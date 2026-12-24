package app.phantom.transport

import android.content.Context
import app.phantom.BleLink

/** Thin wrapper over [BleLink]. "Discovery" currently means: find a peer and run the link test. */
class BleTransportAdapter(context: Context) : TransportLayer {
    private var listener: TransportListener? = null
    private var linked = false
    private var reportedError: String? = null
    private val link = BleLink(context) { listener?.onLog(it) }.also { it.onStatus = ::publish }

    override val name = "ble"
    val isVisible get() = link.isVisible
    val isDiscovering
        get() = link.clientState == TransportState.SCANNING || link.clientState == TransportState.CONNECTING
    val isActive get() = link.isVisible || link.clientState != TransportState.IDLE

    val state: TransportState
        get() {
            val client = link.clientState
            return when {
                client == TransportState.CONNECTED || link.hasIncomingLink -> TransportState.CONNECTED
                client != TransportState.IDLE -> client
                link.lastError != null -> TransportState.ERROR
                link.isAdvertising -> TransportState.ADVERTISING
                else -> TransportState.IDLE
            }
        }

    override fun startAdvertising() = link.beVisible()
    override fun stopAdvertising() = link.stopVisible()
    override fun startDiscovery() = link.findAndTest()
    override fun stopDiscovery() = link.stopDiscovery()
    override fun stopAll() = link.stop()

    override fun setListener(listener: TransportListener) {
        this.listener = listener
        publish()
    }

    private fun publish() {
        val target = listener ?: return
        target.onStateChanged(state)
        val nowLinked = link.clientState == TransportState.CONNECTED
        if (nowLinked && !linked) target.onLinkSuccess()
        linked = nowLinked
        val error = link.lastError
        if (error != null && error != reportedError) target.onError(error)
        reportedError = error
    }
}
