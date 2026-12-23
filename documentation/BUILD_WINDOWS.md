# Building on Windows
These steps follow Google's published compatibility tables. They have not been run on this project.

## 1. Install
- Android Studio **Quail 4 (2026.1.4) or newer**. Older versions cannot open AGP 9.4.
- Extract the archive to `C:\dev\phantom`. Keep the path short and ASCII-only (no Turkish characters).
- Tools > SDK Manager > SDK Platforms: **Android API 36**. SDK Tools (tick Show Package Details): **Build-Tools 36.0.0**, **Platform-Tools**, and **Google USB Driver** for Pixel phones (other brands: the maker's USB driver).

## 2. Open and sync (needs internet)
1. File > Open > `C:\dev\phantom\android`, then Trust Project.
2. Settings > Build, Execution, Deployment > Build Tools > Gradle > Gradle JDK: the bundled JDK (17 or newer).
3. Let sync finish. Do not accept version upgrades before the first build.

## 3. Create the Gradle wrapper scripts
The archive has only `gradle-wrapper.properties`; `gradlew.bat` and the wrapper jar are missing.
In the Gradle tool window choose Execute Gradle Task and run `gradle wrapper`. Keep the generated files.

## 4. Build and test (Terminal tab, PowerShell, in `android\`)
    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    .\gradlew.bat --version
    .\gradlew.bat :core:check :app:assembleDebug
Expected: "36 checks passed" and BUILD SUCCESSFUL.
APK: `app\build\outputs\apk\debug\app-debug.apk`
Without the wrapper you can use Build > Generate App Bundles or APKs > Generate APKs (menu names vary by version).

## 5. If the build fails
    .\gradlew.bat --version *> versions.txt
    .\gradlew.bat :core:check :app:assembleDebug --stacktrace --console=plain *> build-log.txt
If sync itself fails, copy the whole error from the Build window. Send both files; do not edit versions to work around errors first.

## 6. Install and capture Logcat
Enable USB debugging on each phone and accept the prompt.

    $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    & $adb devices
    & $adb -s SERIAL install -r app\build\outputs\apk\debug\app-debug.apk
    & $adb -s SERIAL logcat -c
    # reproduce the problem, then:
    & $adb -s SERIAL logcat -d -v threadtime > phone-a-full.txt
    & $adb -s SERIAL logcat -d -s PHANTOM AndroidRuntime > phone-a-app.txt
    & $adb -s SERIAL logcat -d -b crash > phone-a-crash.txt
Replace SERIAL with the value from `adb devices`; repeat for phone B. Full logs can contain personal device data, so check them before sharing.

Then run the device table in SETUP.md. An emulator is not a substitute for two phones.
