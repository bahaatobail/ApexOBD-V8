package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import com.example.domain.model.DtcRecord
import com.example.domain.model.FreezeFrame
import com.example.domain.model.Mode06Result
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TripRecord
import com.example.domain.model.VehicleInfo
import com.example.domain.model.VehicleProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates real CSV, JSON, and native PDF Diagnostic Health Reports and launches
 * Android's system share sheet via FileProvider.
 */
object ExportManager {

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun timestampSlug(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun exportTripCsv(context: Context, trip: TripRecord): File {
        val file = File(exportsDir(context), "apexobd_trip_${timestampSlug()}.csv")
        val sb = StringBuilder()
        sb.appendLine("# ApexOBD Trip Log")
        sb.appendLine("# Vehicle,${trip.vehicleName}")
        sb.appendLine("# Title,${trip.title}")
        sb.appendLine("# DurationSec,${trip.durationSec},DistanceKm,${String.format(Locale.US, "%.2f", trip.distanceKm)},MaxSpeedKmh,${trip.maxSpeedKmh},MaxRpm,${trip.maxRpm},MaxCoolantC,${trip.maxCoolantC}")
        sb.appendLine("timestamp_ms,rpm,speed_kmh,coolant_c,load_pct,stft_pct,ltft_pct,o2_b1s1_v,o2_b1s2_v")
        runCatching {
            val arr = JSONArray(trip.samplesJson)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                sb.appendLine(
                    "${o.optLong("t")},${o.optInt("rpm")},${o.optInt("spd")},${o.optInt("ect")}," +
                        "${o.optDouble("load")},${o.optDouble("stft")},${o.optDouble("ltft")}," +
                        "${o.optDouble("o2s1")},${o.optDouble("o2s2")}"
                )
            }
        }
        file.writeText(sb.toString())
        return file
    }

    fun exportTripJson(context: Context, trip: TripRecord): File {
        val file = File(exportsDir(context), "apexobd_trip_${timestampSlug()}.json")
        val root = JSONObject().apply {
            put("app", "ApexOBD")
            put("title", trip.title)
            put("vehicle", trip.vehicleName)
            put("startTimeMs", trip.startTimeMs)
            put("endTimeMs", trip.endTimeMs)
            put("durationSec", trip.durationSec)
            put("distanceKm", trip.distanceKm)
            put("avgSpeedKmh", trip.avgSpeedKmh)
            put("maxSpeedKmh", trip.maxSpeedKmh)
            put("maxRpm", trip.maxRpm)
            put("maxCoolantC", trip.maxCoolantC)
            put("minVoltage", trip.minVoltage)
            put("dtcCount", trip.dtcSnapshotCount)
            trip.zeroToHundredSec?.let { put("zeroToHundredSec", it.toDouble()) }
            trip.quarterMileSec?.let { put("quarterMileSec", it.toDouble()) }
            put("samples", runCatching { JSONArray(trip.samplesJson) }.getOrElse { JSONArray() })
        }
        file.writeText(root.toString(2))
        return file
    }

    fun exportDiagnosticPdf(
        context: Context,
        profile: VehicleProfile,
        info: VehicleInfo,
        telemetry: TelemetrySnapshot,
        dtcs: List<DtcRecord>,
        freezeFrame: FreezeFrame?,
        readiness: List<ReadinessMonitor>,
        mode06: List<Mode06Result>
    ): File {
        val file = File(exportsDir(context), "apexobd_health_report_${timestampSlug()}.pdf")
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 points
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val bgPaint = Paint().apply { color = "#141618".toColorInt() }
        val cardPaint = Paint().apply { color = "#212529".toColorInt() }
        val accentPaint = Paint().apply { color = "#38BDF8".toColorInt(); strokeWidth = 2f }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#38BDF8".toColorInt()
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#F1F5F9".toColorInt()
            textSize = 10f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#94A3B8".toColorInt()
            textSize = 9f
        }
        val passPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#34D399".toColorInt()
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val failPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#F59E0B".toColorInt()
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#FBBF24".toColorInt()
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        // Background
        canvas.drawRect(0f, 0f, 595f, 842f, bgPaint)

        // Header band
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        canvas.drawRect(32f, 30f, 563f, 92f, cardPaint)
        canvas.drawLine(32f, 92f, 563f, 92f, accentPaint)
        canvas.drawText("ApexOBD Diagnostic Health Report", 48f, 58f, titlePaint)
        canvas.drawText("${profile.yearRange} ${profile.name}  ·  ${profile.engine}  ·  $dateStr", 48f, 78f, mutedPaint)

        var y = 118f
        // Vehicle & Protocol block
        canvas.drawText("VEHICLE & ECU IDENTIFICATION", 36f, y, sectionPaint)
        y += 16f
        canvas.drawText("VIN: ${info.vin}    CALID: ${info.calibrationId}    CVN: ${info.cvn}", 36f, y, bodyPaint)
        y += 14f
        canvas.drawText("Protocol: ${info.protocol}    Active ECU: ${info.ecuName}", 36f, y, mutedPaint)
        y += 22f

        // Live snapshot summary
        canvas.drawText("LIVE TELEMETRY SNAPSHOT", 36f, y, sectionPaint)
        y += 16f
        canvas.drawText(
            "RPM: ${telemetry.rpm}   Speed: ${telemetry.speedKmh} km/h   Coolant: ${telemetry.coolantTempC} °C   " +
                "Load: ${String.format(Locale.US, "%.1f%%", telemetry.engineLoadPct)}   Voltage: ${String.format(Locale.US, "%.2f V", telemetry.batteryVoltage)}",
            36f, y, bodyPaint
        )
        y += 14f
        canvas.drawText(
            "STFT B1: ${String.format(Locale.US, "%+.1f%%", telemetry.stftB1Pct)}   " +
                "LTFT B1: ${String.format(Locale.US, "%+.1f%%", telemetry.ltftB1Pct)}   " +
                "MAP: ${telemetry.mapKpa} kPa   MAF: ${String.format(Locale.US, "%.1f g/s", telemetry.mafGs)}",
            36f, y, bodyPaint
        )
        y += 24f

        // Trouble codes
        canvas.drawText("DIAGNOSTIC TROUBLE CODES (${dtcs.size})", 36f, y, sectionPaint)
        y += 16f
        if (dtcs.isEmpty()) {
            canvas.drawText("No active, pending, or permanent DTCs reported.", 36f, y, passPaint)
            y += 16f
        } else {
            dtcs.take(8).forEach { dtc ->
                val p = when (dtc.severity) {
                    com.example.domain.model.DtcSeverity.CRITICAL -> failPaint
                    com.example.domain.model.DtcSeverity.WARNING -> warnPaint
                    else -> bodyPaint
                }
                canvas.drawText("${dtc.code} [${dtc.ecuHeader}] (${dtc.category.modeHex})", 36f, y, p)
                canvas.drawText(dtc.description.take(66), 165f, y, bodyPaint)
                y += 15f
            }
        }
        y += 12f

        // Freeze frame
        if (freezeFrame != null) {
            canvas.drawText("FREEZE FRAME SNAPSHOT (${freezeFrame.dtcCode})", 36f, y, sectionPaint)
            y += 16f
            canvas.drawText(
                "RPM: ${freezeFrame.rpm}   Speed: ${freezeFrame.speedKmh} km/h   ECT: ${freezeFrame.coolantTempC} °C   " +
                    "Load: ${String.format(Locale.US, "%.1f%%", freezeFrame.engineLoadPct)}   " +
                    "STFT: ${String.format(Locale.US, "%+.1f%%", freezeFrame.stftB1Pct)}   " +
                    "LTFT: ${String.format(Locale.US, "%+.1f%%", freezeFrame.ltftB1Pct)}",
                36f, y, bodyPaint
            )
            y += 24f
        }

        // I/M Readiness
        canvas.drawText("I/M READINESS MONITORS", 36f, y, sectionPaint)
        y += 16f
        readiness.filter { it.supported }.chunked(2).forEach { row ->
            row.forEachIndexed { idx, m ->
                val x = if (idx == 0) 36f else 305f
                val badge = if (m.complete) "READY" else "INCOMPLETE"
                canvas.drawText(m.name, x, y, bodyPaint)
                canvas.drawText(badge, x + 135f, y, if (m.complete) passPaint else warnPaint)
            }
            y += 15f
        }
        y += 12f

        // Mode $06 results
        canvas.drawText("MODE $06 NON-CONTINUOUS MONITORS (${mode06.size})", 36f, y, sectionPaint)
        y += 16f
        canvas.drawText("MID / TID", 36f, y, mutedPaint)
        canvas.drawText("MONITOR", 110f, y, mutedPaint)
        canvas.drawText("VALUE", 355f, y, mutedPaint)
        canvas.drawText("LIMITS", 425f, y, mutedPaint)
        canvas.drawText("STATUS", 520f, y, mutedPaint)
        y += 14f
        mode06.take(14).forEach { m ->
            val idLabel = String.format(Locale.US, "%02X/%02X", m.mid, m.tid)
            canvas.drawText(idLabel, 36f, y, bodyPaint)
            canvas.drawText("${m.midName.take(28)} · ${m.tidName.take(16)}", 110f, y, mutedPaint)
            canvas.drawText(String.format(Locale.US, "%.2f %s", m.value, m.unit), 355f, y, bodyPaint)
            canvas.drawText(String.format(Locale.US, "%.2f–%.2f", m.minLimit, m.maxLimit), 425f, y, mutedPaint)
            canvas.drawText(if (m.passed) "PASS" else "FAIL", 520f, y, if (m.passed) passPaint else failPaint)
            y += 14f
        }

        // Footer
        canvas.drawText("Generated locally by ApexOBD Automotive Diagnostics · Offline Report", 36f, 815f, mutedPaint)

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
