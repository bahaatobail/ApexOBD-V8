package com.example.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.graphics.toColorInt
import com.example.domain.model.AppSettings
import com.example.domain.model.BatteryTestState
import com.example.domain.model.CustomPid
import com.example.domain.model.DtcRecord
import com.example.domain.model.DtcSeverity
import com.example.domain.model.FreezeFrame
import com.example.domain.model.FuelFillUpRecord
import com.example.domain.model.MaintenanceItem
import com.example.domain.model.MaintenanceStatus
import com.example.domain.model.Mode06Result
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TripRecord
import com.example.domain.model.UnitSystem
import com.example.domain.model.VehicleCatalog
import com.example.domain.model.VehicleInfo
import com.example.domain.model.VehicleProfile
import com.example.ui.FuelStatsState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Full multi-page executive report data bundle covering all ApexOBD readings and tests.
 */
data class FullReportPayload(
    val period: ReportPeriod,
    val selectedTrip: TripRecord?,
    val allTrips: List<TripRecord>,
    val profile: VehicleProfile,
    val vehicleInfo: VehicleInfo,
    val settings: AppSettings,
    val telemetry: TelemetrySnapshot,
    val fuelStats: FuelStatsState,
    val fillUps: List<FuelFillUpRecord>,
    val dtcs: List<DtcRecord>,
    val freezeFrame: FreezeFrame?,
    val readiness: List<ReadinessMonitor>,
    val mode06: List<Mode06Result>,
    val batteryTest: BatteryTestState,
    val maintenanceItems: List<MaintenanceItem>,
    val currentOdometerKm: Double,
    val customPids: List<CustomPid>,
    val generatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Generates publication-quality, printable, multi-page A4 PDF reports (plus CSV & JSON)
 * for Trip, Day, Week, Month, and Year periods covering all tests and sensor data.
 * Uses a clean navy / sky-blue / emerald / amber palette with ZERO red colors.
 */
object ReportExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - MARGIN * 2
    private const val FOOTER_Y = 812f
    private const val MAX_Y = 786f

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun slug(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun filterTripsForPeriod(payload: FullReportPayload): List<TripRecord> {
        return when (payload.period) {
            ReportPeriod.TRIP -> {
                val chosen = payload.selectedTrip ?: payload.allTrips.firstOrNull()
                if (chosen != null) listOf(chosen) else emptyList()
            }
            else -> {
                val cutoff = payload.generatedAtMs - payload.period.windowMs
                payload.allTrips.filter { it.startTimeMs >= cutoff || it.endTimeMs >= cutoff }
            }
        }
    }

    private fun filterFillUpsForPeriod(payload: FullReportPayload): List<FuelFillUpRecord> {
        if (payload.period == ReportPeriod.TRIP) return payload.fillUps.take(5)
        val cutoff = payload.generatedAtMs - payload.period.windowMs
        return payload.fillUps.filter { it.timestampMs >= cutoff }
    }

    fun exportFullPdf(context: Context, payload: FullReportPayload): File {
        val trips = filterTripsForPeriod(payload)
        val fillUps = filterFillUpsForPeriod(payload)
        val imperial = payload.settings.unitSystem == UnitSystem.IMPERIAL
        val distUnit = if (imperial) "mi" else "km"
        val spdUnit = if (imperial) "mph" else "km/h"
        val volUnit = if (imperial) "gal" else "L"
        val tempUnit = if (imperial) "°F" else "°C"
        val curr = payload.settings.currencySymbol

        val file = File(
            exportsDir(context),
            "apexobd_${payload.period.name.lowercase()}_report_${slug()}.pdf"
        )
        val doc = PdfDocument()

        // Palette — original sky/emerald/amber accents with less-navy neutral dark charcoal header (ZERO red!)
        val navy = "#1F2428".toColorInt()
        val navyLight = "#2B3137".toColorInt()
        val pageBg = "#F8FAFC".toColorInt()
        val cardBg = "#FFFFFF".toColorInt()
        val borderCol = "#CBD5E1".toColorInt()
        val sky = "#0284C7".toColorInt()
        val skySoft = "#E0F2FE".toColorInt()
        val emerald = "#059669".toColorInt()
        val emeraldSoft = "#D1FAE5".toColorInt()
        val amber = "#D97706".toColorInt()
        val amberSoft = "#FEF3C7".toColorInt()
        val slateText = "#1F2428".toColorInt()
        val mutedText = "#475569".toColorInt()
        val lightMuted = "#94A3B8".toColorInt()

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = borderCol
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#CBD5E1".toColorInt()
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sky
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateText
            textSize = 9.2f
        }
        val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateText
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.4f
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateText
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val dateFmt = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US)
        val shortDateFmt = SimpleDateFormat("MMM d", Locale.US)
        val periodRangeStr = if (payload.period == ReportPeriod.TRIP && trips.isNotEmpty()) {
            dateFmt.format(Date(trips.first().startTimeMs))
        } else if (payload.period == ReportPeriod.TRIP) {
            "Current live session · ${dateFmt.format(Date(payload.generatedAtMs))}"
        } else {
            "${shortDateFmt.format(Date(payload.generatedAtMs - payload.period.windowMs))} – ${shortDateFmt.format(Date(payload.generatedAtMs))}"
        }

        // Pagination helper
        var pageNum = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        fun drawFooter(c: Canvas, pNum: Int) {
            strokePaint.color = borderCol
            c.drawLine(MARGIN, 798f, PAGE_W - MARGIN, 798f, strokePaint)
            mutedPaint.color = mutedText
            mutedPaint.textSize = 7.6f
            c.drawText(
                "Generated locally by ApexOBD  ·  Vehicle data by VehiclesDB (CC BY 4.0 · https://vehiclesdb.com)",
                MARGIN,
                FOOTER_Y,
                mutedPaint
            )
            val pgText = "Page $pNum"
            c.drawText(pgText, PAGE_W - MARGIN - mutedPaint.measureText(pgText), FOOTER_Y, mutedPaint)
            mutedPaint.textSize = 8.4f
        }

        fun startNewPage(isFirst: Boolean) {
            page?.let {
                drawFooter(it.canvas, pageNum)
                doc.finishPage(it)
            }
            pageNum++
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
            page = doc.startPage(info)
            val c = page!!.canvas
            canvas = c

            // Clean light-slate printable canvas
            fillPaint.color = pageBg
            c.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), fillPaint)

            if (isFirst) {
                // Deep navy hero banner
                fillPaint.color = navy
                c.drawRoundRect(RectF(MARGIN, 24f, PAGE_W - MARGIN, 108f), 10f, 10f, fillPaint)
                fillPaint.color = sky
                c.drawRect(MARGIN, 104f, PAGE_W - MARGIN, 108f, fillPaint)

                c.drawText("ApexOBD ${payload.period.label} Diagnostic & Trip Report", MARGIN + 16f, 52f, titlePaint)
                c.drawText(
                    "${payload.profile.yearRange} ${payload.profile.name}  ·  ${payload.profile.engine.take(46)}",
                    MARGIN + 16f,
                    72f,
                    subHeaderPaint
                )
                c.drawText(
                    "Period: $periodRangeStr  ·  Generated: ${dateFmt.format(Date(payload.generatedAtMs))}",
                    MARGIN + 16f,
                    89f,
                    subHeaderPaint
                )

                // Overall health pill on right of banner
                val hasIssue = payload.dtcs.isNotEmpty() || payload.mode06.any { !it.passed }
                val badgeBg = if (hasIssue) amberSoft else emeraldSoft
                val badgeFg = if (hasIssue) amber else emerald
                val badgeText = if (hasIssue) "ATTENTION" else "HEALTHY"
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = badgeFg
                    textSize = 9.2f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bw = bp.measureText(badgeText) + 20f
                val bx = PAGE_W - MARGIN - 16f - bw
                fillPaint.color = badgeBg
                c.drawRoundRect(RectF(bx, 38f, bx + bw, 58f), 10f, 10f, fillPaint)
                c.drawText(badgeText, bx + 10f, 51.5f, bp)

                y = 126f
            } else {
                // Compact continuation header
                fillPaint.color = navyLight
                c.drawRect(0f, 0f, PAGE_W.toFloat(), 36f, fillPaint)
                val contTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                c.drawText(
                    "ApexOBD ${payload.period.label} Report  ·  ${payload.profile.name}  ·  $periodRangeStr",
                    MARGIN,
                    22f,
                    contTitle
                )
                y = 54f
            }
        }

        fun ensureSpace(needed: Float) {
            if (canvas == null || y + needed > MAX_Y) {
                startNewPage(isFirst = pageNum == 0)
            }
        }

        fun drawSectionTitle(title: String, badge: String? = null) {
            ensureSpace(34f)
            val c = canvas!!
            fillPaint.color = sky
            c.drawRoundRect(RectF(MARGIN, y - 10f, MARGIN + 4f, y + 3f), 2f, 2f, fillPaint)
            c.drawText(title, MARGIN + 10f, y, sectionPaint)
            if (!badge.isNullOrBlank()) {
                mutedPaint.color = mutedText
                c.drawText(badge, PAGE_W - MARGIN - mutedPaint.measureText(badge), y, mutedPaint)
            }
            y += 7f
            strokePaint.color = "#E2E8F0".toColorInt()
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, strokePaint)
            y += 12f
        }

        fun drawBadge(c: Canvas, text: String, x: Float, baselineY: Float, bg: Int, fg: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fg
                textSize = 7.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val w = p.measureText(text) + 12f
            fillPaint.color = bg
            c.drawRoundRect(RectF(x, baselineY - 10f, x + w, baselineY + 3f), 6f, 6f, fillPaint)
            c.drawText(text, x + 6f, baselineY - 1f, p)
        }

        fun fmtTemp(cVal: Int) = if (imperial) "${(cVal * 9 / 5) + 32} $tempUnit" else "$cVal $tempUnit"
        fun fmtSpeed(kmh: Number) = if (imperial) String.format(Locale.US, "%.0f %s", kmh.toDouble() * 0.621371, spdUnit) else String.format(Locale.US, "%.0f %s", kmh.toDouble(), spdUnit)
        fun fmtDist(km: Double) = if (imperial) String.format(Locale.US, "%.2f %s", km * 0.621371, distUnit) else String.format(Locale.US, "%.2f %s", km, distUnit)
        fun fmtDuration(sec: Int): String {
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            return when {
                h > 0 -> "${h}h ${m}m"
                m > 0 -> "${m}m ${s}s"
                else -> "${s}s"
            }
        }

        // Start Page 1
        startNewPage(isFirst = true)

        // 1. EXECUTIVE KPI SUMMARY GRID (2 rows x 4 tiles)
        val totalTrips = trips.size
        val totalDistKm = if (trips.isNotEmpty()) trips.sumOf { it.distanceKm } else payload.fuelStats.distanceKm
        val totalDurSec = if (trips.isNotEmpty()) trips.sumOf { it.durationSec } else payload.fuelStats.totalTimeSec.toInt()
        val maxSpeed = trips.maxOfOrNull { it.maxSpeedKmh } ?: payload.telemetry.speedKmh
        val maxRpm = trips.maxOfOrNull { it.maxRpm } ?: payload.telemetry.rpm
        val maxCoolant = trips.maxOfOrNull { it.maxCoolantC } ?: payload.telemetry.coolantTempC
        val minVolt = trips.minOfOrNull { it.minVoltage } ?: payload.telemetry.batteryVoltage.toDouble()
        val avgSpeed = if (totalDurSec > 0 && totalDistKm > 0.01) {
            totalDistKm / (totalDurSec / 3600.0)
        } else if (trips.isNotEmpty()) {
            trips.map { it.avgSpeedKmh }.average()
        } else {
            payload.telemetry.speedKmh.toDouble()
        }

        val kpis = listOf(
            Triple("TOTAL DISTANCE", fmtDist(totalDistKm), sky),
            Triple("DRIVE TIME", fmtDuration(totalDurSec), sky),
            Triple("AVG / MAX SPEED", "${fmtSpeed(avgSpeed)} / ${fmtSpeed(maxSpeed)}", emerald),
            Triple("TRIPS RECORDED", "$totalTrips", navyLight),
            Triple("PEAK RPM", String.format(Locale.US, "%,d", maxRpm), amber),
            Triple("MAX COOLANT", fmtTemp(maxCoolant), if (maxCoolant >= 102) amber else sky),
            Triple("MIN BATTERY", String.format(Locale.US, "%.2f V", minVolt), if (minVolt < 12.0) amber else emerald),
            Triple("TROUBLE CODES", "${payload.dtcs.size}", if (payload.dtcs.isNotEmpty()) amber else emerald)
        )

        val tileGap = 8f
        val tileW = (CONTENT_W - tileGap * 3) / 4f
        val tileH = 44f
        for (row in 0..1) {
            ensureSpace(tileH + 10f)
            val c = canvas!!
            for (col in 0..3) {
                val (lbl, value, accent) = kpis[row * 4 + col]
                val x = MARGIN + col * (tileW + tileGap)
                val rect = RectF(x, y, x + tileW, y + tileH)
                fillPaint.color = cardBg
                c.drawRoundRect(rect, 7f, 7f, fillPaint)
                strokePaint.color = borderCol
                c.drawRoundRect(rect, 7f, 7f, strokePaint)
                fillPaint.color = accent
                c.drawRoundRect(RectF(x, y, x + tileW, y + 3.5f), 2f, 2f, fillPaint)
                c.drawText(lbl, x + 8f, y + 15f, kpiLabelPaint)
                kpiValuePaint.color = slateText
                kpiValuePaint.textSize = if (value.length > 10) 11f else 13f
                c.drawText(value.take(18), x + 8f, y + 33f, kpiValuePaint)
            }
            y += tileH + 8f
        }
        y += 6f

        // 2. VISUAL CHART SECTION (Sparklines for single Trip OR Bar Chart for Day/Week/Month/Year)
        if (payload.period == ReportPeriod.TRIP && trips.isNotEmpty()) {
            val trip = trips.first()
            val sampleList = runCatching {
                val arr = JSONArray(trip.samplesJson)
                (0 until arr.length()).map { arr.getJSONObject(it) }
            }.getOrDefault(emptyList())
            if (sampleList.size >= 2) {
                drawSectionTitle("TRIP WAVEFORM SUMMARY", "${sampleList.size} recorded frames")
                ensureSpace(108f)
                val c = canvas!!
                drawSparklineCard(
                    c = c,
                    x = MARGIN,
                    y = y,
                    w = (CONTENT_W - 10f) / 2f,
                    h = 90f,
                    title = "Engine Speed (RPM)",
                    values = sampleList.map { it.optDouble("rpm", 0.0).toFloat() },
                    lineColor = amber,
                    unit = "rpm",
                    fillPaint = fillPaint,
                    strokePaint = strokePaint
                )
                drawSparklineCard(
                    c = c,
                    x = MARGIN + (CONTENT_W - 10f) / 2f + 10f,
                    y = y,
                    w = (CONTENT_W - 10f) / 2f,
                    h = 90f,
                    title = if (imperial) "Vehicle Speed (mph)" else "Vehicle Speed (km/h)",
                    values = sampleList.map {
                        val s = it.optDouble("spd", 0.0).toFloat()
                        if (imperial) s * 0.621371f else s
                    },
                    lineColor = sky,
                    unit = spdUnit,
                    fillPaint = fillPaint,
                    strokePaint = strokePaint
                )
                y += 102f
            }
        } else if (trips.isNotEmpty()) {
            drawSectionTitle("${payload.period.label.uppercase(Locale.US)} DISTANCE TREND", "$totalTrips trips")
            ensureSpace(106f)
            val c = canvas!!
            val cardRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + 92f)
            fillPaint.color = cardBg
            c.drawRoundRect(cardRect, 8f, 8f, fillPaint)
            strokePaint.color = borderCol
            c.drawRoundRect(cardRect, 8f, 8f, strokePaint)

            val chartTrips = trips.take(16).reversed()
            val maxDist = max(0.5, chartTrips.maxOf { it.distanceKm })
            val barAreaX = MARGIN + 16f
            val barAreaW = CONTENT_W - 32f
            val slotW = barAreaW / chartTrips.size.coerceAtLeast(1)
            val barW = (slotW * 0.58f).coerceIn(8f, 28f)
            val baseY = y + 70f
            val maxBarH = 48f

            strokePaint.color = "#E2E8F0".toColorInt()
            c.drawLine(barAreaX, baseY, barAreaX + barAreaW, baseY, strokePaint)

            chartTrips.forEachIndexed { idx, t ->
                val bx = barAreaX + idx * slotW + (slotW - barW) / 2f
                val bh = ((t.distanceKm / maxDist) * maxBarH).toFloat().coerceAtLeast(4f)
                fillPaint.color = sky
                c.drawRoundRect(RectF(bx, baseY - bh, bx + barW, baseY), 3f, 3f, fillPaint)
                mutedPaint.textSize = 6.8f
                mutedPaint.color = mutedText
                val dLbl = shortDateFmt.format(Date(t.startTimeMs))
                c.drawText(dLbl, bx + (barW - mutedPaint.measureText(dLbl)) / 2f, baseY + 11f, mutedPaint)
            }
            mutedPaint.textSize = 8.4f
            y += 104f
        }

        // 3. VEHICLE & ECU IDENTIFICATION
        drawSectionTitle("VEHICLE & ECU IDENTIFICATION")
        ensureSpace(58f)
        run {
            val c = canvas!!
            val box = RectF(MARGIN, y, PAGE_W - MARGIN, y + 48f)
            fillPaint.color = cardBg
            c.drawRoundRect(box, 8f, 8f, fillPaint)
            strokePaint.color = borderCol
            c.drawRoundRect(box, 8f, 8f, strokePaint)
            c.drawText("Vehicle: ${payload.profile.yearRange} ${payload.profile.name}   ·   ID: ${payload.profile.id}", MARGIN + 12f, y + 16f, bodyBoldPaint)
            c.drawText("VIN: ${payload.vehicleInfo.vin}    CALID: ${payload.vehicleInfo.calibrationId}    CVN: ${payload.vehicleInfo.cvn}", MARGIN + 12f, y + 30f, bodyPaint)
            c.drawText("Protocol: ${payload.vehicleInfo.protocol}    Active ECU: ${payload.vehicleInfo.ecuName}", MARGIN + 12f, y + 42f, mutedPaint)
            y += 60f
        }

        // 4. FUEL ECONOMY & COST SUMMARY
        drawSectionTitle("FUEL ECONOMY & COST ANALYTICS", "Eco Score: ${payload.fuelStats.ecoScore}/100")
        ensureSpace(74f)
        run {
            val c = canvas!!
            val box = RectF(MARGIN, y, PAGE_W - MARGIN, y + 58f)
            fillPaint.color = cardBg
            c.drawRoundRect(box, 8f, 8f, fillPaint)
            strokePaint.color = borderCol
            c.drawRoundRect(box, 8f, 8f, strokePaint)

            val usedVol = if (imperial) payload.fuelStats.fuelUsedLiters * 0.264172 else payload.fuelStats.fuelUsedLiters
            val idleVol = if (imperial) payload.fuelStats.idleFuelLiters * 0.264172 else payload.fuelStats.idleFuelLiters
            val avgEcon = when {
                payload.fuelStats.distanceKm < 0.05 -> "—"
                imperial -> String.format(Locale.US, "%.1f MPG", (235.215 / payload.fuelStats.avgLPer100Km.coerceAtLeast(0.1)).coerceIn(0.0, 99.9))
                else -> String.format(Locale.US, "%.1f L/100km", payload.fuelStats.avgLPer100Km.coerceIn(0.0, 49.9))
            }
            val idlePct = if (payload.fuelStats.totalTimeSec > 0) (payload.fuelStats.idleTimeSec * 100.0 / payload.fuelStats.totalTimeSec) else 0.0
            val fillUpSpend = fillUps.sumOf { it.totalCost }
            val fillUpVol = fillUps.sumOf { it.liters }.let { if (imperial) it * 0.264172 else it }
            val unitPrice = if (imperial) payload.settings.fuelPricePerLiter * 3.78541 else payload.settings.fuelPricePerLiter

            c.drawText(
                "Session Avg: $avgEcon    Fuel Used: ${String.format(Locale.US, "%.2f %s", usedVol, volUnit)}    Idle Waste: ${String.format(Locale.US, "%.2f %s (%.0f%%)", idleVol, volUnit, idlePct)}",
                MARGIN + 12f,
                y + 16f,
                bodyBoldPaint
            )
            c.drawText(
                "Hard Accel Events: ${payload.fuelStats.hardAccelCount}    STFT: ${String.format(Locale.US, "%+.1f%%", payload.telemetry.stftB1Pct)}    LTFT: ${String.format(Locale.US, "%+.1f%%", payload.telemetry.ltftB1Pct)}    Price: ${String.format(Locale.US, "%s%.2f/%s", curr, unitPrice, volUnit)}",
                MARGIN + 12f,
                y + 32f,
                bodyPaint
            )
            c.drawText(
                "Fill-Ups in ${payload.period.label}: ${fillUps.size} logged  ·  Total Volume: ${String.format(Locale.US, "%.1f %s", fillUpVol, volUnit)}  ·  Total Spend: ${String.format(Locale.US, "%s%.2f", curr, fillUpSpend)}",
                MARGIN + 12f,
                y + 47f,
                mutedPaint
            )
            y += 70f
        }

        // 5. BATTERY & ALTERNATOR HEALTH TEST
        drawSectionTitle("BATTERY & ALTERNATOR TEST")
        ensureSpace(58f)
        run {
            val c = canvas!!
            val box = RectF(MARGIN, y, PAGE_W - MARGIN, y + 48f)
            fillPaint.color = cardBg
            c.drawRoundRect(box, 8f, 8f, fillPaint)
            strokePaint.color = borderCol
            c.drawRoundRect(box, 8f, 8f, strokePaint)

            val bt = payload.batteryTest
            if (bt.restingVoltage == null && bt.minCrankVoltage == null && bt.avgChargeVoltage == null) {
                c.drawText(
                    "Live System Voltage: ${String.format(Locale.US, "%.2f V", payload.telemetry.batteryVoltage)}  (Run the guided test in Menu → Battery for cranking & charging report)",
                    MARGIN + 12f,
                    y + 27f,
                    bodyPaint
                )
            } else {
                c.drawText(
                    "Resting: ${bt.restingVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}   " +
                        "Lowest Crank: ${bt.minCrankVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}   " +
                        "Alt Avg: ${bt.avgChargeVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}   " +
                        "Alt Peak: ${bt.maxChargeVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}",
                    MARGIN + 12f,
                    y + 17f,
                    bodyBoldPaint
                )
                c.drawText(
                    "Battery: ${bt.batteryHealthLabel}   ·   Alternator: ${bt.alternatorHealthLabel}",
                    MARGIN + 12f,
                    y + 30f,
                    bodyPaint
                )
                if (bt.recommendation.isNotBlank()) {
                    c.drawText(bt.recommendation.take(96), MARGIN + 12f, y + 42f, mutedPaint)
                }
            }
            y += 60f
        }

        // 6. DIAGNOSTIC TROUBLE CODES (DTCs) & FREEZE FRAME
        drawSectionTitle("DIAGNOSTIC TROUBLE CODES (DTCs)", "${payload.dtcs.size} found")
        if (payload.dtcs.isEmpty()) {
            ensureSpace(24f)
            drawBadge(canvas!!, "ALL CLEAR", MARGIN, y + 2f, emeraldSoft, emerald)
            canvas!!.drawText("No stored (Mode $03), pending (Mode $07), or permanent (Mode $0A) fault codes reported.", MARGIN + 72f, y + 1f, bodyPaint)
            y += 22f
        } else {
            payload.dtcs.forEach { dtc ->
                ensureSpace(34f)
                val c = canvas!!
                val bg = when (dtc.severity) {
                    DtcSeverity.CRITICAL, DtcSeverity.WARNING -> amberSoft
                    else -> skySoft
                }
                val fg = when (dtc.severity) {
                    DtcSeverity.CRITICAL, DtcSeverity.WARNING -> amber
                    else -> sky
                }
                drawBadge(c, "${dtc.code} · $${dtc.category.modeHex}", MARGIN, y + 2f, bg, fg)
                c.drawText("[${dtc.ecuHeader}] ${dtc.description.take(68)}", MARGIN + 88f, y + 1f, bodyBoldPaint)
                y += 13f
                if (dtc.possibleCauses.isNotBlank()) {
                    c.drawText("Causes: ${dtc.possibleCauses.take(96)}", MARGIN + 10f, y, mutedPaint)
                    y += 12f
                }
                y += 4f
            }
        }

        if (payload.freezeFrame != null) {
            val ff = payload.freezeFrame
            ensureSpace(36f)
            y += 4f
            val c = canvas!!
            fillPaint.color = skySoft
            c.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 26f), 6f, 6f, fillPaint)
            c.drawText(
                "Freeze Frame (${ff.dtcCode}): RPM ${ff.rpm} · Speed ${fmtSpeed(ff.speedKmh)} · ECT ${fmtTemp(ff.coolantTempC)} · Load ${String.format(Locale.US, "%.0f%%", ff.engineLoadPct)} · STFT ${String.format(Locale.US, "%+.1f%%", ff.stftB1Pct)} · LTFT ${String.format(Locale.US, "%+.1f%%", ff.ltftB1Pct)}",
                MARGIN + 10f,
                y + 16f,
                bodyPaint
            )
            y += 38f
        }

        // 7. I/M READINESS MONITORS
        val supportedMon = payload.readiness.filter { it.supported }
        if (supportedMon.isNotEmpty()) {
            drawSectionTitle(
                "I/M EMISSIONS READINESS MONITORS",
                "${supportedMon.count { it.complete }}/${supportedMon.size} ready"
            )
            supportedMon.chunked(2).forEach { pair ->
                ensureSpace(19f)
                val c = canvas!!
                pair.forEachIndexed { idx, m ->
                    val x = if (idx == 0) MARGIN else MARGIN + CONTENT_W / 2f + 6f
                    c.drawText(m.name.take(28), x, y + 1f, bodyPaint)
                    drawBadge(
                        c,
                        if (m.complete) "READY" else "PENDING",
                        x + 170f,
                        y + 2f,
                        if (m.complete) emeraldSoft else amberSoft,
                        if (m.complete) emerald else amber
                    )
                }
                y += 17f
            }
            y += 6f
        }

        // 8. MODE $06 ON-BOARD TESTS (all rows, auto-paginated)
        if (payload.mode06.isNotEmpty()) {
            drawSectionTitle(
                "MODE $06 ON-BOARD MONITOR TESTS",
                "${payload.mode06.count { it.passed }} pass / ${payload.mode06.count { !it.passed }} fail"
            )
            ensureSpace(22f)
            run {
                val c = canvas!!
                c.drawText("MID/TID", MARGIN, y, mutedPaint)
                c.drawText("MONITOR", MARGIN + 60f, y, mutedPaint)
                c.drawText("VALUE", MARGIN + 305f, y, mutedPaint)
                c.drawText("LIMITS", MARGIN + 385f, y, mutedPaint)
                c.drawText("RESULT", MARGIN + 478f, y, mutedPaint)
                y += 12f
            }
            payload.mode06.forEach { m ->
                ensureSpace(17f)
                val c = canvas!!
                val idText = String.format(Locale.US, "%02X/%02X", m.mid, m.tid)
                c.drawText(idText, MARGIN, y, bodyBoldPaint)
                c.drawText("${m.midName.take(26)} · ${m.tidName.take(16)}", MARGIN + 60f, y, bodyPaint)
                c.drawText(String.format(Locale.US, "%.2f %s", m.value, m.unit), MARGIN + 305f, y, bodyPaint)
                c.drawText(String.format(Locale.US, "%.2f–%.2f", m.minLimit, m.maxLimit), MARGIN + 385f, y, mutedPaint)
                drawBadge(
                    c,
                    if (m.passed) "PASS" else "FAIL",
                    MARGIN + 478f,
                    y + 1f,
                    if (m.passed) emeraldSoft else amberSoft,
                    if (m.passed) emerald else amber
                )
                y += 16f
            }
            y += 6f
        }

        // 9. ALL 23 LIVE OBD-II SENSORS SNAPSHOT
        drawSectionTitle(
            "ALL OBD-II SENSOR READOUTS",
            "${payload.telemetry.updatedPids.size} / ${VehicleCatalog.SENSOR_CATALOG.size} live"
        )
        ensureSpace(18f)
        canvas!!.drawText("PID", MARGIN, y, mutedPaint)
        canvas!!.drawText("SENSOR", MARGIN + 48f, y, mutedPaint)
        canvas!!.drawText("CATEGORY", MARGIN + 260f, y, mutedPaint)
        canvas!!.drawText("VALUE", MARGIN + 370f, y, mutedPaint)
        canvas!!.drawText("STATUS", MARGIN + 472f, y, mutedPaint)
        y += 12f
        VehicleCatalog.SENSOR_CATALOG.forEach { item ->
            ensureSpace(16f)
            val c = canvas!!
            val isLive = item.pid in payload.telemetry.updatedPids
            val valueStr = if (isLive) formatSensorForReport(item.pid, payload.telemetry, imperial) else "N/A"
            c.drawText(item.pid, MARGIN, y, bodyBoldPaint)
            c.drawText(item.name.take(36), MARGIN + 48f, y, bodyPaint)
            c.drawText(item.category, MARGIN + 260f, y, mutedPaint)
            c.drawText(valueStr, MARGIN + 370f, y, bodyBoldPaint)
            drawBadge(
                c,
                if (isLive) "LIVE" else "N/A",
                MARGIN + 472f,
                y + 1f,
                if (isLive) emeraldSoft else "#E2E8F0".toColorInt(),
                if (isLive) emerald else mutedText
            )
            y += 15f
        }
        y += 6f

        // 10. SERVICE & MAINTENANCE REMINDERS
        if (payload.maintenanceItems.isNotEmpty()) {
            val odoDisplay = if (imperial) payload.currentOdometerKm * 0.621371 else payload.currentOdometerKm
            drawSectionTitle(
                "SERVICE & MAINTENANCE REMINDERS",
                if (payload.currentOdometerKm > 0) String.format(Locale.US, "Odometer: %,.0f %s", odoDisplay, distUnit) else "Odometer not set"
            )
            payload.maintenanceItems.forEach { m ->
                ensureSpace(18f)
                val c = canvas!!
                val status = m.evaluateStatus(payload.currentOdometerKm, payload.generatedAtMs)
                val remKm = m.remainingKm(payload.currentOdometerKm)
                val remDisp = if (imperial) (remKm * 0.621371).toInt() else remKm
                val remStr = when {
                    payload.currentOdometerKm <= 0 -> "Set odometer"
                    remKm <= 0 -> "Overdue by ${-remDisp} $distUnit"
                    else -> "Due in $remDisp $distUnit"
                }
                c.drawText(m.title.take(30), MARGIN, y, bodyBoldPaint)
                c.drawText(remStr, MARGIN + 210f, y, mutedPaint)
                val (bg, fg) = when (status) {
                    MaintenanceStatus.OVERDUE -> amberSoft to amber
                    MaintenanceStatus.DUE_SOON -> skySoft to sky
                    MaintenanceStatus.OK -> emeraldSoft to emerald
                }
                drawBadge(c, status.label, MARGIN + 462f, y + 1f, bg, fg)
                y += 16f
            }
            y += 6f
        }

        // 11. CUSTOM PIDS
        if (payload.customPids.isNotEmpty()) {
            drawSectionTitle("CUSTOM PIDS", "${payload.customPids.size} configured")
            payload.customPids.forEach { cp ->
                ensureSpace(16f)
                val c = canvas!!
                c.drawText(cp.command, MARGIN, y, bodyBoldPaint)
                c.drawText(cp.name.take(32), MARGIN + 60f, y, bodyPaint)
                c.drawText(cp.formula.take(24), MARGIN + 250f, y, mutedPaint)
                c.drawText("${cp.lastValue} ${cp.unit}".trim(), MARGIN + 430f, y, bodyBoldPaint)
                y += 15f
            }
            y += 6f
        }

        // 12. DETAILED TRIPS TABLE
        drawSectionTitle("TRIPS INCLUDED IN ${payload.period.label.uppercase(Locale.US)} REPORT", "${trips.size} trips")
        if (trips.isEmpty()) {
            ensureSpace(22f)
            canvas!!.drawText("No saved trip recordings fall inside this date range yet. Tap REC on the Trips tab to record drives.", MARGIN, y, mutedPaint)
            y += 18f
        } else {
            ensureSpace(20f)
            run {
                val c = canvas!!
                c.drawText("DATE", MARGIN, y, mutedPaint)
                c.drawText("TRIP / VEHICLE", MARGIN + 78f, y, mutedPaint)
                c.drawText("DIST", MARGIN + 258f, y, mutedPaint)
                c.drawText("TIME", MARGIN + 318f, y, mutedPaint)
                c.drawText("MAX SPD", MARGIN + 368f, y, mutedPaint)
                c.drawText("MAX RPM", MARGIN + 428f, y, mutedPaint)
                c.drawText("DTC", MARGIN + 492f, y, mutedPaint)
                y += 12f
            }
            trips.forEach { t ->
                ensureSpace(17f)
                val c = canvas!!
                c.drawText(shortDateFmt.format(Date(t.startTimeMs)), MARGIN, y, mutedPaint)
                c.drawText(t.title.take(28), MARGIN + 78f, y, bodyBoldPaint)
                c.drawText(fmtDist(t.distanceKm), MARGIN + 258f, y, bodyPaint)
                c.drawText(fmtDuration(t.durationSec), MARGIN + 318f, y, bodyPaint)
                c.drawText(fmtSpeed(t.maxSpeedKmh), MARGIN + 368f, y, bodyPaint)
                c.drawText(String.format(Locale.US, "%,d", t.maxRpm), MARGIN + 428f, y, bodyPaint)
                c.drawText("${t.dtcSnapshotCount}", MARGIN + 492f, y, if (t.dtcSnapshotCount > 0) bodyBoldPaint else mutedPaint)
                y += 15f
            }
        }

        // Suppress unused color warning cleanly
        @Suppress("UNUSED_VARIABLE")
        val _unused = lightMuted

        // Finish final page
        page?.let {
            drawFooter(it.canvas, pageNum)
            doc.finishPage(it)
        }
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun drawSparklineCard(
        c: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        title: String,
        values: List<Float>,
        lineColor: Int,
        unit: String,
        fillPaint: Paint,
        strokePaint: Paint
    ) {
        val rect = RectF(x, y, x + w, y + h)
        fillPaint.color = Color.WHITE
        c.drawRoundRect(rect, 8f, 8f, fillPaint)
        strokePaint.color = "#CBD5E1".toColorInt()
        c.drawRoundRect(rect, 8f, 8f, strokePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#1F2428".toColorInt()
            textSize = 8.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val minVal = values.minOrNull() ?: 0f
        val maxVal = values.maxOrNull() ?: 1f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#64748B".toColorInt()
            textSize = 7.4f
        }
        c.drawText(title, x + 10f, y + 15f, titlePaint)
        val maxLbl = String.format(Locale.US, "max %.0f %s", maxVal, unit)
        c.drawText(maxLbl, x + w - 10f - rangePaint.measureText(maxLbl), y + 15f, rangePaint)

        val padX = 10f
        val plotTop = y + 24f
        val plotH = h - 36f
        val plotW = w - padX * 2f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path()
        values.forEachIndexed { idx, v ->
            val px = x + padX + (idx.toFloat() / (values.size - 1).coerceAtLeast(1)) * plotW
            val norm = ((v - minVal) / range).coerceIn(0f, 1f)
            val py = plotTop + plotH * (1f - norm)
            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        c.drawPath(path, linePaint)
    }

    fun exportPeriodCsv(context: Context, payload: FullReportPayload): File {
        val trips = filterTripsForPeriod(payload)
        val fillUps = filterFillUpsForPeriod(payload)
        val file = File(exportsDir(context), "apexobd_${payload.period.name.lowercase()}_summary_${slug()}.csv")
        val sb = StringBuilder()
        sb.appendLine("# ApexOBD ${payload.period.label} Report")
        sb.appendLine("# Vehicle,${payload.profile.yearRange} ${payload.profile.name} (${payload.profile.id})")
        sb.appendLine("# VIN,${payload.vehicleInfo.vin},CALID,${payload.vehicleInfo.calibrationId},Protocol,${payload.vehicleInfo.protocol}")
        sb.appendLine("# Attribution,Vehicle data by VehiclesDB (https://vehiclesdb.com)")
        sb.appendLine()
        sb.appendLine("[TRIPS]")
        sb.appendLine("date_ms,title,vehicle,duration_sec,distance_km,avg_speed_kmh,max_speed_kmh,max_rpm,max_coolant_c,min_voltage,dtcs")
        trips.forEach { t ->
            sb.appendLine(
                "${t.startTimeMs},\"${t.title.replace("\"", "'")}\",\"${t.vehicleName.replace("\"", "'")}\"," +
                    "${t.durationSec},${String.format(Locale.US, "%.2f", t.distanceKm)},${String.format(Locale.US, "%.1f", t.avgSpeedKmh)}," +
                    "${t.maxSpeedKmh},${t.maxRpm},${t.maxCoolantC},${String.format(Locale.US, "%.2f", t.minVoltage)},${t.dtcSnapshotCount}"
            )
        }
        sb.appendLine()
        sb.appendLine("[FUEL_FILLUPS]")
        sb.appendLine("timestamp_ms,odometer_km,liters,total_cost")
        fillUps.forEach { f ->
            sb.appendLine("${f.timestampMs},${String.format(Locale.US, "%.0f", f.odometerKm)},${String.format(Locale.US, "%.2f", f.liters)},${String.format(Locale.US, "%.2f", f.totalCost)}")
        }
        sb.appendLine()
        sb.appendLine("[DTCS]")
        sb.appendLine("code,mode,ecu,severity,description")
        payload.dtcs.forEach { d ->
            sb.appendLine("${d.code},${d.category.modeHex},${d.ecuHeader},${d.severity},\"${d.description.replace("\"", "'")}\"")
        }
        sb.appendLine()
        sb.appendLine("[SENSORS_SNAPSHOT]")
        sb.appendLine("pid,name,category,value")
        val imperial = payload.settings.unitSystem == UnitSystem.IMPERIAL
        VehicleCatalog.SENSOR_CATALOG.forEach { item ->
            val v = if (item.pid in payload.telemetry.updatedPids) formatSensorForReport(item.pid, payload.telemetry, imperial) else "N/A"
            sb.appendLine("${item.pid},\"${item.name}\",${item.category},\"$v\"")
        }
        file.writeText(sb.toString())
        return file
    }

    fun exportPeriodJson(context: Context, payload: FullReportPayload): File {
        val trips = filterTripsForPeriod(payload)
        val fillUps = filterFillUpsForPeriod(payload)
        val file = File(exportsDir(context), "apexobd_${payload.period.name.lowercase()}_summary_${slug()}.json")
        val imperial = payload.settings.unitSystem == UnitSystem.IMPERIAL
        val root = JSONObject().apply {
            put("app", "ApexOBD")
            put("period", payload.period.label)
            put("generatedAtMs", payload.generatedAtMs)
            put("attribution", "Vehicle data by VehiclesDB (https://vehiclesdb.com)")
            put("vehicle", JSONObject().apply {
                put("id", payload.profile.id)
                put("name", payload.profile.name)
                put("yearRange", payload.profile.yearRange)
                put("engine", payload.profile.engine)
                put("vin", payload.vehicleInfo.vin)
                put("calibrationId", payload.vehicleInfo.calibrationId)
                put("protocol", payload.vehicleInfo.protocol)
            })
            put("fuel", JSONObject().apply {
                put("ecoScore", payload.fuelStats.ecoScore)
                put("fuelUsedLiters", payload.fuelStats.fuelUsedLiters)
                put("idleFuelLiters", payload.fuelStats.idleFuelLiters)
                put("avgLPer100Km", payload.fuelStats.avgLPer100Km)
                put("fillUpsCount", fillUps.size)
                put("fillUpsTotalCost", fillUps.sumOf { it.totalCost })
            })
            put("batteryTest", JSONObject().apply {
                put("batteryHealth", payload.batteryTest.batteryHealthLabel)
                put("alternatorHealth", payload.batteryTest.alternatorHealthLabel)
                payload.batteryTest.restingVoltage?.let { put("restingV", it.toDouble()) }
                payload.batteryTest.minCrankVoltage?.let { put("minCrankV", it.toDouble()) }
                payload.batteryTest.avgChargeVoltage?.let { put("avgChargeV", it.toDouble()) }
            })
            put("dtcs", JSONArray().apply {
                payload.dtcs.forEach { d ->
                    put(JSONObject().apply {
                        put("code", d.code)
                        put("mode", d.category.modeHex)
                        put("ecu", d.ecuHeader)
                        put("severity", d.severity.name)
                        put("description", d.description)
                    })
                }
            })
            put("trips", JSONArray().apply {
                trips.forEach { t ->
                    put(JSONObject().apply {
                        put("title", t.title)
                        put("startTimeMs", t.startTimeMs)
                        put("durationSec", t.durationSec)
                        put("distanceKm", t.distanceKm)
                        put("maxSpeedKmh", t.maxSpeedKmh)
                        put("maxRpm", t.maxRpm)
                        put("maxCoolantC", t.maxCoolantC)
                        put("minVoltage", t.minVoltage)
                    })
                }
            })
            put("sensors", JSONArray().apply {
                VehicleCatalog.SENSOR_CATALOG.forEach { item ->
                    val isLive = item.pid in payload.telemetry.updatedPids
                    put(JSONObject().apply {
                        put("pid", item.pid)
                        put("name", item.name)
                        put("live", isLive)
                        put("value", if (isLive) formatSensorForReport(item.pid, payload.telemetry, imperial) else "N/A")
                    })
                }
            })
        }
        file.writeText(root.toString(2))
        return file
    }

    private fun formatSensorForReport(pid: String, t: TelemetrySnapshot, imperial: Boolean): String {
        fun fmtTemp(c: Int) = if (imperial) "${(c * 9 / 5) + 32} °F" else "$c °C"
        fun fmtPress(kpa: Int) = if (imperial) String.format(Locale.US, "%.1f psi", kpa * 0.145038f) else "$kpa kPa"
        return when (pid) {
            "010C" -> String.format(Locale.US, "%,d rpm", t.rpm)
            "010D" -> if (imperial) "${(t.speedKmh * 0.621371f).toInt()} mph" else "${t.speedKmh} km/h"
            "0105" -> fmtTemp(t.coolantTempC)
            "0104" -> String.format(Locale.US, "%.0f %%", t.engineLoadPct)
            "0111" -> String.format(Locale.US, "%.0f %%", t.throttlePct)
            "0106" -> String.format(Locale.US, "%+.1f %%", t.stftB1Pct)
            "0107" -> String.format(Locale.US, "%+.1f %%", t.ltftB1Pct)
            "010B" -> fmtPress(t.mapKpa)
            "0110" -> String.format(Locale.US, "%.1f g/s", t.mafGs)
            "010E" -> String.format(Locale.US, "%+.1f °", t.timingAdvanceDeg)
            "010F" -> fmtTemp(t.intakeAirTempC)
            "0114" -> String.format(Locale.US, "%.2f V", t.o2B1S1Voltage)
            "0115" -> String.format(Locale.US, "%.2f V", t.o2B1S2Voltage)
            "0124" -> t.o2B1S1Lambda?.let { l ->
                val v = t.o2B1S1WideVoltage?.let { String.format(Locale.US, " · %.2f V", it) } ?: ""
                String.format(Locale.US, "λ %.3f%s", l, v)
            } ?: "—"
            "0125" -> t.o2B1S2Lambda?.let { l ->
                val v = t.o2B1S2WideVoltage?.let { String.format(Locale.US, " · %.2f V", it) } ?: ""
                String.format(Locale.US, "λ %.3f%s", l, v)
            } ?: "—"
            "0134" -> t.o2B1S1Lambda?.let { l ->
                val ma = t.o2B1S1CurrentMa?.let { String.format(Locale.US, " · %+.2f mA", it) } ?: ""
                String.format(Locale.US, "λ %.3f%s", l, ma)
            } ?: "—"
            "0135" -> t.o2B1S2Lambda?.let { l ->
                val ma = t.o2B1S2CurrentMa?.let { String.format(Locale.US, " · %+.2f mA", it) } ?: ""
                String.format(Locale.US, "λ %.3f%s", l, ma)
            } ?: "—"
            "0142", "ATRV" -> String.format(Locale.US, "%.2f V", t.batteryVoltage)
            "011F" -> "${t.runTimeSec / 60}m ${t.runTimeSec % 60}s"
            "0123" -> fmtPress(t.fuelRailPressureKpa)
            "012C" -> String.format(Locale.US, "%.0f %%", t.commandedEgrPct)
            "012F" -> String.format(Locale.US, "%.0f %%", t.fuelLevelPct)
            "0131" -> if (imperial) "${(t.distanceSinceClearKm * 0.621371f).toInt()} mi" else "${t.distanceSinceClearKm} km"
            "0133" -> fmtPress(t.barometricKpa)
            "0146" -> fmtTemp(t.ambientTempC)
            "015C" -> fmtTemp(t.oilTempC)
            else -> "—"
        }
    }
}
