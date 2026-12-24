# PHANTOM project status (23 December 2026)

## Phase 2: OPEN
No Android build, install or device test has happened.

## UI overhaul (source only: not compiled or run)
- Dark single-screen dashboard from XML resources and framework widgets; no new dependencies.
- State pill, identity card with copy, three action buttons, collapsible colored log (300 lines).
- Turkish locale: `textAllCaps="false"`, `Locale.ROOT` for log classification and timestamps.
- `transport/`: `TransportLayer`, `BleTransportAdapter` (wraps BleLink), `RelayTransport` (no-op, never created), `TransportConfig` (relay off). No INTERNET permission.
- `BleLink.kt` gained status hooks and separate stop calls; not compiled, so behaviour is unverified.
- `core/LogLevel.java` classifies log lines and is unit tested.
- An interrupted edit had left two UI versions mixed (layout did not match MainActivity). Reconciled and reference-checked.

## Status by level
| Level | What is in it |
|---|---|
| Verified working in the app | Nothing |
| Compiled | Java core and its tests only (JDK 21 compiler module, Bouncy Castle 1.77; not through Gradle) |
| Unit tested | 41/41 Java checks; 3/3 Python tests (framing reference) |
| Written, not compiled or tested | All Kotlin, manifest, Gradle files |
| Physical devices | None |

## Components
| Component | Compiled | Unit tested |
|---|---|---|
| Packet, Fragments, Reassembly, SendQueue | Yes | Yes |
| Identity (keys, binding, fingerprint) | Yes | Yes |
| IdentityVault | Yes | Yes, with test AES-GCM and in-memory store |
| IdentityStore (Android Keystore, file) | No | No |
| BleLink (BLE, retries, reconnect, echo) | No | No |
| MainActivity (UI, permissions, Bluetooth state) | No | No |

## Build configuration (checked against published tables, never executed)
| Item | Value |
|---|---|
| AGP / Gradle | 9.4.0 / 9.6.0 (AGP 9.4 minimum) |
| Android Studio | Quail 4 2026.1.4 or newer |
| JDK / bytecode | 17 or newer / 17 |
| Kotlin | Built into AGP 9; no separate plugin |
| compileSdk / targetSdk / minSdk | 36 / 36 / 31 |
| Build-Tools | 36.0.0 |
| Only external library | org.bouncycastle:bcprov-jdk18on:1.86 |
| Wrapper | Properties file only; scripts and jar missing; no distribution checksum |

Newer AGP releases exist (9.5); 9.4.0 is kept for the first build.

## Permissions (Android 12+)
BLUETOOTH_SCAN (neverForLocation), BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, requested at runtime. No location, internet, storage or legacy Bluetooth permissions. No foreground service: the test runs only while the app is open. Reviewed in source only.

## Echo test
Debug builds only (`FLAG_DEBUGGABLE`); release builds refuse to advertise or scan. Unencrypted and unauthenticated; random bytes; nothing received is displayed. This gate is untested. Remove the test in Phase 4.

## Latest changes
- Fixed a likely compile error: `@file:SuppressLint` moved to the class.
- Echo test limited to debug builds; on-screen warning strengthened.
- Status lines now also go to Logcat (tag PHANTOM) and are selectable.
- Added BUILD_WINDOWS.md and PEER_ARBITRATION.md.

## Known limits
- Duplicate links when both phones connect to each other (see documentation/architecture/PEER_ARBITRATION.md).
- Reconnect takes the first PHANTOM peer found.
- If MTU negotiation fails (23 bytes), the 2,000-byte test may exceed its 20 s timeout.
- Any nearby device can use the echo while a debug build is visible.
- No authentication, encryption, chat, delivery status or message storage.
- Keystore hardware backing is not checked.

## To close Phase 2
1. `:core:check` and `:app:assembleDebug` succeed on a workstation.
2. APK installs on two Android 12+ phones.
3. documentation/SETUP.md device table passes, or failures are resolved or recorded.
