package com.example.carapp.domain.obd

object ObdDevices {
    private val HINTS = listOf(
        "OBD", "ELM", "VLINK", "V-LINK", "VGATE", "ICAR",
        "VEEPEAK", "KONNWEI", "OBDLINK", "VIECAR", "CARISTA", "LELINK"
    )

    fun isLikelyObd(name: String): Boolean = name.uppercase().let { n -> HINTS.any { it in n } }

    fun candidates(devices: List<ObdDevice>): List<List<ObdDevice>> {
        val matches = devices.filter { it.link != ObdLink.WIFI && (it.advertisesObd || isLikelyObd(it.name)) }
            .distinctBy { it.link to it.address }
        val groups = matches.groupBy { it.address }.values.map { it.sortedBy { d -> d.link != ObdLink.CLASSIC } }
        // Some dual-mode adapters advertise two names and two different addresses.
        if (groups.size == 2 && matches.size == 2 &&
            matches.any { it.name.equals("Android-Vlink", true) && it.link == ObdLink.CLASSIC } &&
            matches.any { it.name.equals("IOS-Vlink", true) && it.link == ObdLink.BLE }) {
            return listOf(matches.sortedBy { it.link != ObdLink.CLASSIC })
        }
        return groups
    }

    fun sorted(devices: Collection<ObdDevice>): List<ObdDevice> =
        devices.sortedWith(
            compareByDescending<ObdDevice> { isLikelyObd(it.name) }
                .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                .thenBy { it.name }
        )
}
