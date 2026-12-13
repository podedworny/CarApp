package com.example.carapp.data.obd

import com.example.carapp.domain.obd.ObdTransport
import kotlinx.coroutines.delay

/** Explicitly synthetic data. Never used as a fallback when a real connection fails. */
class TestElmTransport : ObdTransport {
    private var connected = false
    private var tick = 0
    override suspend fun connect() { delay(200); connected = true }
    override suspend fun command(command: String): String {
        check(connected)
        delay(50)
        return when (command) {
            "ATZ" -> "ELM327 TEST"
            "ATDPN" -> "A6"
            "ATDP" -> "TEST · ISO 15765-4 CAN"
            "0100" -> "SEARCHING...\r41 00 18 1B 80 01"
            "0120" -> "41 20 00 00 00 01"
            "0140" -> "41 40 40 00 00 00"
            "010C" -> { tick++; "41 0C ${(7800 + tick % 15 * 160).toString(16).padStart(4, '0').chunked(2).joinToString(" ")}" }
            "010D" -> "41 0D 32"
            "0105" -> "41 05 7B"
            "0104" -> "41 04 50"
            "010F" -> "41 0F 3C"
            "0110" -> "41 10 02 EE"
            "0111" -> "41 11 26"
            "0142" -> "41 42 38 40"
            "03" -> "43 02 01 33 03 00"
            "07" -> "47 01 04 20"
            "0A" -> "4A 00"
            else -> if (command.startsWith("AT")) "OK" else "NO DATA"
        }
    }
    override fun close() { connected = false }
}
