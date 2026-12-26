package com.example.obd

import com.example.domain.model.DtcCategory
import com.example.domain.model.DtcRecord
import com.example.domain.model.FreezeFrame
import com.example.domain.model.Mode06Result
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.TelemetrySnapshot
import kotlin.math.roundToInt

/**
 * Pure Kotlin OBD-II & ELM327 Protocol Parser.
 *
 * Supports:
 * - AT command cleanup, echo stripping, prompt stripping, and error detection
 * - ISO 15765-4 CAN (11-bit, 500 kbps) header extraction (ATH1: 7E8 / 7E9 / 7EA)
 * - ISO-TP multi-frame reassembly (0x10 First Frame + 0x2X Consecutive Frames)
 * - Mode 01 Live PIDs (RPM, Speed, ECT, Load, STFT/LTFT, MAP, MAF, Throttle, Timing, IAT, O2, Voltage)
 * - Mode 02 Freeze Frame snapshot decoding
 * - Mode 03 / 07 / 0A DTC decoding & Mode 04 clear confirmation
 * - Mode $06 Non-Continuous Monitor MID/TID/UASID decoding (scaling + Pass/Fail)
 * - Mode 09 VIN (09 02), CALID (09 04), and CVN (09 06) ASCII/hex decoding
 */
object ObdProtocolParser {

    sealed class RawStatus {
        data class Ok(val cleaned: String, val frames: List<CanFrame>) : RawStatus()
        data class Error(val reason: String) : RawStatus()
    }

    data class CanFrame(
        val header: String,
        val bytes: List<Int>
    )

    private val ERROR_TOKENS = listOf(
        "UNABLE TO CONNECT",
        "NO DATA",
        "CAN ERROR",
        "BUS INIT: ...ERROR",
        "BUS INIT: ERROR",
        "FB ERROR",
        "BUFFER FULL",
        "STOPPED",
        "ERROR",
        "?"
    )

    /**
     * Strips echoed commands, carriage returns, whitespace, and trailing '>'.
     */
    fun stripResponse(raw: String, sentCommand: String = ""): String {
        val normalizedCmd = sentCommand.replace(" ", "").uppercase()
        return raw
            .replace("\r", "\n")
            .lineSequence()
            .map { it.replace(">", "").trim() }
            .filter { it.isNotEmpty() }
            .filterNot { line ->
                normalizedCmd.isNotEmpty() && line.replace(" ", "").equals(normalizedCmd, ignoreCase = true)
            }
            .filterNot { it.startsWith("SEARCHING", ignoreCase = true) }
            .joinToString("\n")
            .trim()
    }

    /**
     * Detects standard ELM327 error responses.
     */
    fun detectError(cleaned: String): String? {
        if (cleaned.isBlank()) return "Empty response"
        val upper = cleaned.uppercase()
        return ERROR_TOKENS.firstOrNull { token ->
            if (token == "?") upper == "?" else upper.contains(token)
        }
    }

    /**
     * Parses raw hex lines (with optional 3-char 11-bit CAN headers like `7E8`) into CAN frames.
     * Reassembles ISO-TP multi-frame payloads (e.g. `10 14 49 02 01 ...`, `21 ...`, `22 ...`).
     */
    fun parseFrames(raw: String, sentCommand: String = "", expectedHeader: String? = null): RawStatus {
        val cleaned = stripResponse(raw, sentCommand)
        detectError(cleaned)?.let { return RawStatus.Error(it) }

        val grouped = linkedMapOf<String, MutableList<Int>>()
        val isoTpExpectedLength = mutableMapOf<String, Int>()

        for (rawLine in cleaned.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            // Handle headerless ISO-TP multi-frame format from ELM327 v2.1, e.g.
            // `014\r0:490201FFFFFF\r1:FFFFFFFFFFFFFF\r2:FFFFFFFFFFFFFF`
            val indexedMatch = Regex("""^([0-9A-Fa-f])\s*:\s*(.+)$""").matchEntire(trimmed)
            val line = indexedMatch?.groupValues?.get(2)?.trim() ?: trimmed

            val compact = line.replace(" ", "").uppercase()
            if (compact.length < 4 || !compact.all { it in '0'..'9' || it in 'A'..'F' }) continue

            // Detect 11-bit CAN header (3 hex chars) when total length is odd (e.g., 7E804410C1AF8 -> 3 + 10)
            // OR space-separated header `7E8 04 41 0C 1A F8`
            val tokens = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val (header, hexBytes) = if (indexedMatch == null && tokens.size >= 2 && tokens[0].length == 3) {
                tokens[0].uppercase() to tokens.drop(1).flatMap { chunkHexBytes(it) }
            } else if (indexedMatch == null && compact.length >= 5 && compact.length % 2 == 1 &&
                (compact.startsWith("7E") || compact.startsWith("7D"))
            ) {
                compact.substring(0, 3) to chunkHexBytes(compact.substring(3))
            } else {
                (expectedHeader ?: "7E8") to chunkHexBytes(compact)
            }

            if (expectedHeader != null && header != expectedHeader.uppercase()) continue
            if (hexBytes.isEmpty()) continue

            // Check ISO-TP PCI byte when ATH1 header is present
            val hasIsoTpLength = tokens.isNotEmpty() && (
                tokens[0].length == 3 ||
                    (compact.length % 2 == 1 && (compact.startsWith("7E") || compact.startsWith("7D")))
                )

            val bucket = grouped.getOrPut(header) { mutableListOf() }

            if (hasIsoTpLength) {
                val pci = hexBytes[0]
                val pciType = (pci and 0xF0) shr 4
                when (pciType) {
                    0 -> { // Single frame
                        val len = pci and 0x0F
                        val payload = hexBytes.drop(1).take(len)
                        bucket.addAll(payload)
                    }
                    1 -> { // First frame of multi-frame response
                        if (hexBytes.size >= 2) {
                            val totalLen = ((pci and 0x0F) shl 8) or hexBytes[1]
                            isoTpExpectedLength[header] = totalLen
                            bucket.clear()
                            bucket.addAll(hexBytes.drop(2))
                        }
                    }
                    2 -> { // Consecutive frame
                        bucket.addAll(hexBytes.drop(1))
                    }
                    else -> bucket.addAll(hexBytes)
                }
            } else {
                // Headerless payload line (ATS0 / ATH0)
                bucket.addAll(hexBytes)
            }
        }

        val frames = grouped.map { (header, bytes) ->
            val targetLen = isoTpExpectedLength[header]
            val finalBytes = if (targetLen != null && bytes.size > targetLen) {
                bytes.take(targetLen)
            } else {
                bytes
            }
            CanFrame(header = header, bytes = finalBytes)
        }

        return if (frames.isEmpty()) RawStatus.Error("No valid hex frames") else RawStatus.Ok(cleaned, frames)
    }

    private fun chunkHexBytes(hex: String): List<Int> {
        val result = mutableListOf<Int>()
        var i = 0
        while (i + 1 < hex.length) {
            hex.substring(i, i + 2).toIntOrNull(16)?.let { result.add(it) }
            i += 2
        }
        return result
    }

    /**
     * Parses `ATRV` battery voltage response (e.g. "14.1V").
     */
    fun parseAtVoltage(raw: String): Float? {
        val cleaned = stripResponse(raw, "ATRV")
        val match = Regex("""(\d{1,2}\.\d{1,2})""").find(cleaned) ?: return null
        return match.groupValues[1].toFloatOrNull()
    }

    /**
     * Applies a Mode 01 PID response onto an existing [TelemetrySnapshot] and returns the updated copy.
     */
    fun applyMode01Response(
        current: TelemetrySnapshot,
        raw: String,
        sentCommand: String,
        expectedHeader: String = "7E8"
    ): TelemetrySnapshot {
        val parsed = parseFrames(raw, sentCommand, expectedHeader)
        if (parsed !is RawStatus.Ok) return current
        val frame = parsed.frames.firstOrNull() ?: return current
        val b = frame.bytes
        if (b.size < 3 || b[0] != 0x41) return current

        val pid = b[1]
        val pidHex = String.format(java.util.Locale.US, "01%02X", pid)
        val d = b.drop(2)
        val next = when (pid) {
            0x01 -> { // Monitor status (MIL + DTC count)
                val a = d.getOrNull(0) ?: return current
                current.copy(
                    milOn = (a and 0x80) != 0,
                    dtcCount = a and 0x7F,
                    ecuHeader = frame.header,
                    timestampMs = System.currentTimeMillis()
                )
            }
            0x04 -> { // Engine load %
                val a = d.getOrNull(0) ?: return current
                current.copy(engineLoadPct = (a * 100f / 255f), ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x05 -> { // Coolant temp °C
                val a = d.getOrNull(0) ?: return current
                current.copy(coolantTempC = a - 40, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x06 -> { // STFT Bank 1 %
                val a = d.getOrNull(0) ?: return current
                current.copy(stftB1Pct = (a - 128) * 100f / 128f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x07 -> { // LTFT Bank 1 %
                val a = d.getOrNull(0) ?: return current
                current.copy(ltftB1Pct = (a - 128) * 100f / 128f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x0B -> { // MAP kPa & derived boost/vacuum bar relative to 101 kPa sea level
                val a = d.getOrNull(0) ?: return current
                val boost = (a - 101) / 100f
                current.copy(mapKpa = a, boostBar = boost, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x0C -> { // RPM
                val a = d.getOrNull(0) ?: return current
                val c = d.getOrNull(1) ?: return current
                current.copy(rpm = ((a * 256) + c) / 4, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x0D -> { // Speed km/h
                val a = d.getOrNull(0) ?: return current
                current.copy(speedKmh = a, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x0E -> { // Timing advance deg
                val a = d.getOrNull(0) ?: return current
                current.copy(timingAdvanceDeg = (a / 2f) - 64f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x0F -> { // Intake air temp °C
                val a = d.getOrNull(0) ?: return current
                current.copy(intakeAirTempC = a - 40, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x10 -> { // MAF g/s
                val a = d.getOrNull(0) ?: return current
                val c = d.getOrNull(1) ?: return current
                current.copy(mafGs = ((a * 256) + c) / 100f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x11 -> { // Throttle position %
                val a = d.getOrNull(0) ?: return current
                current.copy(throttlePct = a * 100f / 255f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x14 -> { // O2 Sensor B1S1 narrowband voltage (0.000..1.275 V)
                val a = d.getOrNull(0) ?: return current
                val stft = d.getOrNull(1)?.takeIf { it != 0xFF }?.let { (it - 128) * 100f / 128f }
                current.copy(
                    o2B1S1Voltage = a / 200f,
                    stftB1Pct = stft ?: current.stftB1Pct,
                    ecuHeader = frame.header,
                    timestampMs = System.currentTimeMillis()
                )
            }
            0x15 -> { // O2 Sensor B1S2 narrowband voltage (0.000..1.275 V)
                val a = d.getOrNull(0) ?: return current
                current.copy(o2B1S2Voltage = a / 200f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x1F -> { // Run time since engine start (seconds)
                val a = d.getOrNull(0) ?: return current
                val c = d.getOrNull(1) ?: return current
                current.copy(runTimeSec = (a * 256) + c, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x23 -> { // Fuel rail gauge pressure (kPa)
                val a = d.getOrNull(0) ?: return current
                val c = d.getOrNull(1) ?: return current
                current.copy(fuelRailPressureKpa = ((a * 256) + c) * 10, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x24 -> { // Wideband O2 Sensor B1S1 (Fuel-Air Equivalence Ratio + Voltage 0..8 V)
                val a = d.getOrNull(0) ?: return current
                val b2 = d.getOrNull(1) ?: return current
                val c = d.getOrNull(2) ?: return current
                val d2 = d.getOrNull(3) ?: return current
                if (a == 0xFF && b2 == 0xFF && c == 0xFF && d2 == 0xFF) return current
                val lambda = ((a * 256) + b2) * 2f / 65536f
                val wideV = ((c * 256) + d2) * 8f / 65536f
                current.copy(
                    o2B1S1Lambda = lambda,
                    o2B1S1WideVoltage = wideV,
                    ecuHeader = frame.header,
                    timestampMs = System.currentTimeMillis()
                )
            }
            0x25 -> { // Wideband O2 Sensor B1S2 (Fuel-Air Equivalence Ratio + Voltage 0..8 V)
                val a = d.getOrNull(0) ?: return current
                val b2 = d.getOrNull(1) ?: return current
                val c = d.getOrNull(2) ?: return current
                val d2 = d.getOrNull(3) ?: return current
                if (a == 0xFF && b2 == 0xFF && c == 0xFF && d2 == 0xFF) return current
                val lambda = ((a * 256) + b2) * 2f / 65536f
                val wideV = ((c * 256) + d2) * 8f / 65536f
                current.copy(
                    o2B1S2Lambda = lambda,
                    o2B1S2WideVoltage = wideV,
                    ecuHeader = frame.header,
                    timestampMs = System.currentTimeMillis()
                )
            }
            0x2C -> { // Commanded EGR (%)
                val a = d.getOrNull(0) ?: return current
                current.copy(commandedEgrPct = a * 100f / 255f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x2F -> { // Fuel tank level (%)
                val a = d.getOrNull(0) ?: return current
                current.copy(fuelLevelPct = a * 100f / 255f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x31 -> { // Distance traveled since codes cleared (km)
                val a = d.getOrNull(0) ?: return current
                val c = d.getOrNull(1) ?: return current
                current.copy(distanceSinceClearKm = (a * 256) + c, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x33 -> { // Absolute barometric pressure (kPa)
                val a = d.getOrNull(0) ?: return current
                current.copy(barometricKpa = a, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x34 -> { // Wideband O2 Sensor B1S1 (Fuel-Air Equivalence Ratio + Current -128..+128 mA)
                val a = d.getOrNull(0) ?: return current
                val b2 = d.getOrNull(1) ?: return current
                val c = d.getOrNull(2) ?: return current
                val d2 = d.getOrNull(3) ?: return current
                if (a == 0xFF && b2 == 0xFF && c == 0xFF && d2 == 0xFF) return current
                val lambda = ((a * 256) + b2) * 2f / 65536f
                val currentMa = ((c * 256) + d2) / 256f - 128f
                current.copy(
                    o2B1S1Lambda = lambda,
                    o2B1S1CurrentMa = currentMa,
                    ecuHeader = frame.header,
                    timestampMs = System.currentTimeMillis()
                )
            }
            0x35 -> { // Wideband O2 Sensor B1S2 (Fuel-Air Equivalence Ratio + Current -128..+128 mA)
                val a = d.getOrNull(0) ?: return current
                val b2 = d.getOrNull(1) ?: return current
                val c = d.getOrNull(2) ?: return current
                val d2 = d.getOrNull(3) ?: return current
                if (a == 0xFF && b2 == 0xFF && c == 0xFF && d2 == 0xFF) return current
                val lambda = ((a * 256) + b2) * 2f / 65536f
                val currentMa = ((c * 256) + d2) / 256f - 128f
                current.copy(
                    o2B1S2Lambda = lambda,
                    o2B1S2CurrentMa = currentMa,
                    ecuHeader = frame.header,
                    timestampMs = System.currentTimeMillis()
                )
            }
            0x42 -> { // Control module voltage V
                val a = d.getOrNull(0) ?: return current
                val c = d.getOrNull(1) ?: return current
                current.copy(batteryVoltage = ((a * 256) + c) / 1000f, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x46 -> { // Ambient air temp °C
                val a = d.getOrNull(0) ?: return current
                current.copy(ambientTempC = a - 40, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            0x5C -> { // Engine oil temp °C
                val a = d.getOrNull(0) ?: return current
                current.copy(oilTempC = a - 40, ecuHeader = frame.header, timestampMs = System.currentTimeMillis())
            }
            else -> return current
        }
        return next.copy(updatedPids = next.updatedPids + pidHex)
    }

    /**
     * Parses a Mode 01 supported-PIDs bitmask reply (`0100`, `0120`, `0140`).
     * Returns full command strings such as `010C`, `010D`, `0142`.
     */
    fun parseSupportedPids(raw: String, sentCommand: String, basePid: Int): Set<String> {
        val parsed = parseFrames(raw, sentCommand)
        if (parsed !is RawStatus.Ok) return emptySet()
        val b = parsed.frames.firstOrNull()?.bytes ?: return emptySet()
        if (b.size < 6 || b[0] != 0x41 || b[1] != basePid) return emptySet()
        val result = mutableSetOf<String>()
        for (byteIdx in 0..3) {
            val mask = b[2 + byteIdx]
            for (bit in 7 downTo 0) {
                if ((mask and (1 shl bit)) != 0) {
                    val pidNum = basePid + byteIdx * 8 + (8 - bit)
                    result.add(String.format(java.util.Locale.US, "01%02X", pidNum))
                }
            }
        }
        return result
    }

    /**
     * Parses Mode 01 PID 01 I/M Readiness status monitors.
     */
    fun parseReadinessMonitors(raw: String, sentCommand: String = "0101"): List<ReadinessMonitor> {
        val parsed = parseFrames(raw, sentCommand)
        if (parsed !is RawStatus.Ok) return emptyList()
        val b = parsed.frames.firstOrNull()?.bytes ?: return emptyList()
        if (b.size < 6 || b[0] != 0x41 || b[1] != 0x01) return emptyList()

        val byteB = b[3]
        val byteC = b[4]
        val byteD = b[5]

        fun bit(value: Int, pos: Int) = (value and (1 shl pos)) != 0

        return listOf(
            ReadinessMonitor("Misfire", bit(byteB, 0), !bit(byteB, 4), isContinuous = true),
            ReadinessMonitor("Fuel System", bit(byteB, 1), !bit(byteB, 5), isContinuous = true),
            ReadinessMonitor("Components", bit(byteB, 2), !bit(byteB, 6), isContinuous = true),
            ReadinessMonitor("Catalyst", bit(byteC, 0), !bit(byteD, 0)),
            ReadinessMonitor("Heated Catalyst", bit(byteC, 1), !bit(byteD, 1)),
            ReadinessMonitor("EVAP System", bit(byteC, 2), !bit(byteD, 2)),
            ReadinessMonitor("Secondary Air", bit(byteC, 3), !bit(byteD, 3)),
            ReadinessMonitor("O2 Sensor", bit(byteC, 5), !bit(byteD, 5)),
            ReadinessMonitor("O2 Heater", bit(byteC, 6), !bit(byteD, 6)),
            ReadinessMonitor("EGR / VVT", bit(byteC, 7), !bit(byteD, 7))
        )
    }

    /**
     * Decodes Mode 03 (0x43), Mode 07 (0x47), and Mode 0A (0x4A) trouble codes.
     */
    fun parseDtcs(raw: String, category: DtcCategory): List<DtcRecord> {
        val parsed = parseFrames(raw, category.modeHex)
        if (parsed !is RawStatus.Ok) return emptyList()

        val expectedReply = when (category) {
            DtcCategory.STORED -> 0x43
            DtcCategory.PENDING -> 0x47
            DtcCategory.PERMANENT -> 0x4A
        }

        val results = mutableListOf<DtcRecord>()
        for (frame in parsed.frames) {
            val b = frame.bytes
            if (b.isEmpty() || b[0] != expectedReply) continue
            // CAN ISO 15765-4 includes a count byte at index 1; fallback cleanly if even length
            val dataStart = if (b.size >= 2 && (b.size - 2) % 2 == 0) 2 else 1
            var i = dataStart
            while (i + 1 < b.size) {
                val msb = b[i]
                val lsb = b[i + 1]
                if (msb != 0 || lsb != 0) {
                    val code = decodeDtcPair(msb, lsb)
                    val info = DtcDictionary.lookup(code)
                    results.add(
                        DtcRecord(
                            code = code,
                            description = info.description,
                            category = category,
                            severity = info.severity,
                            ecuHeader = frame.header,
                            possibleCauses = info.possibleCauses
                        )
                    )
                }
                i += 2
            }
        }
        return results.distinctBy { "${it.ecuHeader}:${it.category}:${it.code}" }
    }

    fun decodeDtcPair(msb: Int, lsb: Int): String {
        val prefix = when ((msb and 0xC0) shr 6) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val d2 = (msb and 0x30) shr 4
        val d3 = msb and 0x0F
        val d4 = (lsb and 0xF0) shr 4
        val d5 = lsb and 0x0F
        return "$prefix$d2${d3.toString(16).uppercase()}${d4.toString(16).uppercase()}${d5.toString(16).uppercase()}"
    }

    /**
     * Checks whether a Mode 04 clear-codes response succeeded (0x44).
     */
    fun isClearCodesSuccess(raw: String): Boolean {
        val parsed = parseFrames(raw, "04")
        return parsed is RawStatus.Ok && parsed.frames.any { it.bytes.firstOrNull() == 0x44 }
    }

    /**
     * Parses a Mode 02 Freeze Frame DTC trigger (`02 02 00`).
     */
    fun parseFreezeFrameDtc(raw: String): String? {
        val parsed = parseFrames(raw, "020200")
        if (parsed !is RawStatus.Ok) return null
        val b = parsed.frames.firstOrNull()?.bytes ?: return null
        if (b.size < 5 || b[0] != 0x42 || b[1] != 0x02) return null
        val msb = b[3]
        val lsb = b[4]
        return if (msb == 0 && lsb == 0) null else decodeDtcPair(msb, lsb)
    }

    /**
     * Helper to build a FreezeFrame snapshot from individual Mode 02 replies.
     */
    fun parseFreezeFrameValue(raw: String, expectedPid: Int): List<Int>? {
        val parsed = parseFrames(raw)
        if (parsed !is RawStatus.Ok) return null
        val b = parsed.frames.firstOrNull()?.bytes ?: return null
        if (b.size < 4 || b[0] != 0x42 || b[1] != expectedPid) return null
        return b.drop(3) // skip 0x42, PID, frameNum (0x00)
    }

    fun buildFreezeFrame(
        dtcCode: String,
        rpmRaw: String,
        speedRaw: String,
        coolantRaw: String,
        loadRaw: String,
        stftRaw: String,
        ltftRaw: String,
        mapRaw: String,
        throttleRaw: String,
        timingRaw: String
    ): FreezeFrame {
        val rpm = parseFreezeFrameValue(rpmRaw, 0x0C)?.let { ((it[0] * 256) + it.getOrElse(1) { 0 }) / 4 } ?: 0
        val speed = parseFreezeFrameValue(speedRaw, 0x0D)?.firstOrNull() ?: 0
        val coolant = parseFreezeFrameValue(coolantRaw, 0x05)?.firstOrNull()?.minus(40) ?: 0
        val load = parseFreezeFrameValue(loadRaw, 0x04)?.firstOrNull()?.let { it * 100f / 255f } ?: 0f
        val stft = parseFreezeFrameValue(stftRaw, 0x06)?.firstOrNull()?.let { (it - 128) * 100f / 128f } ?: 0f
        val ltft = parseFreezeFrameValue(ltftRaw, 0x07)?.firstOrNull()?.let { (it - 128) * 100f / 128f } ?: 0f
        val map = parseFreezeFrameValue(mapRaw, 0x0B)?.firstOrNull() ?: 0
        val throttle = parseFreezeFrameValue(throttleRaw, 0x11)?.firstOrNull()?.let { it * 100f / 255f } ?: 0f
        val timing = parseFreezeFrameValue(timingRaw, 0x0E)?.firstOrNull()?.let { (it / 2f) - 64f } ?: 0f
        return FreezeFrame(
            dtcCode = dtcCode,
            rpm = rpm,
            speedKmh = speed,
            coolantTempC = coolant,
            engineLoadPct = load,
            stftB1Pct = stft,
            ltftB1Pct = ltft,
            mapKpa = map,
            throttlePct = throttle,
            timingAdvanceDeg = timing
        )
    }

    /**
     * Parses SAE J1979 Mode $06 (ISO 15765-4 CAN 11-bit) Non-Continuous Monitor test results.
     * Each 9-byte record after `0x46` encodes:
     * [MID, TID, UASID, ValHi, ValLo, MinHi, MinLo, MaxHi, MaxLo]
     */
    fun parseMode06(raw: String, sentCommand: String = "06"): List<Mode06Result> {
        val parsed = parseFrames(raw, sentCommand)
        if (parsed !is RawStatus.Ok) return emptyList()

        val results = mutableListOf<Mode06Result>()
        for (frame in parsed.frames) {
            val b = frame.bytes
            if (b.isEmpty() || b[0] != 0x46) continue
            var i = 1
            while (i + 8 < b.size) {
                val mid = b[i]
                val tid = b[i + 1]
                val uasid = b[i + 2]
                val rawVal = (b[i + 3] shl 8) or b[i + 4]
                val rawMin = (b[i + 5] shl 8) or b[i + 6]
                val rawMax = (b[i + 7] shl 8) or b[i + 8]

                val (scaledVal, scaledMin, scaledMax, unit) = scaleUasid(uasid, rawVal, rawMin, rawMax)
                val passed = scaledVal in scaledMin..scaledMax

                results.add(
                    Mode06Result(
                        ecuHeader = frame.header,
                        mid = mid,
                        midName = DtcDictionary.midName(mid),
                        tid = tid,
                        tidName = DtcDictionary.tidName(tid),
                        uasid = uasid,
                        rawValue = rawVal,
                        rawMin = rawMin,
                        rawMax = rawMax,
                        value = (scaledVal * 1000.0).roundToInt() / 1000.0,
                        minLimit = (scaledMin * 1000.0).roundToInt() / 1000.0,
                        maxLimit = (scaledMax * 1000.0).roundToInt() / 1000.0,
                        unit = unit,
                        passed = passed
                    )
                )
                i += 9
            }
        }
        return results
    }

    private data class ScaledTriple(val value: Double, val min: Double, val max: Double, val unit: String)

    /**
     * Common SAE J1979 Annex E Unit And Scaling IDs (UASID).
     */
    private fun scaleUasid(uasid: Int, rawVal: Int, rawMin: Int, rawMax: Int): ScaledTriple {
        fun signed16(v: Int): Int = if (v and 0x8000 != 0) v - 0x10000 else v
        return when (uasid) {
            0x01 -> ScaledTriple(rawVal * 1.0, rawMin * 1.0, rawMax * 1.0, "cnt")
            0x04 -> ScaledTriple(rawVal * 0.001, rawMin * 0.001, rawMax * 0.001, "V")
            0x0A -> ScaledTriple(rawVal * 0.122, rawMin * 0.122, rawMax * 0.122, "mV")
            0x0B -> ScaledTriple(rawVal * 0.001, rawMin * 0.001, rawMax * 0.001, "V")
            0x10 -> ScaledTriple(rawVal * 1.0, rawMin * 1.0, rawMax * 1.0, "ms")
            0x11 -> ScaledTriple(rawVal * 100.0, rawMin * 100.0, rawMax * 100.0, "ms")
            0x14 -> ScaledTriple(rawVal * 0.01, rawMin * 0.01, rawMax * 0.01, "ratio")
            0x15 -> ScaledTriple(rawVal * 0.001, rawMin * 0.001, rawMax * 0.001, "ratio")
            0x16 -> ScaledTriple(rawVal * 0.1, rawMin * 0.1, rawMax * 0.1, "°C")
            0x24 -> ScaledTriple(rawVal * 1.0, rawMin * 1.0, rawMax * 1.0, "cnt")
            0x28 -> ScaledTriple(rawVal * 0.1, rawMin * 0.1, rawMax * 0.1, "kPa")
            0x29 -> ScaledTriple(rawVal * 0.01, rawMin * 0.01, rawMax * 0.01, "kPa")
            0x2B -> ScaledTriple(rawVal * 1.0, rawMin * 1.0, rawMax * 1.0, "switch")
            0x81 -> ScaledTriple(signed16(rawVal) * 0.01, signed16(rawMin) * 0.01, signed16(rawMax) * 0.01, "%")
            0x8B -> ScaledTriple(signed16(rawVal) * 0.001, signed16(rawMin) * 0.001, signed16(rawMax) * 0.001, "V")
            0x96 -> ScaledTriple(signed16(rawVal) * 0.1 - 40.0, signed16(rawMin) * 0.1 - 40.0, signed16(rawMax) * 0.1 - 40.0, "°C")
            0x9D -> ScaledTriple(signed16(rawVal) * 0.01, signed16(rawMin) * 0.01, signed16(rawMax) * 0.01, "°")
            else -> ScaledTriple(rawVal * 1.0, rawMin * 1.0, rawMax * 1.0, "raw")
        }
    }

    /**
     * Parses Mode 09 ASCII responses (`09 02` VIN, `09 04` Calibration ID).
     */
    fun parseMode09Ascii(raw: String, sentCommand: String, expectedPid: Int): String? {
        val parsed = parseFrames(raw, sentCommand)
        if (parsed !is RawStatus.Ok) return null
        val b = parsed.frames.firstOrNull()?.bytes ?: return null
        if (b.size < 4 || b[0] != 0x49 || b[1] != expectedPid) return null
        val ascii = b.drop(3) // skip 0x49, PID, message count
            .filter { it in 0x20..0x7E }
            .map { it.toChar() }
            .joinToString("")
            .trim()
        return ascii.ifEmpty { null }
    }

    /**
     * Parses Mode 09 PID 06 Calibration Verification Number (CVN) as uppercase hex string.
     */
    fun parseMode09Cvn(raw: String): String? {
        val parsed = parseFrames(raw, "0906")
        if (parsed !is RawStatus.Ok) return null
        val b = parsed.frames.firstOrNull()?.bytes ?: return null
        if (b.size < 7 || b[0] != 0x49 || b[1] != 0x06) return null
        return b.drop(3).take(4).joinToString("") { it.toString(16).uppercase().padStart(2, '0') }
    }
}
