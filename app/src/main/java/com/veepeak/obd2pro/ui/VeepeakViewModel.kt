package com.veepeak.obd2pro.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veepeak.obd2pro.data.bluetooth.AndroidVeepeakConnectionManager
import com.veepeak.obd2pro.data.bluetooth.VeepeakConnectionManager
import com.veepeak.obd2pro.data.logging.TelemetryCsvLogger
import com.veepeak.obd2pro.data.logging.TripLoggingState
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.FreezeFrameData
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class VeepeakViewModel(application: Application) : AndroidViewModel(application) {

    private val connectionManager: VeepeakConnectionManager =
        AndroidVeepeakConnectionManager(application.applicationContext, viewModelScope)

    private val csvLogger = TelemetryCsvLogger(
        logsDir = application.getExternalFilesDir("logs")
            ?: File(application.filesDir, "logs")
    )

    val connectionState: StateFlow<ObdConnectionState> = connectionManager.connectionState
    val discoveredAdapters: StateFlow<List<VeepeakAdapter>> = connectionManager.discoveredAdapters
    val isScanning: StateFlow<Boolean> = connectionManager.isScanning
    val telemetry: StateFlow<ObdTelemetry> = connectionManager.telemetry
    val dtcs: StateFlow<List<DiagnosticTroubleCode>> = connectionManager.dtcs
    val freezeFrame: StateFlow<FreezeFrameData?> = connectionManager.freezeFrame
    val loggingState: StateFlow<TripLoggingState> = csvLogger.state

    private val _telemetryHistory = MutableStateFlow<List<ObdTelemetry>>(emptyList())
    val telemetryHistory: StateFlow<List<ObdTelemetry>> = _telemetryHistory.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            telemetry.collect { sample ->
                if (connectionState.value is ObdConnectionState.Connected) {
                    val updated = (_telemetryHistory.value + sample).takeLast(MAX_HISTORY_SAMPLES)
                    _telemetryHistory.value = updated

                    if (csvLogger.state.value.isRecording) {
                        csvLogger.record(sample)
                    }
                }
            }
        }
    }

    fun scanAdapters() = connectionManager.scanAdapters()
    fun stopScan() = connectionManager.stopScan()

    fun connect(adapter: VeepeakAdapter) {
        _telemetryHistory.value = emptyList()
        connectionManager.connect(adapter)
    }

    fun disconnect() {
        if (csvLogger.state.value.isRecording) {
            csvLogger.stop()
        }
        _telemetryHistory.value = emptyList()
        connectionManager.disconnect()
    }

    fun readDtcs() = connectionManager.readDtcs()
    fun clearDtcs() = connectionManager.clearDtcs()

    fun toggleTripRecording() {
        viewModelScope.launch(Dispatchers.IO) {
            if (csvLogger.state.value.isRecording) {
                csvLogger.stop()
            } else {
                csvLogger.start()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        csvLogger.stop()
        connectionManager.disconnect()
    }

    companion object {
        private const val MAX_HISTORY_SAMPLES = 60
    }
}
