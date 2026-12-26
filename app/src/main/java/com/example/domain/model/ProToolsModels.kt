package com.example.domain.model

import kotlin.math.max

/**
 * Models and safe pure-Kotlin expression evaluator for Pro diagnostic tools:
 * Custom PID Builder, Fuel Fill-Up Cost Log, Maintenance Reminders, and Battery/Alternator Test.
 */
data class CustomPid(
    val id: String,
    val name: String,
    val command: String,      // e.g. "015C", "012F", "0142"
    val formula: String,      // e.g. "A-40", "((A*256)+B)/1000", "A*100/255"
    val unit: String,         // e.g. "°C", "%", "V"
    val lastRawHex: String = "",
    val lastValue: String = "—",
    val isTesting: Boolean = false
)

val CUSTOM_PID_PRESETS = listOf(
    CustomPid("preset_oil_temp", "Engine Oil Temp", "015C", "A-40", "°C"),
    CustomPid("preset_fuel_lvl", "Fuel Tank Level", "012F", "A*100/255", "%"),
    CustomPid("preset_ecu_v", "ECM Module Voltage", "0142", "((A*256)+B)/1000", "V"),
    CustomPid("preset_cat_b1s1", "Catalyst Temp B1S1", "013C", "((A*256)+B)/10-40", "°C"),
    CustomPid("preset_baro", "Barometric Pressure", "0133", "A", "kPa"),
    CustomPid("preset_amb_temp", "Ambient Air Temp", "0146", "A-40", "°C"),
    CustomPid("preset_rail_p", "Fuel Rail Pressure", "0123", "((A*256)+B)*10", "kPa"),
    CustomPid("preset_egr", "Commanded EGR", "012C", "A*100/255", "%")
)

/**
 * Safe recursive-descent arithmetic evaluator supporting A, B, C, D byte variables,
 * decimal numbers, +, -, *, /, unary minus, and parentheses. No reflection or scripting engine.
 */
object CustomPidFormulaEvaluator {
    fun evaluate(formula: String, bytes: List<Int>): Double? {
        if (bytes.isEmpty()) return null
        val cleaned = formula
            .uppercase()
            .replace(" ", "")
            .replace("A", (bytes.getOrElse(0) { 0 }).toString())
            .replace("B", (bytes.getOrElse(1) { 0 }).toString())
            .replace("C", (bytes.getOrElse(2) { 0 }).toString())
            .replace("D", (bytes.getOrElse(3) { 0 }).toString())
        if (cleaned.isEmpty() || !cleaned.all { it in '0'..'9' || it in ".+-*/()" }) return null
        return runCatching { Parser(cleaned).parse() }.getOrNull()?.takeIf { it.isFinite() }
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val result = parseExpr()
            if (pos != s.length) error("Unexpected token")
            return result
        }

        private fun parseExpr(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) error("Divide by zero")
                        x /= d
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = parseExpr()
                if (pos >= s.length || s[pos] != ')') error("Unclosed paren")
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos] in '0'..'9' || s[pos] == '.')) pos++
            if (start == pos) error("Expected number")
            return s.substring(start, pos).toDouble()
        }
    }
}

data class FuelFillUpRecord(
    val id: String,
    val timestampMs: Long,
    val odometerKm: Double,
    val liters: Double,
    val totalCost: Double,
    val notes: String = ""
)

enum class MaintenanceStatus(val label: String) {
    OK("OK"),
    DUE_SOON("DUE SOON"),
    OVERDUE("OVERDUE")
}

data class MaintenanceItem(
    val id: String,
    val title: String,
    val category: String,
    val intervalKm: Int,
    val intervalMonths: Int,
    val lastDoneKm: Int,
    val lastDoneTimeMs: Long
) {
    fun evaluateStatus(currentOdometerKm: Double, nowMs: Long = System.currentTimeMillis()): MaintenanceStatus {
        val remainingKm = if (currentOdometerKm > 0) (lastDoneKm + intervalKm) - currentOdometerKm.toInt() else intervalKm
        val monthsElapsed = ((nowMs - lastDoneTimeMs).coerceAtLeast(0L) / (1000.0 * 60 * 60 * 24 * 30.44))
        val remainingMonths = intervalMonths - monthsElapsed
        return when {
            (currentOdometerKm > 0 && remainingKm <= 0) || remainingMonths <= 0.0 -> MaintenanceStatus.OVERDUE
            (currentOdometerKm > 0 && remainingKm <= max(500, (intervalKm * 0.12).toInt())) || remainingMonths <= 1.0 -> MaintenanceStatus.DUE_SOON
            else -> MaintenanceStatus.OK
        }
    }

    fun remainingKm(currentOdometerKm: Double): Int = (lastDoneKm + intervalKm) - currentOdometerKm.toInt()
}

fun defaultMaintenanceItems(nowMs: Long = System.currentTimeMillis()): List<MaintenanceItem> = listOf(
    MaintenanceItem("maint_oil", "Engine Oil & Filter", "Engine", 10_000, 12, 0, nowMs),
    MaintenanceItem("maint_air", "Engine Air Filter", "Intake", 20_000, 24, 0, nowMs),
    MaintenanceItem("maint_cabin", "Cabin / A/C Filter", "Comfort", 15_000, 12, 0, nowMs),
    MaintenanceItem("maint_plugs", "Spark Plugs", "Ignition", 40_000, 48, 0, nowMs),
    MaintenanceItem("maint_brake", "Brake Fluid Flush", "Safety", 40_000, 24, 0, nowMs),
    MaintenanceItem("maint_tires", "Tire Rotation & Pressure", "Tires", 10_000, 6, 0, nowMs)
)

enum class BatteryTestPhase(val label: String, val instruction: String) {
    IDLE("Ready", "Tap Start Test with ignition ON and engine OFF."),
    RESTING("Step 1 of 3 · Resting Battery", "Keep engine OFF for 4 seconds while measuring resting charge."),
    CRANKING("Step 2 of 3 · Start the Engine", "Start your engine now! Monitoring lowest voltage dip during cranking."),
    CHARGING("Step 3 of 3 · Alternator Output", "Let engine idle for 5 seconds while measuring charging voltage."),
    COMPLETE("Test Complete", "Review your battery & alternator health results below.")
}

data class BatteryTestState(
    val phase: BatteryTestPhase = BatteryTestPhase.IDLE,
    val progress: Float = 0f,
    val samples: List<Float> = emptyList(),
    val restingVoltage: Float? = null,
    val minCrankVoltage: Float? = null,
    val avgChargeVoltage: Float? = null,
    val maxChargeVoltage: Float? = null,
    val batteryHealthLabel: String = "—",
    val alternatorHealthLabel: String = "—",
    val recommendation: String = "",
    val completedAtMs: Long = 0L
)
