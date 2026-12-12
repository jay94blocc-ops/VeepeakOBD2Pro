package com.veepeak.obd2pro.data.obd

import com.veepeak.obd2pro.data.bluetooth.ObdTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class Elm327SessionTest {

    private class FakeObdTransport(
        private val responder: (String) -> List<String>
    ) : ObdTransport {
        val sentCommands = mutableListOf<String>()
        private val _incoming = MutableSharedFlow<String>(
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        override val incomingData: Flow<String> = _incoming.asSharedFlow()

        override suspend fun connect() = Unit

        override suspend fun write(command: String) {
            val clean = command.trim()
            sentCommands += clean
            responder(clean).forEach { chunk ->
                _incoming.tryEmit(chunk)
            }
        }

        override suspend fun close() = Unit
    }

    @Test
    fun initialize_runsInitSequenceAndReturnsProtocolName() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeObdTransport { cmd ->
            when (cmd) {
                "ATZ" -> listOf("ELM327 ", "v1.5\r>")
                "ATDP" -> listOf("AUTO, ISO 15765-4 ", "(CAN 11/500)\r>")
                else -> listOf("OK\r>")
            }
        }
        val session = Elm327Session(transport, scope)

        val protocol = session.initialize()

        assertEquals("AUTO, ISO 15765-4 (CAN 11/500)", protocol)
        assertEquals(Elm327Protocol.INIT_COMMANDS + "ATDP", transport.sentCommands)

        session.close()
        scope.cancel()
    }

    @Test
    fun pollTelemetry_reassemblesChunkedBleResponses() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeObdTransport { cmd ->
            when (cmd) {
                "010C" -> listOf("41 0C ", "1A F8\r>")
                "010D" -> listOf("41 0D 3C\r>")
                "0105" -> listOf("41 05 82\r>")
                "0111" -> listOf("41 11 80\r>")
                "0104" -> listOf("41 04 40\r>")
                "010F" -> listOf("41 0F 46\r>")
                "ATRV" -> listOf("14.2V\r>")
                else -> listOf("NO DATA\r>")
            }
        }
        val session = Elm327Session(transport, scope)

        val telemetry = session.pollTelemetry()

        assertEquals(1726, telemetry.rpm)
        assertEquals(60, telemetry.speedKmh)
        assertEquals(90, telemetry.coolantTempC)
        assertEquals(30, telemetry.intakeTempC)
        assertEquals(14.2f, telemetry.batteryVolts, 0.01f)

        session.close()
        scope.cancel()
    }

    @Test
    fun readAndClearDtcs_sendsMode03AndMode04() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeObdTransport { cmd ->
            when (cmd) {
                "03" -> listOf("43 01 71 04 20 00 00\r>")
                "04" -> listOf("44\r>")
                else -> listOf("OK\r>")
            }
        }
        val session = Elm327Session(transport, scope)

        val dtcs = session.readDtcs()
        session.clearDtcs()

        assertEquals(listOf("P0171", "P0420"), dtcs.map { it.code })
        assertEquals(listOf("03", "04"), transport.sentCommands)

        session.close()
        scope.cancel()
    }

    @Test
    fun readFreezeFrame_queriesMode02PidsAndBuildsSnapshot() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeObdTransport { cmd ->
            when (cmd) {
                "020200" -> listOf("42 02 00 01 71\r>")
                "020C00" -> listOf("42 0C 00 1A F8\r>")
                "020D00" -> listOf("42 0D 00 44\r>")
                "020500" -> listOf("42 05 00 84\r>")
                "020400" -> listOf("42 04 00 80\r>")
                "021100" -> listOf("42 11 00 40\r>")
                else -> listOf("NO DATA\r>")
            }
        }
        val session = Elm327Session(transport, scope)

        val ff = session.readFreezeFrame()

        assertEquals("P0171", ff?.triggerDtc)
        assertEquals(1726, ff?.rpm)
        assertEquals(68, ff?.speedKmh)
        assertEquals(92, ff?.coolantTempC)

        session.close()
        scope.cancel()
    }
}
