package com.veepeak.obd2pro.data.bluetooth

import com.veepeak.obd2pro.data.obd.AdapterTransport
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.Elm327Protocol
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin

interface VeepeakConnectionManager {
    val connectionState: StateFlow<ObdConnectionState>
    val discoveredAdapters: StateFlow<List<VeepeakAdapter>>
    val telemetry: StateFlow<ObdTelemetry>
    val dtcs: StateFlow<List<DiagnosticTroubleCode>>

    fun scanAdapters()
    fun connect(adapter: VeepeakAdapter)
    fun disconnect()
    fun readDtcs()
    fun clearDtcs()
}

/**
 * Default implementation providing a built-in Veepeak OBD-II simulator for offline testing
 * alongside placeholders for Bluetooth LE (GATT FFF0) and Classic SPP RFCOMM adapters.
 */
class DefaultVeepeakConnectionManager(
    private val scope: CoroutineScope
) : VeepeakConnectionManager {

    private val _connectionState = MutableStateFlow<ObdConnectionState>(ObdConnectionState.Disconnected)
    override val connectionState: StateFlow<ObdConnectionState> = _connectionState.asStateFlow()

    private val _discoveredAdapters = MutableStateFlow(defaultAdapters())
    override val discoveredAdapters: StateFlow<List<VeepeakAdapter>> = _discoveredAdapters.asStateFlow()

    private val _telemetry = MutableStateFlow(ObdTelemetry())
    override val telemetry: StateFlow<ObdTelemetry> = _telemetry.asStateFlow()

    private val _dtcs = MutableStateFlow<List<DiagnosticTroubleCode>>(emptyList())
    override val dtcs: StateFlow<List<DiagnosticTroubleCode>> = _dtcs.asStateFlow()

    private var pollingJob: Job? = null

    override fun scanAdapters() {
        _discoveredAdapters.value = defaultAdapters()
    }

    override fun connect(adapter: VeepeakAdapter) {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            _connectionState.value = ObdConnectionState.Connecting(adapter)
            delay(450)
            _connectionState.value = ObdConnectionState.Connected(
                adapter = adapter,
                protocolName = "ISO 15765-4 CAN (11-bit, 500 kbaud)"
            )
            _dtcs.value = Elm327Protocol.parseDtcs("43 01 71 04 20 00 00")

            var tick = 0.0
            while (isActive) {
                val wave = (sin(tick) + 1.0) / 2.0
                _telemetry.value = ObdTelemetry(
                    rpm = (820 + wave * 2850).roundToInt(),
                    speedKmh = (wave * 104).roundToInt(),
                    coolantTempC = (86 + wave * 7).roundToInt(),
                    throttlePercent = (12f + (wave * 54f).toFloat()),
                    engineLoadPercent = (18f + (wave * 62f).toFloat()),
                    intakeTempC = (28 + wave * 6).roundToInt(),
                    batteryVolts = 14.1f + (wave * 0.3f).toFloat(),
                    timestampMs = System.currentTimeMillis()
                )
                tick += 0.25
                delay(350)
            }
        }
    }

    override fun disconnect() {
        pollingJob?.cancel()
        pollingJob = null
        _connectionState.value = ObdConnectionState.Disconnected
        _telemetry.value = ObdTelemetry()
    }

    override fun readDtcs() {
        if (_connectionState.value is ObdConnectionState.Connected) {
            _dtcs.value = Elm327Protocol.parseDtcs("43 01 71 04 20 00 00")
        }
    }

    override fun clearDtcs() {
        _dtcs.value = emptyList()
    }

    private fun defaultAdapters(): List<VeepeakAdapter> = listOf(
        VeepeakAdapter(
            name = "Veepeak OBDCheck BLE+ (Demo Simulator)",
            address = "SIM:00:1D:A5:00:01",
            transport = AdapterTransport.SIMULATOR,
            rssi = -42
        ),
        VeepeakAdapter(
            name = "VEEPEAK BLE",
            address = "66:1E:32:9A:4B:12",
            transport = AdapterTransport.BLE,
            rssi = -58
        ),
        VeepeakAdapter(
            name = "Veepeak OBDCheck VP11",
            address = "00:1D:A5:68:98:8B",
            transport = AdapterTransport.CLASSIC_RFCOMM,
            rssi = -64
        )
    )
}
