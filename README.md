# VeepeakOBD2Pro

Native Android (Kotlin + Jetpack Compose + Material 3) OBD-II diagnostic and live telemetry app designed for **Veepeak Bluetooth adapters** (OBDCheck BLE, BLE+, and Classic ELM327) with adaptive layout support for **Samsung Galaxy Z Fold 8 Ultra** and large-screen foldables.

## Features Implemented

- **ELM327 OBD-II Protocol & Session Layer (`data/obd`)**:
  - Standard AT initialization sequence (`ATZ`, `ATE0`, `ATL0`, `ATS0`, `ATH0`, `ATSP0`, `ATDP`)
  - Serialized `Elm327Session` with `>` prompt framing and chunked BLE notification reassembly
  - Mode 01 PID parsers (RPM, Vehicle Speed, Coolant Temp, Throttle Position, Engine Load, Intake Temp, Battery Voltage)
  - Mode 03 SAE J2012 DTC parser & Mode 04 clear command
- **Bluetooth BLE GATT & Classic SPP Transports (`data/bluetooth`)**:
  - `VeepeakBleTransport`: Android `BluetoothGatt` transport targeting Veepeak `FFF0` (`FFF1` notify / `FFF2` write) with fallback to `FFE0` (`FFE1`), API 26–35 compatible
  - `VeepeakClassicTransport`: Classic Bluetooth SPP (`BluetoothSocket` RFCOMM UUID `00001101-...`)
  - `AndroidVeepeakConnectionManager`: BLE scanning + bonded Classic device discovery + built-in **Quick Demo Simulator** for offline testing
  - `BluetoothPermissions`: runtime permission handling (`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` on Android 12+, `ACCESS_FINE_LOCATION` on Android 8–11)
- **Galaxy Z Fold Adaptive UI (`ui/adaptive`, `ui/VeepeakApp.kt`)**:
  - `WindowInfoTracker` posture detection (`Normal`, `BookPosture`, `TabletopPosture`)
  - `NavigationBar` on the narrow cover screen and `NavigationRail` + dual-pane Telemetry/Diagnostics layout on the unfolded inner display

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
