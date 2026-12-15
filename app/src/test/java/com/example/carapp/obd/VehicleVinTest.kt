package com.example.carapp.obd

import com.example.carapp.domain.obd.*
import org.junit.Assert.*
import org.junit.Test

class VehicleVinTest {
    private val vin = "1D4GP00R55B123456"
    private val can = "014\r0: 49 02 01 31 44 34\r1: 47 50 30 30 52 35 35\r2: 42 31 32 33 34 35 36"

    @Test fun parsesCanAndLegacyFragments() {
        assertEquals(vin, VehicleVin.parse(can))
        assertEquals(vin, VehicleVin.parse("49 02 01 00 00 00 31\r49 02 02 44 34 47 50\r" +
            "49 02 03 30 30 52 35\r49 02 04 35 42 31 32\r49 02 05 33 34 35 36"))
    }

    @Test fun rejectsMissingMalformedAndConflictingVin() {
        for (reply in listOf("NO DATA", "7F 09 11", can.dropLast(3), can.replace("2:", "3:"),
            can.replace("44", "49"), can + "\r" + can.dropLast(2) + "37")) {
            assertNull(VehicleVin.parse(reply))
        }
        assertFalse(VehicleVin.valid("00000000000000000"))
    }

    @Test fun decodesConsumptionAndRunTime() {
        assertEquals(2.5, ObdPid.FUEL_RATE.decode(listOf(0, 50))!!, 0.001)
        assertEquals(3712.0, ObdPid.RUN_TIME.decode(listOf(14, 128))!!, 0.001)
    }
}
