package com.veepeak.obd2pro.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.veepeak.obd2pro.data.obd.AdapterTransport
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.Elm327Protocol
import com.veepeak.obd2pro.data.obd.Elm327Session
import com.veepeak.obd2pro.data.obd.FreezeFrameData
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import kotlinx.coroutines.CancellationException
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
    val isScanning: StateFlow<Boolean>
    val telemetry: StateFlow<ObdTelemetry>
    val dtcs: StateFlow<List<DiagnosticTroubleCode>>
    val freezeFrame: StateFlow<FreezeFrameData?>

    fun scanAdapters()
    fun stopScan()
    fun connect(adapter: VeepeakAdapter)
    fun disconnect()
    fun readDtcs()
    fun clearDtcs()
}

/**
 * Production Android connection manager supporting:
 * - Veepeak OBDCheck BLE / BLE+ via [VeepeakBleTransport]
 * - Veepeak OBDCheck VP11 / Classic ELM327 via [VeepeakClassicTransport]
 * - Built-in Demo Simulator for offline testing without a vehicle
 */
class AndroidVeepeakConnectionManager(
    private val context: Context,
    private val scope: CoroutineScope
) : VeepeakConnectionManager {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow<ObdConnectionState>(ObdConnectionState.Disconnected)
    override val connectionState: StateFlow<ObdConnectionState> = _connectionState.asStateFlow()

    private val _discoveredAdapters = MutableStateFlow(listOf(simulatorAdapter()))
    override val discoveredAdapters: StateFlow<List<VeepeakAdapter>> = _discoveredAdapters.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _telemetry = MutableStateFlow(ObdTelemetry())
    override val telemetry: StateFlow<ObdTelemetry> = _telemetry.asStateFlow()

    private val _dtcs = MutableStateFlow<List<DiagnosticTroubleCode>>(emptyList())
    override val dtcs: StateFlow<List<DiagnosticTroubleCode>> = _dtcs.asStateFlow()

    private val _freezeFrame = MutableStateFlow<FreezeFrameData?>(null)
    override val freezeFrame: StateFlow<FreezeFrameData?> = _freezeFrame.asStateFlow()

    private val discoveredMap = LinkedHashMap<String, VeepeakAdapter>().apply {
        val sim = simulatorAdapter()
        put(sim.address, sim)
    }

    private var activeSession: Elm327Session? = null
    private var connectionJob: Job? = null
    private var scanTimeoutJob: Job? = null

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: return
            if (!looksLikeObdAdapter(name)) return

            val entry = VeepeakAdapter(
                name = name,
                address = device.address,
                transport = AdapterTransport.BLE,
                rssi = result.rssi
            )
            discoveredMap[entry.address] = entry
            _discoveredAdapters.value = discoveredMap.values.toList()
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
        }
    }

    @SuppressLint("MissingPermission")
    override fun scanAdapters() {
        discoveredMap.clear()
        val sim = simulatorAdapter()
        discoveredMap[sim.address] = sim

        if (!BluetoothPermissions.hasAllPermissions(context)) {
            _discoveredAdapters.value = discoveredMap.values.toList()
            return
        }

        val btAdapter = bluetoothAdapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _discoveredAdapters.value = discoveredMap.values.toList()
            return
        }

        // 1. Add bonded Classic Bluetooth devices (prioritizing Veepeak / OBD / ELM)
        val bonded = btAdapter.bondedDevices.orEmpty()
        val sortedBonded = bonded.sortedByDescending { looksLikeObdAdapter(it.name.orEmpty()) }
        for (device in sortedBonded) {
            val name = device.name ?: "Bluetooth Device"
            val transport = if (device.type == BluetoothDevice.DEVICE_TYPE_LE) {
                AdapterTransport.BLE
            } else {
                AdapterTransport.CLASSIC_RFCOMM
            }
            discoveredMap[device.address] = VeepeakAdapter(
                name = name,
                address = device.address,
                transport = transport
            )
        }
        _discoveredAdapters.value = discoveredMap.values.toList()

        // 2. Start active BLE scan for Veepeak / OBD-II BLE adapters
        stopScan()
        val scanner = btAdapter.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            scanner.startScan(emptyList(), settings, bleScanCallback)
            _isScanning.value = true
            scanTimeoutJob = scope.launch {
                delay(BLE_SCAN_DURATION_MS)
                stopScan()
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        if (_isScanning.value) {
            runCatching {
                if (BluetoothPermissions.hasAllPermissions(context)) {
                    bluetoothAdapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
                }
            }
            _isScanning.value = false
        }
    }

    @SuppressLint("MissingPermission")
    override fun connect(adapter: VeepeakAdapter) {
        stopScan()
        connectionJob?.cancel()

        if (adapter.transport == AdapterTransport.SIMULATOR) {
            connectSimulator(adapter)
            return
        }

        if (!BluetoothPermissions.hasAllPermissions(context)) {
            _connectionState.value = ObdConnectionState.Error("Bluetooth permissions required")
            return
        }

        val btAdapter = bluetoothAdapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _connectionState.value = ObdConnectionState.Error("Bluetooth is disabled")
            return
        }

        connectionJob = scope.launch {
            closeActiveSession()
            _connectionState.value = ObdConnectionState.Connecting(adapter)

            try {
                val device = btAdapter.getRemoteDevice(adapter.address)
                val transport: ObdTransport = when (adapter.transport) {
                    AdapterTransport.BLE -> VeepeakBleTransport(context, device)
                    AdapterTransport.CLASSIC_RFCOMM -> VeepeakClassicTransport(device, scope)
                    AdapterTransport.SIMULATOR -> error("Handled above")
                }

                transport.connect()
                val session = Elm327Session(transport, scope)
                activeSession = session

                val protocolName = session.initialize()
                _connectionState.value = ObdConnectionState.Connected(
                    adapter = adapter,
                    protocolName = protocolName
                )

                // Initial Mode 03 DTC & Mode 02 Freeze-Frame check
                runCatching { _dtcs.value = session.readDtcs() }
                runCatching { _freezeFrame.value = session.readFreezeFrame() }

                // Live telemetry polling loop
                while (isActive) {
                    _telemetry.value = session.pollTelemetry()
                    delay(POLL_INTERVAL_MS)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                closeActiveSession()
                _connectionState.value = ObdConnectionState.Error(
                    t.message ?: "Failed to connect to ${adapter.name}"
                )
            }
        }
    }

    override fun disconnect() {
        stopScan()
        connectionJob?.cancel()
        connectionJob = null
        scope.launch {
            closeActiveSession()
        }
        _connectionState.value = ObdConnectionState.Disconnected
        _telemetry.value = ObdTelemetry()
        _freezeFrame.value = null
    }

    override fun readDtcs() {
        val state = _connectionState.value as? ObdConnectionState.Connected ?: return
        if (state.adapter.transport == AdapterTransport.SIMULATOR) {
            _dtcs.value = Elm327Protocol.parseDtcs("43 01 71 04 20 00 00")
            _freezeFrame.value = demoFreezeFrame()
            return
        }
        val session = activeSession ?: return
        scope.launch {
            runCatching { session.readDtcs() }
                .onSuccess { _dtcs.value = it }
            runCatching { session.readFreezeFrame() }
                .onSuccess { _freezeFrame.value = it }
        }
    }

    override fun clearDtcs() {
        val state = _connectionState.value as? ObdConnectionState.Connected ?: return
        if (state.adapter.transport == AdapterTransport.SIMULATOR) {
            _dtcs.value = emptyList()
            _freezeFrame.value = null
            return
        }
        val session = activeSession ?: return
        scope.launch {
            runCatching { session.clearDtcs() }
                .onSuccess {
                    _dtcs.value = emptyList()
                    _freezeFrame.value = null
                }
        }
    }

    private fun demoFreezeFrame(): FreezeFrameData = FreezeFrameData(
        triggerDtc = "P0171",
        rpm = 2380,
        speedKmh = 68,
        coolantTempC = 92,
        engineLoadPercent = 54.5f,
        throttlePercent = 31.4f
    )

    private fun connectSimulator(adapter: VeepeakAdapter) {
        connectionJob = scope.launch {
            closeActiveSession()
            _connectionState.value = ObdConnectionState.Connecting(adapter)
            delay(400)
            _connectionState.value = ObdConnectionState.Connected(
                adapter = adapter,
                protocolName = "ISO 15765-4 CAN (11-bit, 500 kbaud)"
            )
            _dtcs.value = Elm327Protocol.parseDtcs("43 01 71 04 20 00 00")
            _freezeFrame.value = demoFreezeFrame()

            var tick = 0.0
            while (isActive) {
                val wave = (sin(tick) + 1.0) / 2.0
                _telemetry.value = ObdTelemetry(
                    rpm = (820 + wave * 2850).roundToInt(),
                    speedKmh = (wave * 104).roundToInt(),
                    coolantTempC = (86 + wave * 7).roundToInt(),
                    throttlePercent = 12f + (wave * 54f).toFloat(),
                    engineLoadPercent = 18f + (wave * 62f).toFloat(),
                    intakeTempC = (28 + wave * 6).roundToInt(),
                    batteryVolts = 14.1f + (wave * 0.3f).toFloat(),
                    timestampMs = System.currentTimeMillis()
                )
                tick += 0.25
                delay(350)
            }
        }
    }

    private suspend fun closeActiveSession() {
        val session = activeSession
        activeSession = null
        runCatching { session?.close() }
    }

    private fun looksLikeObdAdapter(name: String): Boolean {
        val upper = name.uppercase()
        return upper.contains("VEEPEAK") ||
            upper.contains("OBD") ||
            upper.contains("ELM") ||
            upper.contains("IOS-VLINK")
    }

    private fun simulatorAdapter(): VeepeakAdapter = VeepeakAdapter(
        name = "Veepeak OBDCheck BLE+ (Demo Simulator)",
        address = "SIM:00:1D:A5:00:01",
        transport = AdapterTransport.SIMULATOR,
        rssi = -42
    )

    companion object {
        private const val BLE_SCAN_DURATION_MS = 10_000L
        private const val POLL_INTERVAL_MS = 250L
    }
}
