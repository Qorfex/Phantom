package app.phantom.transport

/**
 * Placeholder for an optional private relay. Every method is a no-op: no sockets, no network
 * calls, no exceptions. Nothing in the app creates it.
 *
 * A future phase would put a TLS WebSocket or QUIC client here. It may carry only end-to-end
 * encrypted ratchet or Noise ciphertext, never plaintext, and BLE must keep working without it.
 * A relay would still see IP addresses, timing and sizes: update the threat model first.
 */
class RelayTransport : TransportLayer {
    override val name = "relay"
    override fun startAdvertising() = Unit
    override fun stopAdvertising() = Unit
    override fun startDiscovery() = Unit
    override fun stopDiscovery() = Unit
    override fun stopAll() = Unit
    override fun setListener(listener: TransportListener) = Unit
}
