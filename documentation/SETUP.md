# Build and test on two Android 12+ phones

## Prerequisites
Android Studio (includes a JDK), SDK Platform 36, Build-Tools 36.0.0, Platform-Tools. On each phone: tap Build number 7 times, enable USB debugging.

## Build (from `android/`)
Open the folder in Android Studio and sync, then run Build > Build APK(s). From a terminal with Gradle 9.6 installed:

    gradle wrapper
    ./gradlew :core:check :app:assembleDebug
    adb devices
    adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk

## Device test (record pass/fail, phone models, Android versions)
| # | Step | Expected |
|---|---|---|
| 1 | Install on A and B | Both open |
| 2 | Compare fingerprints | Different |
| 3 | Force-stop, reopen | Each keeps its fingerprint |
| 4 | A: Be Visible | "Visible to nearby PHANTOM phones" |
| 5 | B: Find Nearby & Test Link | "HELLO exchanged", then "TEST OK ... frames each way" (more than 1) |
| 6 | Stop both, swap roles | Same |
| 7 | Both at once: Be Visible, then Find | Both report TEST OK (note any duplicate or failure) |
| 8 | After TEST OK, turn A's Bluetooth off | No crash; B reports disconnect and retries |
| 9 | Within 30 s turn A's Bluetooth on, tap Be Visible | B reaches TEST OK again |
| 10 | Leave A off for about 2 minutes | B gives up after 5 retries |
| 11 | Repeat 4-5 in airplane mode with Bluetooth on | TEST OK |
| 12 | A taps Stop All after TEST OK | Note whether B sees the disconnect (may vary by phone) |

Keep both apps in the foreground. Logs: `adb -s <serial> logcat -d > phone.txt`; the on-screen lines also appear under the Logcat tag PHANTOM. See BUILD_WINDOWS.md.
