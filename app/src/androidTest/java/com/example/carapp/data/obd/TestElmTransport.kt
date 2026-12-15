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
            "0902" -> "014\r0: 49 02 01 31 44 34\r1: 47 50 30 30 52 35 35\r2: 42 31 32 33 34 35 36"
            "0100" -> "SEARCHING...\r41 00 18 1B 80 03"
            "0120" -> "41 20 00 02 00 01"
            "0140" -> "41 40 40 00 00 05"
            "0160" -> "41 60 00 00 00 01"
            "0180" -> "41 80 00 00 00 01"
            "01A0" -> "41 A0 04 00 00 00"
            "01A6" -> "41 A6 00 0D BB A0"
            "010C" -> { tick++; "41 0C ${(7800 + tick % 15 * 160).toString(16).padStart(4, '0').chunked(2).joinToString(" ")}" }
            "010D" -> "41 0D 32"
            "0105" -> "41 05 7B"
            "0104" -> "41 04 50"
            "010F" -> "41 0F 3C"
            "0110" -> "41 10 02 EE"
            "0111" -> "41 11 26"
            "011F" -> "41 1F 0E 80"
            "012F" -> "41 2F 80"
            "015E" -> "NO DATA"
            "0142" -> "41 42 38 40"
            "03" -> "43 02 01 33 03 00"
            "07" -> "47 01 04 20"
            "0A" -> "4A 01 04"
            else -> if (command.startsWith("AT")) "OK" else "NO DATA"
        }
    }
    override fun close() { connected = false }
}
