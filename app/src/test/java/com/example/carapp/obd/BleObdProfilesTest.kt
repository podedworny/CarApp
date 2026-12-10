package com.example.carapp.obd

import com.example.carapp.data.obd.BleObdProfiles
import com.example.carapp.data.obd.GattCharacteristicInfo
import com.example.carapp.data.obd.GattServiceInfo
import com.example.carapp.domain.obd.ObdDevice
import com.example.carapp.domain.obd.ObdDevices
import org.junit.Assert.*
import org.junit.Test

class BleObdProfilesTest {
    @Test fun `chooses known FFF0 profile when available`() {
        val fff0 = BleObdProfiles.uuid16(0xFFF0)
        val fff1 = BleObdProfiles.uuid16(0xFFF1)
        val fff2 = BleObdProfiles.uuid16(0xFFF2)
        val profile = BleObdProfiles.choose(
            listOf(
                GattServiceInfo(
                    fff0,
                    listOf(
                        GattCharacteristicInfo(fff1, notify = true, indicate = false, write = false, writeNoResponse = false),
                        GattCharacteristicInfo(fff2, notify = false, indicate = false, write = true, writeNoResponse = false)
                    )
                )
            )
        )
        assertNotNull(profile)
        assertEquals(fff0, profile!!.service)
        assertEquals(fff1, profile.rx)
        assertEquals(fff2, profile.tx)
    }

    @Test fun `chooses FFE0 with single shared notify and write FFE1 characteristic`() {
        val ffe0 = BleObdProfiles.uuid16(0xFFE0)
        val ffe1 = BleObdProfiles.uuid16(0xFFE1)
        val profile = BleObdProfiles.choose(
            listOf(
                GattServiceInfo(
                    ffe0,
                    listOf(GattCharacteristicInfo(ffe1, notify = true, indicate = false, write = false, writeNoResponse = true))
                )
            )
        )
        assertNotNull(profile)
        assertEquals(ffe0, profile!!.service)
        assertEquals(ffe1, profile.rx)
        assertEquals(ffe1, profile.tx)
    }

    @Test fun `fallback skips standard 180A service and picks custom UART service`() {
        val deviceInfo = BleObdProfiles.uuid16(0x180A)
        val customService = BleObdProfiles.uuid16(0xABCD)
        val customRx = BleObdProfiles.uuid16(0xABC1)
        val customTx = BleObdProfiles.uuid16(0xABC2)
        val profile = BleObdProfiles.choose(
            listOf(
                GattServiceInfo(
                    deviceInfo,
                    listOf(
                        GattCharacteristicInfo(BleObdProfiles.uuid16(0x2A29), notify = true, indicate = false, write = true, writeNoResponse = false)
                    )
                ),
                GattServiceInfo(
                    customService,
                    listOf(
                        GattCharacteristicInfo(customRx, notify = false, indicate = true, write = false, writeNoResponse = false),
                        GattCharacteristicInfo(customTx, notify = false, indicate = false, write = false, writeNoResponse = true)
                    )
                )
            )
        )
        assertNotNull(profile)
        assertEquals(customService, profile!!.service)
        assertEquals(customRx, profile.rx)
        assertEquals(customTx, profile.tx)
    }

    @Test fun `returns null when no matching UART service exists`() {
        val profile = BleObdProfiles.choose(
            listOf(
                GattServiceInfo(
                    BleObdProfiles.uuid16(0x180A),
                    listOf(GattCharacteristicInfo(BleObdProfiles.uuid16(0x2A29), notify = true, indicate = false, write = true, writeNoResponse = false))
                ),
                GattServiceInfo(
                    BleObdProfiles.uuid16(0x1234),
                    listOf(GattCharacteristicInfo(BleObdProfiles.uuid16(0x1235), notify = true, indicate = false, write = false, writeNoResponse = false))
                )
            )
        )
        assertNull(profile)
    }

    @Test fun `recognizes likely OBD adapter names`() {
        assertTrue(ObdDevices.isLikelyObd("IOS-Vlink"))
        assertTrue(ObdDevices.isLikelyObd("OBDII"))
        assertFalse(ObdDevices.isLikelyObd("Mi Band 7"))
    }

    @Test fun `sorts likely OBD devices ahead of stronger non-OBD signals`() {
        val nonObdStrong = ObdDevice("11:11:11:11:11:11", "Mi Band 7", -35)
        val obdWeak = ObdDevice("22:22:22:22:22:22", "Vgate iCar Pro", -78)
        val obdStronger = ObdDevice("33:33:33:33:33:33", "IOS-Vlink", -62)
        val sorted = ObdDevices.sorted(listOf(nonObdStrong, obdWeak, obdStronger))
        assertEquals(listOf(obdStronger, obdWeak, nonObdStrong), sorted)
    }
}
