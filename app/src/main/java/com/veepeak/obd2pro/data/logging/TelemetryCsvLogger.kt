package com.veepeak.obd2pro.data.logging

import com.veepeak.obd2pro.data.obd.ObdTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class TripLoggingState(
    val isRecording: Boolean = false,
    val sampleCount: Int = 0,
    val activeFileName: String? = null,
    val lastSavedFilePath: String? = null
)

/**
 * Records live [ObdTelemetry] samples to timestamped CSV files for trip diagnostics & analysis.
 */
class TelemetryCsvLogger(private val logsDir: File) {

    private val _state = MutableStateFlow(TripLoggingState())
    val state: StateFlow<TripLoggingState> = _state.asStateFlow()

    private var writer: BufferedWriter? = null
    private var activeFile: File? = null

    @Synchronized
    fun start(): File {
        if (_state.value.isRecording && activeFile != null) {
            return activeFile!!
        }
        if (!logsDir.exists()) {
            logsDir.mkdirs()
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(logsDir, "veepeak_trip_$stamp.csv")
        val buffered = BufferedWriter(FileWriter(file, false))
        buffered.write(CSV_HEADER)
        buffered.newLine()
        buffered.flush()

        writer = buffered
        activeFile = file
        _state.value = TripLoggingState(
            isRecording = true,
            sampleCount = 0,
            activeFileName = file.name,
            lastSavedFilePath = _state.value.lastSavedFilePath
        )
        return file
    }

    @Synchronized
    fun record(telemetry: ObdTelemetry) {
        val currentWriter = writer ?: return
        if (!_state.value.isRecording) return

        currentWriter.write(formatCsvRow(telemetry))
        currentWriter.newLine()
        val nextCount = _state.value.sampleCount + 1
        if (nextCount % FLUSH_EVERY_N_SAMPLES == 0) {
            currentWriter.flush()
        }
        _state.value = _state.value.copy(sampleCount = nextCount)
    }

    @Synchronized
    fun stop(): String? {
        val savedPath = activeFile?.absolutePath
        runCatching {
            writer?.flush()
            writer?.close()
        }
        writer = null
        activeFile = null
        _state.value = _state.value.copy(
            isRecording = false,
            activeFileName = null,
            lastSavedFilePath = savedPath ?: _state.value.lastSavedFilePath
        )
        return savedPath
    }

    companion object {
        const val CSV_HEADER =
            "timestamp_utc,rpm,speed_kmh,coolant_temp_c,throttle_pct,engine_load_pct,intake_temp_c,battery_v"

        private const val FLUSH_EVERY_N_SAMPLES = 5

        fun formatCsvRow(telemetry: ObdTelemetry): String {
            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val ts = isoFormat.format(Date(telemetry.timestampMs))
            return String.format(
                Locale.US,
                "%s,%d,%d,%d,%.1f,%.1f,%d,%.2f",
                ts,
                telemetry.rpm,
                telemetry.speedKmh,
                telemetry.coolantTempC,
                telemetry.throttlePercent,
                telemetry.engineLoadPercent,
                telemetry.intakeTempC,
                telemetry.batteryVolts
            )
        }
    }
}
