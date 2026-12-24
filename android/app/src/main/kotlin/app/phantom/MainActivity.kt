package app.phantom

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.phantom.core.LogLevel
import app.phantom.transport.BleTransportAdapter
import app.phantom.transport.TransportListener
import app.phantom.transport.TransportState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_LOG_LINES = 300

class MainActivity : Activity(), TransportListener {
    private val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
    private lateinit var transport: BleTransportAdapter
    private val lines = ArrayDeque<Pair<String, Int>>()
    private var fingerprint: String? = null
    private var afterGrant: (() -> Unit)? = null
    private val pulses = HashMap<View, ObjectAnimator>()

    private fun <T : View> view(id: Int): T = findViewById(id)

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_TURNING_OFF) {
                transport.stopAll()
                onLog(getString(R.string.bluetooth_off))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        view<View>(R.id.root).setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        transport = BleTransportAdapter(applicationContext)
        showIdentity()

        press(view(R.id.visibleButton)) {
            if (transport.isVisible) transport.stopAdvertising()
            else withBluetooth { transport.startAdvertising() }
        }
        press(view(R.id.findButton)) {
            if (!transport.isDiscovering) withBluetooth { transport.startDiscovery() }
        }
        press(view(R.id.stopButton)) {
            transport.stopAll()
            onLog("Stopped")
        }
        press(view(R.id.identityCard)) { copyFingerprint() }
        press(view(R.id.copyFingerprint)) { copyFingerprint() }
        view<View>(R.id.logToggle).setOnClickListener { toggleLog() }
        view<View>(R.id.clearLog).setOnClickListener {
            lines.clear()
            drawLog()
        }
        view<View>(R.id.copyLog).setOnClickListener {
            copy("PHANTOM log", lines.joinToString("\n") { it.first }, R.string.log_copied)
        }
        keepTouches(view(R.id.logScroll))
        keepTouches(view(R.id.logText))
        updateChevron()
        transport.setListener(this)
    }

    private fun showIdentity() {
        val text = view<TextView>(R.id.fingerprint)
        try {
            val value = IdentityStore(this).loadOrCreate().fingerprint()
            fingerprint = value
            text.text = value.split(" ").chunked(4).joinToString("\n") { it.joinToString("  ") }
        } catch (e: Exception) {
            text.text = "Identity error: ${e.message}"
            view<View>(R.id.keystoreBadge).visibility = View.GONE
            view<View>(R.id.copyFingerprint).visibility = View.GONE
        }
    }

    // ---- Interaction ----
    @SuppressLint("ClickableViewAccessibility") // returns false, so clicks and accessibility still work
    private fun press(target: View, action: () -> Unit) {
        target.setOnTouchListener { v, event ->
            val scale = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> 0.98f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 1f
                else -> null
            }
            if (scale != null) v.animate().scaleX(scale).scaleY(scale).setDuration(80).start()
            false
        }
        target.setOnClickListener {
            it.performHapticFeedback(
                if (it.id == R.id.identityCard || it.id == R.id.copyFingerprint) HapticFeedbackConstants.KEYBOARD_TAP
                else HapticFeedbackConstants.VIRTUAL_KEY)
            action()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun keepTouches(target: View) {
        target.setOnTouchListener { v, _ ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
    }

    private fun copy(label: String, value: String, confirmation: Int) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(this, confirmation, Toast.LENGTH_SHORT).show()
    }

    private fun copyFingerprint() {
        copy("PHANTOM fingerprint", fingerprint ?: return, R.string.fingerprint_copied)
        val button = view<TextView>(R.id.copyFingerprint)
        button.setText(R.string.copied)
        button.postDelayed({ button.setText(R.string.copy) }, 1500)
    }

    // ---- State ----
    override fun onStateChanged(state: TransportState) {
        val (label, color, pill) = when (state) {
            TransportState.IDLE -> Triple(R.string.state_ready, R.color.text_muted, R.drawable.pill_neutral)
            TransportState.ADVERTISING -> Triple(R.string.state_advertising, R.color.accent_green, R.drawable.pill_green)
            TransportState.SCANNING -> Triple(R.string.state_scanning, R.color.accent_cyan, R.drawable.pill_cyan)
            TransportState.CONNECTING -> Triple(R.string.state_connecting, R.color.accent_cyan, R.drawable.pill_cyan)
            TransportState.CONNECTED -> Triple(R.string.state_connected, R.color.accent_green, R.drawable.pill_green)
            TransportState.ERROR -> Triple(R.string.state_error, R.color.accent_red, R.drawable.pill_red)
        }
        view<View>(R.id.statePill).setBackgroundResource(pill)
        view<TextView>(R.id.stateText).apply { setText(label); setTextColor(getColor(color)) }
        val dot = view<View>(R.id.stateDot)
        dot.backgroundTintList = ColorStateList.valueOf(getColor(color))
        pulse(dot, state == TransportState.ADVERTISING || state == TransportState.SCANNING ||
            state == TransportState.CONNECTING)

        val visible = transport.isVisible
        view<View>(R.id.visibleButton).setBackgroundResource(if (visible) R.drawable.btn_active else R.drawable.btn_idle)
        view<TextView>(R.id.visibleText).setText(if (visible) R.string.visible_stop else R.string.be_visible)
        val visibleDot = view<View>(R.id.visibleDot)
        visibleDot.visibility = if (visible) View.VISIBLE else View.GONE
        pulse(visibleDot, visible)

        val busy = transport.isDiscovering
        view<View>(R.id.findButton).apply { isEnabled = !busy; alpha = if (busy) 0.6f else 1f }
        view<View>(R.id.progress).visibility = if (busy) View.VISIBLE else View.GONE
        view<TextView>(R.id.findText).setText(when {
            busy && state == TransportState.CONNECTING -> R.string.connecting
            busy -> R.string.scanning
            transport.isActive && state == TransportState.CONNECTED -> R.string.test_again
            else -> R.string.find_test
        })

        val active = transport.isActive
        view<Button>(R.id.stopButton).apply {
            isEnabled = active
            setBackgroundResource(if (active) R.drawable.btn_stop_active else R.drawable.btn_stop_idle)
            setTextColor(getColor(if (active) R.color.accent_red else R.color.text_muted))
        }
    }

    private fun pulse(target: View, on: Boolean) {
        if (on) {
            if (target in pulses) return
            pulses[target] = ObjectAnimator.ofFloat(target, View.ALPHA, 1f, 0.25f).apply {
                duration = 700
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        } else {
            pulses.remove(target)?.cancel()
            target.alpha = 1f
        }
    }

    // ---- Log ----
    override fun onLog(message: String) {
        Log.i("PHANTOM", message) // status text only: no keys or payloads
        val color = when (LogLevel.of(message)) {
            LogLevel.SUCCESS -> R.color.accent_green
            LogLevel.INFO -> R.color.accent_cyan
            LogLevel.WARNING -> R.color.accent_amber
            LogLevel.ERROR -> R.color.accent_red
            LogLevel.PLAIN -> R.color.text_secondary
        }
        val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
        lines.addLast("[$time] $message" to getColor(color))
        while (lines.size > MAX_LOG_LINES) lines.removeFirst()
        drawLog()
    }

    override fun onLinkSuccess() {
        view<View>(R.id.statePill).performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    override fun onError(message: String) {
        view<View>(R.id.statePill).performHapticFeedback(HapticFeedbackConstants.REJECT)
    }

    private fun drawLog() {
        val text = SpannableStringBuilder()
        for ((line, color) in lines) {
            val start = text.length
            text.append(line).append('\n')
            text.setSpan(ForegroundColorSpan(color), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        view<TextView>(R.id.logText).text = text
        val scroll = view<ScrollView>(R.id.logScroll)
        scroll.post { scroll.smoothScrollTo(0, scroll.getChildAt(0).height) }
    }

    private fun toggleLog() {
        val scroll = view<View>(R.id.logScroll)
        scroll.visibility = if (scroll.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        updateChevron()
    }

    private fun updateChevron() {
        val open = view<View>(R.id.logScroll).visibility == View.VISIBLE
        view<TextView>(R.id.logToggle).text = getString(R.string.log_title) + if (open) "  ▾" else "  ▸"
    }

    // ---- Permissions and lifecycle ----
    private fun withBluetooth(action: () -> Unit) {
        if (permissions.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            afterGrant = action
            requestPermissions(permissions, 1)
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        when {
            adapter == null -> onLog(getString(R.string.no_bluetooth))
            !adapter.isEnabled -> startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> action()
        }
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        val action = afterGrant
        afterGrant = null
        if (results.isNotEmpty() && results.all { it == PackageManager.PERMISSION_GRANTED }) action?.let(::withBluetooth)
        else onLog(getString(R.string.need_permission))
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(bluetoothState, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    // Foreground only for now.
    override fun onStop() {
        unregisterReceiver(bluetoothState)
        transport.stopAll()
        super.onStop()
    }
}
