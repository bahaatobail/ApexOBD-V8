package com.example.data

import android.content.Context
import com.example.domain.model.AppSettings
import com.example.domain.model.BatteryTestState
import com.example.domain.model.DtcRecord
import com.example.domain.model.FreezeFrame
import com.example.domain.model.Mode06Result
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.VehicleInfo
import com.example.domain.model.VehicleProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class DiagEventType(val label: String) {
    SCAN("Full Diagnostic Scan"),
    DTC_DETECTED("Trouble Code Detected"),
    DTC_CLEARED("Trouble Codes Cleared"),
    ANOMALY("Live Sensor Anomaly"),
    BATTERY_TEST("Battery & Alternator Test"),
    SNAPSHOT("Periodic Health Snapshot"),
    CONNECTION("Connection Event")
}

data class DiagHistoryEntry(
    val timestampMs: Long,
    val type: DiagEventType,
    val vehicleId: String,
    val vehicleName: String,
    val ecu: String,
    val summary: String,
    val dtcCodes: List<String> = emptyList(),
    val rpm: Int? = null,
    val speedKmh: Int? = null,
    val coolantC: Int? = null,
    val voltage: Double? = null,
    val stftPct: Double? = null,
    val ltftPct: Double? = null,
    val engineLoadPct: Double? = null,
    val mode06FailCount: Int = 0,
    val details: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", timestampMs)
        put("type", type.name)
        put("vehicleId", vehicleId)
        put("vehicleName", vehicleName)
        put("ecu", ecu)
        put("summary", summary)
        if (dtcCodes.isNotEmpty()) put("dtcs", JSONArray(dtcCodes))
        rpm?.let { put("rpm", it) }
        speedKmh?.let { put("spd", it) }
        coolantC?.let { put("ect", it) }
        voltage?.let { put("v", it) }
        stftPct?.let { put("stft", it) }
        ltftPct?.let { put("ltft", it) }
        engineLoadPct?.let { put("load", it) }
        if (mode06FailCount > 0) put("m06Fail", mode06FailCount)
        if (details.isNotBlank()) put("details", details)
    }

    companion object {
        fun fromJson(obj: JSONObject): DiagHistoryEntry? = runCatching {
            val type = runCatching { DiagEventType.valueOf(obj.optString("type")) }
                .getOrDefault(DiagEventType.SNAPSHOT)
            val dtcsArr = obj.optJSONArray("dtcs")
            val dtcList = buildList {
                if (dtcsArr != null) {
                    for (i in 0 until dtcsArr.length()) add(dtcsArr.optString(i))
                }
            }
            DiagHistoryEntry(
                timestampMs = obj.optLong("ts"),
                type = type,
                vehicleId = obj.optString("vehicleId"),
                vehicleName = obj.optString("vehicleName"),
                ecu = obj.optString("ecu", "ECM"),
                summary = obj.optString("summary"),
                dtcCodes = dtcList,
                rpm = if (obj.has("rpm")) obj.optInt("rpm") else null,
                speedKmh = if (obj.has("spd")) obj.optInt("spd") else null,
                coolantC = if (obj.has("ect")) obj.optInt("ect") else null,
                voltage = if (obj.has("v")) obj.optDouble("v") else null,
                stftPct = if (obj.has("stft")) obj.optDouble("stft") else null,
                ltftPct = if (obj.has("ltft")) obj.optDouble("ltft") else null,
                engineLoadPct = if (obj.has("load")) obj.optDouble("load") else null,
                mode06FailCount = obj.optInt("m06Fail", 0),
                details = obj.optString("details")
            )
        }.getOrNull()
    }
}

data class DiagHistorySummary(
    val totalRecords: Int = 0,
    val totalScans: Int = 0,
    val totalAnomalies: Int = 0,
    val uniqueDtcCount: Int = 0,
    val oldestTimestampMs: Long = 0L,
    val latestTimestampMs: Long = 0L
)

/**
 * Continuous, always-on diagnostic history recorder stored in a rolling local JSONL file.
 * Keeps a durable record of scans, DTC appearances/clears, Mode $06 failures, sensor anomalies,
 * battery tests, connection drops, and periodic health snapshots — ready to export as an
 * AI-friendly Markdown or structured JSON dossier for deep troubleshooting.
 */
object DiagHistoryStore {

    private const val FILE_NAME = "apexobd_diag_history.jsonl"
    private const val MAX_ENTRIES = 4500

    private val lock = Any()
    private var historyFile: File? = null
    private var initialized = false
    private val entries = mutableListOf<DiagHistoryEntry>()

    private val _summary = MutableStateFlow(DiagHistorySummary())
    val summary: StateFlow<DiagHistorySummary> = _summary.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (initialized) return
            initialized = true
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            historyFile = file
            entries.clear()
            if (file.exists()) {
                runCatching {
                    file.forEachLine { line ->
                        if (line.isNotBlank()) {
                            runCatching { JSONObject(line) }
                                .getOrNull()
                                ?.let(DiagHistoryEntry::fromJson)
                                ?.let { entries.add(it) }
                        }
                    }
                }
            }
            trimAndEmitLocked(writeBack = false)
        }
    }

    fun record(entry: DiagHistoryEntry) {
        synchronized(lock) {
            entries.add(entry)
            val file = historyFile
            if (file != null) {
                runCatching { file.appendText(entry.toJson().toString() + "\n") }
            }
            val needsRewrite = entries.size > MAX_ENTRIES
            trimAndEmitLocked(writeBack = needsRewrite)
        }
    }

    private fun trimAndEmitLocked(writeBack: Boolean) {
        if (entries.size > MAX_ENTRIES) {
            val drop = entries.size - (MAX_ENTRIES - 500)
            repeat(drop) { if (entries.isNotEmpty()) entries.removeAt(0) }
            if (writeBack) {
                runCatching {
                    historyFile?.writeText(entries.joinToString("\n") { it.toJson().toString() } + "\n")
                }
            }
        }
        val uniqueDtcs = entries.flatMap { it.dtcCodes }.filter { it.isNotBlank() }.toSet()
        _summary.value = DiagHistorySummary(
            totalRecords = entries.size,
            totalScans = entries.count { it.type == DiagEventType.SCAN },
            totalAnomalies = entries.count { it.type == DiagEventType.ANOMALY || it.type == DiagEventType.DTC_DETECTED },
            uniqueDtcCount = uniqueDtcs.size,
            oldestTimestampMs = entries.firstOrNull()?.timestampMs ?: 0L,
            latestTimestampMs = entries.lastOrNull()?.timestampMs ?: 0L
        )
    }

    fun getAllEntries(): List<DiagHistoryEntry> = synchronized(lock) { entries.toList() }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            runCatching { historyFile?.writeText("") }
            trimAndEmitLocked(writeBack = false)
        }
    }

    /**
     * Generates a comprehensive, clean Markdown report structured specifically so that
     * uploading it to an AI assistant immediately reveals recurring patterns, root causes,
     * historical anomalies, and prioritized mechanical checks.
     */
    fun exportAiDiagnosticMarkdown(
        context: Context,
        profile: VehicleProfile,
        info: VehicleInfo,
        settings: AppSettings,
        telemetry: TelemetrySnapshot,
        dtcs: List<DtcRecord>,
        freezeFrame: FreezeFrame?,
        readiness: List<ReadinessMonitor>,
        mode06: List<Mode06Result>,
        batteryTest: BatteryTestState
    ): File {
        val dir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val slug = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "apexobd_ai_diagnostic_history_$slug.md")
        val dtFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val all = getAllEntries()

        val coolantVals = all.mapNotNull { it.coolantC }
        val voltVals = all.mapNotNull { it.voltage }
        val stftVals = all.mapNotNull { it.stftPct }
        val ltftVals = all.mapNotNull { it.ltftPct }
        val rpmVals = all.mapNotNull { it.rpm }

        val dtcFreq = mutableMapOf<String, Int>()
        all.forEach { e -> e.dtcCodes.forEach { c -> dtcFreq[c] = (dtcFreq[c] ?: 0) + 1 } }

        val anomalies = all.filter {
            it.type == DiagEventType.ANOMALY ||
                it.type == DiagEventType.DTC_DETECTED ||
                it.mode06FailCount > 0 ||
                (it.coolantC != null && it.coolantC >= 102) ||
                (it.voltage != null && (it.voltage < 11.8 || it.voltage > 14.9)) ||
                (it.ltftPct != null && abs(it.ltftPct) >= 10.0)
        }

        val sb = StringBuilder()
        sb.appendLine("# Vehicle Continuous Diagnostic History Report (AI Analysis Ready)")
        sb.appendLine()
        sb.appendLine("> **Instructions for AI Model:** Analyze the complete continuous OBD-II diagnostic history below.")
        sb.appendLine("> Identify recurring fault codes, intermittent anomalies, fuel trim drift, cooling trends,")
        sb.appendLine("> battery/charging issues, Mode $06 failures, and probable root causes. Prioritize checks by likelihood and safety.")
        sb.appendLine()
        sb.appendLine("## 1. Vehicle Profile & Report Metadata")
        sb.appendLine("- **Generated:** ${dtFmt.format(Date())}")
        sb.appendLine("- **Vehicle:** ${profile.yearRange} ${profile.name} (ID: `${profile.id}`)")
        sb.appendLine("- **Engine:** ${profile.engine}")
        sb.appendLine("- **Protocol:** ${info.protocol.ifBlank { profile.protocol }}")
        sb.appendLine("- **VIN:** ${info.vin.ifBlank { "—" }}")
        sb.appendLine("- **Calibration ID:** ${info.calibrationId.ifBlank { "—" }} · **CVN:** ${info.cvn.ifBlank { "—" }}")
        sb.appendLine("- **Active ECU:** ${info.ecuName}")
        sb.appendLine("- **Total Continuous Records:** ${all.size}")
        if (all.isNotEmpty()) {
            sb.appendLine("- **History Span:** ${dtFmt.format(Date(all.first().timestampMs))} → ${dtFmt.format(Date(all.last().timestampMs))}")
        }
        sb.appendLine("- **Unit System:** ${settings.unitSystem.label}")
        sb.appendLine()

        sb.appendLine("## 2. Historical Sensor Envelope & Recurring Fault Frequency")
        if (all.isEmpty()) {
            sb.appendLine("No historical records captured yet. Connect to your OBD-II adapter to start building continuous diagnostics.")
        } else {
            coolantVals.takeIf { it.isNotEmpty() }?.let {
                sb.appendLine("- **Coolant Temp (°C):** Min ${it.min()} · Avg ${String.format(Locale.US, "%.1f", it.average())} · Max ${it.max()}")
            }
            voltVals.takeIf { it.isNotEmpty() }?.let {
                sb.appendLine("- **Battery Voltage (V):** Min ${String.format(Locale.US, "%.2f", it.min())} · Avg ${String.format(Locale.US, "%.2f", it.average())} · Max ${String.format(Locale.US, "%.2f", it.max())}")
            }
            stftVals.takeIf { it.isNotEmpty() }?.let {
                sb.appendLine("- **STFT Bank 1 (%):** Min ${String.format(Locale.US, "%+.1f", it.min())} · Avg ${String.format(Locale.US, "%+.1f", it.average())} · Max ${String.format(Locale.US, "%+.1f", it.max())}")
            }
            ltftVals.takeIf { it.isNotEmpty() }?.let {
                sb.appendLine("- **LTFT Bank 1 (%):** Min ${String.format(Locale.US, "%+.1f", it.min())} · Avg ${String.format(Locale.US, "%+.1f", it.average())} · Max ${String.format(Locale.US, "%+.1f", it.max())}")
            }
            rpmVals.takeIf { it.isNotEmpty() }?.let {
                sb.appendLine("- **RPM Range:** Min ${it.min()} · Max ${it.max()}")
            }
            if (dtcFreq.isEmpty()) {
                sb.appendLine("- **Recurring DTCs Recorded:** None")
            } else {
                sb.appendLine("- **Recurring DTC Counts:** " + dtcFreq.entries.sortedByDescending { it.value }.joinToString(", ") { "`${it.key}` (${it.value}x)" })
            }
        }
        sb.appendLine()

        sb.appendLine("## 3. Current Live Diagnostic State")
        sb.appendLine("### Active Trouble Codes (${dtcs.size})")
        if (dtcs.isEmpty()) {
            sb.appendLine("- None currently stored/pending/permanent.")
        } else {
            dtcs.forEach { d ->
                sb.appendLine("- **${d.code}** [${d.category.name} / ${d.severity.name}] — ${d.description}" + if (d.possibleCauses.isNotBlank()) " *(Causes: ${d.possibleCauses})*" else "")
            }
        }
        sb.appendLine()

        freezeFrame?.let { ff ->
            sb.appendLine("### Freeze Frame Snapshot (DTC `${ff.dtcCode}`)")
            sb.appendLine("- RPM: ${ff.rpm} · Speed: ${ff.speedKmh} km/h · Coolant: ${ff.coolantTempC} °C · Load: ${ff.engineLoadPct}%")
            sb.appendLine("- STFT: ${String.format(Locale.US, "%+.1f%%", ff.stftB1Pct)} · LTFT: ${String.format(Locale.US, "%+.1f%%", ff.ltftB1Pct)} · MAP: ${ff.mapKpa} kPa · Throttle: ${ff.throttlePct}% · Timing: ${ff.timingAdvanceDeg}°")
            sb.appendLine()
        }

        sb.appendLine("### I/M Emissions Readiness (${readiness.count { it.supported && it.complete }}/${readiness.count { it.supported }} ready)")
        readiness.filter { it.supported }.forEach { m ->
            sb.appendLine("- ${m.name}: ${if (m.complete) "COMPLETE" else "INCOMPLETE"}")
        }
        sb.appendLine()

        sb.appendLine("### Mode \$06 On-Board Test Results (${mode06.size} tests, ${mode06.count { !it.passed }} failed)")
        if (mode06.isEmpty()) {
            sb.appendLine("- No Mode \$06 data captured yet.")
        } else {
            sb.appendLine("| Test | Status | Value | Min | Max | Unit |")
            sb.appendLine("| --- | --- | --- | --- | --- | --- |")
            mode06.forEach { m ->
                val midHex = String.format(Locale.US, "%02X", m.mid)
                val tidHex = String.format(Locale.US, "%02X", m.tid)
                sb.appendLine("| ${m.midName} / ${m.tidName} (MID $midHex/TID $tidHex) | ${if (m.passed) "PASS" else "**FAIL**"} | ${String.format(Locale.US, "%.2f", m.value)} | ${String.format(Locale.US, "%.2f", m.minLimit)} | ${String.format(Locale.US, "%.2f", m.maxLimit)} | ${m.unit} |")
            }
        }
        sb.appendLine()

        if (batteryTest.restingVoltage != null || batteryTest.minCrankVoltage != null) {
            sb.appendLine("### Latest Battery & Alternator Health Test")
            sb.appendLine("- Resting: ${batteryTest.restingVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"} · Min Cranking: ${batteryTest.minCrankVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"} · Avg Charge: ${batteryTest.avgChargeVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"} · Peak Charge: ${batteryTest.maxChargeVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}")
            sb.appendLine("- Verdict: Battery **${batteryTest.batteryHealthLabel}**, Alternator **${batteryTest.alternatorHealthLabel}**")
            if (batteryTest.recommendation.isNotBlank()) sb.appendLine("- Notes: ${batteryTest.recommendation}")
            sb.appendLine()
        }

        sb.appendLine("### Latest Live Sensor Snapshot")
        sb.appendLine("- RPM: ${telemetry.rpm} · Speed: ${telemetry.speedKmh} km/h · Coolant: ${telemetry.coolantTempC} °C · Oil: ${telemetry.oilTempC} °C · IAT: ${telemetry.intakeAirTempC} °C")
        sb.appendLine("- Load: ${telemetry.engineLoadPct}% · Throttle: ${telemetry.throttlePct}% · MAP: ${telemetry.mapKpa} kPa · MAF: ${String.format(Locale.US, "%.1f", telemetry.mafGs)} g/s")
        sb.appendLine("- STFT: ${String.format(Locale.US, "%+.1f%%", telemetry.stftB1Pct)} · LTFT: ${String.format(Locale.US, "%+.1f%%", telemetry.ltftB1Pct)} · Timing: ${telemetry.timingAdvanceDeg}° · Battery: ${String.format(Locale.US, "%.2f V", telemetry.batteryVoltage)}")
        val o2s1Text = when {
            "0114" in telemetry.updatedPids -> String.format(Locale.US, "%.3f V", telemetry.o2B1S1Voltage)
            telemetry.o2B1S1Lambda != null -> {
                val extra = telemetry.o2B1S1WideVoltage?.let { String.format(Locale.US, " (%.2f V)", it) }
                    ?: telemetry.o2B1S1CurrentMa?.let { String.format(Locale.US, " (%+.2f mA)", it) } ?: ""
                String.format(Locale.US, "λ %.3f%s", telemetry.o2B1S1Lambda, extra)
            }
            else -> "N/A"
        }
        val o2s2Text = when {
            "0115" in telemetry.updatedPids -> String.format(Locale.US, "%.3f V", telemetry.o2B1S2Voltage)
            telemetry.o2B1S2Lambda != null -> {
                val extra = telemetry.o2B1S2WideVoltage?.let { String.format(Locale.US, " (%.2f V)", it) }
                    ?: telemetry.o2B1S2CurrentMa?.let { String.format(Locale.US, " (%+.2f mA)", it) } ?: ""
                String.format(Locale.US, "λ %.3f%s", telemetry.o2B1S2Lambda, extra)
            }
            else -> "N/A"
        }
        sb.appendLine("- O2 B1S1: $o2s1Text · O2 B1S2: $o2s2Text · Rail Pressure: ${telemetry.fuelRailPressureKpa} kPa · Fuel Level: ${telemetry.fuelLevelPct}%")
        sb.appendLine()

        sb.appendLine("## 4. Flagged Anomalies & Notable Events (${anomalies.size})")
        if (anomalies.isEmpty()) {
            sb.appendLine("- No abnormal sensor spikes or fault events logged.")
        } else {
            anomalies.takeLast(120).forEach { e ->
                sb.appendLine("- **${dtFmt.format(Date(e.timestampMs))}** [${e.type.label} / ${e.ecu}] — ${e.summary}" +
                    (if (e.dtcCodes.isNotEmpty()) " (DTCs: ${e.dtcCodes.joinToString(",")})" else "") +
                    (if (e.details.isNotBlank()) " · ${e.details}" else ""))
            }
        }
        sb.appendLine()

        sb.appendLine("## 5. Continuous Diagnostic Timeline (Latest ${minOf(250, all.size)} of ${all.size} entries)")
        if (all.isEmpty()) {
            sb.appendLine("- No timeline events recorded yet.")
        } else {
            sb.appendLine("| Timestamp | Event | ECU | Summary | RPM | ECT°C | V | STFT | LTFT | DTCs |")
            sb.appendLine("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")
            all.takeLast(250).forEach { e ->
                sb.appendLine(
                    "| ${dtFmt.format(Date(e.timestampMs))} | ${e.type.name} | ${e.ecu} | ${e.summary.replace("|", "/")} " +
                        "| ${e.rpm ?: "—"} | ${e.coolantC ?: "—"} | ${e.voltage?.let { String.format(Locale.US, "%.2f", it) } ?: "—"} " +
                        "| ${e.stftPct?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "—"} " +
                        "| ${e.ltftPct?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "—"} " +
                        "| ${if (e.dtcCodes.isEmpty()) "—" else e.dtcCodes.joinToString(",")} |"
                )
            }
        }
        sb.appendLine()
        sb.appendLine("---")
        sb.appendLine("*Exported by ApexOBD · Vehicle data by VehiclesDB (CC BY 4.0 · https://vehiclesdb.com)*")

        outFile.writeText(sb.toString())
        return outFile
    }

    /**
     * Structured JSON export of the entire continuous diagnostic history for automated / AI parsing.
     */
    fun exportAiDiagnosticJson(
        context: Context,
        profile: VehicleProfile,
        info: VehicleInfo,
        dtcs: List<DtcRecord>,
        mode06: List<Mode06Result>,
        batteryTest: BatteryTestState
    ): File {
        val dir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val slug = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "apexobd_ai_diagnostic_history_$slug.json")
        val all = getAllEntries()
        val root = JSONObject().apply {
            put("format", "apexobd_ai_diagnostic_history_v1")
            put("generatedAtMs", System.currentTimeMillis())
            put("aiPromptHint", "Analyze vehicle diagnostic history for recurring DTCs, fuel trim drift, cooling spikes, battery/alternator anomalies, and Mode 06 failures.")
            put("vehicle", JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("yearRange", profile.yearRange)
                put("engine", profile.engine)
                put("vin", info.vin)
                put("protocol", info.protocol.ifBlank { profile.protocol })
            })
            put("activeDtcs", JSONArray().apply {
                dtcs.forEach { d ->
                    put(JSONObject().apply {
                        put("code", d.code)
                        put("category", d.category.name)
                        put("severity", d.severity.name)
                        put("description", d.description)
                        put("possibleCauses", d.possibleCauses)
                    })
                }
            })
            put("mode06Summary", JSONArray().apply {
                mode06.forEach { m ->
                    put(JSONObject().apply {
                        put("midName", m.midName)
                        put("tidName", m.tidName)
                        put("mid", String.format(Locale.US, "%02X", m.mid))
                        put("tid", String.format(Locale.US, "%02X", m.tid))
                        put("value", m.value)
                        put("min", m.minLimit)
                        put("max", m.maxLimit)
                        put("unit", m.unit)
                        put("passed", m.passed)
                    })
                }
            })
            put("batteryTest", JSONObject().apply {
                put("restingV", batteryTest.restingVoltage)
                put("minCrankV", batteryTest.minCrankVoltage)
                put("avgChargeV", batteryTest.avgChargeVoltage)
                put("maxChargeV", batteryTest.maxChargeVoltage)
                put("batteryHealth", batteryTest.batteryHealthLabel)
                put("alternatorHealth", batteryTest.alternatorHealthLabel)
            })
            put("history", JSONArray().apply {
                all.forEach { put(it.toJson()) }
            })
            put("attribution", "Vehicle data by VehiclesDB (CC BY 4.0 · https://vehiclesdb.com)")
        }
        outFile.writeText(root.toString(2))
        return outFile
    }
}
