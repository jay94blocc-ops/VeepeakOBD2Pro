package com.veepeak.obd2pro.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import com.veepeak.obd2pro.data.obd.Elm327Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Classic Bluetooth SPP (RFCOMM) transport for Veepeak OBDCheck VP11 / Mini / ELM327 Classic adapters.
 */
@SuppressLint("MissingPermission")
class VeepeakClassicTransport(
    private val device: BluetoothDevice,
    private val scope: CoroutineScope
) : ObdTransport {

    private val _incomingData = MutableSharedFlow<String>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private var socket: BluetoothSocket? = null
    private var readJob: Job? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        val sppUuid = UUID.fromString(Elm327Protocol.SPP_UUID)
        val rfcommSocket = device.createRfcommSocketToServiceRecord(sppUuid)
        rfcommSocket.connect()
        socket = rfcommSocket

        readJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(1024)
            val input = rfcommSocket.inputStream
            while (isActive) {
                try {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    _incomingData.tryEmit(String(buffer, 0, count, Charsets.US_ASCII))
                } catch (_: IOException) {
                    break
                }
            }
        }
    }

    override suspend fun write(command: String) = withContext(Dispatchers.IO) {
        val output = socket?.outputStream ?: throw IOException("Classic Bluetooth socket not connected")
        output.write(command.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        readJob?.cancel()
        readJob = null
        runCatching { socket?.close() }
        socket = null
    }
}
