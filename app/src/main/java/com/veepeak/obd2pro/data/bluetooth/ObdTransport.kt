package com.veepeak.obd2pro.data.bluetooth

import kotlinx.coroutines.flow.Flow

/**
 * Low-level bidirectional byte/text transport for an ELM327 OBD-II adapter
 * (implemented by BLE GATT and Classic Bluetooth SPP RFCOMM).
 */
interface ObdTransport {
    /** Emits raw UTF-8/ASCII chunks received from the adapter. */
    val incomingData: Flow<String>

    suspend fun connect()
    suspend fun write(command: String)
    suspend fun close()
}
