package com.example.carapp.data.obd

import com.example.carapp.domain.obd.ObdPid
import com.example.carapp.domain.obd.ObdTransport
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal val READ_ONLY_COMMANDS = setOf(
    "ATZ", "ATE0", "ATL0", "ATS1", "ATH0", "ATSP0", "ATCAF1", "ATDP", "ATDPN",
    "0100", "0120", "0140", "0160", "0180", "01A0", "0902", "03", "07", "0A"
) + ObdPid.entries.map { it.command }

// A complete ELM prompt with an ECU error leaves the transport synchronized.
internal fun checkedReply(reply: String): String {
    require(listOf("CAN ERROR", "BUS ERROR", "UNABLE TO CONNECT", "BUFFER FULL", "BUS INIT: ERROR", "STOPPED")
        .none { reply.contains(it, true) }) { "Sterownik nie zwrócił pełnej odpowiedzi." }
    return reply
}


internal class StreamElmTransport<T : Closeable>(
    private val open: () -> T,
    private val establish: (T) -> Unit,
    private val input: (T) -> InputStream,
    private val output: (T) -> OutputStream
) : ObdTransport {
    @Volatile private var socket: T? = null
    private val closed = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor()

    override suspend fun connect() = blocking(15000) {
        val target = open()
        socket = target
        if (closed.get()) {
            target.close()
            throw IOException("Połączenie anulowane.")
        }
        establish(target)
    }

    override suspend fun command(command: String): String = blocking(if (command == "0100") 30000 else 8000) {
        require(command in READ_ONLY_COMMANDS) { "Niedozwolone polecenie diagnostyczne." }
        val connected = socket ?: throw IOException("Adapter nie jest połączony.")
        val stream = output(connected)
        stream.write((command + "\r").toByteArray(Charsets.US_ASCII))
        stream.flush()
        val response = input(connected)
        val result = StringBuilder()
        while (true) {
            val next = response.read()
            if (next == -1) throw IOException("Adapter przerwał połączenie.")
            if (next == '>'.code) break
            result.append(next.toChar())
            if (result.length > 16384) throw IOException("Odpowiedź adaptera jest zbyt długa.")
        }
        checkedReply(result.toString())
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
        if (!closed.compareAndSet(false, true)) return
        runCatching { socket?.close() }
        worker.shutdownNow()
    }


}
