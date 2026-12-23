package app.phantom

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
    private lateinit var output: TextView
    private lateinit var link: BleLink
    private var afterGrant: (() -> Unit)? = null

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_TURNING_OFF) {
                link.stop()
                output.append("Bluetooth turned off; stopped\n")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        output = text("", 14f)
        output.setTextIsSelectable(true)
        link = BleLink(applicationContext) {
            Log.i("PHANTOM", it) // status text only: no keys or payloads
            output.append("$it\n")
        }

        val identity = try {
            "Your fingerprint\n" + IdentityStore(this).loadOrCreate().fingerprint()
        } catch (e: Exception) {
            "Identity error: ${e.message}"
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(text("PHANTOM", 28f).apply { setTextColor(Color.rgb(0, 230, 118)) })
            addView(text("DEVELOPER TEST. NOT A MESSENGER. The link test is unencrypted and unauthenticated and sends random bytes only.", 14f))
            addView(text(identity, 16f).apply { setPadding(0, 32, 0, 32) })
            addView(button("Be visible") { withBluetooth { link.beVisible() } })
            addView(button("Find nearby and test link") { withBluetooth { link.findAndTest() } })
            addView(button("Stop") { link.stop(); output.append("Stopped\n") })
            addView(output)
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        })
    }

    private fun text(value: String, size: Float) = TextView(this).apply {
        text = value; textSize = size; setTextColor(Color.WHITE)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label; setOnClickListener { action() }
    }

    private fun withBluetooth(action: () -> Unit) {
        if (permissions.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            afterGrant = action
            requestPermissions(permissions, 1)
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        when {
            adapter == null -> output.append("No Bluetooth on this device\n")
            !adapter.isEnabled -> startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> action()
        }
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        val action = afterGrant
        afterGrant = null
        if (results.isNotEmpty() && results.all { it == PackageManager.PERMISSION_GRANTED }) action?.let(::withBluetooth)
        else output.append("Nearby devices permission is needed to find and be found. Enable it in Settings > Apps.\n")
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(bluetoothState, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    // Foreground only for now.
    override fun onStop() {
        unregisterReceiver(bluetoothState)
        link.stop()
        super.onStop()
    }
}
