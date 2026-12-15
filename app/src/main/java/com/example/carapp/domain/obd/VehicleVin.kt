package com.example.carapp.domain.obd

object VehicleVin {
    private val format = Regex("[A-HJ-NPR-Z0-9]{17}")

    fun valid(value: String) = format.matches(value) && value.toSet().size > 1

    /** Mode 09 PID 02, with headers off. Reject ambiguous or incomplete ECU replies. */
    fun parse(reply: String): String? {
        val frames = try {
            ObdParser.frames(reply, 0x49)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (frames.isEmpty() || frames.any { it.getOrNull(1) != 2 }) return null
        val bytes = when {
            // CAN: one data item followed by 17 ASCII characters.
            frames.all { it.size == 20 && it[2] == 1 } ->
                frames.distinct().singleOrNull()?.drop(3) ?: return null
            // Legacy protocols: five ordered four-byte fragments, with three leading zeros.
            frames.size == 5 && frames.withIndex().all { (i, f) -> f.size == 7 && f[2] == i + 1 } -> {
                val data = frames.flatMap { it.drop(3) }
                if (data.take(3).any { it != 0 }) return null
                data.drop(3)
            }
            else -> return null
        }
        return bytes.map { it.toChar() }.joinToString("").takeIf(::valid)
    }
}
