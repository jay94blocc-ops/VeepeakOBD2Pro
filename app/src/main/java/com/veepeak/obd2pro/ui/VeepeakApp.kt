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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import com.veepeak.obd2pro.data.logging.TripLoggingState
import com.veepeak.obd2pro.data.logging.TripShareHelper
import com.veepeak.obd2pro.data.obd.AdapterTransport
import com.veepeak.obd2pro.data.obd.DiagnosticTroubleCode
import com.veepeak.obd2pro.data.obd.FreezeFrameData
import com.veepeak.obd2pro.data.obd.ObdConnectionState
import com.veepeak.obd2pro.data.obd.ObdTelemetry
import com.veepeak.obd2pro.data.obd.VeepeakAdapter
import com.veepeak.obd2pro.ui.adaptive.DevicePosture
import com.veepeak.obd2pro.ui.components.RadialGaugeCard
import com.veepeak.obd2pro.ui.components.TelemetrySparklineCard
import com.veepeak.obd2pro.ui.theme.AlertRed
import com.veepeak.obd2pro.ui.theme.ElectricCyan
import com.veepeak.obd2pro.ui.theme.NominalGreen
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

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
    val telemetryHistory by viewModel.telemetryHistory.collectAsStateWithLifecycle()
    val dtcs by viewModel.dtcs.collectAsStateWithLifecycle()
    val freezeFrame by viewModel.freezeFrame.collectAsStateWithLifecycle()
    val loggingState by viewModel.loggingState.collectAsStateWithLifecycle()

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

    val shareLastCsv: () -> Unit = {
        loggingState.lastSavedFilePath?.let { path ->
            TripShareHelper.shareCsvFile(context, path)
        }
    }

    var selectedDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    val isTabletop = devicePosture is DevicePosture.TabletopPosture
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

            when {
                // Galaxy Z Fold Tabletop Mode: Upper half = Radial HUD Gauges, Lower half = Controls & Trend
                isTabletop && selectedDestination == AppDestination.DASHBOARD -> {
                    TabletopCockpitPane(
                        telemetry = telemetry,
                        telemetryHistory = telemetryHistory,
                        connectionState = connectionState,
                        loggingState = loggingState,
                        dtcCount = dtcs.size,
                        onToggleRecording = viewModel::toggleTripRecording,
                        onShareCsv = shareLastCsv,
                        onOpenDiagnostics = { selectedDestination = AppDestination.DIAGNOSTICS },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                }

                // Unfolded Galaxy Z Fold / Book Posture: Dual-pane Telemetry + Diagnostics
                isExpanded && selectedDestination == AppDestination.DASHBOARD -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        TelemetryPane(
                            telemetry = telemetry,
                            telemetryHistory = telemetryHistory,
                            connectionState = connectionState,
                            loggingState = loggingState,
                            onToggleRecording = viewModel::toggleTripRecording,
                            onShareCsv = shareLastCsv,
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                        )
                        DiagnosticsPane(
                            dtcs = dtcs,
                            freezeFrame = freezeFrame,
                            isConnected = connectionState is ObdConnectionState.Connected,
                            onScanDtcs = viewModel::readDtcs,
                            onClearDtcs = viewModel::clearDtcs,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }

                else -> {
                    when (selectedDestination) {
                        AppDestination.DASHBOARD -> TelemetryPane(
                            telemetry = telemetry,
                            telemetryHistory = telemetryHistory,
                            connectionState = connectionState,
                            loggingState = loggingState,
                            onToggleRecording = viewModel::toggleTripRecording,
                            onShareCsv = shareLastCsv,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        )

                        AppDestination.DIAGNOSTICS -> DiagnosticsPane(
                            dtcs = dtcs,
                            freezeFrame = freezeFrame,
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
        is DevicePosture.TabletopPosture -> " • Fold Tabletop HUD"
        DevicePosture.Normal -> ""
    }
    return status + postureTag
}

/**
 * Dedicated split-hinge layout for Galaxy Z Fold in half-opened Tabletop posture:
 * Upper deck displays high-contrast radial gauges; lower deck holds touch controls, trend & PIDs.
 */
@Composable
private fun TabletopCockpitPane(
    telemetry: ObdTelemetry,
    telemetryHistory: List<ObdTelemetry>,
    connectionState: ObdConnectionState,
    loggingState: TripLoggingState,
    dtcCount: Int,
    onToggleRecording: () -> Unit,
    onShareCsv: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Upper screen half (HUD)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrimaryRadialGaugesRow(
                telemetry = telemetry,
                modifier = Modifier.fillMaxWidth()
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        // Lower screen half (Control deck)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TripLoggerCard(
                loggingState = loggingState,
                isConnected = connectionState is ObdConnectionState.Connected,
                onToggleRecording = onToggleRecording,
                onShareCsv = onShareCsv
            )
            TelemetrySparklineCard(history = telemetryHistory)
            SecondaryPidGrid(telemetry = telemetry)
            OutlinedButton(
                onClick = onOpenDiagnostics,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Build, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Open DTC Diagnostics ($dtcCount active)")
            }
        }
    }
}

@Composable
private fun PrimaryRadialGaugesRow(
    telemetry: ObdTelemetry,
    modifier: Modifier = Modifier
) {
    val speedMph = (telemetry.speedKmh * 0.621371f).roundToInt()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RadialGaugeCard(
            title = "ENGINE RPM",
            value = telemetry.rpm.toFloat(),
            maxValue = 7000f,
            displayValue = "${telemetry.rpm}",
            unit = "RPM",
            redlineStartRatio = 0.80f,
            accentColor = ElectricCyan,
            modifier = Modifier.weight(1f)
        )
        RadialGaugeCard(
            title = "SPEED",
            value = telemetry.speedKmh.toFloat(),
            maxValue = 220f,
            displayValue = "${telemetry.speedKmh}",
            unit = "km/h",
            subtitle = "$speedMph mph",
            accentColor = NominalGreen,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TripLoggerCard(
    loggingState: TripLoggingState,
    isConnected: Boolean,
    onToggleRecording: () -> Unit,
    onShareCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (loggingState.isRecording) "Recording Trip CSV" else "Trip Data Logger",
                    style = MaterialTheme.typography.titleMedium
                )
                val subtitle = when {
                    loggingState.isRecording -> "${loggingState.sampleCount} samples • ${loggingState.activeFileName.orEmpty()}"
                    loggingState.lastSavedFilePath != null -> "Saved: ${File(loggingState.lastSavedFilePath).name} (${loggingState.sampleCount} rows)"
                    else -> "Capture live OBD-II PIDs to timestamped CSV"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!loggingState.isRecording && loggingState.lastSavedFilePath != null) {
                    IconButton(onClick = onShareCsv) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share CSV Trip Log",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                if (loggingState.isRecording) {
                    Button(
                        onClick = onToggleRecording,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                } else {
                    OutlinedButton(
                        onClick = onToggleRecording,
                        enabled = isConnected
                    ) {
                        Icon(
                            imageVector = Icons.Default.FiberManualRecord,
                            contentDescription = null,
                            tint = if (isConnected) AlertRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Record")
                    }
                }
            }
        }
    }
}

private data class SecondaryMetric(
    val title: String,
    val value: String,
    val unit: String,
    val progress: Float
)

@Composable
private fun SecondaryPidGrid(
    telemetry: ObdTelemetry,
    modifier: Modifier = Modifier
) {
    val metrics = listOf(
        SecondaryMetric("Coolant Temp", "${telemetry.coolantTempC}", "°C", (telemetry.coolantTempC / 120f).coerceIn(0f, 1f)),
        SecondaryMetric("Throttle", String.format(Locale.US, "%.1f", telemetry.throttlePercent), "%", (telemetry.throttlePercent / 100f).coerceIn(0f, 1f)),
        SecondaryMetric("Engine Load", String.format(Locale.US, "%.1f", telemetry.engineLoadPercent), "%", (telemetry.engineLoadPercent / 100f).coerceIn(0f, 1f)),
        SecondaryMetric("Battery", String.format(Locale.US, "%.1f", telemetry.batteryVolts), "V", ((telemetry.batteryVolts - 10f) / 6f).coerceIn(0f, 1f))
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        metrics.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { metric ->
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = metric.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = metric.value,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = metric.unit,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 3.dp)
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
}

@Composable
private fun TelemetryPane(
    telemetry: ObdTelemetry,
    telemetryHistory: List<ObdTelemetry>,
    connectionState: ObdConnectionState,
    loggingState: TripLoggingState,
    onToggleRecording: () -> Unit,
    onShareCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Live OBD-II Telemetry", style = MaterialTheme.typography.headlineSmall)
        if (connectionState is ObdConnectionState.Disconnected) {
            Text(
                text = "Tap Quick Demo or pair a Veepeak OBDCheck BLE/Classic adapter to stream live PIDs.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        PrimaryRadialGaugesRow(
            telemetry = telemetry,
            modifier = Modifier.fillMaxWidth()
        )
        TelemetrySparklineCard(history = telemetryHistory)
        TripLoggerCard(
            loggingState = loggingState,
            isConnected = connectionState is ObdConnectionState.Connected,
            onToggleRecording = onToggleRecording,
            onShareCsv = onShareCsv
        )
        SecondaryPidGrid(telemetry = telemetry)
    }
}

@Composable
private fun FreezeFrameCard(
    freezeFrame: FreezeFrameData,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Freeze-Frame Snapshot (Mode 02)", style = MaterialTheme.typography.titleMedium)
                AssistChip(onClick = {}, label = { Text(freezeFrame.triggerDtc) })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FreezeFrameStat("RPM", "${freezeFrame.rpm}")
                FreezeFrameStat("Speed", "${freezeFrame.speedKmh} km/h")
                FreezeFrameStat("Coolant", "${freezeFrame.coolantTempC} °C")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FreezeFrameStat("Load", String.format(Locale.US, "%.1f%%", freezeFrame.engineLoadPercent))
                FreezeFrameStat("Throttle", String.format(Locale.US, "%.1f%%", freezeFrame.throttlePercent))
                Spacer(Modifier.width(48.dp))
            }
        }
    }
}

@Composable
private fun FreezeFrameStat(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun DiagnosticsPane(
    dtcs: List<DiagnosticTroubleCode>,
    freezeFrame: FreezeFrameData?,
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
                IconButton(onClick = onClearDtcs, enabled = isConnected && (dtcs.isNotEmpty() || freezeFrame != null)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear DTCs")
                }
            }
        }

        if (freezeFrame != null) {
            FreezeFrameCard(freezeFrame = freezeFrame)
        }

        if (dtcs.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isConnected) "No active trouble codes detected." else "Connect to a vehicle to scan Mode 03 DTCs & Mode 02 Freeze-Frame.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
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

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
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
