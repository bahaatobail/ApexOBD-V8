package com.example.ui

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.data.ApexObdDatabase
import com.example.data.AppLogSummary
import com.example.data.AppLogger
import com.example.data.AppRepository
import com.example.data.DiagEventType
import com.example.data.DiagHistoryEntry
import com.example.data.DiagHistoryStore
import com.example.data.DiagHistorySummary
import com.example.data.ExportManager
import com.example.data.FullReportPayload
import com.example.data.ProToolsStore
import com.example.data.ReportExporter
import com.example.data.SettingsStore
import com.example.data.CatalogMakeSummary
import com.example.data.CatalogVehicleEntity
import com.example.data.VehiclesDbRepository
import com.example.domain.model.AccelRunResult
import com.example.domain.model.AccelStatus
import com.example.domain.model.AppSettings
import com.example.domain.model.BatteryTestPhase
import com.example.domain.model.BatteryTestState
import com.example.domain.model.ChartSample
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.CustomPid
import com.example.domain.model.CustomPidFormulaEvaluator
import com.example.domain.model.DEFAULT_VEHICLE_PROFILES
import com.example.domain.model.DiagScanState
import com.example.domain.model.DtcRecord
import com.example.domain.model.EcuTarget
import com.example.domain.model.FreezeFrame
import com.example.domain.model.FuelFillUpRecord
import com.example.domain.model.GaugeCardId
import com.example.domain.model.MaintenanceItem
import com.example.domain.model.Mode06Result
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.ReportPeriod
import com.example.domain.model.SimDriveMode
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TerminalLogLine
import com.example.domain.model.TransportType
import com.example.domain.model.TripRecord
import com.example.domain.model.VehicleInfo
import com.example.domain.model.VehicleProfile
import com.example.obd.BluetoothDeviceDiscovery
import com.example.obd.DiscoveredObdDevice
import com.example.obd.ObdProtocolParser
import com.example.obd.ObdSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

enum class AppDestination(val label: String) {
    COCKPIT("Home"),
    DIAGNOSTICS("Diag"),
    CHARTS("Charts"),
    TRIPS("Trips"),
    MENU("Menu"),
    FUEL("Fuel"),
    BATTERY_TEST("Battery"),
    CUSTOM_PIDS("Custom PIDs"),
    MAINTENANCE("Service"),
    GARAGE("Garage"),
    SENSORS("Sensors"),
    SETTINGS("Settings"),
    TERMINAL("Terminal")
}

data class FuelStatsState(
    val instantRateLph: Double = 0.0,
    val instantLPer100Km: Double = 0.0,
    val fuelUsedLiters: Double = 0.0,
    val distanceKm: Double = 0.0,
    val avgLPer100Km: Double = 0.0,
    val totalTimeSec: Double = 0.0,
    val idleTimeSec: Double = 0.0,
    val idleFuelLiters: Double = 0.0,
    val hardAccelCount: Int = 0,
    val ecoScore: Int = 88,
    val usingMafSensor: Boolean = true,
    val isFuelCutOff: Boolean = false,
    val usingWidebandLambda: Boolean = false,
    val calcMethodLabel: String = "MAF LIVE"
)

data class TripRecordingState(
    val isRecording: Boolean = false,
    val startTimeMs: Long = 0L,
    val durationSec: Int = 0,
    val distanceKm: Double = 0.0,
    val maxSpeedKmh: Int = 0,
    val maxRpm: Int = 0,
    val maxCoolantC: Int = 0,
    val minVoltage: Double = 14.5,
    val sampleCount: Int = 0
)

data class AccelTimerState(
    val status: AccelStatus = AccelStatus.IDLE,
    val elapsedSec: Float = 0f,
    val distanceM: Double = 0.0,
    val zeroToHundredSec: Float? = null,
    val quarterMileSec: Float? = null,
    val trapKmh: Int? = null,
    val peakRpm: Int = 0,
    val history: List<AccelRunResult> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppRepository(ApexObdDatabase.getInstance(application))
    private val vehiclesDbRepo = VehiclesDbRepository(application)
    private val settingsStore = SettingsStore(application)
    private val proToolsStore = ProToolsStore(application)
    val sessionManager = ObdSessionManager(application)

    private val _appSettings = MutableStateFlow(settingsStore.load())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _customPids = MutableStateFlow(proToolsStore.loadCustomPids())
    val customPids: StateFlow<List<CustomPid>> = _customPids.asStateFlow()

    private val _fillUps = MutableStateFlow(proToolsStore.loadFillUps())
    val fillUps: StateFlow<List<FuelFillUpRecord>> = _fillUps.asStateFlow()

    private val _maintenanceItems = MutableStateFlow(proToolsStore.loadMaintenance())
    val maintenanceItems: StateFlow<List<MaintenanceItem>> = _maintenanceItems.asStateFlow()

    private val _odometerKm = MutableStateFlow(proToolsStore.loadOdometerKm())
    val odometerKm: StateFlow<Double> = _odometerKm.asStateFlow()

    private val _batteryTest = MutableStateFlow(BatteryTestState())
    val batteryTest: StateFlow<BatteryTestState> = _batteryTest.asStateFlow()
    private var batteryTestJob: Job? = null

    val connectionState: StateFlow<ObdConnectionState> = sessionManager.connectionState
    val telemetry: StateFlow<TelemetrySnapshot> = sessionManager.telemetry
    val dtcs: StateFlow<List<DtcRecord>> = sessionManager.dtcs
    val freezeFrame: StateFlow<FreezeFrame?> = sessionManager.freezeFrame
    val readiness: StateFlow<List<ReadinessMonitor>> = sessionManager.readiness
    val mode06Results: StateFlow<List<Mode06Result>> = sessionManager.mode06Results
    val vehicleInfo: StateFlow<VehicleInfo> = sessionManager.vehicleInfo
    val terminalLogs: StateFlow<List<TerminalLogLine>> = sessionManager.terminalLogs
    val diagScanState: StateFlow<DiagScanState> = sessionManager.diagScanState
    val isScanningDiag: StateFlow<Boolean> = sessionManager.isScanningDiag

    val vehicleProfiles: StateFlow<List<VehicleProfile>> = repository.vehicleProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DEFAULT_VEHICLE_PROFILES)

    val catalogCount: StateFlow<Int> = vehiclesDbRepo.totalCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val isCatalogImporting: StateFlow<Boolean> = vehiclesDbRepo.isImporting

    private val _catalogKindFilter = MutableStateFlow("ALL")
    val catalogKindFilter: StateFlow<String> = _catalogKindFilter.asStateFlow()

    private val _catalogSelectedMakeSlug = MutableStateFlow<String?>(null)
    val catalogSelectedMakeSlug: StateFlow<String?> = _catalogSelectedMakeSlug.asStateFlow()

    private val _catalogSearchQuery = MutableStateFlow("")
    val catalogSearchQuery: StateFlow<String> = _catalogSearchQuery.asStateFlow()

    val catalogMakes: StateFlow<List<CatalogMakeSummary>> = _catalogKindFilter
        .flatMapLatest { kind -> vehiclesDbRepo.observeMakes(kind) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val catalogModels: StateFlow<List<CatalogVehicleEntity>> = combine(
        _catalogKindFilter,
        _catalogSelectedMakeSlug,
        _catalogSearchQuery
    ) { kind, makeSlug, query -> Triple(kind, makeSlug, query) }
        .flatMapLatest { (kind, makeSlug, query) ->
            vehiclesDbRepo.observeFilteredModels(kind, makeSlug, query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedTrips: StateFlow<List<TripRecord>> = repository.trips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeProfile = MutableStateFlow(DEFAULT_VEHICLE_PROFILES.first())
    val activeProfile: StateFlow<VehicleProfile> = _activeProfile.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppDestination.COCKPIT)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _hudEnabled = MutableStateFlow(false)
    val hudEnabled: StateFlow<Boolean> = _hudEnabled.asStateFlow()

    private val _gaugeOrder = MutableStateFlow(GaugeCardId.entries.toList())
    val gaugeOrder: StateFlow<List<GaugeCardId>> = _gaugeOrder.asStateFlow()

    private val _chartPaused = MutableStateFlow(false)
    val chartPaused: StateFlow<Boolean> = _chartPaused.asStateFlow()

    private val _chartSamples = MutableStateFlow<List<ChartSample>>(emptyList())
    val chartSamples: StateFlow<List<ChartSample>> = _chartSamples.asStateFlow()

    private val _simDriveMode = MutableStateFlow(SimDriveMode.AUTO_CYCLE)
    val simDriveMode: StateFlow<SimDriveMode> = _simDriveMode.asStateFlow()

    private val _tripRecording = MutableStateFlow(TripRecordingState())
    val tripRecording: StateFlow<TripRecordingState> = _tripRecording.asStateFlow()

    private val _accelTimer = MutableStateFlow(AccelTimerState())
    val accelTimer: StateFlow<AccelTimerState> = _accelTimer.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    data class PendingPdfReport(val file: File, val title: String)
    private val _pendingPdfReport = MutableStateFlow<PendingPdfReport?>(null)
    val pendingPdfReport: StateFlow<PendingPdfReport?> = _pendingPdfReport.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredObdDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredObdDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanningDevices = MutableStateFlow(false)
    val isScanningDevices: StateFlow<Boolean> = _isScanningDevices.asStateFlow()

    private val _deviceScanMessage = MutableStateFlow<String?>(null)
    val deviceScanMessage: StateFlow<String?> = _deviceScanMessage.asStateFlow()

    private val _fuelStats = MutableStateFlow(FuelStatsState())
    val fuelStats: StateFlow<FuelStatsState> = _fuelStats.asStateFlow()

    val appLogSummary: StateFlow<AppLogSummary> = AppLogger.summary
    val diagHistorySummary: StateFlow<DiagHistorySummary> = DiagHistoryStore.summary

    private val tripSamples = mutableListOf<JSONObject>()
    private var lastSampleTs = 0L
    private var lastDiagSnapshotMs = 0L
    private var lastAnomalyLogMs = 0L
    private var speedSum = 0.0
    private var accelStartMs = 0L
    private var accelLastTs = 0L
    private var wasHardAccel = false
    private var smoothedInstantLph: Double? = null
    private var smoothedInstantL100: Double? = null
    private var lastWasIdle = true

    init {
        AppLogger.init(application)
        DiagHistoryStore.init(application)
        val initialSettings = _appSettings.value
        sessionManager.applySettings(
            pollDelay = initialSettings.pollingSpeed.delayMs,
            autoReconnect = initialSettings.autoReconnect,
            autoSkip = initialSettings.autoSkipUnsupportedPids,
            bgMode = initialSettings.backgroundRefreshMode
        )
        viewModelScope.launch {
            repository.ensureDefaultProfilesSeeded()
        }
        viewModelScope.launch {
            vehiclesDbRepo.ensureImported()
        }
        // Only start Demo Simulator if the user explicitly enabled Demo Mode in Settings
        if (initialSettings.demoModeEnabled) {
            AppLogger.info("APP", "Demo Simulator enabled in Settings — starting simulator")
            sessionManager.connect(TransportType.SIMULATOR, _activeProfile.value)
        } else {
            AppLogger.info("APP", "Started in Real Vehicle mode (Demo Simulator off)")
        }

        // Observe successful Bluetooth connections to save adapter address
        viewModelScope.launch {
            connectionState.collect { state ->
                if (state.status == ConnectionStatus.CONNECTED && state.transportType == TransportType.BLUETOOTH_CLASSIC) {
                    val rawAddr = state.endpointLabel.trim().uppercase()
                    val addr = rawAddr.takeIf { BluetoothAdapter.checkBluetoothAddress(it) }
                        ?: settingsStore.loadSavedBluetoothAddress()
                    if (addr.isNotBlank() && BluetoothAdapter.checkBluetoothAddress(addr)) {
                        settingsStore.saveSavedBluetoothAddress(addr)
                    }
                }
            }
        }

        // Part 3: Auto-connect when app opens if Demo Mode is off
        if (!initialSettings.demoModeEnabled) {
            viewModelScope.launch(Dispatchers.IO) {
                var adapter = resolveBtAdapter(getApplication())
                while (adapter == null || !adapter.isEnabled) {
                    if (userDisconnected || _appSettings.value.demoModeEnabled) {
                        return@launch
                    }
                    val st = connectionState.value.status
                    if (st == ConnectionStatus.CONNECTED || st == ConnectionStatus.CONNECTING || st == ConnectionStatus.INITIALIZING) {
                        return@launch
                    }
                    delay(1500L)
                    adapter = resolveBtAdapter(getApplication())
                }

                for (attempt in 1..3) {
                    if (userDisconnected || _appSettings.value.demoModeEnabled) break
                    val currentStatus = connectionState.value.status
                    if (currentStatus == ConnectionStatus.CONNECTED ||
                        currentStatus == ConnectionStatus.CONNECTING ||
                        currentStatus == ConnectionStatus.INITIALIZING
                    ) {
                        break
                    }
                    val savedAddr = settingsStore.loadSavedBluetoothAddress().trim().uppercase()
                    val targetAddr = if (savedAddr.isNotBlank() && BluetoothAdapter.checkBluetoothAddress(savedAddr)) {
                        savedAddr
                    } else {
                        val paired = BluetoothDeviceDiscovery.getPairedClassicDevices(getApplication()).getOrNull().orEmpty()
                        val obdDev = paired.firstOrNull { it.name.equals("OBDII", ignoreCase = true) }
                            ?: paired.firstOrNull { it.name.uppercase().contains("OBDII") }
                        obdDev?.address.orEmpty()
                    }
                    if (targetAddr.isBlank()) {
                        AppLogger.info("APP", "Auto-connect skipped: no saved adapter and no paired device named OBDII")
                        break
                    }

                    AppLogger.info("APP", "Auto-connect attempt $targetAddr (attempt $attempt/3)")
                    connectAdapter(TransportType.BLUETOOTH_CLASSIC, targetAddr)

                    val startWait = System.currentTimeMillis()
                    while (true) {
                        val elapsed = System.currentTimeMillis() - startWait
                        val st = connectionState.value.status
                        val maxWait = if (st == ConnectionStatus.INITIALIZING) 18000L else 12000L
                        if (st == ConnectionStatus.CONNECTED) {
                            if (BluetoothAdapter.checkBluetoothAddress(targetAddr)) {
                                settingsStore.saveSavedBluetoothAddress(targetAddr)
                            }
                            return@launch
                        }
                        if (st == ConnectionStatus.ERROR || userDisconnected || _appSettings.value.demoModeEnabled || elapsed >= maxWait) {
                            break
                        }
                        delay(200L)
                    }

                    if (attempt < 3 && !userDisconnected && !_appSettings.value.demoModeEnabled) {
                        delay(5000L)
                    }
                }
            }
        }

        // Feed chart ring buffer, active trip recorder, and acceleration timer from live StateFlow
        viewModelScope.launch {
            telemetry.collect { snap ->
                if (connectionState.value.status != ConnectionStatus.CONNECTED) return@collect
                if (snap.timestampMs == lastSampleTs) return@collect
                val rawGapSec = if (lastSampleTs == 0L) 0.15 else (snap.timestampMs - lastSampleTs) / 1000.0
                lastSampleTs = snap.timestampMs
                if (rawGapSec > 10.0) {
                    // Long pause / reconnect — skip integration jump so fuel & distance stay accurate
                    smoothedInstantLph = null
                    smoothedInstantL100 = null
                    return@collect
                }
                val dtSec = rawGapSec.coerceIn(0.01, 5.0)

                val s1NarrowLive = "0114" in snap.updatedPids
                val s2NarrowLive = "0115" in snap.updatedPids
                val s1WideLive = !s1NarrowLive && snap.o2B1S1Lambda != null
                val s2WideLive = !s2NarrowLive && snap.o2B1S2Lambda != null
                val s1Live = s1NarrowLive || s1WideLive
                val s2Live = s2NarrowLive || s2WideLive
                val s1Val = if (s1WideLive) (snap.o2B1S1Lambda ?: 1.0f) else snap.o2B1S1Voltage
                val s2Val = if (s2WideLive) (snap.o2B1S2Lambda ?: 1.0f) else snap.o2B1S2Voltage

                if (!_chartPaused.value) {
                    val sample = ChartSample(
                        timestampMs = snap.timestampMs,
                        rpm = snap.rpm.toFloat(),
                        speedKmh = snap.speedKmh.toFloat(),
                        o2B1S1 = s1Val,
                        o2B1S2 = s2Val,
                        o2S1Live = s1Live,
                        o2S2Live = s2Live,
                        o2S1Wideband = s1WideLive,
                        o2S2Wideband = s2WideLive,
                        stftPct = snap.stftB1Pct,
                        ltftPct = snap.ltftB1Pct,
                        loadPct = snap.engineLoadPct,
                        coolantC = snap.coolantTempC.toFloat()
                    )
                    _chartSamples.update { list ->
                        val next = list + sample
                        if (next.size > 160) next.takeLast(160) else next
                    }
                }

                // Trip recording accumulator
                if (_tripRecording.value.isRecording) {
                    val distDeltaKm = (snap.speedKmh / 3600.0) * dtSec
                    speedSum += snap.speedKmh
                    tripSamples.add(
                        JSONObject().apply {
                            put("t", snap.timestampMs)
                            put("rpm", snap.rpm)
                            put("spd", snap.speedKmh)
                            put("ect", snap.coolantTempC)
                            put("load", String.format(java.util.Locale.US, "%.1f", snap.engineLoadPct).toDouble())
                            put("stft", String.format(java.util.Locale.US, "%.1f", snap.stftB1Pct).toDouble())
                            put("ltft", String.format(java.util.Locale.US, "%.1f", snap.ltftB1Pct).toDouble())
                            if (s1Live) put("o2s1", String.format(java.util.Locale.US, "%.3f", s1Val).toDouble())
                            if (s2Live) put("o2s2", String.format(java.util.Locale.US, "%.3f", s2Val).toDouble())
                            if (s1WideLive) put("o2s1_type", "lambda")
                            if (s2WideLive) put("o2s2_type", "lambda")
                        }
                    )
                    _tripRecording.update { st ->
                        st.copy(
                            durationSec = ((snap.timestampMs - st.startTimeMs) / 1000L).toInt(),
                            distanceKm = st.distanceKm + distDeltaKm,
                            maxSpeedKmh = max(st.maxSpeedKmh, snap.speedKmh),
                            maxRpm = max(st.maxRpm, snap.rpm),
                            maxCoolantC = max(st.maxCoolantC, snap.coolantTempC),
                            minVoltage = min(st.minVoltage, snap.batteryVoltage.toDouble()),
                            sampleCount = tripSamples.size
                        )
                    }
                }

                // Acceleration Timer state machine (0–100 km/h & 1/4 mile = 402.336 m)
                updateAccelTimer(snap)

                // Fuel Economy & Driver Eco Score live accumulator
                updateFuelStats(snap, dtSec)

                // Continuous diagnostic history recorder (anomalies + 60s health snapshot)
                recordContinuousDiagnostics(snap)
            }
        }
    }

    private fun recordContinuousDiagnostics(snap: TelemetrySnapshot) {
        val now = snap.timestampMs
        val profile = _activeProfile.value
        val ecu = connectionState.value.activeEcu.shortName

        // Detect live sensor anomalies (throttled to at most once every 30s to save battery & disk)
        if (now - lastAnomalyLogMs >= 30_000L) {
            val anomalyMsg = when {
                snap.coolantTempC >= 102 -> "High coolant temp (${snap.coolantTempC} °C)"
                snap.batteryVoltage in 5f..11.8f -> "Low battery voltage (${String.format(java.util.Locale.US, "%.2f V", snap.batteryVoltage)})"
                snap.batteryVoltage >= 14.9f -> "Overcharging voltage (${String.format(java.util.Locale.US, "%.2f V", snap.batteryVoltage)})"
                kotlin.math.abs(snap.ltftB1Pct) >= 10f -> "High LTFT fuel trim drift (${String.format(java.util.Locale.US, "%+.1f%%", snap.ltftB1Pct)})"
                kotlin.math.abs(snap.stftB1Pct) >= 15f -> "High STFT spike (${String.format(java.util.Locale.US, "%+.1f%%", snap.stftB1Pct)})"
                else -> null
            }
            if (anomalyMsg != null) {
                lastAnomalyLogMs = now
                DiagHistoryStore.record(
                    DiagHistoryEntry(
                        timestampMs = now,
                        type = DiagEventType.ANOMALY,
                        vehicleId = profile.id,
                        vehicleName = profile.name,
                        ecu = ecu,
                        summary = anomalyMsg,
                        rpm = snap.rpm,
                        speedKmh = snap.speedKmh,
                        coolantC = snap.coolantTempC,
                        voltage = snap.batteryVoltage.toDouble(),
                        stftPct = snap.stftB1Pct.toDouble(),
                        ltftPct = snap.ltftB1Pct.toDouble(),
                        engineLoadPct = snap.engineLoadPct.toDouble()
                    )
                )
            }
        }

        // Periodic compact health snapshot every 60s while connected
        if (now - lastDiagSnapshotMs >= 60_000L) {
            lastDiagSnapshotMs = now
            DiagHistoryStore.record(
                DiagHistoryEntry(
                    timestampMs = now,
                    type = DiagEventType.SNAPSHOT,
                    vehicleId = profile.id,
                    vehicleName = profile.name,
                    ecu = ecu,
                    summary = "Live snapshot: ${snap.rpm} rpm, ${snap.speedKmh} km/h, ${snap.coolantTempC} °C",
                    dtcCodes = dtcs.value.map { it.code }.distinct(),
                    rpm = snap.rpm,
                    speedKmh = snap.speedKmh,
                    coolantC = snap.coolantTempC,
                    voltage = snap.batteryVoltage.toDouble(),
                    stftPct = snap.stftB1Pct.toDouble(),
                    ltftPct = snap.ltftB1Pct.toDouble(),
                    engineLoadPct = snap.engineLoadPct.toDouble()
                )
            )
        }
    }

    private fun updateFuelStats(snap: TelemetrySnapshot, dtSec: Double) {
        val isSim = connectionState.value.transportType == TransportType.SIMULATOR
        val instant = com.example.domain.FuelEconomyCalculator.computeInstant(
            snap = snap,
            settings = _appSettings.value,
            isSimulator = isSim
        )

        // Smooth instant display values with gentle EMA (snapping instantly to 0 on DFCO / idle transitions)
        val displayLph: Double
        val displayL100: Double
        if (instant.isFuelCutOff || snap.rpm < 150) {
            smoothedInstantLph = 0.0
            smoothedInstantL100 = 0.0
            displayLph = 0.0
            displayL100 = 0.0
        } else {
            val prevLph = smoothedInstantLph
            val prevL100 = smoothedInstantL100
            val alpha = 0.35
            displayLph = if (prevLph == null || lastWasIdle != instant.isIdle) {
                instant.rateLph
            } else {
                prevLph + alpha * (instant.rateLph - prevLph)
            }
            displayL100 = if (instant.isIdle) {
                0.0
            } else if (prevL100 == null || lastWasIdle) {
                instant.lPer100Km
            } else {
                prevL100 + alpha * (instant.lPer100Km - prevL100)
            }
            smoothedInstantLph = displayLph
            smoothedInstantL100 = displayL100
        }
        lastWasIdle = instant.isIdle

        val distDeltaKm = (snap.speedKmh / 3600.0) * dtSec
        val fuelDeltaL = (instant.rateLph / 3600.0) * dtSec

        val isHardAccel = snap.throttlePct > 65f
        val newHardEvent = isHardAccel && !wasHardAccel
        wasHardAccel = isHardAccel

        _fuelStats.update { st ->
            val newFuel = st.fuelUsedLiters + fuelDeltaL
            val newDist = st.distanceKm + distDeltaKm
            val newTotalTime = st.totalTimeSec + dtSec
            val newIdleTime = st.idleTimeSec + if (instant.isIdle) dtSec else 0.0
            val newIdleFuel = st.idleFuelLiters + if (instant.isIdle) fuelDeltaL else 0.0
            val newHardCount = st.hardAccelCount + if (newHardEvent) 1 else 0
            val newAvg = if (newDist > 0.05) ((newFuel / newDist) * 100.0).coerceIn(0.0, 49.9) else 0.0

            val idleRatio = if (newTotalTime > 5.0) newIdleTime / newTotalTime else 0.0
            val idlePenalty = (idleRatio * 30.0).toInt().coerceIn(0, 28)
            val accelPenalty = (newHardCount * 4).coerceIn(0, 26)
            val rpmPenalty = if (snap.rpm > 3500) 8 else if (snap.rpm > 2800) 3 else 0
            val trimPenalty = if (kotlin.math.abs(snap.ltftB1Pct) > 10f) 6 else 0
            val score = (100 - idlePenalty - accelPenalty - rpmPenalty - trimPenalty).coerceIn(20, 100)

            FuelStatsState(
                instantRateLph = displayLph,
                instantLPer100Km = displayL100,
                fuelUsedLiters = newFuel,
                distanceKm = newDist,
                avgLPer100Km = newAvg,
                totalTimeSec = newTotalTime,
                idleTimeSec = newIdleTime,
                idleFuelLiters = newIdleFuel,
                hardAccelCount = newHardCount,
                ecoScore = score,
                usingMafSensor = instant.usingMaf,
                isFuelCutOff = instant.isFuelCutOff,
                usingWidebandLambda = instant.usingWidebandLambda,
                calcMethodLabel = instant.methodLabel
            )
        }
    }

    fun resetFuelStats() {
        wasHardAccel = false
        smoothedInstantLph = null
        smoothedInstantL100 = null
        _fuelStats.value = FuelStatsState()
        postToast("Fuel trip statistics reset")
    }

    fun updateFuelPrice(pricePerLiter: Double, currencySymbol: String) {
        updateSettings(_appSettings.value.copy(fuelPricePerLiter = pricePerLiter, currencySymbol = currencySymbol))
        postToast("Fuel price saved")
    }

    fun updateFuelCalibration(
        fuelType: com.example.domain.model.FuelType,
        displacementL: Float,
        tankCapacityL: Float,
        calibrationFactor: Float
    ) {
        val updated = _appSettings.value.copy(
            fuelType = fuelType,
            engineDisplacementL = displacementL.coerceIn(0.6f, 8.0f),
            fuelTankCapacityL = tankCapacityL.coerceIn(20.0f, 150.0f),
            fuelCalibrationFactor = calibrationFactor.coerceIn(0.60f, 1.50f)
        )
        updateSettings(updated)
        postToast("Fuel calibration saved (${String.format(java.util.Locale.US, "%+.0f%%", (updated.fuelCalibrationFactor - 1f) * 100f)})")
    }

    fun matchFuelToDashboard(dashboardAvgValue: Double, imperial: Boolean): Boolean {
        val current = _appSettings.value
        val newFactor = com.example.domain.FuelEconomyCalculator.computeCalibrationFromDashboard(
            currentFactor = current.fuelCalibrationFactor,
            currentAppAvgLPer100Km = _fuelStats.value.avgLPer100Km,
            dashboardAvgValue = dashboardAvgValue,
            imperial = imperial
        ) ?: return false
        updateSettings(current.copy(fuelCalibrationFactor = newFactor))
        postToast("Matched dashboard · trim ${String.format(java.util.Locale.US, "%+.1f%%", (newFactor - 1f) * 100f)}")
        return true
    }

    fun addFillUp(record: FuelFillUpRecord) {
        val next = (listOf(record) + _fillUps.value).sortedByDescending { it.timestampMs }
        _fillUps.value = next
        proToolsStore.saveFillUps(next)
        if (record.odometerKm > _odometerKm.value) {
            updateOdometerKm(record.odometerKm)
        }
        postToast("Fill-up logged")
    }

    fun deleteFillUp(id: String) {
        val next = _fillUps.value.filterNot { it.id == id }
        _fillUps.value = next
        proToolsStore.saveFillUps(next)
    }

    fun updateOdometerKm(km: Double) {
        val safe = km.coerceAtLeast(0.0)
        _odometerKm.value = safe
        proToolsStore.saveOdometerKm(safe)
    }

    fun addMaintenanceItem(item: MaintenanceItem) {
        val next = _maintenanceItems.value + item
        _maintenanceItems.value = next
        proToolsStore.saveMaintenance(next)
        postToast("Added ${item.title}")
    }

    fun markMaintenanceDone(id: String) {
        val now = System.currentTimeMillis()
        val odo = _odometerKm.value.toInt()
        val next = _maintenanceItems.value.map {
            if (it.id == id) it.copy(lastDoneKm = odo, lastDoneTimeMs = now) else it
        }
        _maintenanceItems.value = next
        proToolsStore.saveMaintenance(next)
        postToast("Service marked complete")
    }

    fun deleteMaintenanceItem(id: String) {
        val next = _maintenanceItems.value.filterNot { it.id == id }
        _maintenanceItems.value = next
        proToolsStore.saveMaintenance(next)
    }

    fun addCustomPid(pid: CustomPid) {
        val next = _customPids.value + pid
        _customPids.value = next
        proToolsStore.saveCustomPids(next)
        postToast("Added ${pid.name}")
    }

    fun deleteCustomPid(id: String) {
        val next = _customPids.value.filterNot { it.id == id }
        _customPids.value = next
        proToolsStore.saveCustomPids(next)
    }

    fun testCustomPid(pid: CustomPid) {
        viewModelScope.launch {
            _customPids.update { list -> list.map { if (it.id == pid.id) it.copy(isTesting = true) else it } }
            val raw = withContext(Dispatchers.IO) { sessionManager.queryCommand(pid.command) }
            val cleaned = ObdProtocolParser.stripResponse(raw, pid.command)
            val err = ObdProtocolParser.detectError(cleaned)
            val (decodedValue, displayRaw) = if (raw == "NOT CONNECTED" || err != null) {
                (if (err?.contains("NO DATA", true) == true) "N/A" else "ERR") to (if (raw == "NOT CONNECTED") "Not connected" else cleaned.ifBlank { err ?: "Error" })
            } else {
                val parsed = ObdProtocolParser.parseFrames(raw, pid.command)
                if (parsed is ObdProtocolParser.RawStatus.Ok && parsed.frames.isNotEmpty()) {
                    val bytes = parsed.frames.first().bytes
                    val dataBytes = if (bytes.size > 2) bytes.drop(2) else bytes
                    val num = CustomPidFormulaEvaluator.evaluate(pid.formula, dataBytes)
                    val formatted = if (num != null) {
                        if (kotlin.math.abs(num) >= 100) String.format(java.util.Locale.US, "%.0f", num)
                        else String.format(java.util.Locale.US, "%.2f", num)
                    } else "ERR"
                    formatted to cleaned.take(48)
                } else {
                    "ERR" to cleaned.take(48)
                }
            }
            _customPids.update { list ->
                list.map {
                    if (it.id == pid.id) it.copy(lastValue = decodedValue, lastRawHex = displayRaw, isTesting = false) else it
                }
            }
        }
    }

    fun startBatteryTest() {
        batteryTestJob?.cancel()
        batteryTestJob = viewModelScope.launch {
            val isSim = connectionState.value.transportType == TransportType.SIMULATOR &&
                connectionState.value.status == ConnectionStatus.CONNECTED
            val samples = mutableListOf<Float>()
            val restSamples = mutableListOf<Float>()
            val crankSamples = mutableListOf<Float>()
            val chargeSamples = mutableListOf<Float>()

            // Phase 1: Resting (4 seconds)
            for (i in 0 until 16) {
                val base = telemetry.value.batteryVoltage
                val v = if (isSim) 12.62f + ((i % 3) - 1) * 0.03f else base
                samples.add(v); restSamples.add(v)
                _batteryTest.value = BatteryTestState(
                    phase = BatteryTestPhase.RESTING,
                    progress = (i + 1) / 48f,
                    samples = samples.toList(),
                    restingVoltage = restSamples.average().toFloat()
                )
                delay(250)
            }

            // Phase 2: Cranking dip (4 seconds)
            for (i in 0 until 16) {
                val v = if (isSim) {
                    when (i) {
                        3 -> 10.4f
                        4 -> 9.95f
                        5 -> 10.25f
                        6 -> 11.4f
                        in 7..15 -> 13.8f + (i - 7) * 0.05f
                        else -> 12.5f
                    }
                } else telemetry.value.batteryVoltage
                samples.add(v); crankSamples.add(v)
                _batteryTest.value = _batteryTest.value.copy(
                    phase = BatteryTestPhase.CRANKING,
                    progress = (16 + i + 1) / 48f,
                    samples = samples.toList(),
                    minCrankVoltage = crankSamples.minOrNull()
                )
                delay(250)
            }

            // Phase 3: Charging / Alternator (4 seconds)
            for (i in 0 until 16) {
                val v = if (isSim) 14.22f + ((i % 3) - 1) * 0.04f else telemetry.value.batteryVoltage
                samples.add(v); chargeSamples.add(v)
                _batteryTest.value = _batteryTest.value.copy(
                    phase = BatteryTestPhase.CHARGING,
                    progress = (32 + i + 1) / 48f,
                    samples = samples.toList(),
                    avgChargeVoltage = chargeSamples.average().toFloat(),
                    maxChargeVoltage = chargeSamples.maxOrNull()
                )
                delay(250)
            }

            val restAvg = restSamples.average().toFloat()
            val minCrank = crankSamples.minOrNull() ?: restAvg
            val avgChg = chargeSamples.average().toFloat()
            val maxChg = chargeSamples.maxOrNull() ?: avgChg

            val battVerdict = when {
                restAvg >= 12.3f && minCrank >= 9.6f -> "HEALTHY"
                restAvg >= 11.9f && minCrank >= 9.0f -> "CHECK"
                else -> "WEAK"
            }
            val altVerdict = when {
                avgChg in 13.4f..14.8f -> "HEALTHY"
                avgChg > 14.8f -> "HIGH V"
                else -> "CHECK"
            }
            val advice = buildString {
                append(
                    when (battVerdict) {
                        "HEALTHY" -> "Your battery holds charge well and stayed solid during cranking. "
                        "CHECK" -> "Battery looks slightly low — consider charging it or testing before cold weather. "
                        else -> "Battery dropped low under load — have it load-tested at a shop soon. "
                    }
                )
                append(
                    when (altVerdict) {
                        "HEALTHY" -> "Alternator charging output is right in the ideal 13.5–14.7 V window."
                        "HIGH V" -> "Alternator voltage is higher than normal — inspect the voltage regulator."
                        else -> "Alternator output looks low — check belt tension and charging cable grounds."
                    }
                )
            }

            _batteryTest.value = BatteryTestState(
                phase = BatteryTestPhase.COMPLETE,
                progress = 1f,
                samples = samples.toList(),
                restingVoltage = restAvg,
                minCrankVoltage = minCrank,
                avgChargeVoltage = avgChg,
                maxChargeVoltage = maxChg,
                batteryHealthLabel = battVerdict,
                alternatorHealthLabel = altVerdict,
                recommendation = advice,
                completedAtMs = System.currentTimeMillis()
            )
            DiagHistoryStore.record(
                DiagHistoryEntry(
                    timestampMs = System.currentTimeMillis(),
                    type = DiagEventType.BATTERY_TEST,
                    vehicleId = _activeProfile.value.id,
                    vehicleName = _activeProfile.value.name,
                    ecu = "BAT",
                    summary = "Battery: $battVerdict (Rest ${String.format(java.util.Locale.US, "%.2fV", restAvg)}, Crank ${String.format(java.util.Locale.US, "%.2fV", minCrank)}) · Alt: $altVerdict (${String.format(java.util.Locale.US, "%.2fV", avgChg)})",
                    voltage = restAvg.toDouble(),
                    details = advice
                )
            )
            postToast("Battery & Alternator test complete")
        }
    }

    fun cancelBatteryTest() {
        batteryTestJob?.cancel()
        _batteryTest.value = BatteryTestState()
    }

    private fun updateAccelTimer(snap: TelemetrySnapshot) {
        val st = _accelTimer.value
        val now = snap.timestampMs
        when (st.status) {
            AccelStatus.ARMED -> {
                if (snap.speedKmh >= 4) {
                    accelStartMs = now
                    accelLastTs = now
                    _accelTimer.update {
                        it.copy(
                            status = AccelStatus.RUNNING,
                            elapsedSec = 0f,
                            distanceM = 0.0,
                            zeroToHundredSec = null,
                            quarterMileSec = null,
                            trapKmh = null,
                            peakRpm = snap.rpm
                        )
                    }
                }
            }
            AccelStatus.RUNNING -> {
                val dt = ((now - accelLastTs) / 1000.0).coerceIn(0.0, 0.5)
                accelLastTs = now
                val elapsed = ((now - accelStartMs) / 1000f)
                val newDist = st.distanceM + (snap.speedKmh / 3.6) * dt
                val zero100 = st.zeroToHundredSec ?: if (snap.speedKmh >= 100) elapsed else null
                val peak = max(st.peakRpm, snap.rpm)
                val quarterReached = newDist >= 402.336
                if (quarterReached || elapsed > 35f) {
                    val qSec = if (quarterReached) elapsed else null
                    val trap = if (quarterReached) snap.speedKmh else null
                    val result = AccelRunResult(
                        zeroToHundredSec = zero100,
                        quarterMileSec = qSec,
                        quarterMileTrapKmh = trap,
                        peakRpm = peak,
                        timestampMs = now
                    )
                    _accelTimer.update {
                        it.copy(
                            status = AccelStatus.COMPLETE,
                            elapsedSec = elapsed,
                            distanceM = newDist,
                            zeroToHundredSec = zero100,
                            quarterMileSec = qSec,
                            trapKmh = trap,
                            peakRpm = peak,
                            history = (listOf(result) + it.history).take(8)
                        )
                    }
                } else {
                    _accelTimer.update {
                        it.copy(
                            elapsedSec = elapsed,
                            distanceM = newDist,
                            zeroToHundredSec = zero100,
                            peakRpm = peak
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    fun navigateTo(dest: AppDestination) {
        _currentDestination.value = dest
    }

    fun toggleHud(enabled: Boolean) {
        _hudEnabled.value = enabled
    }

    fun toggleChartPause() {
        _chartPaused.update { !it }
    }

    fun clearCharts() {
        _chartSamples.value = emptyList()
    }

    fun moveGauge(fromIndex: Int, toIndex: Int) {
        _gaugeOrder.update { current ->
            if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return@update current
            val mutable = current.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            mutable
        }
    }

    fun resetGaugeOrder() {
        _gaugeOrder.value = GaugeCardId.entries.toList()
        postToast("Gauge grid reset to default order")
    }

    fun updateSettings(newSettings: AppSettings) {
        _appSettings.value = newSettings
        settingsStore.save(newSettings)
        sessionManager.applySettings(
            pollDelay = newSettings.pollingSpeed.delayMs,
            autoReconnect = newSettings.autoReconnect,
            autoSkip = newSettings.autoSkipUnsupportedPids,
            bgMode = newSettings.backgroundRefreshMode
        )
    }

    fun setAppInForeground(inForeground: Boolean) {
        sessionManager.setAppInForeground(inForeground)
    }

    fun selectVehicleProfile(profile: VehicleProfile) {
        _activeProfile.value = profile
        if (connectionState.value.status == ConnectionStatus.CONNECTED) {
            sessionManager.connect(connectionState.value.transportType, profile, connectionState.value.endpointLabel)
        }
        postToast("Profile switched to ${profile.name}")
    }

    fun addVehicleProfile(profile: VehicleProfile) {
        viewModelScope.launch {
            repository.saveProfile(profile)
            _activeProfile.value = profile
            postToast("Saved ${profile.name}")
        }
    }

    fun setCatalogKindFilter(kind: String) {
        if (_catalogKindFilter.value != kind) {
            _catalogKindFilter.value = kind
            _catalogSelectedMakeSlug.value = null
        }
    }

    fun setCatalogSelectedMake(makeSlug: String?) {
        _catalogSelectedMakeSlug.value = makeSlug
    }

    fun setCatalogSearchQuery(query: String) {
        _catalogSearchQuery.value = query
    }

    fun clearCatalogFilters() {
        _catalogKindFilter.value = "ALL"
        _catalogSelectedMakeSlug.value = null
        _catalogSearchQuery.value = ""
    }

    fun selectCatalogVehicle(entity: CatalogVehicleEntity) {
        val existing = vehicleProfiles.value.find { it.id == entity.id }
        if (existing != null) {
            selectVehicleProfile(existing)
        } else {
            val profile = entity.toVehicleProfile()
            viewModelScope.launch {
                repository.saveProfile(profile)
                _activeProfile.value = profile
                if (connectionState.value.status == ConnectionStatus.CONNECTED) {
                    sessionManager.connect(
                        connectionState.value.transportType,
                        profile,
                        connectionState.value.endpointLabel
                    )
                }
                postToast("Saved ${profile.name} (${entity.id})")
            }
        }
    }

    private var userDisconnected = false

    private fun resolveBtAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter ?: runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()
    }

    fun connectAdapter(type: TransportType, endpoint: String = "") {
        if (type == TransportType.BLUETOOTH_CLASSIC) {
            userDisconnected = false
        }
        val switching = connectionState.value.transportType != type
        if (switching || type != TransportType.SIMULATOR) {
            clearTransientSessionUi()
        }
        sessionManager.connect(type, _activeProfile.value, endpoint)
    }

    fun retryConnection() {
        sessionManager.retryConnection()
    }

    fun disconnectAdapter() {
        userDisconnected = true
        val wasSim = connectionState.value.transportType == TransportType.SIMULATOR
        sessionManager.disconnect()
        if (wasSim) {
            clearTransientSessionUi()
        }
    }

    fun getUnifiedLogLines(): List<String> {
        val list = mutableListOf<Triple<Long, String, String>>()
        AppLogger.getEntriesChronological(1200).forEach { (ts, line) ->
            list.add(Triple(ts, "APP", line))
        }
        terminalLogs.value.forEach { tl ->
            val tsStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(tl.timestampMs))
            list.add(Triple(tl.timestampMs, "OBD", "[$tsStr] [${tl.direction}] ${tl.text}"))
        }
        DiagHistoryStore.getAllEntries().forEach { de ->
            val tsStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(de.timestampMs))
            list.add(Triple(de.timestampMs, "DIAG", "[$tsStr] [${de.type.name}] ${de.ecu}: ${de.summary}"))
        }
        savedTrips.value.forEach { tr ->
            val tsStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(tr.startTimeMs))
            list.add(Triple(tr.startTimeMs, "DIAG", "[$tsStr] [TRIP-SUMMARY] '${tr.title}' (${tr.vehicleName}): Duration ${tr.durationSec}s, Distance ${String.format(Locale.US, "%.2f", tr.distanceKm)} km, Avg Speed ${String.format(Locale.US, "%.1f", tr.avgSpeedKmh)} km/h, Max Speed ${tr.maxSpeedKmh} km/h"))
        }
        return list.sortedBy { it.first }.map { "[${it.second}] ${it.third}" }
    }

    /**
     * Writes apexobd_log_yyyyMMdd_HHmmss.txt (UTF-8) to /sdcard/Download/ApexOBD/ and any mounted
     * head-unit USB drive (/storage/udisk, /storage/udiskh, /storage/udisk3 -> ApexOBD/).
     * Returns the full list of saved paths, or an exact error if nothing could be written.
     */
    fun saveUnifiedLog(context: Context): Result<String> = runCatching {
        val lines = getUnifiedLogLines()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "apexobd_log_$timestamp.txt"
        val content = lines.joinToString("\n").ifBlank { "(No log entries recorded yet.)\n" }
        val savedPaths = mutableListOf<String>()
        val errors = mutableListOf<String>()

        // 1. Primary target: /sdcard/Download/ApexOBD/
        val primaryDir = File(android.os.Environment.getExternalStorageDirectory(), "Download/ApexOBD")
        runCatching {
            if (!primaryDir.exists() && !primaryDir.mkdirs()) {
                throw java.io.IOException("Could not create ${primaryDir.absolutePath}")
            }
            val primaryFile = File(primaryDir, fileName)
            primaryFile.writeText(content, Charsets.UTF_8)
            savedPaths.add(primaryFile.absolutePath)
        }.onFailure { err ->
            errors.add("${primaryDir.absolutePath}: ${err.message ?: err.javaClass.simpleName}")
            // Scoped-storage fallback on Android 10+ if public Download isn't writable
            context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)?.let { extDownloads ->
                runCatching {
                    val appLogDir = File(extDownloads, "ApexOBD")
                    if (!appLogDir.exists()) appLogDir.mkdirs()
                    val fallbackFile = File(appLogDir, fileName)
                    fallbackFile.writeText(content, Charsets.UTF_8)
                    savedPaths.add(fallbackFile.absolutePath)
                }.onFailure { fbErr ->
                    errors.add("${extDownloads.absolutePath}/ApexOBD: ${fbErr.message ?: fbErr.javaClass.simpleName}")
                }
            }
        }

        // 2. Also write to any mounted USB drive under ApexOBD/
        listOf("/storage/udisk", "/storage/udiskh", "/storage/udisk3").forEach { usbRootPath ->
            val usbRoot = File(usbRootPath)
            if (usbRoot.exists() && usbRoot.isDirectory) {
                val udiskDir = File(usbRoot, "ApexOBD")
                runCatching {
                    if (!udiskDir.exists() && !udiskDir.mkdirs()) {
                        throw java.io.IOException("Could not create ${udiskDir.absolutePath}")
                    }
                    val usbFile = File(udiskDir, fileName)
                    usbFile.writeText(content, Charsets.UTF_8)
                    savedPaths.add(usbFile.absolutePath)
                }.onFailure { err ->
                    errors.add("${udiskDir.absolutePath}: ${err.message ?: err.javaClass.simpleName}")
                }
            }
        }

        if (savedPaths.isEmpty()) {
            throw java.io.IOException(errors.joinToString("; ").ifBlank { "No writable storage location found." })
        }

        buildString {
            append("Saved:\n")
            savedPaths.forEach { appendLine(it) }
            if (errors.isNotEmpty()) {
                append("Warnings:\n")
                errors.forEach { appendLine(it) }
            }
        }.trim()
    }

    fun shareUnifiedLog() {
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    val lines = getUnifiedLogLines()
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val fileName = "apexobd_log_$timestamp.txt"
                    val content = lines.joinToString("\n").ifBlank { "(No log entries recorded yet.)\n" }
                    // Share strictly from cache/exports (configured in res/xml/file_paths.xml)
                    val exportDir = File(getApplication<Application>().cacheDir, "exports").apply { if (!exists()) mkdirs() }
                    val outFile = File(exportDir, fileName)
                    outFile.writeText(content, Charsets.UTF_8)
                    outFile
                }
                ExportManager.shareFile(
                    getApplication(),
                    file,
                    "text/plain",
                    "Share ApexOBD Unified Log"
                )
            }.onFailure {
                AppLogger.error("EXPORT", "Unified log share failed", it)
                postToast("Share failed: ${it.message}")
            }
        }
    }

    fun clearUnifiedLog() {
        AppLogger.clear()
        DiagHistoryStore.clear()
        clearTerminalLogs()
        postToast("Logs cleared (trips preserved)")
    }

    private fun clearTransientSessionUi() {
        lastSampleTs = 0L
        smoothedInstantLph = null
        smoothedInstantL100 = null
        wasHardAccel = false
        _chartSamples.value = emptyList()
        _fuelStats.value = FuelStatsState()
    }

    fun refreshPairedClassicDevices() {
        BluetoothDeviceDiscovery.stopBleScan()
        _isScanningDevices.value = false
        BluetoothDeviceDiscovery.getPairedClassicDevices(getApplication())
            .onSuccess { list ->
                _discoveredDevices.value = list
                _deviceScanMessage.value = if (list.isEmpty()) {
                    "No paired Bluetooth devices found. Pair your ELM327 in Android Bluetooth settings first."
                } else {
                    null
                }
            }
            .onFailure { err ->
                _discoveredDevices.value = emptyList()
                _deviceScanMessage.value = err.message
            }
    }

    fun startBleScan() {
        _discoveredDevices.value = emptyList()
        _deviceScanMessage.value = null
        _isScanningDevices.value = true
        BluetoothDeviceDiscovery.startBleScan(
            context = getApplication(),
            onDeviceFound = { device ->
                _discoveredDevices.update { current ->
                    val existing = current.indexOfFirst { it.address == device.address }
                    val updated = if (existing >= 0) {
                        current.toMutableList().apply { set(existing, device) }
                    } else {
                        current + device
                    }
                    updated.sortedWith(
                        compareByDescending<DiscoveredObdDevice> { it.isLikelyObd }
                            .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                    )
                }
            },
            onError = { msg ->
                _deviceScanMessage.value = msg
            },
            onFinished = {
                _isScanningDevices.value = false
                if (_discoveredDevices.value.isEmpty() && _deviceScanMessage.value == null) {
                    _deviceScanMessage.value = "No BLE adapters found nearby. Make sure your adapter is powered on."
                }
            }
        )
    }

    fun stopBleScan() {
        BluetoothDeviceDiscovery.stopBleScan()
        _isScanningDevices.value = false
    }

    fun clearDiscoveredDevices() {
        BluetoothDeviceDiscovery.stopBleScan()
        _isScanningDevices.value = false
        _discoveredDevices.value = emptyList()
        _deviceScanMessage.value = null
    }

    fun setEcuTarget(target: EcuTarget) {
        sessionManager.setEcuTarget(target)
    }

    fun setSimDriveMode(mode: SimDriveMode) {
        _simDriveMode.value = mode
        sessionManager.setSimDriveMode(mode)
    }

    fun triggerWotLaunch() {
        _accelTimer.update {
            it.copy(
                status = AccelStatus.ARMED,
                elapsedSec = 0f,
                distanceM = 0.0,
                zeroToHundredSec = null,
                quarterMileSec = null,
                trapKmh = null,
                peakRpm = 0
            )
        }
        _simDriveMode.value = SimDriveMode.WOT_PULL
        sessionManager.triggerWotPull()
        postToast("Launch timer armed · WOT pull started")
    }

    fun armAccelTimer() {
        _accelTimer.update {
            it.copy(
                status = AccelStatus.ARMED,
                elapsedSec = 0f,
                distanceM = 0.0,
                zeroToHundredSec = null,
                quarterMileSec = null,
                trapKmh = null,
                peakRpm = 0
            )
        }
        postToast("Timer armed — accelerate from standstill")
    }

    fun resetAccelTimer() {
        _accelTimer.update { it.copy(status = AccelStatus.IDLE, elapsedSec = 0f, distanceM = 0.0) }
    }

    fun injectDemoFault() {
        if (connectionState.value.transportType != TransportType.SIMULATOR ||
            connectionState.value.status != ConnectionStatus.CONNECTED
        ) {
            postToast("Enable Demo Simulator in Settings to inject demo faults")
            return
        }
        sessionManager.injectSampleFault()
        postToast("Demo faults injected (P0301 & P0133)")
    }

    fun refreshDiagnostics() {
        sessionManager.refreshDiagnostics()
    }

    fun clearDtcs() {
        sessionManager.clearDtcs { ok ->
            postToast(if (ok) "Trouble codes cleared (Mode $04)" else "Failed to clear DTCs")
        }
    }

    fun sendRawCommand(command: String) {
        sessionManager.sendRawCommand(command)
    }

    fun clearTerminalLogs() {
        sessionManager.clearTerminalLogs()
    }

    fun toggleTripRecording() {
        val current = _tripRecording.value
        if (!current.isRecording) {
            tripSamples.clear()
            speedSum = 0.0
            _tripRecording.value = TripRecordingState(
                isRecording = true,
                startTimeMs = System.currentTimeMillis(),
                minVoltage = telemetry.value.batteryVoltage.toDouble().coerceAtLeast(10.0)
            )
            postToast("Trip logging started")
        } else {
            val end = System.currentTimeMillis()
            val arr = JSONArray()
            tripSamples.forEach { arr.put(it) }
            val avgSpeed = if (tripSamples.isNotEmpty()) speedSum / tripSamples.size else 0.0
            val trip = TripRecord(
                title = "${_activeProfile.value.name} Log",
                vehicleName = "${_activeProfile.value.yearRange} ${_activeProfile.value.name}",
                startTimeMs = current.startTimeMs,
                endTimeMs = end,
                durationSec = max(1, current.durationSec),
                distanceKm = current.distanceKm,
                avgSpeedKmh = avgSpeed,
                maxSpeedKmh = current.maxSpeedKmh,
                maxRpm = current.maxRpm,
                maxCoolantC = current.maxCoolantC,
                minVoltage = current.minVoltage,
                dtcSnapshotCount = dtcs.value.size,
                zeroToHundredSec = _accelTimer.value.zeroToHundredSec,
                quarterMileSec = _accelTimer.value.quarterMileSec,
                samplesJson = arr.toString()
            )
            _tripRecording.value = TripRecordingState(isRecording = false)
            viewModelScope.launch {
                repository.saveTrip(trip)
                postToast("Trip saved (${trip.durationSec}s · ${tripSamples.size} frames)")
            }
        }
    }

    fun deleteTrip(id: Long) {
        viewModelScope.launch { repository.deleteTrip(id) }
    }

    fun exportTripCsv(trip: TripRecord) {
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) { ExportManager.exportTripCsv(getApplication(), trip) }
                ExportManager.shareFile(getApplication(), file, "text/csv", "Export Trip CSV")
            }.onFailure {
                postToast("CSV export failed: ${it.message}")
            }
        }
    }

    fun exportTripJson(trip: TripRecord) {
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) { ExportManager.exportTripJson(getApplication(), trip) }
                ExportManager.shareFile(getApplication(), file, "application/json", "Export Trip JSON")
            }.onFailure {
                postToast("JSON export failed: ${it.message}")
            }
        }
    }

    private fun buildReportPayload(
        period: ReportPeriod,
        selectedTrip: TripRecord?
    ): FullReportPayload {
        return FullReportPayload(
            period = period,
            selectedTrip = selectedTrip,
            allTrips = savedTrips.value,
            profile = _activeProfile.value,
            vehicleInfo = vehicleInfo.value,
            settings = _appSettings.value,
            telemetry = telemetry.value,
            fuelStats = _fuelStats.value,
            fillUps = _fillUps.value,
            dtcs = dtcs.value,
            freezeFrame = freezeFrame.value,
            readiness = readiness.value,
            mode06 = mode06Results.value,
            batteryTest = _batteryTest.value,
            maintenanceItems = _maintenanceItems.value,
            currentOdometerKm = _odometerKm.value,
            customPids = _customPids.value
        )
    }

    fun exportFullReportPdf(period: ReportPeriod, selectedTrip: TripRecord? = null) {
        viewModelScope.launch {
            runCatching {
                val payload = buildReportPayload(period, selectedTrip)
                val file = withContext(Dispatchers.IO) {
                    ReportExporter.exportFullPdf(getApplication(), payload)
                }
                _pendingPdfReport.value = PendingPdfReport(file = file, title = "${period.label} PDF Report")
            }.onFailure {
                AppLogger.error("EXPORT", "PDF export failed", it)
                postToast("PDF export failed: ${it.message}")
            }
        }
    }

    fun dismissPendingPdf() {
        _pendingPdfReport.value = null
    }

    fun sharePendingPdf(report: PendingPdfReport) {
        runCatching {
            ExportManager.shareFile(
                getApplication(),
                report.file,
                "application/pdf",
                "Share ${report.title}"
            )
        }.onFailure {
            AppLogger.error("EXPORT", "PDF share failed", it)
            postToast("PDF share failed: ${it.message}")
        }
    }

    /**
     * Copies a generated PDF report into /sdcard/Download/ApexOBD/ and any mounted USB drive
     * (/storage/udisk, /storage/udiskh, /storage/udisk3 -> ApexOBD/). Returns all saved full paths.
     */
    fun savePdfToStorage(context: Context, sourceFile: File): Result<String> = runCatching {
        val fileName = sourceFile.name
        val savedPaths = mutableListOf<String>()
        val errors = mutableListOf<String>()

        val primaryDir = File(android.os.Environment.getExternalStorageDirectory(), "Download/ApexOBD")
        runCatching {
            if (!primaryDir.exists() && !primaryDir.mkdirs()) {
                throw java.io.IOException("Could not create ${primaryDir.absolutePath}")
            }
            val dst = File(primaryDir, fileName)
            sourceFile.copyTo(dst, overwrite = true)
            savedPaths.add(dst.absolutePath)
        }.onFailure { err ->
            errors.add("${primaryDir.absolutePath}: ${err.message ?: err.javaClass.simpleName}")
            context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)?.let { extDownloads ->
                runCatching {
                    val appDir = File(extDownloads, "ApexOBD")
                    if (!appDir.exists()) appDir.mkdirs()
                    val fallbackDst = File(appDir, fileName)
                    sourceFile.copyTo(fallbackDst, overwrite = true)
                    savedPaths.add(fallbackDst.absolutePath)
                }.onFailure { fbErr ->
                    errors.add("${extDownloads.absolutePath}/ApexOBD: ${fbErr.message ?: fbErr.javaClass.simpleName}")
                }
            }
        }

        listOf("/storage/udisk", "/storage/udiskh", "/storage/udisk3").forEach { usbRootPath ->
            val usbRoot = File(usbRootPath)
            if (usbRoot.exists() && usbRoot.isDirectory) {
                val udiskDir = File(usbRoot, "ApexOBD")
                runCatching {
                    if (!udiskDir.exists() && !udiskDir.mkdirs()) {
                        throw java.io.IOException("Could not create ${udiskDir.absolutePath}")
                    }
                    val usbDst = File(udiskDir, fileName)
                    sourceFile.copyTo(usbDst, overwrite = true)
                    savedPaths.add(usbDst.absolutePath)
                }.onFailure { err ->
                    errors.add("${udiskDir.absolutePath}: ${err.message ?: err.javaClass.simpleName}")
                }
            }
        }

        if (savedPaths.isEmpty()) {
            throw java.io.IOException(errors.joinToString("; ").ifBlank { "No writable storage location found." })
        }

        buildString {
            append("Saved:\n")
            savedPaths.forEach { appendLine(it) }
            if (errors.isNotEmpty()) {
                append("Warnings:\n")
                errors.forEach { appendLine(it) }
            }
        }.trim()
    }

    fun exportPeriodCsv(period: ReportPeriod, selectedTrip: TripRecord? = null) {
        viewModelScope.launch {
            runCatching {
                val payload = buildReportPayload(period, selectedTrip)
                val file = withContext(Dispatchers.IO) {
                    ReportExporter.exportPeriodCsv(getApplication(), payload)
                }
                ExportManager.shareFile(
                    getApplication(),
                    file,
                    "text/csv",
                    "Share ${period.label} CSV Report"
                )
            }.onFailure {
                postToast("CSV export failed: ${it.message}")
            }
        }
    }

    fun exportPeriodJson(period: ReportPeriod, selectedTrip: TripRecord? = null) {
        viewModelScope.launch {
            runCatching {
                val payload = buildReportPayload(period, selectedTrip)
                val file = withContext(Dispatchers.IO) {
                    ReportExporter.exportPeriodJson(getApplication(), payload)
                }
                ExportManager.shareFile(
                    getApplication(),
                    file,
                    "application/json",
                    "Share ${period.label} JSON Report"
                )
            }.onFailure {
                AppLogger.error("EXPORT", "JSON export failed", it)
                postToast("JSON export failed: ${it.message}")
            }
        }
    }

    fun exportHealthReportPdf() {
        exportFullReportPdf(ReportPeriod.TRIP, null)
    }

    fun setDemoModeEnabled(enabled: Boolean) {
        val updated = _appSettings.value.copy(demoModeEnabled = enabled)
        updateSettings(updated)
        if (enabled) {
            AppLogger.info("APP", "Demo Simulator turned ON from Settings")
            clearTransientSessionUi()
            sessionManager.connect(TransportType.SIMULATOR, _activeProfile.value)
            postToast("Demo Simulator enabled")
        } else {
            AppLogger.info("APP", "Demo Simulator turned OFF from Settings")
            if (connectionState.value.transportType == TransportType.SIMULATOR) {
                sessionManager.disconnect()
                clearTransientSessionUi()
            }
            postToast("Demo Simulator disabled — ready for real adapter")
        }
    }

    fun exportAiDiagnosticMarkdown() {
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    DiagHistoryStore.exportAiDiagnosticMarkdown(
                        context = getApplication(),
                        profile = _activeProfile.value,
                        info = vehicleInfo.value,
                        settings = _appSettings.value,
                        telemetry = telemetry.value,
                        dtcs = dtcs.value,
                        freezeFrame = freezeFrame.value,
                        readiness = readiness.value,
                        mode06 = mode06Results.value,
                        batteryTest = _batteryTest.value
                    )
                }
                AppLogger.info("EXPORT", "Exported AI diagnostic Markdown history (${file.length()} bytes)")
                ExportManager.shareFile(
                    getApplication(),
                    file,
                    "text/markdown",
                    "Share AI Diagnostic History (.md)"
                )
            }.onFailure {
                AppLogger.error("EXPORT", "AI Markdown export failed", it)
                postToast("AI report export failed: ${it.message}")
            }
        }
    }

    fun exportAiDiagnosticJson() {
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    DiagHistoryStore.exportAiDiagnosticJson(
                        context = getApplication(),
                        profile = _activeProfile.value,
                        info = vehicleInfo.value,
                        dtcs = dtcs.value,
                        mode06 = mode06Results.value,
                        batteryTest = _batteryTest.value
                    )
                }
                AppLogger.info("EXPORT", "Exported AI diagnostic JSON history (${file.length()} bytes)")
                ExportManager.shareFile(
                    getApplication(),
                    file,
                    "application/json",
                    "Share AI Diagnostic History (.json)"
                )
            }.onFailure {
                AppLogger.error("EXPORT", "AI JSON export failed", it)
                postToast("AI JSON export failed: ${it.message}")
            }
        }
    }

    fun clearDiagHistory() {
        DiagHistoryStore.clear()
        AppLogger.info("DIAG", "Diagnostic history cleared by user")
        postToast("Diagnostic history cleared")
    }

    fun exportAppErrorLog() {
        shareUnifiedLog()
    }

    fun clearAppErrorLog() {
        clearUnifiedLog()
    }

    fun getRecentAppLogLines(): List<String> = getUnifiedLogLines().takeLast(120).reversed()

    fun consumeToast() {
        _statusToast.value = null
    }

    private fun postToast(msg: String) {
        _statusToast.value = msg
    }

    override fun onCleared() {
        super.onCleared()
        BluetoothDeviceDiscovery.stopBleScan()
        sessionManager.release()
    }
}
