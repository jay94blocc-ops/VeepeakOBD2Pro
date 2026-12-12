package com.veepeak.obd2pro.data.obd

enum class ObdPid(
    val command: String,
    val label: String,
    val unit: String,
    val expectedResponsePrefix: String
) {
    ENGINE_RPM("010C", "Engine RPM", "RPM", "410C"),
    VEHICLE_SPEED("010D", "Vehicle Speed", "km/h", "410D"),
    COOLANT_TEMP("0105", "Coolant Temp", "°C", "4105"),
    THROTTLE_POS("0111", "Throttle", "%", "4111"),
    ENGINE_LOAD("0104", "Engine Load", "%", "4104"),
    INTAKE_TEMP("010F", "Intake Temp", "°C", "410F"),
    BATTERY_VOLTAGE("ATRV", "Battery", "V", "")
}

data class ObdTelemetry(
    val rpm: Int = 0,
    val speedKmh: Int = 0,
    val coolantTempC: Int = 0,
    val throttlePercent: Float = 0f,
    val engineLoadPercent: Float = 0f,
    val intakeTempC: Int = 0,
    val batteryVolts: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class DtcSeverity { INFO, WARNING, CRITICAL }

data class DiagnosticTroubleCode(
    val code: String,
    val description: String,
    val system: String,
    val severity: DtcSeverity = DtcSeverity.WARNING
)

/** Snapshot of engine/vehicle conditions captured by the ECU when a DTC was set (Mode 02). */
data class FreezeFrameData(
    val triggerDtc: String,
    val rpm: Int,
    val speedKmh: Int,
    val coolantTempC: Int,
    val engineLoadPercent: Float,
    val throttlePercent: Float
)

enum class AdapterTransport { BLE, CLASSIC_RFCOMM, SIMULATOR }

data class VeepeakAdapter(
    val name: String,
    val address: String,
    val transport: AdapterTransport,
    val rssi: Int? = null
)

sealed interface ObdConnectionState {
    data object Disconnected : ObdConnectionState
    data class Connecting(val adapter: VeepeakAdapter) : ObdConnectionState
    data class Connected(val adapter: VeepeakAdapter, val protocolName: String) : ObdConnectionState
    data class Error(val message: String) : ObdConnectionState
}
