# VeepeakOBD2Pro

Native Android (Kotlin + Jetpack Compose + Material 3) OBD-II diagnostic and live telemetry app designed for **Veepeak Bluetooth adapters** (OBDCheck BLE, BLE+, and Classic ELM327) with adaptive layout support for **Samsung Galaxy Z Fold 8 Ultra** and large-screen foldables.

## Features Scaffolded

- **ELM327 OBD-II Protocol Layer (`data/obd`)**:
  - Standard AT initialization sequence (`ATZ`, `ATE0`, `ATL0`, `ATS0`, `ATH0`, `ATSP0`)
  - Veepeak BLE GATT UUID constants (`FFF0` / `FFF1` / `FFF2`) and Classic SPP RFCOMM UUID
  - Mode 01 PID parsers (RPM, Vehicle Speed, Coolant Temp, Throttle Position, Engine Load, Intake Temp, Battery Voltage)
  - Mode 03 SAE J2012 DTC parser & Mode 04 clear command
- **Connection & Simulator Layer (`data/bluetooth`)**:
  - `VeepeakConnectionManager` interface with a built-in **Quick Demo Simulator** for testing live telemetry and DTC workflows without a physical vehicle
- **Galaxy Z Fold Adaptive UI (`ui/adaptive`, `ui/VeepeakApp.kt`)**:
  - `WindowInfoTracker` posture detection (`Normal`, `BookPosture`, `TabletopPosture`)
  - `NavigationBar` on the narrow cover screen and `NavigationRail` + dual-pane Telemetry/Diagnostics layout on the unfolded inner display
  - Android 12+ (`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`) and legacy Bluetooth manifest permissions

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
