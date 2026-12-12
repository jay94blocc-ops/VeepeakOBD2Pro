# VeepeakOBD2Pro

Native Android (Kotlin + Jetpack Compose + Material 3) OBD-II diagnostic and live telemetry app designed for **Veepeak Bluetooth adapters** (OBDCheck BLE, BLE+, and Classic ELM327) with adaptive layout support for **Samsung Galaxy Z Fold 8 Ultra** and large-screen foldables.

## Features Implemented

- **ELM327 OBD-II Protocol & Session Layer (`data/obd`)**:
  - Standard AT initialization sequence (`ATZ`, `ATE0`, `ATL0`, `ATS0`, `ATH0`, `ATSP0`, `ATDP`)
  - Serialized `Elm327Session` with `>` prompt framing and chunked BLE notification reassembly
  - Mode 01 PID parsers (RPM, Vehicle Speed, Coolant Temp, Throttle Position, Engine Load, Intake Temp, Battery Voltage)
  - Mode 03 SAE J2012 DTC parser, Mode 02 Freeze-Frame snapshot reader, & Mode 04 clear command
- **Bluetooth BLE GATT & Classic SPP Transports (`data/bluetooth`)**:
  - `VeepeakBleTransport`: Android `BluetoothGatt` transport targeting Veepeak `FFF0` (`FFF1` notify / `FFF2` write) with fallback to `FFE0` (`FFE1`), API 26–35 compatible
  - `VeepeakClassicTransport`: Classic Bluetooth SPP (`BluetoothSocket` RFCOMM UUID `00001101-...`)
  - `AndroidVeepeakConnectionManager`: BLE scanning + bonded Classic device discovery + built-in **Quick Demo Simulator**
  - `BluetoothPermissions`: runtime permission handling (`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` on Android 12+, `ACCESS_FINE_LOCATION` on Android 8–11)
- **Trip / PID CSV Data Logger & ShareSheet Export (`data/logging`)**:
  - `TelemetryCsvLogger`: records live OBD-II telemetry samples to timestamped CSV files (`veepeak_trip_YYYYMMDD_HHmmss.csv`) in app external storage
  - `TripShareHelper` + `FileProvider`: one-tap export of saved trip CSV files via the Android ShareSheet
- **Custom Radial Canvas Gauges, Sparkline Chart & Galaxy Z Fold Adaptive UI (`ui/components`, `ui/adaptive`, `ui/VeepeakApp.kt`)**:
  - `RadialGaugeCard`: animated Compose `Canvas` radial tachometer (with redline warning zone) and speedometer (km/h + mph)
  - `TelemetrySparklineCard`: rolling 60-sample dual-series Compose `Canvas` trend chart (RPM + Speed)
  - `WindowInfoTracker` posture detection (`Normal`, `BookPosture`, `TabletopPosture`)
  - **Tabletop Mode**: split-hinge cockpit with radial HUD gauges on the upper display and touch controls / sparkline / CSV logger / secondary PIDs on the lower deck
  - **Book / Expanded Mode**: `NavigationRail` + side-by-side Telemetry & Diagnostics (including Mode 02 Freeze-Frame) panes
  - **Cover Screen**: compact `NavigationBar` layout

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
