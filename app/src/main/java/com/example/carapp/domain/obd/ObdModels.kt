package com.example.carapp.domain.obd

enum class ObdPid(val code: Int, val unit: String, val bytes: Int) {
    ENGINE_LOAD(0x04, "%", 1), COOLANT(0x05, "°C", 1), RPM(0x0C, "obr./min", 2),
    SPEED(0x0D, "km/h", 1), INTAKE_TEMPERATURE(0x0F, "°C", 1),
    AIR_FLOW(0x10, "g/s", 2), THROTTLE(0x11, "%", 1), FUEL_LEVEL(0x2F, "%", 1),
    VOLTAGE(0x42, "V", 2), AMBIENT(0x46, "°C", 1), OIL_TEMPERATURE(0x5C, "°C", 1),
    RUN_TIME(0x1F, "od uruchomienia", 2), FUEL_RATE(0x5E, "l/h", 2),
    ODOMETER(0xA6, "km", 4);

    val command get() = "01" + code.toString(16).padStart(2, '0').uppercase()

    fun decode(data: List<Int>): Double? {
        if (data.size < bytes) return null
        val a = data[0]
        val b = data.getOrElse(1) { 0 }
        return when (this) {
            ENGINE_LOAD, THROTTLE, FUEL_LEVEL -> a * 100.0 / 255
            COOLANT, INTAKE_TEMPERATURE, AMBIENT, OIL_TEMPERATURE -> a - 40.0
            RPM -> (256 * a + b) / 4.0
            SPEED -> a.toDouble()
            AIR_FLOW -> (256 * a + b) / 100.0
            RUN_TIME -> (256 * a + b).toDouble()
            FUEL_RATE -> (256 * a + b) / 20.0
            ODOMETER -> data.take(4).fold(0L) { total, byte -> total * 256 + byte }
                .takeIf { it in 10L..99_999_999L }?.div(10.0)
            VOLTAGE -> (256 * a + b) / 1000.0
        }
    }
}

data class ObdReading(val pid: ObdPid, val value: Double, val capturedAt: Long)
enum class ObdLink { BLE, CLASSIC, WIFI }

data class ObdDevice(
    val address: String,
    val name: String,
    val rssi: Int? = null,
    val link: ObdLink = ObdLink.BLE,
    val advertisesObd: Boolean = false
) {
    companion object {
        val wifi = ObdDevice("192.168.0.10", "Adapter samochodowy", link = ObdLink.WIFI)
    }
}
data class ObdConnectionInfo(val adapter: String, val protocol: String, val supportedPids: Set<Int>, val vin: String? = null)
enum class DtcKind(val mode: Int) { CONFIRMED(0x03), PENDING(0x07), PERMANENT(0x0A) }
enum class DtcReadStatus { SUCCESS, NO_DATA, UNSUPPORTED, INCOMPLETE }
data class DtcResult(val kind: DtcKind, val status: DtcReadStatus, val codes: List<String>)
data class ObdScan(val capturedAt: Long, val results: List<DtcResult>, val readings: List<ObdReading>)
data class ObdReport(val id: String, val carId: String, val adapter: String, val protocol: String,
                     val demo: Boolean, val scan: ObdScan)

interface ObdTransport {
    suspend fun connect()
    suspend fun command(command: String): String
    /** Must immediately unblock a pending connect/read, including from another thread. */
    fun close()
}
interface ObdSession {
    suspend fun connect(): ObdConnectionInfo
    suspend fun readLive(): List<ObdReading>
    suspend fun scan(): ObdScan
    fun close()
}
fun interface ObdSessionFactory { fun create(device: ObdDevice): ObdSession }
fun interface ObdDeviceScanner { fun scan(): kotlinx.coroutines.flow.Flow<List<ObdDevice>> }
interface ObdReportRepository {
    suspend fun getReports(carId: String): List<ObdReport>
    suspend fun save(report: ObdReport)
}

data class ObdDependencies(val devices: ObdDeviceScanner, val sessions: ObdSessionFactory,
                           val reports: ObdReportRepository)
