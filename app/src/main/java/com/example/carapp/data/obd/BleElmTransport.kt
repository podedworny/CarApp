package com.example.carapp.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.example.carapp.domain.obd.ObdTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class BleElmTransport(context: Context, private val address: String) : ObdTransport {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(BluetoothManager::class.java)
    @Volatile private var gatt: BluetoothGatt? = null
    private val closed = AtomicBoolean(false)
    private val incoming = Channel<ByteArray>(Channel.UNLIMITED)
    @Volatile private var pending: CompletableDeferred<Unit>? = null
    @Volatile private var connected = false
    @Volatile private var rx: BluetoothGattCharacteristic? = null
    @Volatile private var tx: BluetoothGattCharacteristic? = null
    @Volatile private var txWriteType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

    private fun failPending(error: Exception) {
        pending?.completeExceptionally(error)
        pending = null
    }

    private fun lost(error: Exception) {
        val wasConnected = connected
        connected = false
        failPending(error)
        if (wasConnected || closed.get()) {
            incoming.close(error)
        }
    }

    private val callback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                try {
                    if (!gatt.discoverServices()) {
                        failPending(IOException("Nie udało się wykryć usług Bluetooth LE."))
                    }
                } catch (security: SecurityException) {
                    failPending(security)
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                val msg = if (!connected) {
                    "Nie udało się połączyć z adapterem (kod $status)."
                } else {
                    "Adapter przerwał połączenie."
                }
                lost(IOException(msg))
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                failPending(IOException("Nie udało się odczytać usług adaptera (kod $status)."))
                return
            }
            val serviceInfos = gatt.services.map { service ->
                GattServiceInfo(
                    uuid = service.uuid,
                    characteristics = service.characteristics.map { ch ->
                        val props = ch.properties
                        GattCharacteristicInfo(
                            uuid = ch.uuid,
                            notify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0,
                            indicate = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0,
                            write = (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0,
                            writeNoResponse = (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        )
                    }
                )
            }
            val profile = BleObdProfiles.choose(serviceInfos)
            if (profile == null) {
                failPending(IOException("To urządzenie nie wygląda na adapter OBD-II BLE (brak usługi komunikacji szeregowej)."))
                return
            }
            val gattService = gatt.getService(profile.service)
            val rxChar = gattService?.getCharacteristic(profile.rx)
            val txChar = gattService?.getCharacteristic(profile.tx)
            if (rxChar == null || txChar == null) {
                failPending(IOException("To urządzenie nie wygląda na adapter OBD-II BLE (brak usługi komunikacji szeregowej)."))
                return
            }
            rx = rxChar
            tx = txChar
            txWriteType = if ((txChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            }

            try {
                if (!gatt.setCharacteristicNotification(rxChar, true)) {
                    failPending(IOException("Nie udało się włączyć powiadomień Bluetooth LE."))
                    return
                }
                val cccd = rxChar.getDescriptor(BleObdProfiles.uuid16(0x2902))
                if (cccd == null) {
                    connected = true
                    pending?.complete(Unit)
                    pending = null
                    return
                }
                val value = if ((rxChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                val started = writeDescriptorCompat(gatt, cccd, value)
                if (!started) {
                    failPending(IOException("Nie udało się uruchomić odbioru danych z adaptera."))
                }
            } catch (security: SecurityException) {
                failPending(security)
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                connected = true
                pending?.complete(Unit)
                pending = null
            } else {
                failPending(IOException("Nie udało się uruchomić powiadomień BLE (kod $status)."))
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                pending?.complete(Unit)
                pending = null
            } else {
                failPending(IOException("Nie udało się wysłać polecenia do adaptera."))
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == rx?.uuid) {
                incoming.trySend(value.copyOf())
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= 33) return
            if (characteristic.uuid == rx?.uuid) {
                @Suppress("DEPRECATION")
                characteristic.value?.let { incoming.trySend(it.copyOf()) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ): Boolean = if (Build.VERSION.SDK_INT >= 33) {
        gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
    } else {
        @Suppress("DEPRECATION")
        descriptor.value = value
        @Suppress("DEPRECATION")
        gatt.writeDescriptor(descriptor)
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        chunk: ByteArray
    ): Boolean = if (Build.VERSION.SDK_INT >= 33) {
        gatt.writeCharacteristic(characteristic, chunk, txWriteType) == BluetoothStatusCodes.SUCCESS
    } else {
        @Suppress("DEPRECATION")
        characteristic.writeType = txWriteType
        @Suppress("DEPRECATION")
        characteristic.value = chunk
        @Suppress("DEPRECATION")
        gatt.writeCharacteristic(characteristic)
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withTimeout(20000) {
        val adapter = manager?.adapter ?: throw IOException("Bluetooth jest niedostępny.")
        check(adapter.isEnabled) { "Włącz Bluetooth." }
        if (closed.get()) throw IOException("Połączenie anulowane.")
        try {
            var lastError: IOException? = null
            for (attempt in 0 until 2) {
                if (closed.get()) throw IOException("Połączenie anulowane.")
                val deferred = CompletableDeferred<Unit>()
                pending = deferred
                val currentGatt = adapter.getRemoteDevice(address)
                    .connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
                    ?: run {
                        pending = null
                        throw IOException("Nie udało się nawiązać połączenia Bluetooth LE.")
                    }
                gatt = currentGatt
                if (closed.get()) {
                    runCatching { currentGatt.disconnect(); currentGatt.close() }
                    throw IOException("Połączenie anulowane.")
                }
                try {
                    deferred.await()
                    return@withTimeout
                } catch (error: IOException) {
                    lastError = error
                    pending = null
                    runCatching { currentGatt.close() }
                    if (gatt === currentGatt) gatt = null
                    if (attempt == 0 && !closed.get()) {
                        delay(600)
                    } else {
                        throw error
                    }
                }
            }
            throw lastError ?: IOException("Nie udało się połączyć z adapterem.")
        } catch (cancelled: CancellationException) {
            close()
            throw cancelled
        }
    }

    override suspend fun command(command: String): String = withTimeout(if (command == "0100") 30000 else 8000) {
        require(command in READ_ONLY_COMMANDS) { "Niedozwolone polecenie diagnostyczne." }
        check(!closed.get()) { "Połączenie jest zamknięte." }
        while (incoming.tryReceive().isSuccess) {
            // Drain stale notifications before issuing a new command.
        }
        val bytes = (command + "\r").toByteArray(Charsets.US_ASCII)
        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(offset + 20, bytes.size)
            val chunk = bytes.copyOfRange(offset, end)
            val ack = CompletableDeferred<Unit>()
            pending = ack
            val currentGatt = gatt ?: throw IOException("Adapter nie jest połączony.")
            val txChar = tx ?: throw IOException("Adapter nie jest połączony.")
            val started = writeCharacteristicCompat(currentGatt, txChar, chunk)
            if (!started) {
                pending = null
                throw IOException("Nie udało się wysłać polecenia do adaptera.")
            }
            withTimeout(3000) { ack.await() }
            offset = end
        }

        val result = StringBuilder()
        while (true) {
            val packet = try {
                incoming.receive()
            } catch (_: ClosedReceiveChannelException) {
                throw IOException("Adapter przerwał połączenie.")
            }
            var done = false
            for (b in packet) {
                val ch = (b.toInt() and 0xFF).toChar()
                if (ch == '>') {
                    done = true
                    break
                }
                result.append(ch)
                if (result.length > 16384) throw IOException("Odpowiedź adaptera jest zbyt długa.")
            }
            if (done) break
        }

        val reply = result.toString()
        if (listOf("CAN ERROR", "BUS ERROR", "UNABLE TO CONNECT", "BUFFER FULL", "BUS INIT: ERROR")
                .any { reply.contains(it, true) }
        ) {
            throw IOException("Nie udało się odczytać danych ze sterownika. Sprawdź adapter i zapłon.")
        }
        reply
    }

    @SuppressLint("MissingPermission")
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        connected = false
        val err = IOException("Połączenie jest zamknięte.")
        failPending(err)
        incoming.close(err)
        val currentGatt = gatt
        gatt = null
        runCatching {
            currentGatt?.disconnect()
            currentGatt?.close()
        }
    }

    companion object {
        private val READ_ONLY_COMMANDS = setOf(
            "ATZ", "ATE0", "ATL0", "ATS1", "ATH0", "ATSP0", "ATCAF1", "ATDP", "ATDPN",
            "0100", "0120", "0140", "0104", "0105", "010C", "010D", "010F", "0110", "0111", "0142",
            "03", "07", "0A"
        )
    }
}
