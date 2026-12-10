package com.example.carapp.domain.obd

object ObdDevices {
    private val HINTS = listOf(
        "OBD", "ELM", "VLINK", "V-LINK", "VGATE", "ICAR",
        "VEEPEAK", "KONNWEI", "OBDLINK", "VIECAR", "CARISTA", "LELINK"
    )

    fun isLikelyObd(name: String): Boolean = name.uppercase().let { n -> HINTS.any { it in n } }

    fun sorted(devices: Collection<ObdDevice>): List<ObdDevice> =
        devices.sortedWith(
            compareByDescending<ObdDevice> { isLikelyObd(it.name) }
                .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                .thenBy { it.name }
        )
}
