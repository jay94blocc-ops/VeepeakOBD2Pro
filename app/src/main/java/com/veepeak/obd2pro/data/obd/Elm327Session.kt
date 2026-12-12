package com.veepeak.obd2pro.data.obd

import com.veepeak.obd2pro.data.bluetooth.ObdTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * Serialized ELM327 command/response session over an [ObdTransport].
 * Buffers incoming chunks until the ELM327 prompt character ('>') is received.
 */
class Elm327Session(
    private val transport: ObdTransport,
    scope: CoroutineScope
) {
    private val commandMutex = Mutex()
    private val responseChannel = Channel<String>(Channel.UNLIMITED)
    private val buffer = StringBuilder()

    private val readerJob: Job = scope.launch {
        transport.incomingData.collect { chunk ->
            buffer.append(chunk)
            while (true) {
                val promptIndex = buffer.indexOf('>')
                if (promptIndex == -1) break
                val frame = buffer.substring(0, promptIndex + 1)
                buffer.delete(0, promptIndex + 1)
                responseChannel.trySend(frame)
            }
        }
    }

    /**
     * Runs the standard ELM327 initialization sequence and queries the active OBD-II protocol.
     * Returns the protocol description reported by `ATDP` (e.g., "AUTO, ISO 15765-4 (CAN 11/500)").
     */
    suspend fun initialize(): String {
        for (cmd in Elm327Protocol.INIT_COMMANDS) {
            val timeout = if (cmd == "ATZ") 4_000L else 2_000L
            sendCommand(cmd, timeoutMs = timeout)
            if (cmd == "ATZ") {
                delay(300)
            }
        }
        val protocolRaw = runCatching { sendCommand("ATDP", timeoutMs = 2_000L) }
            .getOrDefault("")
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(">", "")
            .trim()

        return protocolRaw.ifBlank { "ELM327 Auto Protocol" }
    }

    /**
     * Sends a single AT or OBD-II command (appending '\r') and awaits the response ending in '>'.
     */
    suspend fun sendCommand(command: String, timeoutMs: Long = 2_500L): String =
        commandMutex.withLock {
            // Drain any stale frames before issuing a new command
            while (responseChannel.tryReceive().isSuccess) {
                // discard
            }
            transport.write("${command.trim()}\r")
            withTimeout(timeoutMs) {
                responseChannel.receive()
            }
        }

    /** Polls the core Mode 01 PIDs plus adapter battery voltage. */
    suspend fun pollTelemetry(): ObdTelemetry {
        val rpm = runCatching { Elm327Protocol.parseRpm(sendCommand(ObdPid.ENGINE_RPM.command)) }.getOrNull() ?: 0
        val speed = runCatching { Elm327Protocol.parseSpeedKmh(sendCommand(ObdPid.VEHICLE_SPEED.command)) }.getOrNull() ?: 0
        val coolant = runCatching { Elm327Protocol.parseCoolantTempC(sendCommand(ObdPid.COOLANT_TEMP.command)) }.getOrNull() ?: 0
        val throttle = runCatching { Elm327Protocol.parseThrottlePercent(sendCommand(ObdPid.THROTTLE_POS.command)) }.getOrNull() ?: 0f
        val load = runCatching { Elm327Protocol.parseEngineLoadPercent(sendCommand(ObdPid.ENGINE_LOAD.command)) }.getOrNull() ?: 0f
        val intake = runCatching { Elm327Protocol.parseIntakeTempC(sendCommand(ObdPid.INTAKE_TEMP.command)) }.getOrNull() ?: 0
        val volts = runCatching { Elm327Protocol.parseBatteryVoltage(sendCommand(ObdPid.BATTERY_VOLTAGE.command)) }.getOrNull() ?: 0f

        return ObdTelemetry(
            rpm = rpm,
            speedKmh = speed,
            coolantTempC = coolant,
            throttlePercent = throttle,
            engineLoadPercent = load,
            intakeTempC = intake,
            batteryVolts = volts,
            timestampMs = System.currentTimeMillis()
        )
    }

    suspend fun readDtcs(): List<DiagnosticTroubleCode> {
        val raw = sendCommand(Elm327Protocol.CMD_READ_DTCS, timeoutMs = 4_000L)
        return Elm327Protocol.parseDtcs(raw)
    }

    suspend fun readFreezeFrame(): FreezeFrameData? {
        val triggerDtc = runCatching {
            Elm327Protocol.parseFreezeFrameDtc(sendCommand(Elm327Protocol.CMD_FF_DTC, timeoutMs = 3_000L))
        }.getOrNull() ?: return null

        val rpm = runCatching { Elm327Protocol.parseFreezeFrameRpm(sendCommand(Elm327Protocol.CMD_FF_RPM)) }.getOrNull() ?: 0
        val speed = runCatching { Elm327Protocol.parseFreezeFrameSpeedKmh(sendCommand(Elm327Protocol.CMD_FF_SPEED)) }.getOrNull() ?: 0
        val coolant = runCatching { Elm327Protocol.parseFreezeFrameCoolantTempC(sendCommand(Elm327Protocol.CMD_FF_COOLANT)) }.getOrNull() ?: 0
        val load = runCatching { Elm327Protocol.parseFreezeFrameLoadPercent(sendCommand(Elm327Protocol.CMD_FF_LOAD)) }.getOrNull() ?: 0f
        val throttle = runCatching { Elm327Protocol.parseFreezeFrameThrottlePercent(sendCommand(Elm327Protocol.CMD_FF_THROTTLE)) }.getOrNull() ?: 0f

        return FreezeFrameData(
            triggerDtc = triggerDtc,
            rpm = rpm,
            speedKmh = speed,
            coolantTempC = coolant,
            engineLoadPercent = load,
            throttlePercent = throttle
        )
    }

    suspend fun clearDtcs() {
        sendCommand(Elm327Protocol.CMD_CLEAR_DTCS, timeoutMs = 4_000L)
    }

    suspend fun close() {
        readerJob.cancel()
        responseChannel.close()
        transport.close()
    }
}
