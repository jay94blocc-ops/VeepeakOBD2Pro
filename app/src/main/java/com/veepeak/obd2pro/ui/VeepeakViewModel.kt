package com.veepeak.obd2pro.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veepeak.obd2pro.data.bluetooth.AndroidVeepeakConnectionManager
import com.veepeak.obd2pro.data.bluetooth.VeepeakConnectionManager
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import kotlinx.coroutines.flow.StateFlow

class VeepeakViewModel(application: Application) : AndroidViewModel(application) {

    private val connectionManager: VeepeakConnectionManager =
        AndroidVeepeakConnectionManager(application.applicationContext, viewModelScope)

    val connectionState: StateFlow<ObdConnectionState> = connectionManager.connectionState
    val discoveredAdapters: StateFlow<List<VeepeakAdapter>> = connectionManager.discoveredAdapters
    val isScanning: StateFlow<Boolean> = connectionManager.isScanning
    val telemetry: StateFlow<ObdTelemetry> = connectionManager.telemetry
    val dtcs: StateFlow<List<DiagnosticTroubleCode>> = connectionManager.dtcs

    fun scanAdapters() = connectionManager.scanAdapters()
    fun stopScan() = connectionManager.stopScan()
    fun connect(adapter: VeepeakAdapter) = connectionManager.connect(adapter)
    fun disconnect() = connectionManager.disconnect()
    fun readDtcs() = connectionManager.readDtcs()
    fun clearDtcs() = connectionManager.clearDtcs()

    override fun onCleared() {
        super.onCleared()
        connectionManager.disconnect()
    }
}
