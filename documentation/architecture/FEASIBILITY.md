# PHANTOM: Feasibility Assessment (Phase 1, 23 December 2026)

Nothing here has been tested on a phone. Platform behaviour comes from vendor documentation and prior knowledge, and each row must be confirmed on devices.

## 1. What each platform supports
| Capability | Android | iOS |
|---|---|---|
| BLE scan / GATT client | Yes | Yes (CBCentralManager) |
| BLE advertise / GATT server | Yes, but not on every device: check at runtime | Yes (CBPeripheralManager) |
| Both roles at once | Usually | Yes |
| Advertisement content | UUIDs, service and manufacturer data | Service UUIDs and local name only |
| L2CAP channels | API 29+ | iOS 11+ |
| Bluetooth Classic for apps | RFCOMM | MFi accessories only: not usable |
| Wi-Fi Direct | Yes | No public API |
| Wi-Fi Aware | API 26+, hardware dependent | iOS 26+, iPhone 12+, system pairing step |
| Local Wi-Fi (mDNS + TCP) | Yes | Yes, with local network permission |

## 2. Android to iOS
BLE GATT is the only baseline. Both sides use one custom service UUID. Local Wi-Fi is a second path when both share a network. Wi-Fi Aware is a later experiment: shared standard does not prove interoperability.

## 3. Symmetric P2P on one phone
Each phone runs a GATT server + advertiser (incoming) and a scanner + GATT client (outgoing). If both connect to each other, both sides exchange a random 16-byte nonce after connecting; the link opened by the side with the lower nonce survives. No long-term ID is advertised.

## 4. Sessions and protocols
| Need | Choice | Reason |
|---|---|---|
| Live 1:1 | Noise `Noise_XX_25519_ChaChaPoly_SHA256` (snow) | Mutual authentication, forward secrecy, small. snow's upstream README states it has no formal audit |
| Identity | Ed25519 key signs the Noise X25519 static key | Separates signing from key agreement |
| Offline 1:1 (Phase 10) | Double Ratchet; evaluate vodozemac and libsignal | Noise XX needs both peers online. libsignal is AGPL-3.0, which affects app licensing. Review current vodozemac advisories before adopting |
| Groups (Phase 12) | MLS (OpenMLS) | RFC 9420. Needs agreed commit order (see below) |
| Storage | SQLCipher | Encrypted SQLite |

## 5. BLE limits
- Payload per write is MTU minus 3 (20 bytes by default, at most 512), so fragmentation is mandatory.
- Expect roughly tens of KB/s (estimate, to be measured). Large video over BLE is impractical.
- Few concurrent links are reliable; cap at 4 for the MVP.
- Range varies widely with bodies, walls and hardware.
- A fixed service UUID reveals that someone nearby runs PHANTOM.

## 6. Offline delivery and mesh
Sender queues ciphertext; opt-in relays hold copies with expiry and quota; the recipient returns an encrypted acknowledgement. Practical mesh is small, delay-tolerant, bounded flooding (TTL ≤ 7, duplicate cache). Delivery cannot be guaranteed.

## 7. Foreground and background
| Function | Android | iOS |
|---|---|---|
| Discover and connect | Foreground, or foreground service (`connectedDevice`) with visible notification | Full in foreground |
| Background scan | Foreground service; vendor battery managers may still kill it | Only for specified UUIDs, slower, duplicates merged |
| Background advertising | Foreground service | UUID moves to an overflow area: Android generally cannot discover it |
| After user force-quits / force-stops | Stops | Stops |

So "Android finds a backgrounded iPhone" must not be promised.

## 8. Battery
Scan in duty cycles (for example 10 s on, 20 s off), low-power advertising, faster modes only while the Nearby screen is open, user-selectable intensity, stop relaying at low battery.

## 9. Native versus Flutter
Flutter: screens only. Kotlin/Swift: BLE, Wi-Fi, lifecycle, Keystore/Keychain, permissions. Rust (UniFFI bindings): packets, fragmentation, crypto, routing, storage logic. Private keys never cross into Dart.

## 10. Points where the spec needs changing
1. **Secure Enclave / Keystore:** hardware stores do not uniformly support Curve25519. Wrap the private keys with a hardware-backed AES (Android) or Keychain-protected key (iOS).
2. **MLS without a server:** concurrent commits can fork a group. All members stay equal; see SECURITY_LAYERS.md for conflict resolution.
3. **Disappearing / deleted messages:** cannot be enforced on a recipient's phone.
4. **Android 11 and older:** BLE scanning needs location permission. Proposal: minSdk 31 (Android 12) to avoid it.
5. **Android 17 (target SDK 37):** local network access needs `ACCESS_LOCAL_NETWORK`; this matters once Wi-Fi is added.
6. **Design references:** the screenshots show other products. Use them for mood only, not their logos or assets. "Logout" and "2-step verification" do not fit an app without accounts.

## Sources
- https://developer.android.com/privacy-and-security/local-network-permission
- https://digital-markets-act.ec.europa.eu/factsheet-how-dma-making-smartphones-better-interoperability-and-data-portability-case-studies-2026-05-11_en
- https://github.com/mcginty/snow
