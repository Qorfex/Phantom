package app.phantom.transport

/**
 * Build-time transport switches.
 *
 * BLE is always priority #1. A private relay is optional and off. Enabling one later requires
 * implementing [RelayTransport], setting [RELAY_ENABLED], configuring a TLS endpoint and
 * explicitly adding the INTERNET permission to AndroidManifest.xml. Flipping the flag alone
 * does nothing.
 */
object TransportConfig {
    const val RELAY_ENABLED = false
    const val RELAY_ENDPOINT = ""
}
