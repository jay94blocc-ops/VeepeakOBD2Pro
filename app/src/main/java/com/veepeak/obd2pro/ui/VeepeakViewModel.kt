package com.veepeak.obd2pro.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veepeak.obd2pro.data.bluetooth.DefaultVeepeakConnectionManager
import com.veepeak.obd2pro.data.bluetooth.VeepeakConnectionManager
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import kotlinx.coroutines.flow.StateFlow

class VeepeakViewModel : ViewModel() {

    private val connectionManager: VeepeakConnectionManager =
        DefaultVeepeakConnectionManager(viewModelScope)

    val connectionState: StateFlow<ObdConnectionState> = connectionManager.connectionState
    val discoveredAdapters: StateFlow<List<VeepeakAdapter>> = connectionManager.discoveredAdapters
    val telemetry: StateFlow<ObdTelemetry> = connectionManager.telemetry
    val dtcs: StateFlow<List<DiagnosticTroubleCode>> = connectionManager.dtcs

    fun scanAdapters() = connectionManager.scanAdapters()
    fun connect(adapter: VeepeakAdapter) = connectionManager.connect(adapter)
    fun disconnect() = connectionManager.disconnect()
    fun readDtcs() = connectionManager.readDtcs()
    fun clearDtcs() = connectionManager.clearDtcs()
}
