package com.example.domain.model

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    INITIALIZING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

enum class TransportType(val label: String, val subtitle: String) {
    SIMULATOR("Demo Simulator", "Synthetic CAN frames · Zero hardware"),
    BLUETOOTH_CLASSIC("Bluetooth Classic", "SPP / RFCOMM · Standard ELM327"),
    BLUETOOTH_LE("Bluetooth LE", "BLE GATT · v2.x & OBDLink CX"),
    USB_SERIAL("USB OTG Serial", "FTDI / CP210x / CH340 adapters"),
    TCP_WIFI("Wi-Fi / TCP", "192.168.0.10:35000 socket adapters")
}

enum class EcuTarget(
    val headerHex: String,
    val txHeader: String,
    val shortName: String,
    val fullName: String
) {
    ECM("7E8", "7E0", "ECM", "Engine Control Module (0x7E8)"),
    TCM("7E9", "7E1", "TCM", "Transmission Control Module (0x7E9)"),
    SCM("7EA", "7E2", "SCM", "Chassis / ABS / SCM (0x7EA)")
}

enum class SimDriveMode(val label: String) {
    AUTO_CYCLE("Auto Cycle"),
    IDLE("Idle"),
    CITY("City Cruise"),
    WOT_PULL("WOT Pull"),
    HIGHWAY("Highway")
}

data class VehicleProfile(
    val id: String,
    val name: String,
    val yearRange: String,
    val engine: String,
    val protocol: String,
    val protocolCode: String, // e.g. ATSP6 or ATSP0
    val redlineRpm: Int,
    val shiftLightRpm: Int,
    val maxSpeedKmh: Int,
    val ecmAddress: String = "0x7E8",
    val tcmAddress: String = "0x7E9",
    val scmAddress: String = "0x7EA",
    val isDefault: Boolean = false
)

val DEFAULT_VEHICLE_PROFILES = listOf(
    VehicleProfile(
        id = "hyundai_ix35_lm",
        name = "Hyundai ix35 LM",
        yearRange = "2010–2015",
        engine = "2.0 / 2.4 MPI (Theta II / Nu)",
        protocol = "ISO 15765-4 CAN (11-bit, 500 kbps)",
        protocolCode = "ATSP6",
        redlineRpm = 6500,
        shiftLightRpm = 5800,
        maxSpeedKmh = 200,
        ecmAddress = "0x7E8",
        tcmAddress = "0x7E9",
        scmAddress = "0x7EA",
        isDefault = true
    ),
    VehicleProfile(
        id = "generic_can_11bit",
        name = "Generic OBD-II CAN",
        yearRange = "2008–Present",
        engine = "Standard Spark Ignition",
        protocol = "Auto Protocol (ATSP0)",
        protocolCode = "ATSP0",
        redlineRpm = 6800,
        shiftLightRpm = 6000,
        maxSpeedKmh = 240
    ),
    VehicleProfile(
        id = "turbo_gdi_profile",
        name = "Turbo GDI Sport",
        yearRange = "2016–2025",
        engine = "1.6 / 2.0 T-GDI",
        protocol = "ISO 15765-4 CAN (11-bit, 500 kbps)",
        protocolCode = "ATSP6",
        redlineRpm = 7000,
        shiftLightRpm = 6200,
        maxSpeedKmh = 260
    )
)

data class TelemetrySnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val rpm: Int = 0,
    val speedKmh: Int = 0,
    val coolantTempC: Int = 0,
    val engineLoadPct: Float = 0f,
    val stftB1Pct: Float = 0f,
    val ltftB1Pct: Float = 0f,
    val mapKpa: Int = 34,
    val mafGs: Float = 0f,
    val throttlePct: Float = 0f,
    val timingAdvanceDeg: Float = 0f,
    val intakeAirTempC: Int = 24,
    val batteryVoltage: Float = 12.6f,
    val o2B1S1Voltage: Float = 0.45f,
    val o2B1S2Voltage: Float = 0.65f,
    val o2B1S1Lambda: Float? = null,
    val o2B1S1WideVoltage: Float? = null,
    val o2B1S1CurrentMa: Float? = null,
    val o2B1S2Lambda: Float? = null,
    val o2B1S2WideVoltage: Float? = null,
    val o2B1S2CurrentMa: Float? = null,
    val boostBar: Float = -0.66f,
    val runTimeSec: Int = 0,
    val fuelRailPressureKpa: Int = 0,
    val commandedEgrPct: Float = 0f,
    val fuelLevelPct: Float = 0f,
    val distanceSinceClearKm: Int = 0,
    val barometricKpa: Int = 101,
    val ambientTempC: Int = 22,
    val oilTempC: Int = 0,
    val supportedPids: Set<String> = emptySet(),
    val updatedPids: Set<String> = emptySet(),
    val milOn: Boolean = false,
    val dtcCount: Int = 0,
    val ecuHeader: String = "7E8"
)

enum class DtcCategory(val label: String, val modeHex: String) {
    STORED("Stored (Mode $03)", "03"),
    PENDING("Pending (Mode $07)", "07"),
    PERMANENT("Permanent (Mode $0A)", "0A")
}

data class DtcRecord(
    val code: String,
    val description: String,
    val category: DtcCategory,
    val severity: DtcSeverity,
    val ecuHeader: String = "7E8",
    val possibleCauses: String = ""
)

enum class DtcSeverity {
    CRITICAL,
    WARNING,
    INFO
}

data class FreezeFrame(
    val dtcCode: String,
    val rpm: Int,
    val speedKmh: Int,
    val coolantTempC: Int,
    val engineLoadPct: Float,
    val stftB1Pct: Float,
    val ltftB1Pct: Float,
    val mapKpa: Int,
    val throttlePct: Float,
    val timingAdvanceDeg: Float
)

data class ReadinessMonitor(
    val name: String,
    val supported: Boolean,
    val complete: Boolean,
    val isContinuous: Boolean = false
)

data class Mode06Result(
    val ecuHeader: String,
    val mid: Int,
    val midName: String,
    val tid: Int,
    val tidName: String,
    val uasid: Int,
    val rawValue: Int,
    val rawMin: Int,
    val rawMax: Int,
    val value: Double,
    val minLimit: Double,
    val maxLimit: Double,
    val unit: String,
    val passed: Boolean
)

data class VehicleInfo(
    val vin: String = "—",
    val calibrationId: String = "—",
    val cvn: String = "—",
    val ecuName: String = "0x7E8 ECM",
    val protocol: String = "ISO 15765-4 CAN (11/500)"
)

data class TerminalLogLine(
    val timestampMs: Long,
    val direction: String, // TX, RX, SYS, ERR
    val text: String
)

data class ChartSample(
    val timestampMs: Long,
    val rpm: Float,
    val speedKmh: Float,
    val o2B1S1: Float,
    val o2B1S2: Float,
    val o2S1Live: Boolean = true,
    val o2S2Live: Boolean = true,
    val o2S1Wideband: Boolean = false,
    val o2S2Wideband: Boolean = false,
    val stftPct: Float,
    val ltftPct: Float,
    val loadPct: Float,
    val coolantC: Float
)

enum class GaugeCardId(val title: String, val unit: String) {
    COOLANT("COOLANT", "°C"),
    LOAD("ENGINE LOAD", "%"),
    STFT("STFT B1", "%"),
    LTFT("LTFT B1", "%"),
    BATTERY("VOLTAGE", "V"),
    MAF("MAF FLOW", "g/s"),
    MAP("MAP", "kPa"),
    TIMING("TIMING ADV", "°"),
    THROTTLE("THROTTLE", "%"),
    IAT("INTAKE TEMP", "°C")
}

enum class AccelStatus {
    IDLE,
    ARMED,
    RUNNING,
    COMPLETE
}

data class AccelRunResult(
    val zeroToHundredSec: Float? = null,
    val quarterMileSec: Float? = null,
    val quarterMileTrapKmh: Int? = null,
    val peakRpm: Int = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TripRecord(
    val id: Long = 0,
    val title: String,
    val vehicleName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSec: Int,
    val distanceKm: Double,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Int,
    val maxRpm: Int,
    val maxCoolantC: Int,
    val minVoltage: Double,
    val dtcSnapshotCount: Int,
    val zeroToHundredSec: Float? = null,
    val quarterMileSec: Float? = null,
    val samplesJson: String = "[]"
)

data class ObdConnectionState(
    val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val transportType: TransportType = TransportType.BLUETOOTH_CLASSIC,
    val protocolLabel: String = "Disconnected",
    val activeEcu: EcuTarget = EcuTarget.ECM,
    val endpointLabel: String = "Not connected",
    val latencyMs: Int = 0,
    val lastError: String? = null,
    val initProgress: String = "",
    val lastDataTimestampMs: Long = 0L,
    val packetsReceived: Int = 0,
    val isDataLive: Boolean = false,
    val dataAgeMs: Long = 0L,
    val reconnectAttempt: Int = 0
)

enum class DiagnosticFilter(val label: String, val subtitle: String) {
    ALL("All Checks", "DTCs, Freeze Frame, I/M & Mode $06"),
    DTCS("Trouble Codes", "Mode $03 Stored, $07 Pending & $0A Permanent"),
    FREEZE_FRAME("Freeze Frame", "Mode $02 snapshot captured at fault"),
    READINESS("I/M Readiness", "Mode $01 PID $01 emissions monitors"),
    MODE_06("On-Board Tests", "Mode $06 MID / TID pass-fail limits")
}

data class DiagScanState(
    val isScanning: Boolean = false,
    val stepLabel: String = "",
    val progress: Float = 0f,
    val completedAtMs: Long = 0L,
    val durationMs: Long = 0L,
    val dtcCount: Int = 0,
    val mode06FailCount: Int = 0,
    val errorMessage: String? = null,
    val hasCompletedRun: Boolean = false
)

enum class UnitSystem(val label: String, val speedUnit: String, val tempUnit: String, val distUnit: String, val pressUnit: String) {
    METRIC("Metric (km/h, °C, bar)", "KM/H", "°C", "km", "bar"),
    IMPERIAL("Imperial (mph, °F, psi)", "MPH", "°F", "mi", "psi")
}

enum class TextScaleOption(val label: String, val multiplier: Float, val subtitle: String) {
    NORMAL("Standard", 1.0f, "Balanced comfortable reading"),
    LARGE("Large", 1.12f, "Bigger labels & values"),
    EXTRA_LARGE("Extra Large", 1.24f, "Maximum clarity in car")
}

enum class PollingSpeed(val label: String, val delayMs: Long, val subtitle: String) {
    FAST("Fast", 45L, "Smoothest RPM · uses more battery"),
    BALANCED("Balanced", 120L, "Smooth live gauges · lower battery"),
    BATTERY_SAVER("Eco Saver", 280L, "Best battery & older adapters")
}

enum class BackgroundRefreshMode(val label: String, val subtitle: String) {
    SMART_SAVER("Smart Saver", "Low-power 1.5s link while in Maps · instant wake"),
    FULL_LIVE("Always Fast", "Full speed in background · best on charger"),
    PAUSE_BACKGROUND("Pause Hidden", "Stops polling in background · max battery")
}

enum class ReportPeriod(val label: String, val subtitle: String, val windowMs: Long) {
    TRIP("Trip", "Selected or latest session", 0L),
    DAY("Day", "Last 24 hours", 24L * 60 * 60 * 1000L),
    WEEK("Week", "Last 7 days", 7L * 24 * 60 * 60 * 1000L),
    MONTH("Month", "Last 30 days", 30L * 24 * 60 * 60 * 1000L),
    YEAR("Year", "Last 365 days", 365L * 24 * 60 * 60 * 1000L)
}

enum class FuelType(val label: String, val stoichAfr: Double, val densityGPerL: Double) {
    GASOLINE_E0("Gasoline (E0)", 14.7, 745.0),
    GASOLINE_E10("Gasoline (E10)", 14.1, 750.0),
    DIESEL("Diesel", 14.5, 835.0),
    E85("E85 Flex", 9.8, 785.0),
    LPG("LPG / Autogas", 15.5, 540.0)
}

data class AppSettings(
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val textScale: TextScaleOption = TextScaleOption.LARGE,
    val pollingSpeed: PollingSpeed = PollingSpeed.BALANCED,
    val backgroundRefreshMode: BackgroundRefreshMode = BackgroundRefreshMode.SMART_SAVER,
    val autoReconnect: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoSkipUnsupportedPids: Boolean = true,
    val shiftAlertEnabled: Boolean = true,
    val demoModeEnabled: Boolean = false,
    val matchCarSpeedometer: Boolean = false,
    val fuelPricePerLiter: Double = 1.45,
    val currencySymbol: String = "$",
    val fuelType: FuelType = FuelType.GASOLINE_E0,
    val engineDisplacementL: Float = 2.0f,
    val fuelTankCapacityL: Float = 55.0f,
    val fuelCalibrationFactor: Float = 1.0f
)

fun AppSettings.displaySpeed(realSpeedKmh: Int): Int {
    return if (matchCarSpeedometer && realSpeedKmh > 0) realSpeedKmh + 5 else realSpeedKmh
}

fun AppSettings.displaySpeedMph(realSpeedKmh: Int): Int {
    val kmh = displaySpeed(realSpeedKmh)
    return (kmh * 0.621371f).toInt()
}

data class SensorCatalogItem(
    val pid: String,
    val name: String,
    val shortCode: String,
    val category: String,
    val description: String
)


