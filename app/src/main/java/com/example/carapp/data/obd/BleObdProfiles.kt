package com.example.carapp.data.obd

import java.util.UUID

data class GattCharacteristicInfo(
    val uuid: UUID,
    val notify: Boolean,
    val indicate: Boolean,
    val write: Boolean,
    val writeNoResponse: Boolean
) {
    val canReceive: Boolean get() = notify || indicate
    val canSend: Boolean get() = write || writeNoResponse
}

data class GattServiceInfo(
    val uuid: UUID,
    val characteristics: List<GattCharacteristicInfo>
)

data class BleUartProfile(
    val service: UUID,
    val rx: UUID,
    val tx: UUID
)

object BleObdProfiles {
    fun uuid16(short: Int): UUID = UUID.fromString("0000%04x-0000-1000-8000-00805f9b34fb".format(short))

    private val FFE0 = uuid16(0xFFE0)
    private val FFE2 = uuid16(0xFFE2)

    val KNOWN = listOf(
        BleUartProfile(uuid16(0xFFF0), uuid16(0xFFF1), uuid16(0xFFF2)),
        BleUartProfile(FFE0, uuid16(0xFFE1), uuid16(0xFFE1)),
        BleUartProfile(uuid16(0x18F0), uuid16(0x2AF0), uuid16(0x2AF1)),
        BleUartProfile(
            UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e"),
            UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e"),
            UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        )
    )

    val ADVERTISED_SERVICES = KNOWN.map { it.service }.toSet()
    private val STANDARD = setOf(0x1800, 0x1801, 0x180A, 0x180F).map(::uuid16).toSet()

    fun choose(services: List<GattServiceInfo>): BleUartProfile? {
        for (profile in KNOWN) {
            val service = services.firstOrNull { it.uuid == profile.service } ?: continue
            val rx = service.characteristics.firstOrNull { it.uuid == profile.rx && it.canReceive } ?: continue
            val tx = service.characteristics.firstOrNull { it.uuid == profile.tx && it.canSend }
                ?: if (profile.service == FFE0) {
                    service.characteristics.firstOrNull { it.uuid == FFE2 && it.canSend }
                } else {
                    null
                }
            if (tx != null) return BleUartProfile(service.uuid, rx.uuid, tx.uuid)
        }

        for (service in services) {
            if (service.uuid in STANDARD) continue
            val rx = service.characteristics.firstOrNull { it.canReceive } ?: continue
            val tx = service.characteristics.firstOrNull { it.canSend } ?: continue
            return BleUartProfile(service.uuid, rx.uuid, tx.uuid)
        }
        return null
    }
}
