package com.veepeak.obd2pro.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import com.veepeak.obd2pro.data.obd.Elm327Protocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID

/**
 * Android BLE GATT transport for Veepeak OBDCheck BLE / BLE+ adapters.
 * Supports primary Veepeak FFF0 (FFF1 notify / FFF2 write) and fallback FFE0 (FFE1) profiles.
 */
@SuppressLint("MissingPermission")
class VeepeakBleTransport(
    private val context: Context,
    private val device: BluetoothDevice
) : ObdTransport {

    private val _incomingData = MutableSharedFlow<String>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null

    private var readyDeferred = CompletableDeferred<Unit>()
    private var writeDeferred: CompletableDeferred<Unit>? = null

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                failReady(IOException("BLE GATT connection failed (status=$status)"))
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    gatt.discoverServices()
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    failReady(IOException("BLE GATT disconnected"))
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                failReady(IOException("BLE service discovery failed (status=$status)"))
                return
            }

            val (notifyChar, writeChar) = resolveObdCharacteristics(gatt)
                ?: run {
                    failReady(IOException("Veepeak OBD-II GATT service (FFF0/FFE0) not found"))
                    return
                }

            writeCharacteristic = writeChar
            gatt.setCharacteristicNotification(notifyChar, true)

            val cccd = notifyChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                writeDescriptorCompat(gatt, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                readyDeferred.complete(Unit)
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid == CCCD_UUID) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    readyDeferred.complete(Unit)
                } else {
                    failReady(IOException("Failed to enable BLE notifications (status=$status)"))
                }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                writeDeferred?.complete(Unit)
            } else {
                writeDeferred?.completeExceptionally(IOException("BLE write failed (status=$status)"))
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            emitBytes(value)
        }

        @Deprecated("Deprecated in API 33; retained for API 26-32 compatibility")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                characteristic.value?.let(::emitBytes)
            }
        }
    }

    override suspend fun connect() {
        readyDeferred = CompletableDeferred()
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            ?: throw IOException("Unable to initiate BLE GATT connection")

        withTimeout(CONNECT_TIMEOUT_MS) {
            readyDeferred.await()
        }
    }

    override suspend fun write(command: String) {
        val activeGatt = gatt ?: throw IOException("BLE GATT not connected")
        val targetChar = writeCharacteristic ?: throw IOException("BLE write characteristic unavailable")
        val payload = command.toByteArray(Charsets.US_ASCII)

        // Chunk to 20-byte default ATT MTU for broad compatibility across ELM327 BLE adapters
        for (offset in payload.indices step MAX_BLE_CHUNK_BYTES) {
            val end = minOf(offset + MAX_BLE_CHUNK_BYTES, payload.size)
            val chunk = payload.copyOfRange(offset, end)
            val usesWriteResponse =
                targetChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0

            if (usesWriteResponse) {
                val deferred = CompletableDeferred<Unit>()
                writeDeferred = deferred
                writeCharacteristicCompat(activeGatt, targetChar, chunk)
                withTimeout(WRITE_TIMEOUT_MS) {
                    deferred.await()
                }
            } else {
                writeCharacteristicCompat(activeGatt, targetChar, chunk)
                // WRITE_NO_RESPONSE has no Android callback to acknowledge completion.
                // A short gap keeps BLE packets ordered instead of relying on a callback.
                if (offset + MAX_BLE_CHUNK_BYTES < payload.size) {
                    delay(NO_RESPONSE_CHUNK_DELAY_MS)
                }
            }
        }
    }

    override suspend fun close() {
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        writeCharacteristic = null
    }

    private fun emitBytes(bytes: ByteArray) {
        if (bytes.isNotEmpty()) {
            _incomingData.tryEmit(bytes.toString(Charsets.US_ASCII))
        }
    }

    private fun failReady(error: Throwable) {
        if (!readyDeferred.isCompleted) {
            readyDeferred.completeExceptionally(error)
        }
    }

    private fun resolveObdCharacteristics(
        gatt: BluetoothGatt
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        // Primary: Veepeak OBDCheck BLE / BLE+ (FFF0: FFF1 notify, FFF2 write)
        val fff0 = gatt.getService(UUID.fromString(Elm327Protocol.VEEPEAK_BLE_SERVICE_UUID))
        if (fff0 != null) {
            val notify = fff0.getCharacteristic(UUID.fromString(Elm327Protocol.VEEPEAK_BLE_NOTIFY_UUID))
            val write = fff0.getCharacteristic(UUID.fromString(Elm327Protocol.VEEPEAK_BLE_WRITE_UUID))
            if (notify != null && write != null) {
                return notify to write
            }
        }

        // Fallback: HM-10 / generic ELM327 BLE serial bridge (FFE0: FFE1 notify+write)
        val ffe0 = gatt.getService(FFE0_SERVICE_UUID)
        if (ffe0 != null) {
            val ffe1 = ffe0.getCharacteristic(FFE1_CHAR_UUID)
            if (ffe1 != null) {
                return ffe1 to ffe1
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, value)
        } else {
            descriptor.value = value
            gatt.writeDescriptor(descriptor)
        }
    }

    @Suppress("DEPRECATION")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        val writeType =
            if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, value, writeType)
        } else {
            characteristic.writeType = writeType
            characteristic.value = value
            gatt.writeCharacteristic(characteristic)
        }
    }

    companion object {
        private val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val FFE0_SERVICE_UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        private val FFE1_CHAR_UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
        private const val MAX_BLE_CHUNK_BYTES = 20
        private const val NO_RESPONSE_CHUNK_DELAY_MS = 20L
        private const val CONNECT_TIMEOUT_MS = 12_000L
        private const val WRITE_TIMEOUT_MS = 3_000L
    }
}
