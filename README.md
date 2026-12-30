<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Karnage Blink Icon" width="84" />
  <h1>Karnage Blink (Android)</h1>
  <p>Android companion app for the <strong>Karnage Blink</strong> wireless gaming mouse (T331 HID protocol).</p>
  <img src="app/src/main/res/drawable/mouse_blink.png" alt="Karnage Blink Gaming Mouse" width="220" />
</div>

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Jetpack Glance** home screen widgets. It talks directly to the mouse over **USB OTG** (wired `248A:5D2E` / 2.4 GHz dongle `249A:5C2F`) and monitors **BLE** battery levels (`248A:8266`) — no PC required.

## Features

- **Mouse Configuration (T331 HID Protocol)**
  - DPI levels & per-stage DPI colors
  - Polling / report rate (`125 / 250 / 500 / 1000 Hz`)
  - Lighting modes & RGB color picker
  - Button remapping (clicks, DPI controls, scroll, media keys, triple fire, disable)
  - Sleep timer & factory reset
- **Live Battery & Notifications**
  - Foreground notification service for live DPI change alerts and ongoing battery status
  - BLE & connected accessory battery tracking
- **Home Screen Widgets (Jetpack Glance)**
  - **Karnage Battery** (`2×1` pill)
  - **Karnage Controls** (`4×1` quick controls)
  - **Karnage Mini Battery** (`1×1`)
  - **Karnage DPI Pill** (`1×1`)
  - **All Devices Battery** (`4×1` dynamic widget for tablet, pen, mouse, keyboard, buds)

## Download

Grab the latest APK from [Releases](https://github.com/SweetGiraffo/KarnageBlinkAndroid/releases).

## Requirements & Build

- **Min SDK:** Android 8.0 (API 26)
- **Target / Compile SDK:** Android 15 (API 35)
- **JDK:** 17
- **Permissions:** USB host (optional), Bluetooth LE (optional), Notifications, Foreground service

```bash
./gradlew assembleDebug
```
