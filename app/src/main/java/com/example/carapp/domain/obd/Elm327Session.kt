package com.example.carapp.domain.obd

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Read-only diagnostics. No DTC clearing, ECU writes, coding or service reset commands. */
class Elm327Session(private val transport: ObdTransport, private val adapter: String,
                    private val demo: Boolean = false, private val now: () -> Long = System::currentTimeMillis) : ObdSession {
    private val commands = Mutex()
    private var info: ObdConnectionInfo? = null
    private var canProtocol = false

    override suspend fun connect(): ObdConnectionInfo = commands.withLock {
        try {
            transport.connect()
            // Compatible adapters can return their own brand in the reset banner.
            transport.command("ATZ")
            listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATSP0").forEach { command ->
                check(transport.command(command).contains("OK", true)) { "Adapter nie obsługuje konfiguracji $command." }
            }
            // CAF1 is a CAN-specific option; some older adapters reject it on non-CAN vehicles.
            transport.command("ATCAF1")
            val supported = ObdParser.supported(transport.command("0100"), 0).toMutableSet()
            for (base in listOf(0x20, 0x40)) {
                if (base !in supported) break
                val reply = transport.command("01${base.toString(16)}")
                if (reply.trim().equals("NO DATA", ignoreCase = true) || reply.trim() == "?") break
                supported += ObdParser.supported(reply, base)
            }
            val protocolNumber = transport.command("ATDPN").replace(">", "").trim().removePrefix("A").toIntOrNull(16)
            check(protocolNumber in 1..9) { "Nie udało się ustalić protokołu OBD-II." }
            canProtocol = protocolNumber in 6..9
            val protocol = transport.command("ATDP").replace(">", "").trim()
            ObdConnectionInfo(adapter, protocol, supported, demo).also { info = it }
        } catch (error: Exception) { close(); throw error }
    }

    override suspend fun readLive(): List<ObdReading> = commands.withLock { live() }
    private suspend fun live(): List<ObdReading> {
        val connected = checkNotNull(info) { "Brak połączenia z samochodem." }
        return ObdPid.entries.filter { it.code in connected.supportedPids }.mapNotNull { pid ->
            val reply = transport.command("01${pid.code.toString(16).padStart(2, '0').uppercase()}")
            ObdParser.reading(reply, pid, now())
        }
    }

    override suspend fun scan(): ObdScan = commands.withLock {
        checkNotNull(info)
        val results = DtcKind.entries.map { kind ->
            ObdParser.troubleCodes(transport.command(kind.mode.toString(16).padStart(2, '0').uppercase()), kind, canProtocol)
        }
        ObdScan(now(), results, live())
    }

    override fun close() { info = null; transport.close() }
}
