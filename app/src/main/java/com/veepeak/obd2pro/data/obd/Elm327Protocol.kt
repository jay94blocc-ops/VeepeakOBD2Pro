package com.veepeak.obd2pro.data.obd

/**
 * ELM327 AT initialization and SAE J1979 OBD-II Mode 01 / Mode 03 response parser.
 * Designed for Veepeak OBDCheck BLE, BLE+, and Classic ELM327 v1.5/v2.x adapters.
 */
object Elm327Protocol {

    /** Standard Veepeak BLE GATT service & characteristic UUIDs (FFF0 serial bridge). */
    const val VEEPEAK_BLE_SERVICE_UUID = "0000fff0-0000-1000-8000-00805f9b34fb"
    const val VEEPEAK_BLE_NOTIFY_UUID = "0000fff1-0000-1000-8000-00805f9b34fb"
    const val VEEPEAK_BLE_WRITE_UUID = "0000fff2-0000-1000-8000-00805f9b34fb"

    /** Classic Bluetooth SPP UUID for ELM327 RFCOMM adapters. */
    const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"

    /** Initialization sequence sent upon connecting to an ELM327 adapter. */
    val INIT_COMMANDS = listOf(
        "ATZ",   // Reset adapter
        "ATE0",  // Echo off
        "ATL0",  // Linefeeds off
        "ATS0",  // Spaces off
        "ATH0",  // Headers off
        "ATSP0"  // Auto-select OBD-II protocol
    )

    const val CMD_READ_DTCS = "03"
    const val CMD_CLEAR_DTCS = "04"

    private fun cleanHex(raw: String): String =
        raw.uppercase()
            .replace("\r", "")
            .replace("\n", "")
            .replace(">", "")
            .replace(" ", "")
            .trim()

    private fun extractPayloadBytes(raw: String, prefix: String): List<Int>? {
        val cleaned = cleanHex(raw)
        val idx = cleaned.indexOf(prefix)
        if (idx == -1) return null
        val payload = cleaned.substring(idx + prefix.length)
        if (payload.length < 2 || payload.length % 2 != 0) return null
        return payload.chunked(2).mapNotNull { it.toIntOrNull(16) }
    }

    /** Mode 01 PID 0C: ((A * 256) + B) / 4 */
    fun parseRpm(raw: String): Int? {
        val bytes = extractPayloadBytes(raw, ObdPid.ENGINE_RPM.expectedResponsePrefix) ?: return null
        if (bytes.size < 2) return null
        return ((bytes[0] * 256) + bytes[1]) / 4
    }

    /** Mode 01 PID 0D: A (km/h) */
    fun parseSpeedKmh(raw: String): Int? {
        val bytes = extractPayloadBytes(raw, ObdPid.VEHICLE_SPEED.expectedResponsePrefix) ?: return null
        return bytes.firstOrNull()
    }

    /** Mode 01 PID 05: A - 40 (°C) */
    fun parseCoolantTempC(raw: String): Int? {
        val bytes = extractPayloadBytes(raw, ObdPid.COOLANT_TEMP.expectedResponsePrefix) ?: return null
        return bytes.firstOrNull()?.minus(40)
    }

    /** Mode 01 PID 11: (A * 100) / 255 (%) */
    fun parseThrottlePercent(raw: String): Float? {
        val bytes = extractPayloadBytes(raw, ObdPid.THROTTLE_POS.expectedResponsePrefix) ?: return null
        return bytes.firstOrNull()?.let { (it * 100f) / 255f }
    }

    /** Mode 01 PID 04: (A * 100) / 255 (%) */
    fun parseEngineLoadPercent(raw: String): Float? {
        val bytes = extractPayloadBytes(raw, ObdPid.ENGINE_LOAD.expectedResponsePrefix) ?: return null
        return bytes.firstOrNull()?.let { (it * 100f) / 255f }
    }

    /** Mode 01 PID 0F: A - 40 (°C) */
    fun parseIntakeTempC(raw: String): Int? {
        val bytes = extractPayloadBytes(raw, ObdPid.INTAKE_TEMP.expectedResponsePrefix) ?: return null
        return bytes.firstOrNull()?.minus(40)
    }

    /** ATRV response example: "14.2V" */
    fun parseBatteryVoltage(raw: String): Float? {
        val match = Regex("""(\d+\.\d+)""").find(raw) ?: return null
        return match.groupValues[1].toFloatOrNull()
    }

    /**
     * Parses a Mode 03 response (e.g., "43 01 33 03 00 00 00") into standard SAE J2012 DTC codes.
     */
    fun parseDtcs(raw: String): List<DiagnosticTroubleCode> {
        val cleaned = cleanHex(raw)
        val idx = cleaned.indexOf("43")
        if (idx == -1) return emptyList()
        val data = cleaned.substring(idx + 2)
        val results = mutableListOf<DiagnosticTroubleCode>()

        for (i in 0 until data.length - 3 step 4) {
            val chunk = data.substring(i, i + 4)
            if (chunk == "0000") continue
            val firstNibble = chunk[0].digitToIntOrNull(16) ?: continue
            val prefixChar = when ((firstNibble shr 2) and 0x03) {
                0 -> 'P'
                1 -> 'C'
                2 -> 'B'
                else -> 'U'
            }
            val secondDigit = firstNibble and 0x03
            val code = "$prefixChar$secondDigit${chunk.substring(1)}"
            val system = when (prefixChar) {
                'P' -> "Powertrain"
                'C' -> "Chassis"
                'B' -> "Body"
                else -> "Network"
            }
            results += DiagnosticTroubleCode(
                code = code,
                description = knownDescriptions[code] ?: "Standard $system diagnostic trouble code",
                system = system,
                severity = if (code.startsWith("P03")) DtcSeverity.CRITICAL else DtcSeverity.WARNING
            )
        }
        return results
    }

    private val knownDescriptions = mapOf(
        "P0133" to "O2 Sensor Circuit Slow Response (Bank 1, Sensor 1)",
        "P0171" to "System Too Lean (Bank 1)",
        "P0300" to "Random/Multiple Cylinder Misfire Detected",
        "P0420" to "Catalyst System Efficiency Below Threshold (Bank 1)",
        "P0442" to "Evaporative Emission System Leak Detected (Small Leak)"
    )
}
