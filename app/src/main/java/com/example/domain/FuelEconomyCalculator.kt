package com.example.domain

import com.example.domain.model.AppSettings
import com.example.domain.model.TelemetrySnapshot

data class InstantFuelResult(
    val rateLph: Double,
    val lPer100Km: Double,
    val isIdle: Boolean,
    val isFuelCutOff: Boolean,
    val usingMaf: Boolean,
    val usingWidebandLambda: Boolean,
    val methodLabel: String
)

/**
 * Pure physics fuel consumption calculator tuned to match factory vehicle dashboard readouts:
 * - Prefers live MAF (PID 0110) with optional wideband Lambda correction (0124 / 0134)
 * - Falls back to ideal-gas Speed-Density (RPM + MAP + IAT + displacement + VE) when MAF is absent
 * - Detects deceleration fuel cut-off (DFCO) so coasting in gear reads 0.0 like the cluster
 * - Applies vehicle FuelType stoichiometry/density and user dashboard calibration multiplier
 */
object FuelEconomyCalculator {

    private const val MOLAR_MASS_AIR_G_PER_MOL = 28.9647
    private const val GAS_CONSTANT_R = 8.31446
    private const val DEFAULT_VOLUMETRIC_EFFICIENCY = 0.85

    fun computeInstant(
        snap: TelemetrySnapshot,
        settings: AppSettings,
        isSimulator: Boolean
    ): InstantFuelResult {
        val isIdle = snap.speedKmh < 3
        val usingMaf = snap.mafGs > 0.2f && (isSimulator || "0110" in snap.updatedPids)
        val lambda = snap.o2B1S1Lambda?.takeIf { it in 0.65f..1.60f }?.toDouble()
        val usingWideband = lambda != null && !isIdle && snap.engineLoadPct > 15f

        // Detect deceleration fuel cut-off (DFCO): car moving, RPM elevated, throttle closed, low load
        val isDfco = snap.speedKmh >= 20 &&
            snap.rpm >= 1200 &&
            snap.throttlePct <= 2.5f &&
            snap.engineLoadPct <= 18f &&
            (isSimulator || "0111" in snap.updatedPids || "0104" in snap.updatedPids)

        if (isDfco) {
            return InstantFuelResult(
                rateLph = 0.0,
                lPer100Km = 0.0,
                isIdle = false,
                isFuelCutOff = true,
                usingMaf = usingMaf,
                usingWidebandLambda = usingWideband,
                methodLabel = "FUEL CUT"
            )
        }

        // Engine off (key on, engine not running)
        if (snap.rpm < 150) {
            return InstantFuelResult(
                rateLph = 0.0,
                lPer100Km = 0.0,
                isIdle = true,
                isFuelCutOff = false,
                usingMaf = usingMaf,
                usingWidebandLambda = false,
                methodLabel = "ENGINE OFF"
            )
        }

        val effMafGs = if (usingMaf) {
            snap.mafGs.toDouble()
        } else {
            // Ideal-gas Speed-Density estimate: MAF = (RPM/2 / 60) * VE * V_d * (MAP * M_air / (R * T_K))
            val mapKpa = if ("010B" in snap.updatedPids || isSimulator) {
                snap.mapKpa.coerceIn(15, 280).toDouble()
            } else {
                // Rough fallback when neither MAF nor MAP is live
                (26.0 + snap.engineLoadPct.coerceIn(0f, 100f) * 0.74)
            }
            val iatC = if ("010F" in snap.updatedPids || isSimulator) {
                snap.intakeAirTempC.coerceIn(-40, 120).toDouble()
            } else {
                25.0
            }
            val tempK = iatC + 273.15
            val dispL = settings.engineDisplacementL.coerceIn(0.6f, 8.0f).toDouble()
            val airDensityGPerL = (mapKpa * MOLAR_MASS_AIR_G_PER_MOL) / (GAS_CONSTANT_R * tempK)
            ((snap.rpm.toDouble() / 120.0) * DEFAULT_VOLUMETRIC_EFFICIENCY * dispL * airDensityGPerL)
                .coerceAtLeast(0.8)
        }

        val stoichAfr = settings.fuelType.stoichAfr
        val densityGPerL = settings.fuelType.densityGPerL
        val effAfr = if (usingWideband && lambda != null) stoichAfr * lambda else stoichAfr
        val calFactor = settings.fuelCalibrationFactor.coerceIn(0.60f, 1.50f).toDouble()

        val rawLph = ((effMafGs / effAfr) / densityGPerL) * 3600.0 * calFactor
        val clampedLph = rawLph.coerceIn(0.0, 65.0)
        val l100 = if (!isIdle && snap.speedKmh > 0) {
            ((clampedLph / snap.speedKmh) * 100.0).coerceIn(0.0, 49.9)
        } else {
            0.0
        }

        val methodLabel = when {
            usingMaf && usingWideband -> "MAF + λ LIVE"
            usingMaf -> "MAF LIVE"
            "010B" in snap.updatedPids -> "MAP EST"
            else -> "LOAD EST"
        }

        return InstantFuelResult(
            rateLph = clampedLph,
            lPer100Km = l100,
            isIdle = isIdle,
            isFuelCutOff = false,
            usingMaf = usingMaf,
            usingWidebandLambda = usingWideband,
            methodLabel = methodLabel
        )
    }

    /**
     * Computes a new calibration factor so the app's trip average matches the car's dashboard reading.
     */
    fun computeCalibrationFromDashboard(
        currentFactor: Float,
        currentAppAvgLPer100Km: Double,
        dashboardAvgValue: Double,
        imperial: Boolean
    ): Float? {
        if (currentAppAvgLPer100Km < 1.0 || dashboardAvgValue <= 0.1) return null
        val targetL100 = if (imperial) 235.215 / dashboardAvgValue else dashboardAvgValue
        if (targetL100 !in 1.5..45.0) return null
        val newFactor = currentFactor.toDouble() * (targetL100 / currentAppAvgLPer100Km)
        return newFactor.coerceIn(0.60, 1.50).toFloat()
    }
}
