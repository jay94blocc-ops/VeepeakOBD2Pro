package com.veepeak.obd2pro.data.logging

import com.veepeak.obd2pro.data.obd.ObdTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TelemetryCsvLoggerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun startRecordStop_writesHeaderAndTelemetryRows() {
        val logsDir = tempFolder.newFolder("logs")
        val logger = TelemetryCsvLogger(logsDir)

        val file = logger.start()
        assertTrue(logger.state.value.isRecording)

        logger.record(
            ObdTelemetry(
                rpm = 2450,
                speedKmh = 72,
                coolantTempC = 91,
                throttlePercent = 34.5f,
                engineLoadPercent = 48.2f,
                intakeTempC = 29,
                batteryVolts = 14.25f,
                timestampMs = 1_700_000_000_000L
            )
        )
        logger.record(
            ObdTelemetry(
                rpm = 3100,
                speedKmh = 88,
                coolantTempC = 92,
                throttlePercent = 52.0f,
                engineLoadPercent = 63.1f,
                intakeTempC = 30,
                batteryVolts = 14.30f,
                timestampMs = 1_700_000_001_000L
            )
        )

        val savedPath = logger.stop()
        assertFalse(logger.state.value.isRecording)
        assertNotNull(savedPath)
        assertEquals(2, logger.state.value.sampleCount)

        val lines = File(savedPath!!).readLines()
        assertEquals(3, lines.size)
        assertEquals(TelemetryCsvLogger.CSV_HEADER, lines[0])
        assertTrue(lines[1].endsWith(",2450,72,91,34.5,48.2,29,14.25"))
        assertTrue(lines[2].endsWith(",3100,88,92,52.0,63.1,30,14.30"))
        assertEquals(file.absolutePath, savedPath)
    }
}
