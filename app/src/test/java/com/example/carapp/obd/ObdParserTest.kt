package com.example.carapp.obd

import com.example.carapp.domain.obd.*
import org.junit.Assert.*
import org.junit.Test

class ObdParserTest {
    @Test fun `decodes standard supported sensor values with correct units`() {
        assertEquals(2000.0, ObdParser.reading("010C\r41 0C 1F 40\r>", ObdPid.RPM, 5)!!.value, 0.001)
        assertEquals(85.0, ObdParser.reading("41057D", ObdPid.COOLANT, 5)!!.value, 0.001)
        assertEquals(14.4, ObdParser.reading("41 42 38 40", ObdPid.VOLTAGE, 5)!!.value, 0.001)
        assertEquals(7.5, ObdParser.reading("41 10 02 EE", ObdPid.AIR_FLOW, 5)!!.value, 0.001)
        assertNull(ObdParser.reading("41 0C 1F", ObdPid.RPM, 5))
        assertNull(ObdParser.reading("NO DATA", ObdPid.SPEED, 5))
    }
    @Test fun `supported masks combine replies from more than one ECU`() {
        val pids = ObdParser.supported("SEARCHING...\r41 00 00 18 00 00\r41 00 08 00 00 01>", 0)
        assertTrue(pids.containsAll(listOf(5, 12, 13, 32)))
        assertFalse(1 in pids)
        assertEquals(setOf(66), ObdParser.supported("41 40 40 00 00 00", 64))
    }
    @Test fun `CAN and older protocols use different DTC layouts`() {
        assertEquals(listOf("P0133", "P0300"), ObdParser.troubleCodes("43 02 01 33 03 00", DtcKind.CONFIRMED, true).codes)
        assertEquals(listOf("P0133"), ObdParser.troubleCodes("43 01 33 00 00 00 00", DtcKind.CONFIRMED, false).codes)
        assertEquals(emptyList<String>(), ObdParser.troubleCodes("43 00", DtcKind.CONFIRMED, true).codes)
    }
    @Test fun `numbered multiline CAN replies preserve all codes and deduplicate ECUs`() {
        val reply = "00A\r0: 43 04 01 33 03 00\r1: 04 20 C1 23\r43 01 01 33\r>"
        assertEquals(listOf("P0133", "P0300", "P0420", "U0123"), ObdParser.troubleCodes(reply, DtcKind.CONFIRMED, true).codes)
    }
    @Test fun `missing unsupported and clean replies stay distinct`() {
        assertEquals(DtcReadStatus.NO_DATA, ObdParser.troubleCodes("NO DATA", DtcKind.PENDING, true).status)
        assertEquals(DtcReadStatus.UNSUPPORTED, ObdParser.troubleCodes("7F 07 11", DtcKind.PENDING, true).status)
        assertEquals(DtcReadStatus.SUCCESS, ObdParser.troubleCodes("47 00", DtcKind.PENDING, true).status)
        assertEquals(listOf("P0133"), ObdParser.troubleCodes("7F 03 11\r43 01 01 33", DtcKind.CONFIRMED, true).codes)
        assertEquals(listOf("P07F1"), ObdParser.troubleCodes("430107F1", DtcKind.CONFIRMED, true).codes)
    }
    @Test fun `truncated or unrelated messages are never reported as a clean scan`() {
        assertTrue(runCatching { ObdParser.troubleCodes("43 02 01 33", DtcKind.CONFIRMED, true) }.isFailure)
        assertTrue(runCatching { ObdParser.troubleCodes("CAN ERROR", DtcKind.CONFIRMED, true) }.isFailure)
        assertTrue(runCatching { ObdParser.troubleCodes("0: 43 04 01 33 03 00\r2: 04 20 C1 23", DtcKind.CONFIRMED, true) }.isFailure)
        assertTrue(runCatching { ObdParser.supported("ELM327 v1.5\rOK", 0) }.isFailure)
    }
}
