package com.example

import com.example.domain.model.DtcCategory
import com.example.domain.model.TelemetrySnapshot
import com.example.obd.ObdProtocolParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdProtocolParserTest {

    @Test
    fun parsesMode01RpmSpeedAndCoolantWithHeaders() {
        var snap = TelemetrySnapshot()
        snap = ObdProtocolParser.applyMode01Response(snap, "010C\r7E8 04 41 0C 1A F8\r>", "010C", "7E8")
        assertEquals(1726, snap.rpm)

        snap = ObdProtocolParser.applyMode01Response(snap, "7E8 03 41 0D 50\r>", "010D", "7E8")
        assertEquals(80, snap.speedKmh)

        snap = ObdProtocolParser.applyMode01Response(snap, "7E8 03 41 05 84\r>", "0105", "7E8")
        assertEquals(92, snap.coolantTempC)
    }

    @Test
    fun decodesMode03DtcsAndMode04Clear() {
        val dtcs = ObdProtocolParser.parseDtcs("7E8 06 43 02 04 20 01 71\r>", DtcCategory.STORED)
        assertEquals(2, dtcs.size)
        assertEquals("P0420", dtcs[0].code)
        assertEquals("P0171", dtcs[1].code)
        assertTrue(ObdProtocolParser.isClearCodesSuccess("7E8 01 44\r>"))
    }

    @Test
    fun decodesMode06PassAndFailRecords() {
        // Multi-frame ISO-TP: 0x46 + 2 * 9 bytes = 19 bytes (0x13)
        // Record 1: MID=01 TID=05 UASID=10 (ms) val=42 min=0 max=120 -> PASS
        // Record 2: MID=21 TID=80 UASID=14 (ratio*0.01) val=0x0024 (0.36) min=0x0041 (0.65) max=0x00FA (2.50) -> FAIL
        val raw = """
            7E8 10 13 46 01 05 10 00 2A
            7E8 21 00 00 00 78 21 80 14
            7E8 22 00 24 00 41 00 FA 00
            >
        """.trimIndent()
        val results = ObdProtocolParser.parseMode06(raw, "06")
        assertEquals(2, results.size)
        assertTrue(results[0].passed)
        assertEquals(42.0, results[0].value, 0.01)
        assertEquals("ms", results[0].unit)
        assertFalse(results[1].passed)
        assertEquals(0x21, results[1].mid)
        assertEquals(0.36, results[1].value, 0.01)
    }

    @Test
    fun decodesMultiFrameVin() {
        // Payload: 49 02 01 + "KMHJT81BDCU123456" (20 bytes = 0x14)
        val raw = """
            7E8 10 14 49 02 01 4B 4D 48
            7E8 21 4A 54 38 31 42 44 43
            7E8 22 55 31 32 33 34 35 36
            >
        """.trimIndent()
        val vin = ObdProtocolParser.parseMode09Ascii(raw, "0902", 0x02)
        assertEquals("KMHJT81BDCU123456", vin)
    }

    @Test
    fun detectsElmErrorsAndVoltage() {
        assertEquals("UNABLE TO CONNECT", ObdProtocolParser.detectError("SEARCHING...\nUNABLE TO CONNECT"))
        assertEquals(14.1f, ObdProtocolParser.parseAtVoltage("ATRV\r14.1V\r>") ?: 0f, 0.01f)
    }

    @Test
    fun parsesNarrowbandAndWidebandO2Sensors() {
        var snap = TelemetrySnapshot()
        // Narrowband B1S1: 0x5A = 90 -> 0.45 V, STFT byte 0xFF (ignored)
        snap = ObdProtocolParser.applyMode01Response(snap, "7E8 04 41 14 5A FF\r>", "0114", "7E8")
        assertEquals(0.45f, snap.o2B1S1Voltage, 0.005f)
        assertTrue("0114" in snap.updatedPids)

        // Narrowband B1S2: 0x8C = 140 -> 0.70 V
        snap = ObdProtocolParser.applyMode01Response(snap, "7E8 04 41 15 8C FF\r>", "0115", "7E8")
        assertEquals(0.70f, snap.o2B1S2Voltage, 0.005f)
        assertTrue("0115" in snap.updatedPids)

        // Wideband B1S1 (0124): lambda = 0x8000 -> 1.000, voltage = 0x4000 -> 2.00 V
        snap = ObdProtocolParser.applyMode01Response(snap, "7E8 06 41 24 80 00 40 00\r>", "0124", "7E8")
        assertEquals(1.0f, snap.o2B1S1Lambda ?: 0f, 0.005f)
        assertEquals(2.0f, snap.o2B1S1WideVoltage ?: 0f, 0.01f)
        assertTrue("0124" in snap.updatedPids)

        // Wideband B1S2 (0135): lambda = 0x8000 -> 1.000, current = 0x8100 -> +1.00 mA
        snap = ObdProtocolParser.applyMode01Response(snap, "7E8 06 41 35 80 00 81 00\r>", "0135", "7E8")
        assertEquals(1.0f, snap.o2B1S2Lambda ?: 0f, 0.005f)
        assertEquals(1.0f, snap.o2B1S2CurrentMa ?: 0f, 0.01f)
        assertTrue("0135" in snap.updatedPids)

        // Invalid all-FF wideband frame must be ignored
        val unchanged = ObdProtocolParser.applyMode01Response(snap, "7E8 06 41 24 FF FF FF FF\r>", "0124", "7E8")
        assertEquals(snap.o2B1S1Lambda, unchanged.o2B1S1Lambda)

        // Mock 0100 bitmask must advertise both 0114 and 0115
        val supported = ObdProtocolParser.parseSupportedPids("7E8 06 41 00 BE 3F B8 13\r>", "0100", 0x00)
        assertTrue("0114" in supported)
        assertTrue("0115" in supported)
    }

    @Test
    fun parsesRealHeadUnitElm21ProbeReplies() {
        // Exact 0100 reply from the user's Allwinner T3 head-unit probe
        val supported = ObdProtocolParser.parseSupportedPids(
            "SEARCHING...\r4100BE3EB013\r\r>",
            "0100",
            0x00
        )
        assertTrue("0105" in supported)
        assertTrue("010B" in supported)
        assertTrue("010C" in supported)
        assertTrue("010D" in supported)
        assertTrue("010F" in supported)
        assertTrue("0111" in supported)
        assertTrue("0114" in supported)
        assertTrue("0120" in supported)
        assertFalse("0110" in supported)
        assertFalse("0115" in supported)

        // Exact headerless RPM (0x1550 / 4 = 1364) and Coolant (0x40 - 40 = 24 °C)
        var snap = TelemetrySnapshot()
        snap = ObdProtocolParser.applyMode01Response(snap, "410C1550\r\r>", "010C")
        snap = ObdProtocolParser.applyMode01Response(snap, "410540\r\r>", "0105")
        assertEquals(1364, snap.rpm)
        assertEquals(24, snap.coolantTempC)

        // Exact ATRV voltage reply
        assertEquals(14.0f, ObdProtocolParser.parseAtVoltage("14.0V\r>") ?: 0f, 0.01f)

        // Exact headerless all-FF 0902 VIN reply must return null cleanly
        val blankVin = ObdProtocolParser.parseMode09Ascii(
            "014\r0:490201FFFFFF\r1:FFFFFFFFFFFFFF\r2:FFFFFFFFFFFFFF\r\r>",
            "0902",
            0x02
        )
        assertEquals(null, blankVin)

        // Valid headerless multi-frame VIN using the same ELM327 v2.1 format must decode cleanly
        val validVin = ObdProtocolParser.parseMode09Ascii(
            "014\r0:4902014B4D48\r1:4A543831424443\r2:55313233343536\r\r>",
            "0902",
            0x02
        )
        assertEquals("KMHJT81BDCU123456", validVin)
    }
}
