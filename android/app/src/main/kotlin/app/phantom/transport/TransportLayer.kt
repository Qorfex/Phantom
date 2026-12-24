package app.phantom.transport

enum class TransportState { IDLE, ADVERTISING, SCANNING, CONNECTING, CONNECTED, ERROR }

interface TransportListener {
    fun onStateChanged(state: TransportState)
    fun onLog(message: String)
    fun onLinkSuccess()
    fun onError(message: String)
}

interface TransportLayer {
    val name: String
    fun startAdvertising()
    fun stopAdvertising()
    fun startDiscovery()
    fun stopDiscovery()
    fun stopAll()
    fun setListener(listener: TransportListener)
}
