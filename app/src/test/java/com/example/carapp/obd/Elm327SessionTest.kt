package com.example.carapp.obd

import com.example.carapp.domain.obd.*
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class Elm327SessionTest {
    @Test fun `queries support before polling and never sends write commands`() = runTest {
        val transport = ScriptedTransport()
        val session = Elm327Session(transport, "Test")
        val info = session.connect()
        assertEquals(setOf(12, 13), info.supportedPids)
        assertEquals(listOf(ObdPid.RPM, ObdPid.SPEED), session.readLive().map { it.pid })
        val scan = session.scan()
        assertEquals(listOf("P0133"), scan.results.first().codes)
        assertEquals(DtcReadStatus.NO_DATA, scan.results[1].status)
        assertEquals(DtcReadStatus.UNSUPPORTED, scan.results[2].status)
        assertFalse(transport.calls.contains("0105"))
        assertFalse(transport.calls.contains("04"))
        assertTrue(transport.calls.indexOf("0100") < transport.calls.indexOf("010C"))
        session.close()
        assertTrue(transport.closed)
    }
    @Test fun `scanning and live polling cannot interleave adapter commands`() = runTest {
        val transport = ScriptedTransport()
        val session = Elm327Session(transport, "Test")
        session.connect()
        val live = async { session.readLive() }
        val scan = async { session.scan() }
        live.await(); scan.await()
        assertEquals(1, transport.maximumConcurrent)
    }
    @Test fun `adapter-only response without ECU data fails connection and closes transport`() = runTest {
        val transport = ScriptedTransport().apply { noEcu = true }
        assertTrue(runCatching { Elm327Session(transport, "Test").connect() }.isFailure)
        assertTrue(transport.closed)
    }
    @Test fun `branded adapter with a missing optional PID page keeps base readings`() = runTest {
        val session = Elm327Session(ScriptedTransport().apply { optionalPageMissing = true }, "Vgate")
        val info = session.connect()
        assertTrue(12 in info.supportedPids)
        assertEquals(2, session.readLive().size)
        session.close()
    }

    private class ScriptedTransport : ObdTransport {
        var optionalPageMissing = false
        val calls = mutableListOf<String>()
        var closed = false
        var noEcu = false
        var concurrent = 0
        var maximumConcurrent = 0
        override suspend fun connect() = Unit
        override suspend fun command(command: String): String {
            calls += command
            concurrent++
            maximumConcurrent = maxOf(maximumConcurrent, concurrent)
            delay(1)
            concurrent--
            return when (command) {
                "ATZ" -> "vLinker"
                "0100" -> when {
                    noEcu -> "NO DATA"
                    optionalPageMissing -> "41 00 00 18 00 01"
                    else -> "41 00 00 18 00 00"
                }
                "0120" -> "NO DATA"
                "ATDPN" -> "A6"
                "ATDP" -> "ISO 15765-4 CAN"
                "010C" -> "41 0C 1F 40"
                "010D" -> "41 0D 32"
                "03" -> "43 01 01 33"
                "07" -> "NO DATA"
                "0A" -> "?"
                else -> "OK"
            }
        }
        override fun close() { closed = true }
    }
}
