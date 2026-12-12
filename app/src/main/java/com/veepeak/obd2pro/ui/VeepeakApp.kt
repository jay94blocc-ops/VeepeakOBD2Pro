package com.veepeak.obd2pro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.veepeak.obd2pro.data.bluetooth.BluetoothPermissions
import com.veepeak.obd2pro.data.obd.AdapterTransport
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import com.veepeak.obd2pro.ui.adaptive.DevicePosture
import java.util.Locale

private enum class AppDestination(val label: String, val icon: ImageVector) {
    DASHBOARD("Telemetry", Icons.Default.Speed),
    DIAGNOSTICS("DTCs", Icons.Default.Build),
    ADAPTER("Veepeak", Icons.Default.Bluetooth)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VeepeakApp(
    widthSizeClass: WindowWidthSizeClass,
    devicePosture: DevicePosture,
    viewModel: VeepeakViewModel = viewModel()
) {
    val context = LocalContext.current
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val adapters by viewModel.discoveredAdapters.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val dtcs by viewModel.dtcs.collectAsStateWithLifecycle()

    var hasBtPermissions by remember {
        mutableStateOf(BluetoothPermissions.hasAllPermissions(context))
    }
    var pendingAdapterToConnect by remember { mutableStateOf<VeepeakAdapter?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        hasBtPermissions = granted || BluetoothPermissions.hasAllPermissions(context)
        if (hasBtPermissions) {
            val pending = pendingAdapterToConnect
            pendingAdapterToConnect = null
            if (pending != null) {
                viewModel.connect(pending)
            } else {
                viewModel.scanAdapters()
            }
        }
    }

    fun requestPermissionsAndScan() {
        if (BluetoothPermissions.hasAllPermissions(context)) {
            hasBtPermissions = true
            viewModel.scanAdapters()
        } else {
            pendingAdapterToConnect = null
            permissionLauncher.launch(BluetoothPermissions.requiredPermissions())
        }
    }

    fun connectAdapterWithPermissions(adapter: VeepeakAdapter) {
        if (adapter.transport == AdapterTransport.SIMULATOR ||
            BluetoothPermissions.hasAllPermissions(context)
        ) {
            viewModel.connect(adapter)
        } else {
            pendingAdapterToConnect = adapter
            permissionLauncher.launch(BluetoothPermissions.requiredPermissions())
        }
    }

    var selectedDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded ||
        devicePosture is DevicePosture.BookPosture
    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Veepeak OBD2 Pro")
                        Text(
                            text = connectionSubtitle(connectionState, devicePosture),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (connectionState is ObdConnectionState.Connected) {
                        OutlinedButton(
                            onClick = viewModel::disconnect,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text("Disconnect")
                        }
                    } else {
                        Button(
                            onClick = { adapters.firstOrNull()?.let(::connectAdapterWithPermissions) },
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text("Quick Demo")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!useNavRail) {
                NavigationBar {
                    AppDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = selectedDestination == dest,
                            onClick = { selectedDestination = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavRail) {
                NavigationRail {
                    Spacer(Modifier.height(12.dp))
                    AppDestination.entries.forEach { dest ->
                        NavigationRailItem(
                            selected = selectedDestination == dest,
                            onClick = { selectedDestination = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }

            // On unfolded Galaxy Z Fold inner display, show dual-pane Telemetry + Diagnostics
            if (isExpanded && selectedDestination == AppDestination.DASHBOARD) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    TelemetryPane(
                        telemetry = telemetry,
                        connectionState = connectionState,
                        columns = 2,
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight()
                    )
                    DiagnosticsPane(
                        dtcs = dtcs,
                        isConnected = connectionState is ObdConnectionState.Connected,
                        onScanDtcs = viewModel::readDtcs,
                        onClearDtcs = viewModel::clearDtcs,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                when (selectedDestination) {
                    AppDestination.DASHBOARD -> TelemetryPane(
                        telemetry = telemetry,
                        connectionState = connectionState,
                        columns = if (useNavRail) 3 else 2,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )

                    AppDestination.DIAGNOSTICS -> DiagnosticsPane(
                        dtcs = dtcs,
                        isConnected = connectionState is ObdConnectionState.Connected,
                        onScanDtcs = viewModel::readDtcs,
                        onClearDtcs = viewModel::clearDtcs,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )

                    AppDestination.ADAPTER -> AdapterConnectionPane(
                        adapters = adapters,
                        connectionState = connectionState,
                        isScanning = isScanning,
                        hasBluetoothPermissions = hasBtPermissions,
                        onScan = ::requestPermissionsAndScan,
                        onConnect = ::connectAdapterWithPermissions,
                        onDisconnect = viewModel::disconnect,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                }
            }
        }
    }
}

private fun connectionSubtitle(
    state: ObdConnectionState,
    posture: DevicePosture
): String {
    val status = when (state) {
        is ObdConnectionState.Disconnected -> "Disconnected"
        is ObdConnectionState.Connecting -> "Connecting to ${state.adapter.name}..."
        is ObdConnectionState.Connected -> "${state.adapter.name} • ${state.protocolName}"
        is ObdConnectionState.Error -> "Error: ${state.message}"
    }
    val postureTag = when (posture) {
        is DevicePosture.BookPosture -> " • Fold Book Mode"
        is DevicePosture.TabletopPosture -> " • Fold Tabletop Mode"
        DevicePosture.Normal -> ""
    }
    return status + postureTag
}

private data class GaugeMetric(
    val title: String,
    val value: String,
    val unit: String,
    val progress: Float
)

@Composable
private fun TelemetryPane(
    telemetry: ObdTelemetry,
    connectionState: ObdConnectionState,
    columns: Int,
    modifier: Modifier = Modifier
) {
    val metrics = listOf(
        GaugeMetric("Engine RPM", "${telemetry.rpm}", "RPM", (telemetry.rpm / 7000f).coerceIn(0f, 1f)),
        GaugeMetric("Vehicle Speed", "${telemetry.speedKmh}", "km/h", (telemetry.speedKmh / 220f).coerceIn(0f, 1f)),
        GaugeMetric("Coolant Temp", "${telemetry.coolantTempC}", "°C", (telemetry.coolantTempC / 120f).coerceIn(0f, 1f)),
        GaugeMetric("Throttle", String.format(Locale.US, "%.1f", telemetry.throttlePercent), "%", (telemetry.throttlePercent / 100f).coerceIn(0f, 1f)),
        GaugeMetric("Engine Load", String.format(Locale.US, "%.1f", telemetry.engineLoadPercent), "%", (telemetry.engineLoadPercent / 100f).coerceIn(0f, 1f)),
        GaugeMetric("Battery", String.format(Locale.US, "%.1f", telemetry.batteryVolts), "V", ((telemetry.batteryVolts - 10f) / 6f).coerceIn(0f, 1f))
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Live OBD-II Telemetry", style = MaterialTheme.typography.headlineSmall)
        if (connectionState is ObdConnectionState.Disconnected) {
            Text(
                text = "Tap Quick Demo or pair a Veepeak OBDCheck BLE/Classic adapter to stream live PIDs.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(metrics) { metric ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = metric.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = metric.value,
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = metric.unit,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { metric.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsPane(
    dtcs: List<DiagnosticTroubleCode>,
    isConnected: Boolean,
    onScanDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Diagnostic Trouble Codes", style = MaterialTheme.typography.headlineSmall)
            Row {
                IconButton(onClick = onScanDtcs, enabled = isConnected) {
                    Icon(Icons.Default.Refresh, contentDescription = "Scan DTCs")
                }
                IconButton(onClick = onClearDtcs, enabled = isConnected && dtcs.isNotEmpty()) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear DTCs")
                }
            }
        }

        if (dtcs.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isConnected) "No active trouble codes detected." else "Connect to a vehicle to scan Mode 03 DTCs.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(dtcs, key = { it.code }) { dtc ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dtc.code, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = dtc.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                AssistChip(onClick = {}, label = { Text(dtc.system) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdapterConnectionPane(
    adapters: List<VeepeakAdapter>,
    connectionState: ObdConnectionState,
    isScanning: Boolean,
    hasBluetoothPermissions: Boolean,
    onScan: () -> Unit,
    onConnect: (VeepeakAdapter) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Veepeak Bluetooth Adapters", style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = onScan) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Scanning...")
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan")
                }
            }
        }

        if (!hasBluetoothPermissions) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Bluetooth permission is needed to discover Veepeak BLE and Classic SPP adapters. Tap Scan to grant permission, or use the Demo Simulator below.",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(adapters, key = { it.address }) { adapter ->
                val isThisConnected = connectionState is ObdConnectionState.Connected &&
                    connectionState.adapter.address == adapter.address
                val isThisConnecting = connectionState is ObdConnectionState.Connecting &&
                    connectionState.adapter.address == adapter.address
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isThisConnected) Icons.Default.BluetoothConnected else Icons.Default.Bluetooth,
                                contentDescription = null,
                                tint = if (isThisConnected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(adapter.name, style = MaterialTheme.typography.titleMedium)
                                val rssiLabel = adapter.rssi?.let { " • $it dBm" }.orEmpty()
                                Text(
                                    text = "${adapter.transport.name} • ${adapter.address}$rssiLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        when {
                            isThisConnected -> OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                            isThisConnecting -> CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                            else -> Button(onClick = { onConnect(adapter) }) { Text("Connect") }
                        }
                    }
                }
            }
        }
    }
}
