package com.example.carapp.domain.obd

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Read-only diagnostics. No DTC clearing, ECU writes, coding or service reset commands. */
class Elm327Session(private val transport: ObdTransport, private val adapter: String,
                    private val now: () -> Long = System::currentTimeMillis) : ObdSession {
    private val commands = Mutex()
    private var info: ObdConnectionInfo? = null
    private var lastReadings = emptyList<ObdReading>()
    private var previousOdometer: Double? = null
    private var canProtocol = false

    override suspend fun connect(): ObdConnectionInfo = commands.withLock {
        try {
            lastReadings = emptyList()
            previousOdometer = null
            transport.connect()
            // Compatible adapters can return their own brand in the reset banner.
            transport.command("ATZ")
            listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATSP0").forEach { command ->
                check(transport.command(command).contains("OK", true)) { "Adapter nie obsługuje konfiguracji $command." }
            }
            // CAF1 is a CAN-specific option; some older adapters reject it on non-CAN vehicles.
            transport.command("ATCAF1")
            val supported = ObdParser.supported(transport.command("0100"), 0).toMutableSet()
            for (base in 0x20..0xA0 step 0x20) {
                if (base !in supported) break
                val page = try {
                    ObdParser.supported(transport.command("01${base.toString(16).uppercase()}"), base)
                } catch (_: IllegalArgumentException) {
                    break
                }
                supported += page
            }
            val protocolNumber = transport.command("ATDPN").replace(">", "").trim().removePrefix("A").toIntOrNull(16)
            check(protocolNumber in 1..9) { "Nie udało się ustalić protokołu OBD-II." }
            canProtocol = protocolNumber in 6..9
            val protocol = transport.command("ATDP").replace(">", "").trim()
            val vin = try {
                VehicleVin.parse(transport.command("0902"))
            } catch (_: IllegalArgumentException) {
                null // Optional ECU service. Live diagnostics still work without automatic mileage.
            }
            ObdConnectionInfo(adapter, protocol, supported, vin).also { info = it }
        } catch (error: Exception) { close(); throw error }
    }

    override suspend fun readLive(): List<ObdReading> = commands.withLock {
        val supported = checkNotNull(info).supportedPids
        lastReadings = ObdPid.entries.filter { it.code in supported }.mapNotNull { pid ->
            val reading = try {
                ObdParser.reading(transport.command(pid.command), pid, now())
            } catch (_: IllegalArgumentException) {
                null
            }
            if (pid != ObdPid.ODOMETER) return@mapNotNull reading

            // Confirm with a second consecutive sample before publishing to the garage or report.
            val previous = previousOdometer
            previousOdometer = reading?.value
            reading?.takeIf { previous != null && it.value - previous in 0.0..1.0 }
        }
        lastReadings
    }

    override suspend fun scan(): ObdScan = commands.withLock {
        checkNotNull(info)
        val results = DtcKind.entries.map { kind ->
            val command = kind.mode.toString(16).padStart(2, '0').uppercase()
            try {
                ObdParser.troubleCodes(transport.command(command), kind, canProtocol)
            } catch (_: IllegalArgumentException) {
                DtcResult(kind, DtcReadStatus.INCOMPLETE, emptyList())
            }
        }
        ObdScan(now(), results, lastReadings)
    }

    override fun close() { info = null; transport.close() }
}
