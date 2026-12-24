<div align="center">

# 👻 PHANTOM

**Decentralized, Off-Grid Bluetooth Low Energy (BLE) Communication Prototype for Android**

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Protocol](https://img.shields.io/badge/Transport-Bluetooth%20LE-0082FC?style=for-the-badge&logo=bluetooth&logoColor=white)](#)
[![Phase](https://img.shields.io/badge/Milestone-Phase%203%20UI%20%26%20Link%20Test-00E676?style=for-the-badge)](#roadmap--milestones)
[![Security](https://img.shields.io/badge/Security-DEV%20TEST%20%7C%20NO%20E2EE%20YET-F59E0B?style=for-the-badge)](#development-status--security-notice)

<br />

<img src="documentation/Screenshot.png" alt="PHANTOM Phase 3 UI" width="320" />

</div>

---

## 📌 Overview

**PHANTOM** is an experimental Android project exploring **peer-to-peer, internet-independent communication** using Bluetooth Low Energy (BLE). The goal is to build a resilient foundation for anonymous device discovery and local link verification without relying on cellular networks or centralized servers.

---

## ⚠️ Development Status & Security Notice

> **DEV TEST · NO E2EE YET**  
> This milestone is strictly a **BLE Link Test & UI Prototype**. Communication during testing is currently **unencrypted and unauthenticated**, transmitting random test bytes only. End-to-End Encryption (E2EE) and cryptographic identity verification are planned for upcoming phases.

---

## ✨ Phase 3 Highlights

* **Anonymous Identity Panel** — Displays an Android **Keystore**-backed anonymous identity fingerprint with one-tap copy support.
* **Bluetooth Link Test Controls** — Clean, distraction-free actions to manage radio visibility and peer discovery:
  * **Be Visible** — Advertises the device to nearby PHANTOM peers.
  * **Find Nearby & Test Link** — Scans for nearby devices and executes a basic link test.
  * **Stop All** — Immediately halts active scanning and advertising.
* **Live Activity Log** — Real-time console view tracking BLE state changes, scan events, and visibility status with built-in **Copy** and **Clear** controls.
* **Dark-First Tactical UI** — High-contrast dark interface designed for readability and rapid field testing.

---

## 🗺️ Roadmap & Milestones

The repository maintains a strict chronological history using isolated branches and tags so each foundation remains preserved.

| Phase | Branch / Tag | Status | Description |
| :--- | :--- | :--- | :--- |
| **Phase 2** | `phase-2-ble-foundation` | ✅ Preserved | Core BLE advertising & scanning foundation |
| **Phase 3** | `phase-3-ui-messenger` | 🚧 Active | Tactical UI, Keystore identity display, link test controls & activity log |
| **Phase 4** | *Planned* | ⏳ Upcoming | End-to-End Encryption (E2EE) & authenticated message framing |

---

## 📂 Repository Structure

```text
Phantom/
├── android/                  # Android Studio project (Kotlin, XML layouts, Gradle)
├── documentation/            # Architecture notes & UI screenshots
│   └── screenshot.png        # Phase 3 application preview
├── tests/                    # Test suites & verification helpers
├── tools/                    # Utility scripts
├── PROJECT_STATUS.md         # Current engineering status log
└── README.md
