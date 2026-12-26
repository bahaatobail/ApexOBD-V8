package com.example

import com.example.domain.FuelEconomyCalculator
import com.example.domain.model.AppSettings
import com.example.domain.model.FuelType
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TransportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelEconomyCalculatorTest {

    @Test
    fun defaultConnectionStateIsNotSimulator() {
        val def = ObdConnectionState()
        assertFalse(def.transportType == TransportType.SIMULATOR)
        assertEquals("Not connected", def.endpointLabel)
    }

    @Test
    fun computesMafFuelRateAndDfcoFuelCutOff() {
        val cruise = TelemetrySnapshot(
            rpm = 2200,
            speedKmh = 90,
            engineLoadPct = 35f,
            throttlePct = 18f,
            mafGs = 18.0f,
            updatedPids = setOf("010C", "010D", "0104", "0111", "0110")
        )
        val res = FuelEconomyCalculator.computeInstant(cruise, AppSettings(), isSimulator = false)
        assertTrue(res.usingMaf)
        assertFalse(res.isFuelCutOff)
        // 18 g/s / 14.7 / 745 * 3600 = 5.917 L/h -> 6.57 L/100km at 90 km/h
        assertEquals(5.92, res.rateLph, 0.08)
        assertEquals(6.57, res.lPer100Km, 0.1)

        // Coasting in gear (DFCO) must read 0.0 like car dashboard
        val coast = cruise.copy(throttlePct = 1.0f, engineLoadPct = 12f, mafGs = 4.0f)
        val dfco = FuelEconomyCalculator.computeInstant(coast, AppSettings(), isSimulator = false)
        assertTrue(dfco.isFuelCutOff)
        assertEquals(0.0, dfco.rateLph, 0.001)
        assertEquals(0.0, dfco.lPer100Km, 0.001)
    }

    @Test
    fun speedDensityUsesDisplacementAndMapAndCalibration() {
        val noMaf = TelemetrySnapshot(
            rpm = 2000,
            speedKmh = 70,
            mapKpa = 50,
            intakeAirTempC = 25,
            engineLoadPct = 40f,
            throttlePct = 15f,
            updatedPids = setOf("010C", "010D", "010B", "010F", "0111")
        )
        val s20 = AppSettings(engineDisplacementL = 2.0f, fuelType = FuelType.GASOLINE_E0)
        val s16 = AppSettings(engineDisplacementL = 1.6f, fuelType = FuelType.GASOLINE_E0)
        val r20 = FuelEconomyCalculator.computeInstant(noMaf, s20, isSimulator = false)
        val r16 = FuelEconomyCalculator.computeInstant(noMaf, s16, isSimulator = false)
        assertFalse(r20.usingMaf)
        assertTrue(r20.rateLph > r16.rateLph)
        assertEquals(r20.rateLph * 0.8, r16.rateLph, 0.05)

        val factor = FuelEconomyCalculator.computeCalibrationFromDashboard(
            currentFactor = 1.0f,
            currentAppAvgLPer100Km = 8.0,
            dashboardAvgValue = 7.2,
            imperial = false
        )
        assertNotNull(factor)
        assertEquals(0.90f, factor ?: 0f, 0.005f)
    }

    @Test
    fun dieselAndWidebandLambdaAdjustFuelFlow() {
        val snap = TelemetrySnapshot(
            rpm = 2500,
            speedKmh = 100,
            engineLoadPct = 55f,
            throttlePct = 35f,
            mafGs = 24.0f,
            o2B1S1Lambda = 0.88f, // Rich acceleration
            updatedPids = setOf("010C", "010D", "0104", "0111", "0110", "0124")
        )
        val gas = FuelEconomyCalculator.computeInstant(snap, AppSettings(fuelType = FuelType.GASOLINE_E0), false)
        val diesel = FuelEconomyCalculator.computeInstant(snap, AppSettings(fuelType = FuelType.DIESEL), false)
        assertTrue(gas.usingWidebandLambda)
        assertTrue(gas.rateLph > diesel.rateLph)
    }
}
