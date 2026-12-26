package com.example.obd

import com.example.domain.model.SimDriveMode
import com.example.domain.model.TransportType
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/**
 * High-fidelity synthetic ELM327 v2.1 + ISO 15765-4 CAN (11-bit, 500 kbps) ECU simulator
 * modeled after a 2010–2015 Hyundai ix35 LM 2.0 / 2.4 MPI (ECM 0x7E8, TCM 0x7E9, SCM 0x7EA).
 *
 * Returns real hex frames with `ATH1` CAN headers so the entire UI exercises
 * the real [ObdProtocolParser] end-to-end without physical hardware.
 */
class MockObdTransport : ObdTransport {
    override val type: TransportType = TransportType.SIMULATOR
    override val displayName: String = "ELM327 v2.1 Demo Simulator"

    @Volatile
    override var isConnected: Boolean = false
        private set

    @Volatile
    var driveMode: SimDriveMode = SimDriveMode.AUTO_CYCLE

    @Volatile
    private var showHeaders = false

    @Volatile
    private var activeTxHeader = "7E0"

    @Volatile
    private var simStartMs = System.currentTimeMillis()

    @Volatile
    private var activeDtcs = mutableListOf(0x0420) // P0420 catalyst efficiency

    @Volatile
    private var pendingDtcs = mutableListOf(0x0171) // P0171 system too lean

    private val permanentDtcs = listOf(0x0300) // P0300 permanent record

    // Smooth physics state
    private var simSpeedKmh = 0.0
    private var simRpm = 780.0
    private var simCoolant = 76.0
    private var simThrottle = 12.0
    private var simLoad = 24.0
    private var simLastUpdateMs = System.currentTimeMillis()
    private var wotStartMs = 0L

    override suspend fun connect(endpoint: String): Result<Unit> {
        delay(220.milliseconds)
        simStartMs = System.currentTimeMillis()
        simLastUpdateMs = simStartMs
        isConnected = true
        return Result.success(Unit)
    }

    override suspend fun disconnect() {
        isConnected = false
    }

    fun triggerWotPull() {
        simSpeedKmh = 0.0
        simRpm = 880.0
        wotStartMs = System.currentTimeMillis()
        driveMode = SimDriveMode.WOT_PULL
    }

    fun injectSampleFault() {
        if (!activeDtcs.contains(0x0301)) activeDtcs.add(0x0301)
        if (!pendingDtcs.contains(0x0133)) pendingDtcs.add(0x0133)
    }

    override suspend fun sendCommand(command: String, timeoutMs: Long): String {
        if (!isConnected) return "UNABLE TO CONNECT\r>"
        val cmd = command.replace(" ", "").uppercase(Locale.US)
        delay(12.milliseconds) // realistic CAN bus round-trip latency

        stepPhysics()

        val reply = when {
            cmd == "ATZ" -> "ELM327 v2.1"
            cmd == "ATE0" || cmd == "ATL0" || cmd == "ATS0" || cmd == "ATSP0" || cmd == "ATSP6" -> "OK"
            cmd == "ATH1" -> {
                showHeaders = true
                "OK"
            }
            cmd == "ATH0" -> {
                showHeaders = false
                "OK"
            }
            cmd.startsWith("ATSH") && cmd.length >= 7 -> {
                activeTxHeader = cmd.substring(4, 7)
                "OK"
            }
            cmd == "ATDP" -> "ISO 15765-4 (CAN 11/500)"
            cmd == "ATDPN" -> "A6"
            cmd == "ATRV" -> String.format(Locale.US, "%.1fV", computeBatteryVoltage())

            // Mode 01 Live PIDs (Byte C 0xB8 includes 0111, 0113, 0114, 0115)
            cmd == "0100" -> formatSingleFrame(activeRxHeader(), "41 00 BE 3F B8 13")
            cmd == "0101" -> {
                val milBit = if (activeDtcs.isNotEmpty()) 0x80 else 0x00
                val count = activeDtcs.size and 0x7F
                val a = milBit or count
                // Byte B = 0x07 (misfire/fuel/comp supported, all complete)
                // Byte C = 0x65 (cat, evap, O2, O2 heater supported)
                // Byte D = 0x00 (all complete except catalyst pending if P0420 active)
                val d = if (activeDtcs.contains(0x0420)) 0x01 else 0x00
                formatSingleFrame(activeRxHeader(), String.format(Locale.US, "41 01 %02X 07 E5 %02X", a, d))
            }
            cmd == "0104" -> formatPid1Byte(0x04, (simLoad * 255.0 / 100.0).toInt().coerceIn(0, 255))
            cmd == "0105" -> formatPid1Byte(0x05, (simCoolant + 40.0).toInt().coerceIn(0, 255))
            cmd == "0106" -> {
                val stft = computeStft()
                formatPid1Byte(0x06, (stft * 128.0 / 100.0 + 128.0).toInt().coerceIn(0, 255))
            }
            cmd == "0107" -> {
                val ltft = if (pendingDtcs.contains(0x0171)) 9.4 else 2.3
                formatPid1Byte(0x07, (ltft * 128.0 / 100.0 + 128.0).toInt().coerceIn(0, 255))
            }
            cmd == "010B" -> {
                val map = (28.0 + simLoad * 0.72).toInt().coerceIn(24, 104)
                formatPid1Byte(0x0B, map)
            }
            cmd == "010C" -> {
                val raw = (simRpm * 4.0).toInt().coerceIn(0, 65535)
                formatPid2Byte(0x0C, raw)
            }
            cmd == "010D" -> formatPid1Byte(0x0D, simSpeedKmh.toInt().coerceIn(0, 255))
            cmd == "010E" -> {
                val timing = (12.0 + (simRpm / 1000.0) * 4.8 - simLoad * 0.14).coerceIn(4.0, 38.0)
                formatPid1Byte(0x0E, ((timing + 64.0) * 2.0).toInt().coerceIn(0, 255))
            }
            cmd == "010F" -> {
                val iat = (28.0 + (simCoolant - 70.0).coerceAtLeast(0.0) * 0.25).toInt()
                formatPid1Byte(0x0F, (iat + 40).coerceIn(0, 255))
            }
            cmd == "0110" -> {
                val maf = (2.8 + (simRpm / 6500.0) * (simLoad / 100.0) * 145.0)
                formatPid2Byte(0x10, (maf * 100.0).toInt().coerceIn(0, 65535))
            }
            cmd == "0111" -> formatPid1Byte(0x11, (simThrottle * 255.0 / 100.0).toInt().coerceIn(0, 255))
            cmd == "0114" -> {
                val t = (System.currentTimeMillis() - simStartMs) / 1000.0
                val o2v = (0.48 + 0.36 * sin(t * 4.6)).coerceIn(0.08, 0.90)
                val stftByte = (computeStft() * 128.0 / 100.0 + 128.0).toInt().coerceIn(0, 255)
                formatSingleFrame(
                    activeRxHeader(),
                    String.format(Locale.US, "41 14 %02X %02X", (o2v * 200).toInt(), stftByte)
                )
            }
            cmd == "0115" -> {
                val t = (System.currentTimeMillis() - simStartMs) / 1000.0
                val o2Rear = if (activeDtcs.contains(0x0420)) {
                    (0.54 + 0.22 * sin(t * 2.9)).coerceIn(0.20, 0.85) // catalyst degraded oscillation
                } else {
                    (0.67 + 0.03 * sin(t * 0.8)).coerceIn(0.55, 0.78) // healthy flatline
                }
                formatSingleFrame(
                    activeRxHeader(),
                    String.format(Locale.US, "41 15 %02X FF", (o2Rear * 200).toInt())
                )
            }
            cmd == "011F" -> {
                val secs = ((System.currentTimeMillis() - simStartMs) / 1000L).toInt().coerceAtLeast(1)
                formatPid2Byte(0x1F, secs)
            }
            cmd == "0120" -> formatSingleFrame(activeRxHeader(), "41 20 A0 13 20 01")
            cmd == "0123" -> {
                val railKpa = (3200 + (simLoad * 95.0)).toInt()
                formatPid2Byte(0x23, railKpa / 10)
            }
            cmd == "012C" -> formatPid1Byte(0x2C, (18.0 + simLoad * 0.25).toInt().coerceIn(0, 255))
            cmd == "012F" -> formatPid1Byte(0x2F, (64.0 * 255.0 / 100.0).toInt())
            cmd == "0131" -> formatPid2Byte(0x31, 1482)
            cmd == "0133" -> formatPid1Byte(0x33, 101)
            cmd == "0140" -> formatSingleFrame(activeRxHeader(), "41 40 44 00 00 10")
            cmd == "0142" -> {
                val mv = (computeBatteryVoltage() * 1000f).toInt()
                formatPid2Byte(0x42, mv)
            }
            cmd == "0146" -> formatPid1Byte(0x46, 24 + 40)
            cmd == "015C" -> formatPid1Byte(0x5C, (simCoolant + 7.0 + 40.0).toInt().coerceIn(0, 255))

            // Mode 02 Freeze Frame (captured at P0420 event)
            cmd == "020200" -> {
                if (activeDtcs.isEmpty()) "NO DATA"
                else formatSingleFrame(activeRxHeader(), String.format(Locale.US, "42 02 00 %02X %02X", (activeDtcs[0] shr 8) and 0xFF, activeDtcs[0] and 0xFF))
            }
            cmd == "020C00" -> formatSingleFrame(activeRxHeader(), "42 0C 00 26 20") // 2440 rpm
            cmd == "020D00" -> formatSingleFrame(activeRxHeader(), "42 0D 00 4C")    // 76 km/h
            cmd == "020500" -> formatSingleFrame(activeRxHeader(), "42 05 00 84")    // 92 °C
            cmd == "020400" -> formatSingleFrame(activeRxHeader(), "42 04 00 87")    // 52.9%
            cmd == "020600" -> formatSingleFrame(activeRxHeader(), "42 06 00 8C")    // +9.4%
            cmd == "020700" -> formatSingleFrame(activeRxHeader(), "42 07 00 89")    // +7.0%
            cmd == "020B00" -> formatSingleFrame(activeRxHeader(), "42 0B 00 44")    // 68 kPa
            cmd == "021100" -> formatSingleFrame(activeRxHeader(), "42 11 00 4D")    // 30.2%
            cmd == "020E00" -> formatSingleFrame(activeRxHeader(), "42 0E 00 A6")    // +19.0°

            // Mode 03 / 07 / 0A DTCs
            cmd == "03" -> buildDtcFrame(0x43, if (activeTxHeader == "7E1") listOf(0x0741) else activeDtcs)
            cmd == "07" -> buildDtcFrame(0x47, if (activeTxHeader == "7E1") emptyList() else pendingDtcs)
            cmd == "0A" -> buildDtcFrame(0x4A, if (activeTxHeader == "7E1") emptyList() else permanentDtcs)
            cmd == "04" -> {
                activeDtcs.clear()
                pendingDtcs.clear()
                formatSingleFrame(activeRxHeader(), "44")
            }

            // Mode $06 Non-Continuous Monitors
            cmd == "06" || cmd == "0600" || cmd == "0601" || cmd == "0621" -> buildMode06Response()

            // Mode 09 Vehicle Info (Hyundai ix35 LM synthetic VIN & CALID)
            cmd == "0902" -> buildAsciiMultiFrame(0x02, "KMHJT81BDCU123456")
            cmd == "0904" -> buildAsciiMultiFrame(0x04, "LM20MP14K8A2")
            cmd == "0906" -> formatSingleFrame(activeRxHeader(), "49 06 01 A8 4F 2C 91")

            else -> "NO DATA"
        }

        return "$reply\r>"
    }

    private fun activeRxHeader(): String = when (activeTxHeader) {
        "7E1" -> "7E9"
        "7E2" -> "7EA"
        else -> "7E8"
    }

    private fun formatPid1Byte(pid: Int, a: Int): String {
        return formatSingleFrame(activeRxHeader(), String.format(Locale.US, "41 %02X %02X", pid, a))
    }

    private fun formatPid2Byte(pid: Int, value: Int): String {
        val a = (value shr 8) and 0xFF
        val b = value and 0xFF
        return formatSingleFrame(activeRxHeader(), String.format(Locale.US, "41 %02X %02X %02X", pid, a, b))
    }

    private fun formatSingleFrame(header: String, payloadHex: String): String {
        if (!showHeaders) return payloadHex
        val byteCount = payloadHex.split(" ").count { it.isNotBlank() }
        return String.format(Locale.US, "%s %02X %s", header, byteCount, payloadHex)
    }

    private fun buildDtcFrame(serviceReply: Int, dtcs: List<Int>): String {
        val bytes = mutableListOf(serviceReply, dtcs.size)
        if (dtcs.isEmpty()) {
            bytes.add(0x00)
            bytes.add(0x00)
        } else {
            dtcs.forEach { dtc ->
                bytes.add((dtc shr 8) and 0xFF)
                bytes.add(dtc and 0xFF)
            }
        }
        return formatIsoTpPayload(activeRxHeader(), bytes)
    }

    private fun buildMode06Response(): String {
        val rx = activeRxHeader()
        val catVal = if (activeDtcs.contains(0x0420)) 0x0024 else 0x006A // 0.36 fail vs 1.06 pass (ratio 0.01)
        val records = if (activeTxHeader == "7E1") {
            // TCM (0x7E9) synthetic checks
            listOf(
                listOf(0x35, 0x85, 0x14, 0x00, 0x18, 0x00, 0x00, 0x00, 0x50) // VVT/Shift ratio PASS
            )
        } else {
            listOf(
                // O2 B1S1 Rich-to-Lean Switch Time (UASID 0x10 = ms, 42 ms, limit 0..120 ms) -> PASS
                listOf(0x01, 0x05, 0x10, 0x00, 0x2A, 0x00, 0x00, 0x00, 0x78),
                // O2 B1S1 Min Voltage (UASID 0x0B = V*0.001, 0.088V, limit 0.000..0.250V) -> PASS
                listOf(0x01, 0x07, 0x0B, 0x00, 0x58, 0x00, 0x00, 0x00, 0xFA),
                // O2 B1S2 Sensor Period (UASID 0x10 = ms, 580 ms, limit 100..900 ms) -> PASS
                listOf(0x02, 0x0A, 0x10, 0x02, 0x44, 0x00, 0x64, 0x03, 0x84),
                // Catalyst Monitor Bank 1 OSC (UASID 0x14 = ratio*0.01, min 0.65, max 2.50) -> FAIL if P0420 active
                listOf(0x21, 0x80, 0x14, 0x00, catVal, 0x00, 0x41, 0x00, 0xFA),
                // O2 Heater B1S1 (UASID 0x10 = ms, 290 ms, limit 0..600 ms) -> PASS
                listOf(0x41, 0x05, 0x10, 0x01, 0x22, 0x00, 0x00, 0x02, 0x58),
                // Misfire Cylinder 1 EWMA (UASID 0x01 = cnt, 1, limit 0..10) -> PASS
                listOf(0xA2, 0x0B, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x0A),
                // Misfire Cylinder 3 Current Cycle (UASID 0x01 = cnt, 4 if P0301 else 0, limit 0..15)
                listOf(0xA4, 0x0C, 0x01, 0x00, if (activeDtcs.contains(0x0301)) 0x12 else 0x02, 0x00, 0x00, 0x00, 0x0F)
            )
        }
        val payload = mutableListOf(0x46)
        records.forEach { payload.addAll(it) }
        return formatIsoTpPayload(rx, payload)
    }

    private fun buildAsciiMultiFrame(pid: Int, text: String): String {
        val payload = mutableListOf(0x49, pid, 0x01)
        text.toByteArray(Charsets.US_ASCII).forEach { payload.add(it.toInt() and 0xFF) }
        return formatIsoTpPayload(activeRxHeader(), payload)
    }

    private fun formatIsoTpPayload(header: String, payload: List<Int>): String {
        if (!showHeaders) {
            return payload.joinToString(" ") { String.format(Locale.US, "%02X", it) }
        }
        if (payload.size <= 7) {
            val hex = payload.joinToString(" ") { String.format(Locale.US, "%02X", it) }
            return String.format(Locale.US, "%s %02X %s", header, payload.size, hex)
        }
        val lines = mutableListOf<String>()
        val totalLen = payload.size
        val firstChunk = payload.take(6)
        val ffPci0 = 0x10 or ((totalLen shr 8) and 0x0F)
        val ffPci1 = totalLen and 0xFF
        lines.add(
            buildString {
                append(header).append(" ")
                append(String.format(Locale.US, "%02X %02X ", ffPci0, ffPci1))
                append(firstChunk.joinToString(" ") { String.format(Locale.US, "%02X", it) })
            }
        )
        var offset = 6
        var seq = 1
        while (offset < payload.size) {
            val chunk = payload.subList(offset, min(offset + 7, payload.size))
            val cfPci = 0x20 or (seq and 0x0F)
            lines.add(
                buildString {
                    append(header).append(" ")
                    append(String.format(Locale.US, "%02X ", cfPci))
                    append(chunk.joinToString(" ") { String.format(Locale.US, "%02X", it) })
                }
            )
            offset += 7
            seq++
        }
        return lines.joinToString("\r")
    }

    private fun computeStft(): Double {
        val t = (System.currentTimeMillis() - simStartMs) / 1000.0
        val base = if (pendingDtcs.contains(0x0171)) 4.8 else 0.5
        return (base + 3.2 * sin(t * 1.45) + 1.1 * sin(t * 3.1)).coerceIn(-22.0, 25.0)
    }

    private fun computeBatteryVoltage(): Float {
        val t = (System.currentTimeMillis() - simStartMs) / 1000.0
        return (14.12 + 0.14 * sin(t * 0.7)).toFloat()
    }

    private fun stepPhysics() {
        val now = System.currentTimeMillis()
        val dt = ((now - simLastUpdateMs) / 1000.0).coerceIn(0.0, 0.25)
        if (dt <= 0.001) return
        simLastUpdateMs = now

        val elapsedSec = (now - simStartMs) / 1000.0

        val (targetSpeed, targetThrottle) = when (driveMode) {
            SimDriveMode.IDLE -> 0.0 to 12.0
            SimDriveMode.CITY -> (42.0 + 18.0 * sin(elapsedSec * 0.35)) to (26.0 + 14.0 * sin(elapsedSec * 0.5))
            SimDriveMode.HIGHWAY -> (108.0 + 8.0 * sin(elapsedSec * 0.25)) to (38.0 + 6.0 * sin(elapsedSec * 0.4))
            SimDriveMode.WOT_PULL -> {
                val pullSec = (now - wotStartMs) / 1000.0
                if (pullSec < 13.5) {
                    (pullSec * 12.8).coerceAtMost(175.0) to 96.0
                } else {
                    driveMode = SimDriveMode.AUTO_CYCLE
                    68.0 to 28.0
                }
            }
            SimDriveMode.AUTO_CYCLE -> {
                val phase = elapsedSec % 36.0
                when {
                    phase < 5.0 -> 0.0 to 12.5                              // Idle at light
                    phase < 14.0 -> ((phase - 5.0) * 11.2) to 72.0          // Brisk pull 0–100 km/h
                    phase < 22.0 -> (100.0 + 12.0 * sin(phase)) to 36.0     // Cruise
                    phase < 30.0 -> (100.0 - (phase - 22.0) * 10.0) to 14.0 // Decel
                    else -> (20.0 + 10.0 * sin(phase * 1.3)) to 26.0        // City roll
                }
            }
        }

        val speedRate = if (driveMode == SimDriveMode.WOT_PULL) 22.0 else 18.0
        val speedDelta = (targetSpeed - simSpeedKmh).coerceIn(-speedRate * dt, speedRate * dt)
        simSpeedKmh = max(0.0, simSpeedKmh + speedDelta)
        simThrottle += (targetThrottle - simThrottle) * (dt * 6.0).coerceAtMost(1.0)

        // Realistic 6-speed automatic gear ratio model for ix35 LM
        val gearRatio = when {
            simSpeedKmh < 2.0 -> 0.0
            simSpeedKmh < 28.0 -> 130.0
            simSpeedKmh < 54.0 -> 82.0
            simSpeedKmh < 82.0 -> 56.0
            simSpeedKmh < 112.0 -> 42.0
            simSpeedKmh < 146.0 -> 32.0
            else -> 26.0
        }

        val targetRpm = if (simSpeedKmh < 2.0) {
            780.0 + 30.0 * sin(elapsedSec * 2.5)
        } else {
            val baseRpm = simSpeedKmh * gearRatio + simThrottle * (if (driveMode == SimDriveMode.WOT_PULL) 28.0 else 11.0)
            baseRpm.coerceIn(1150.0, 6420.0)
        }
        simRpm += (targetRpm - simRpm) * (dt * 7.5).coerceAtMost(1.0)

        val targetLoad = (18.0 + simThrottle * 0.78 + (if (driveMode == SimDriveMode.WOT_PULL) 10.0 else 0.0)).coerceIn(15.0, 99.0)
        simLoad += (targetLoad - simLoad) * (dt * 5.0).coerceAtMost(1.0)

        // Gradual warm-up toward 89–92 °C operating temp
        val targetCoolant = 90.0 + 2.5 * sin(elapsedSec * 0.08) + if (driveMode == SimDriveMode.WOT_PULL) 3.5 else 0.0
        simCoolant += (targetCoolant - simCoolant) * (dt * 0.28).coerceAtMost(1.0)
    }
}
