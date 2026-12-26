package com.example

import com.example.data.AppLogger
import com.example.domain.model.AppSettings
import com.example.domain.model.displaySpeed
import com.example.domain.model.displaySpeedMph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.roundToInt

class ApexFunctionsUnitTest {

    @Test
    fun displaySpeed_defaultOff_returnsRealSpeed() {
        val settings = AppSettings()
        assertEquals(0, settings.displaySpeed(0))
        assertEquals(60, settings.displaySpeed(60))
        assertEquals(100, settings.displaySpeed(100))
    }

    @Test
    fun displaySpeed_matchOn_addsFiveOnlyWhenMoving() {
        val settings = AppSettings(matchCarSpeedometer = true)
        assertEquals(0, settings.displaySpeed(0))
        assertEquals(6, settings.displaySpeed(1))
        assertEquals(65, settings.displaySpeed(60))
        assertEquals(105, settings.displaySpeed(100))
    }

    @Test
    fun displaySpeedMph_addsBeforeConverting() {
        val off = AppSettings(matchCarSpeedometer = false)
        val on = AppSettings(matchCarSpeedometer = true)

        assertEquals(0, on.displaySpeedMph(0))
        assertEquals((100 * 0.621371).roundToInt(), off.displaySpeedMph(100))
        assertEquals((105 * 0.621371).roundToInt(), on.displaySpeedMph(100))
    }

    @Test
    fun appLogger_parseTimestampMs_handlesValidAndInvalidLines() {
        val valid = "[2026-12-26 12:30:45.123] [INFO] [APP] Started"
        val ts = AppLogger.parseTimestampMs(valid)
        assertNotNull(ts)

        assertNull(AppLogger.parseTimestampMs("not a timestamp line"))
        assertNull(AppLogger.parseTimestampMs("[short] msg"))
    }
}
