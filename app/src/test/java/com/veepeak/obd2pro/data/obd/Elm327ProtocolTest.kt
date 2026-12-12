package com.veepeak.obd2pro.data.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class Elm327ProtocolTest {

    @Test
    fun parseRpm_decodesStandardMode01Response() {
        // 41 0C 1A F8 -> ((0x1A * 256) + 0xF8) / 4 = 1726 RPM
        val rpm = Elm327Protocol.parseRpm("41 0C 1A F8\r>")
        assertEquals(1726, rpm)
    }

    @Test
    fun parseSpeedKmh_decodesStandardMode01Response() {
        // 41 0D 3C -> 60 km/h
        val speed = Elm327Protocol.parseSpeedKmh("410D3C>")
        assertEquals(60, speed)
    }

    @Test
    fun parseCoolantTempC_decodesOffsetBy40() {
        // 41 05 82 -> 130 - 40 = 90 °C
        val temp = Elm327Protocol.parseCoolantTempC("41 05 82>")
        assertEquals(90, temp)
    }

    @Test
    fun parseThrottlePercent_decodesPercentage() {
        val throttle = Elm327Protocol.parseThrottlePercent("41 11 80>")
        assertNotNull(throttle)
        assertEquals(50.196f, throttle!!, 0.05f)
    }

    @Test
    fun parseBatteryVoltage_extractsFloatVoltage() {
        val volts = Elm327Protocol.parseBatteryVoltage("14.3V\r>")
        assertNotNull(volts)
        assertEquals(14.3f, volts!!, 0.001f)
    }

    @Test
    fun parseDtcs_decodesPowertrainCodesAndSkipsPadding() {
        val dtcs = Elm327Protocol.parseDtcs("43 01 71 04 20 00 00>")
        assertEquals(listOf("P0171", "P0420"), dtcs.map { it.code })
    }

    @Test
    fun parseFreezeFrame_decodesMode02TriggerDtcAndPids() {
        assertEquals("P0171", Elm327Protocol.parseFreezeFrameDtc("42 02 00 01 71>"))
        assertEquals(1726, Elm327Protocol.parseFreezeFrameRpm("42 0C 00 1A F8>"))
        assertEquals(68, Elm327Protocol.parseFreezeFrameSpeedKmh("42 0D 00 44>"))
        assertEquals(92, Elm327Protocol.parseFreezeFrameCoolantTempC("42 05 00 84>"))
    }
}
