package com.example.carapp.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.example.carapp.domain.obd.ObdDevice
import com.example.carapp.domain.obd.ObdDeviceProvider
import com.example.carapp.domain.obd.ObdTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class BluetoothObdDevices(context: Context) : ObdDeviceProvider {
    private val manager = context.applicationContext.getSystemService(BluetoothManager::class.java)
    @SuppressLint("MissingPermission") // The route requests BLUETOOTH_CONNECT before listing paired devices.
    override suspend fun pairedDevices(): List<ObdDevice> = withContext(Dispatchers.IO) {
        val adapter = manager?.adapter ?: error("Ten telefon nie ma Bluetooth.")
        check(adapter.isEnabled) { "Włącz Bluetooth w ustawieniach telefonu." }
        adapter.bondedDevices.filter { it.type != android.bluetooth.BluetoothDevice.DEVICE_TYPE_LE }
            .map { ObdDevice(it.address, it.name ?: "Adapter Bluetooth") }.sortedBy { it.name }
    }
}

/** One RFCOMM socket per session. Cancellation closes the socket, unblocking native I/O. */
class BluetoothElmTransport(context: Context, private val address: String) : ObdTransport {
    private val manager = context.applicationContext.getSystemService(BluetoothManager::class.java)
    @Volatile private var socket: BluetoothSocket? = null
    private val closed = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "obd-rfcomm").apply { isDaemon = true }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect() = blocking(15000) {
        val adapter = manager?.adapter ?: throw IOException("Bluetooth jest niedostępny.")
        check(adapter.isEnabled) { "Włącz Bluetooth w ustawieniach telefonu." }
        val target = adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(SPP_UUID)
        socket = target
        if (closed.get()) { target.close(); throw IOException("Połączenie anulowane.") }
        target.connect()
    }

    override suspend fun command(command: String): String = blocking(if (command == "0100") 30000 else 8000) {
        require(command in READ_ONLY_COMMANDS) { "Niedozwolone polecenie diagnostyczne." }
        val connected = socket ?: throw IOException("Adapter nie jest połączony.")
        connected.outputStream.write((command + "\r").toByteArray(Charsets.US_ASCII))
        connected.outputStream.flush()
        val result = StringBuilder()
        while (true) {
            val next = connected.inputStream.read()
            if (next == -1) throw IOException("Adapter przerwał połączenie.")
            if (next == '>'.code) break
            result.append(next.toChar())
            if (result.length > 16384) throw IOException("Odpowiedź adaptera jest zbyt długa.")
        }
        val reply = result.toString()
        if (listOf("CAN ERROR", "BUS ERROR", "UNABLE TO CONNECT", "BUFFER FULL", "BUS INIT: ERROR").any { reply.contains(it, true) }) {
            throw IOException("Nie udało się odczytać danych ze sterownika. Sprawdź adapter i zapłon.")
        }
        reply
    }

    private suspend fun <T> blocking(timeoutMillis: Long, action: () -> T): T = withTimeout(timeoutMillis) {
        check(!closed.get()) { "Połączenie jest zamknięte." }
        suspendCancellableCoroutine { continuation ->
            val task = worker.submit {
                try {
                    val value = action()
                    if (continuation.isActive) continuation.resume(value)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
            continuation.invokeOnCancellation { close(); task.cancel(true) }
        }
    }

    override fun close() {
        closed.set(true)
        runCatching { socket?.close() }
        worker.shutdownNow()
    }

    companion object {
        private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private val READ_ONLY_COMMANDS = setOf("ATZ", "ATE0", "ATL0", "ATS1", "ATH0", "ATSP0", "ATCAF1", "ATDP", "ATDPN",
            "0100", "0120", "0140", "0104", "0105", "010C", "010D", "010F", "0110", "0111", "0142", "03", "07", "0A")
    }
}
