@file:Suppress("DEPRECATION")           // Android 12 needs the old GATT calls

package app.phantom

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import app.phantom.core.Fragments
import app.phantom.core.Packet
import app.phantom.core.Reassembly
import app.phantom.core.SendQueue
import app.phantom.transport.TransportState
import java.security.SecureRandom
import java.util.UUID

private fun uuid(n: Int) = UUID.fromString("7f2a000$n-9c4b-4f6e-a1d3-5048414e544d")
private val SERVICE = uuid(1)
private val RX = uuid(2)
private val TX = uuid(3)
private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

private const val SCAN_MS = 15_000L
private const val CONNECT_MS = 10_000L
private const val REPLY_MS = 20_000L
private const val SEND_MS = 5_000L
private const val MAX_RECONNECTS = 5
private const val TEST_BYTES = 2000

/**
 * BLE link test: HELLO both ways, then random test bytes echoed back. UNENCRYPTED and
 * unauthenticated; no identities or user messages are sent. All state lives on the main thread.
 */
@SuppressLint("MissingPermission") // MainActivity checks permissions before any call
class BleLink(private val context: Context, private val log: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val random = SecureRandom()

    /** The unauthenticated test must never run in a release build. */
    private val debugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun bytes(n: Int) = ByteArray(n).also(random::nextBytes)
    private fun packet(type: Int, payload: ByteArray) = Packet(type, bytes(16), payload, 0, 0).encode()
    private fun split(packet: ByteArray, mtu: Int) = Fragments.split(packet, random.nextInt(65536), mtu)

    // ---------------- Status for the UI ----------------
    var onStatus: (() -> Unit)? = null
    private val notifyStatus = Runnable { onStatus?.invoke() }

    /** Coalesced and posted, so observers never re-enter a GATT operation. */
    private fun changed() {
        main.removeCallbacks(notifyStatus)
        main.post(notifyStatus)
    }

    private var advertising = false
        set(value) { field = value; changed() }

    /** Message of the last unrecovered failure. */
    var lastError: String? = null
        private set

    private fun problem(message: String) {
        lastError = message
        changed()
        log(message)
    }

    /** True from the moment visibility is requested until it is stopped. */
    val isVisible get() = server != null
    val isAdvertising get() = advertising
    val hasIncomingLink get() = centrals.values.any { it.subscribed }
    val clientState get() = when (stage) {
        Stage.IDLE -> TransportState.IDLE
        Stage.SCANNING, Stage.WAITING -> TransportState.SCANNING
        Stage.CONNECTING, Stage.HELLO, Stage.ECHO -> TransportState.CONNECTING
        Stage.LINKED -> TransportState.CONNECTED
    }

    // ---------------- Incoming side: advertiser and GATT server ----------------
    private class Central(val device: BluetoothDevice) {
        var mtu = 23
        var subscribed = false
        val queue = SendQueue()
        var watchdog: Runnable? = null
    }

    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var tx: BluetoothGattCharacteristic? = null
    private val centrals = HashMap<String, Central>()
    private val serverRx = Reassembly()

    private fun central(device: BluetoothDevice) = centrals.getOrPut(device.address) { Central(device) }

    fun beVisible() {
        if (!debugBuild) return log("Link test is disabled in release builds")
        if (server != null) return log("Already visible")
        lastError = null
        if (!manager.adapter.isMultipleAdvertisementSupported) return problem("This phone cannot advertise over BLE")
        val s = manager.openGattServer(context, serverCallback) ?: return problem("Cannot open GATT server")
        server = s
        changed()
        val service = BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(BluetoothGattCharacteristic(RX,
            BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE))
        val notify = BluetoothGattCharacteristic(TX, BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0)
        notify.addDescriptor(BluetoothGattDescriptor(CCCD,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        service.addCharacteristic(notify)
        tx = notify
        if (!s.addService(service)) {
            stopServer()
            problem("Cannot add service")
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settings: AdvertiseSettings) { main.post {
                if (server == null) return@post
                advertising = true
                log("Visible to nearby PHANTOM phones")
            } }
        override fun onStartFailure(code: Int) { main.post { stopServer(); problem("Advertising failed: $code") } }
    }

    private val serverCallback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            main.post {
                if (server == null) return@post
                advertiser = manager.adapter.bluetoothLeAdvertiser
                val a = advertiser
                if (status != BluetoothGatt.GATT_SUCCESS || a == null) {
                    stopServer()
                    return@post problem("Service setup failed: $status")
                }
                a.startAdvertising(
                    AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                        .setConnectable(true).setTimeout(0).build(),
                    AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(SERVICE)).build(),
                    advertiseCallback)
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            main.post {
                if (server == null) return@post
                if (newState == BluetoothProfile.STATE_CONNECTED) central(device)
                else if (newState == BluetoothProfile.STATE_DISCONNECTED) forget(device.address)
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            main.post { if (server != null) central(device).mtu = mtu }
        }

        override fun onDescriptorWriteRequest(device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            val ok = descriptor.uuid == CCCD && !preparedWrite && offset == 0
            val on = value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            main.post {
                if (ok && server != null) {
                    central(device).subscribed = on
                    changed()
                }
                if (responseNeeded) respond(device, requestId, ok)
            }
        }

        override fun onDescriptorReadRequest(device: BluetoothDevice, requestId: Int, offset: Int,
            descriptor: BluetoothGattDescriptor) {
            main.post {
                val value = if (centrals[device.address]?.subscribed == true)
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                val ok = descriptor.uuid == CCCD && offset == 0
                server?.sendResponse(device, requestId,
                    if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0,
                    if (ok) value else null)
            }
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int,
            characteristic: BluetoothGattCharacteristic, preparedWrite: Boolean, responseNeeded: Boolean,
            offset: Int, value: ByteArray) {
            val ok = characteristic.uuid == RX && !preparedWrite && offset == 0
            val frame = value.copyOf()
            main.post {
                if (responseNeeded) respond(device, requestId, ok)
                if (ok) received(device, frame)
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            main.post {
                val c = centrals[device.address] ?: return@post
                disarm(c)
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    c.queue.sent()
                    pump(c)
                } else retryLater(c)
            }
        }
    }

    private fun respond(device: BluetoothDevice, requestId: Int, ok: Boolean) {
        server?.sendResponse(device, requestId,
            if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, null)
    }

    private fun received(device: BluetoothDevice, frame: ByteArray) {
        if (server == null) return
        val c = central(device)
        try {
            val whole = serverRx.add(device.address, frame, SystemClock.elapsedRealtime()) ?: return
            val p = Packet.decode(whole)
            val reply = when {
                p.type == Packet.HELLO && p.payload.size == 16 -> packet(Packet.HELLO, bytes(16))
                p.type == Packet.DATA && p.payload.size == TEST_BYTES -> whole // echo
                else -> throw IllegalArgumentException("unexpected packet")
            }
            if (!c.subscribed) return log("Peer has not subscribed; no reply")
            log("Received ${whole.size} bytes; replying")
            if (!c.queue.offer(split(reply, c.mtu))) return log("Send queue full; reply dropped")
            pump(c)
        } catch (e: IllegalArgumentException) {
            log("Rejected data: ${e.message}")
        }
    }

    private fun pump(c: Central) {
        transmit(c, c.queue.next() ?: return)
    }

    private fun transmit(c: Central, frame: ByteArray) {
        val s = server ?: return
        val characteristic = tx ?: return
        val accepted = if (Build.VERSION.SDK_INT >= 33) {
            s.notifyCharacteristicChanged(c.device, characteristic, false, frame) == BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.value = frame
            s.notifyCharacteristicChanged(c.device, characteristic, false)
        }
        if (!accepted) return retryLater(c)
        val watchdog = Runnable { drop(c, "No send confirmation") }
        c.watchdog = watchdog
        main.postDelayed(watchdog, SEND_MS)
    }

    private fun retryLater(c: Central) {
        main.postDelayed({
            if (centrals[c.device.address] !== c) return@postDelayed
            val frame = c.queue.retry()
            if (frame == null) drop(c, "Reply failed after retries") else transmit(c, frame)
        }, 100L * c.queue.attempts())
    }

    private fun disarm(c: Central) {
        c.watchdog?.let(main::removeCallbacks)
        c.watchdog = null
    }

    private fun drop(c: Central, reason: String) {
        log(reason)
        server?.cancelConnection(c.device)
        forget(c.device.address)
    }

    private fun forget(address: String) {
        val c = centrals.remove(address) ?: return
        disarm(c)
        serverRx.drop(address)
        changed()
        if (c.subscribed) log("Incoming link closed")
    }

    private fun stopServer() {
        runCatching { advertiser?.stopAdvertising(advertiseCallback) } // throws if Bluetooth is off
        advertiser = null
        centrals.values.forEach {
            disarm(it)
            // Only peers that connected to us; leave our own outgoing link alone.
            if (it.subscribed) server?.cancelConnection(it.device)
        }
        centrals.clear()
        serverRx.clear()
        server?.close()
        server = null
        advertising = false
    }

    // ---------------- Outgoing side: scanner and GATT client ----------------
    private enum class Stage { IDLE, SCANNING, CONNECTING, HELLO, ECHO, LINKED, WAITING }

    private var stage = Stage.IDLE
        set(value) { field = value; changed() }
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var mtu = 23
    private var discovering = false
    private var reconnects = 0
    private var queue = SendQueue()
    private val clientRx = Reassembly()
    private var sentData = ByteArray(0)

    private val deadline = Runnable { fail("Timed out while ${stage.name.lowercase()}") }
    private val writeDeadline = Runnable { fail("No write confirmation") }
    private val reconnect = Runnable { startScan() }

    private fun arm(ms: Long) {
        main.removeCallbacks(deadline)
        main.postDelayed(deadline, ms)
    }

    fun findAndTest() {
        if (!debugBuild) return log("Link test is disabled in release builds")
        resetClient()
        lastError = null
        reconnects = 0
        startScan()
    }

    private fun startScan() {
        val s = manager.adapter.bluetoothLeScanner ?: return problem("Scanner unavailable")
        scanner = s
        stage = Stage.SCANNING
        s.startScan(
            listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback)
        arm(SCAN_MS)
        log("Scanning...")
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            main.post {
                if (stage != Stage.SCANNING) return@post
                stopScan()
                stage = Stage.CONNECTING
                arm(CONNECT_MS)
                log("Found a peer, connecting (signal ${result.rssi} dBm)")
                gatt = result.device.connectGatt(context, false, clientCallback, BluetoothDevice.TRANSPORT_LE)
                if (gatt == null) fail("Connect refused")
            }
        }
        override fun onScanFailed(errorCode: Int) { main.post { fail("Scan failed: $errorCode") } }
    }

    private val clientCallback = object : BluetoothGattCallback() {
        /** Runs on the main thread and ignores callbacks from closed connections. */
        private fun on(g: BluetoothGatt, block: () -> Unit) { main.post { if (g === gatt) block() } }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = on(g) {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                if (!g.requestMtu(517)) discover(g)
            } else fail("Disconnected (status $status)")
        }

        override fun onMtuChanged(g: BluetoothGatt, value: Int, status: Int) = on(g) {
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = value
            discover(g)
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = on(g) {
            if (stage != Stage.CONNECTING) return@on
            val notify = g.getService(SERVICE)?.getCharacteristic(TX)
            val descriptor = notify?.getDescriptor(CCCD)
            if (status != BluetoothGatt.GATT_SUCCESS || notify == null || descriptor == null)
                return@on fail("PHANTOM service not found")
            if (!g.setCharacteristicNotification(notify, true)) return@on fail("Subscribe refused")
            val accepted = if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            } else {
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(descriptor)
            }
            if (!accepted) fail("Subscribe refused")
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = on(g) {
            if (status != BluetoothGatt.GATT_SUCCESS) return@on fail("Subscribe failed: $status")
            stage = Stage.HELLO
            arm(REPLY_MS)
            send(packet(Packet.HELLO, bytes(16)))
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = on(g) {
            main.removeCallbacks(writeDeadline)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                queue.sent()
                pumpClient()
            } else retryWrite(g)
        }

        // Android 13+
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            val frame = value.copyOf()
            on(g) { answer(frame) }
        }

        // Android 12
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val frame = c.value.copyOf()
            on(g) { answer(frame) }
        }
    }

    private fun discover(g: BluetoothGatt) {
        if (discovering || stage != Stage.CONNECTING) return
        discovering = true
        if (!g.discoverServices()) fail("Service discovery refused")
    }

    private fun send(data: ByteArray) {
        if (!queue.offer(split(data, mtu))) return fail("Send queue full")
        pumpClient()
    }

    private fun pumpClient() {
        write(queue.next() ?: return)
    }

    private fun write(frame: ByteArray) {
        val g = gatt ?: return
        val rx = g.getService(SERVICE)?.getCharacteristic(RX) ?: return fail("RX missing")
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val accepted = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(rx, frame, type) == BluetoothStatusCodes.SUCCESS
        } else {
            rx.writeType = type
            rx.value = frame
            g.writeCharacteristic(rx)
        }
        if (accepted) main.postDelayed(writeDeadline, SEND_MS) else retryWrite(g)
    }

    private fun retryWrite(g: BluetoothGatt) {
        val current = queue
        main.postDelayed({
            if (g !== gatt || current !== queue) return@postDelayed
            val frame = current.retry()
            if (frame == null) fail("Write failed after retries") else write(frame)
        }, 100L * current.attempts())
    }

    private fun answer(frame: ByteArray) {
        try {
            val whole = clientRx.add("server", frame, SystemClock.elapsedRealtime()) ?: return
            val p = Packet.decode(whole)
            if (stage == Stage.HELLO && p.type == Packet.HELLO && p.payload.size == 16) {
                log("HELLO exchanged; sending $TEST_BYTES test bytes (MTU $mtu)")
                stage = Stage.ECHO
                arm(REPLY_MS)
                sentData = packet(Packet.DATA, bytes(TEST_BYTES))
                send(sentData)
            } else if (stage == Stage.ECHO && whole.contentEquals(sentData)) {
                main.removeCallbacks(deadline)
                stage = Stage.LINKED
                reconnects = 0
                log("TEST OK: ${whole.size} bytes echoed intact, ${split(whole, mtu).size} frames each way. Link stays open.")
            } else fail("Unexpected reply")
        } catch (e: IllegalArgumentException) {
            fail("Rejected reply: ${e.message}")
        }
    }

    private fun stopScan() {
        runCatching { scanner?.stopScan(scanCallback) } // throws if Bluetooth is off
        scanner = null
    }

    private fun resetClient() {
        main.removeCallbacks(deadline)
        main.removeCallbacks(writeDeadline)
        main.removeCallbacks(reconnect)
        stopScan()
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        stage = Stage.IDLE
        mtu = 23
        discovering = false
        queue = SendQueue()
        clientRx.clear()
    }

    private fun fail(reason: String) {
        resetClient()
        if (reconnects >= MAX_RECONNECTS) return problem("$reason. Gave up after $MAX_RECONNECTS retries.")
        val delay = 1000L shl reconnects
        reconnects++
        stage = Stage.WAITING
        log("$reason. Retry $reconnects in ${delay / 1000} s")
        main.postDelayed(reconnect, delay)
    }

    fun stopVisible() = stopServer()

    fun stopDiscovery() = resetClient()

    fun stop() {
        lastError = null
        resetClient()
        stopServer()
    }
}
