package com.example.obd

import android.content.Context
import com.example.data.AppLogger
import com.example.data.DiagEventType
import com.example.data.DiagHistoryEntry
import com.example.data.DiagHistoryStore
import com.example.domain.model.BackgroundRefreshMode
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.DiagScanState
import com.example.domain.model.DtcCategory
import com.example.domain.model.DtcRecord
import com.example.domain.model.EcuTarget
import com.example.domain.model.FreezeFrame
import com.example.domain.model.Mode06Result
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.SimDriveMode
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TerminalLogLine
import com.example.domain.model.TransportType
import com.example.domain.model.VehicleInfo
import com.example.domain.model.VehicleProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds

/**
 * Dedicated background-dispatcher ELM327 session manager.
 *
 * Guarantees serial I/O never blocks the UI thread via [ioDispatcher] + [commandMutex].
 * Key reliability improvements from real-car Bluetooth field testing:
 * - Starts live PID polling immediately after AT initialization (no 20s startup freeze)
 * - Tracks live data freshness (`lastDataTimestampMs`, `isDataLive`, `dataAgeMs`, `packetsReceived`)
 * - Automatically skips PIDs that repeatedly return NO DATA so polling stays fast
 * - Detects dead sockets (`OBD_LINK_LOST`) and auto-reconnects up to 3 times unless user disconnected
 * - Yields polling cleanly during diagnostic scans and always resumes immediately afterward
 * - Reports explicit scan step progress and completion banner state via [diagScanState]
 */
class ObdSessionManager(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val commandMutex = Mutex()

    val mockTransport = MockObdTransport()
    @Volatile
    private var transport: ObdTransport? = null
    private var connectJob: Job? = null
    private var vehicleInfoJob: Job? = null
    private var diagScanJob: Job? = null
    private var pollJob: Job? = null
    private var watchdogJob: Job? = null
    private val sessionGeneration = AtomicLong(0L)

    private val _connectionState = MutableStateFlow(ObdConnectionState())
    val connectionState: StateFlow<ObdConnectionState> = _connectionState.asStateFlow()

    private val _telemetry = MutableStateFlow(TelemetrySnapshot())
    val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

    private val _dtcs = MutableStateFlow<List<DtcRecord>>(emptyList())
    val dtcs: StateFlow<List<DtcRecord>> = _dtcs.asStateFlow()

    private val _freezeFrame = MutableStateFlow<FreezeFrame?>(null)
    val freezeFrame: StateFlow<FreezeFrame?> = _freezeFrame.asStateFlow()

    private val _readiness = MutableStateFlow<List<ReadinessMonitor>>(emptyList())
    val readiness: StateFlow<List<ReadinessMonitor>> = _readiness.asStateFlow()

    private val _mode06Results = MutableStateFlow<List<Mode06Result>>(emptyList())
    val mode06Results: StateFlow<List<Mode06Result>> = _mode06Results.asStateFlow()

    private val _vehicleInfo = MutableStateFlow(VehicleInfo())
    val vehicleInfo: StateFlow<VehicleInfo> = _vehicleInfo.asStateFlow()

    private val _terminalLogs = MutableStateFlow<List<TerminalLogLine>>(emptyList())
    val terminalLogs: StateFlow<List<TerminalLogLine>> = _terminalLogs.asStateFlow()

    private val _diagScanState = MutableStateFlow(DiagScanState())
    val diagScanState: StateFlow<DiagScanState> = _diagScanState.asStateFlow()

    private val _isScanningDiag = MutableStateFlow(false)
    val isScanningDiag: StateFlow<Boolean> = _isScanningDiag.asStateFlow()

    @Volatile
    private var userRequestedDisconnect = false

    @Volatile
    private var pausePollingForDiag = false

    @Volatile
    private var pollDelayMs: Long = 80L

    @Volatile
    private var autoReconnectEnabled: Boolean = true

    @Volatile
    private var autoSkipUnsupported: Boolean = true

    @Volatile
    private var appInForeground: Boolean = true

    @Volatile
    private var backgroundRefreshMode: BackgroundRefreshMode = BackgroundRefreshMode.SMART_SAVER

    private val pollWake = Channel<Unit>(Channel.CONFLATED)
    private val watchdogWake = Channel<Unit>(Channel.CONFLATED)

    private var activeProfile: VehicleProfile? = null
    private var activeTransportType: TransportType = TransportType.BLUETOOTH_CLASSIC
    private var activeEndpoint: String = ""
    private var consecutiveBusErrors = 0
    private var unsupportedPidCounts = mutableMapOf<String, Int>()
    private val disabledPids = mutableSetOf<String>()
    private val supportedPids = mutableSetOf<String>()

    fun applySettings(
        pollDelay: Long,
        autoReconnect: Boolean,
        autoSkip: Boolean,
        bgMode: BackgroundRefreshMode = BackgroundRefreshMode.SMART_SAVER
    ) {
        pollDelayMs = pollDelay.coerceIn(30L, 500L)
        autoReconnectEnabled = autoReconnect
        autoSkipUnsupported = autoSkip
        backgroundRefreshMode = bgMode
        if (!autoSkip) disabledPids.clear()
        updateKeepAliveService()
        pollWake.trySend(Unit)
        watchdogWake.trySend(Unit)
    }

    fun setAppInForeground(inForeground: Boolean) {
        if (appInForeground == inForeground) return
        appInForeground = inForeground
        updateKeepAliveService()
        if (inForeground) {
            // Wake both loops immediately so data refreshes within <150ms returning from Maps
            pollWake.trySend(Unit)
            watchdogWake.trySend(Unit)
            ensurePollingAlive()
        }
    }

    private fun updateKeepAliveService() {
        val shouldKeepAlive = !appInForeground &&
            !userRequestedDisconnect &&
            activeTransportType != TransportType.SIMULATOR &&
            _connectionState.value.status == ConnectionStatus.CONNECTED &&
            backgroundRefreshMode != BackgroundRefreshMode.PAUSE_BACKGROUND

        if (shouldKeepAlive) {
            val modeDesc = if (backgroundRefreshMode == BackgroundRefreshMode.SMART_SAVER) {
                "Low-power background refresh active · Tap to return"
            } else {
                "Full-speed background refresh active · Tap to return"
            }
            ObdKeepAliveService.start(context, modeDesc)
        } else {
            ObdKeepAliveService.stop(context)
        }
    }

    fun connect(
        type: TransportType,
        profile: VehicleProfile,
        endpoint: String = ""
    ) {
        val myGen = sessionGeneration.incrementAndGet()
        val switchingTransport = activeTransportType != type || type != TransportType.SIMULATOR
        userRequestedDisconnect = false
        pausePollingForDiag = false
        activeProfile = profile
        activeTransportType = type
        activeEndpoint = endpoint
        cancelAllJobs()
        resetPidTracking()

        // Never let leftover simulator VIN/DTCs/Mode06/telemetry leak into a real car session
        if (switchingTransport) {
            clearSessionData()
        }

        connectJob = scope.launch {
            // Always kill the mock simulator immediately when connecting to real hardware
            if (type != TransportType.SIMULATOR) {
                runCatching { mockTransport.disconnect() }
            }
            val ok = openAndInitialize(type, profile, endpoint, attempt = 0, expectedGen = myGen)
            if (myGen != sessionGeneration.get()) return@launch
            if (!ok) {
                DiagHistoryStore.record(
                    DiagHistoryEntry(
                        timestampMs = System.currentTimeMillis(),
                        type = DiagEventType.CONNECTION,
                        vehicleId = profile.id,
                        vehicleName = profile.name,
                        ecu = _connectionState.value.activeEcu.shortName,
                        summary = "Failed to connect via ${type.label}",
                        details = _connectionState.value.lastError.orEmpty()
                    )
                )
                return@launch
            }

            DiagHistoryStore.record(
                DiagHistoryEntry(
                    timestampMs = System.currentTimeMillis(),
                    type = DiagEventType.CONNECTION,
                    vehicleId = profile.id,
                    vehicleName = profile.name,
                    ecu = _connectionState.value.activeEcu.shortName,
                    summary = "Connected via ${type.label} (${endpoint.ifBlank { type.name }})"
                )
            )

            // Query supported PID bitmasks quickly so we poll real ECU sensors accurately
            discoverSupportedPidsInternal(myGen)
            if (myGen != sessionGeneration.get()) return@launch

            // Start live polling immediately so RPM / Speed / Coolant / Voltage appear within <1s!
            startWatchdogLoop(myGen)
            startPollingLoop(myGen)

            // For the built-in simulator, populate Mode $09 + initial diagnostics immediately
            // without delaying real hardware startup.
            if (type == TransportType.SIMULATOR) {
                readVehicleInfoInternal(myGen)
                if (myGen == sessionGeneration.get()) scanDiagnosticsInternal(myGen)
            } else {
                // On real adapters, gently fetch VIN/CalID in the background after polling starts
                vehicleInfoJob?.cancel()
                vehicleInfoJob = scope.launch {
                    delay(900.milliseconds)
                    if (myGen == sessionGeneration.get() && !userRequestedDisconnect && isActiveTransportConnected()) {
                        readVehicleInfoInternal(myGen)
                    }
                }
            }
        }
    }

    fun retryConnection() {
        val profile = activeProfile ?: return
        connect(activeTransportType, profile, activeEndpoint)
    }

    fun disconnect() {
        val myGen = sessionGeneration.incrementAndGet()
        val wasSim = activeTransportType == TransportType.SIMULATOR
        userRequestedDisconnect = true
        pausePollingForDiag = false
        ObdKeepAliveService.stop(context)
        cancelAllJobs()
        val oldTransport = transport
        transport = null
        if (wasSim) {
            clearSessionData()
        }
        _connectionState.update {
            it.copy(
                status = ConnectionStatus.DISCONNECTED,
                protocolLabel = "Disconnected",
                endpointLabel = "Not connected",
                latencyMs = 0,
                initProgress = "",
                isDataLive = false,
                dataAgeMs = 0L,
                reconnectAttempt = 0
            )
        }
        scope.launch {
            commandMutex.withLock {
                runCatching { mockTransport.disconnect() }
                runCatching { oldTransport?.disconnect() }
                if (myGen == sessionGeneration.get()) {
                    appendLog("SYS", "Disconnected from adapter.")
                }
            }
        }
    }

    fun clearSessionData() {
        _telemetry.value = TelemetrySnapshot()
        _dtcs.value = emptyList()
        _freezeFrame.value = null
        _readiness.value = emptyList()
        _mode06Results.value = emptyList()
        _vehicleInfo.value = VehicleInfo()
        _diagScanState.value = DiagScanState()
    }

    private fun isActiveTransportConnected(): Boolean = transport?.isConnected == true

    private fun isSimulatorActive(): Boolean =
        activeTransportType == TransportType.SIMULATOR && transport === mockTransport

    fun setEcuTarget(target: EcuTarget) {
        val myGen = sessionGeneration.get()
        scope.launch {
            commandMutex.withLock {
                if (myGen != sessionGeneration.get()) return@withLock
                if (isActiveTransportConnected()) {
                    executeLocked("ATSH ${target.txHeader}", timeoutMs = 1500L)
                }
                resetPidTracking()
                _connectionState.update { it.copy(activeEcu = target) }
                appendLog("SYS", "Switched ECU header to ${target.fullName}")
            }
            if (myGen == sessionGeneration.get() && isActiveTransportConnected()) {
                scanDiagnosticsInternal(myGen)
            }
        }
    }

    fun setSimDriveMode(mode: SimDriveMode) {
        if (!isSimulatorActive()) return
        mockTransport.driveMode = mode
        appendLog("SYS", "Simulator drive mode → ${mode.label}")
    }

    fun triggerWotPull() {
        if (!isSimulatorActive()) return
        mockTransport.triggerWotPull()
        appendLog("SYS", "Simulator WOT launch pull armed (0 → 175 km/h)")
    }

    fun injectSampleFault() {
        if (!isSimulatorActive()) {
            appendLog("SYS", "Ignored demo fault request — simulator is not active.")
            return
        }
        mockTransport.injectSampleFault()
        appendLog("SYS", "Injected demo faults P0301 (Stored) & P0133 (Pending)")
        val myGen = sessionGeneration.get()
        if (isActiveTransportConnected()) {
            diagScanJob?.cancel()
            diagScanJob = scope.launch { scanDiagnosticsInternal(myGen) }
        }
    }

    fun refreshDiagnostics() {
        if (!isActiveTransportConnected()) {
            _diagScanState.update {
                it.copy(
                    isScanning = false,
                    stepLabel = "",
                    progress = 0f,
                    errorMessage = "Adapter is not connected. Connect in Garage and try again.",
                    hasCompletedRun = false
                )
            }
            return
        }
        if (_isScanningDiag.value) return
        val myGen = sessionGeneration.get()
        diagScanJob?.cancel()
        diagScanJob = scope.launch { scanDiagnosticsInternal(myGen) }
    }

    fun clearDtcs(onResult: (Boolean) -> Unit = {}) {
        if (!isActiveTransportConnected()) {
            onResult(false)
            return
        }
        val myGen = sessionGeneration.get()
        scope.launch {
            pausePollingForDiag = true
            val ok = try {
                commandMutex.withLock {
                    if (myGen != sessionGeneration.get()) return@withLock false
                    val raw = executeLocked("04", timeoutMs = 3000L)
                    ObdProtocolParser.isClearCodesSuccess(raw)
                }
            } finally {
                if (myGen == sessionGeneration.get()) pausePollingForDiag = false
            }
            if (myGen != sessionGeneration.get()) return@launch
            if (ok) {
                appendLog("SYS", "Mode $04 accepted — trouble codes cleared.")
                val p = activeProfile
                DiagHistoryStore.record(
                    DiagHistoryEntry(
                        timestampMs = System.currentTimeMillis(),
                        type = DiagEventType.DTC_CLEARED,
                        vehicleId = p?.id.orEmpty(),
                        vehicleName = p?.name.orEmpty(),
                        ecu = _connectionState.value.activeEcu.shortName,
                        summary = "Trouble codes cleared via Mode $04"
                    )
                )
                scanDiagnosticsInternal(myGen)
            } else {
                appendLog("ERR", "Failed to clear DTCs (check ignition ON / engine OFF).")
            }
            onResult(ok)
        }
    }

    fun sendRawCommand(cmd: String) {
        if (!isActiveTransportConnected() || cmd.isBlank()) return
        val myGen = sessionGeneration.get()
        scope.launch {
            commandMutex.withLock {
                if (myGen != sessionGeneration.get()) return@withLock
                executeLocked(cmd.trim().uppercase(), timeoutMs = 2500L)
            }
        }
    }

    suspend fun queryCommand(cmd: String): String {
        if (!isActiveTransportConnected() || cmd.isBlank()) return "NOT CONNECTED"
        val myGen = sessionGeneration.get()
        return commandMutex.withLock {
            if (myGen != sessionGeneration.get()) return@withLock "NOT CONNECTED"
            executeLocked(cmd.trim().uppercase(), timeoutMs = 2500L, log = true)
        }
    }

    fun clearTerminalLogs() {
        _terminalLogs.value = emptyList()
    }

    private fun resetPidTracking() {
        consecutiveBusErrors = 0
        unsupportedPidCounts.clear()
        disabledPids.clear()
        supportedPids.clear()
    }

    private suspend fun discoverSupportedPidsInternal(expectedGen: Long) {
        val found = mutableSetOf<String>()
        var switchedToAutoProto = false
        var updatedProtoLabel: String? = null
        commandMutex.withLock {
            if (expectedGen != sessionGeneration.get()) return@withLock
            listOf("0100" to 0x00, "0120" to 0x20, "0140" to 0x40).forEach { (cmd, base) ->
                if (expectedGen != sessionGeneration.get() || !isActiveTransportConnected()) return@withLock
                val timeout = if (cmd == "0100") 4500L else 2000L
                var raw = executeLocked(cmd, timeoutMs = timeout, log = true)
                // If a profile locked ATSP6 (or another protocol) fails 0100, retry with auto protocol (ATSP0).
                if (cmd == "0100" && raw != OBD_LINK_LOST &&
                    ObdProtocolParser.parseSupportedPids(raw, cmd, base).isEmpty() &&
                    activeProfile?.protocolCode != "ATSP0" &&
                    !switchedToAutoProto
                ) {
                    switchedToAutoProto = true
                    appendLog("SYS", "0100 failed on ${activeProfile?.protocolCode}; falling back to auto protocol (ATSP0)...")
                    val sp0 = executeLocked("ATSP0", timeoutMs = 1500L, log = true)
                    if (sp0 != OBD_LINK_LOST) {
                        delay(200.milliseconds)
                        raw = executeLocked("0100", timeoutMs = 4500L, log = true)
                        if (raw != OBD_LINK_LOST && ObdProtocolParser.parseSupportedPids(raw, cmd, base).isNotEmpty()) {
                            updatedProtoLabel = resolveProtocolLabel(activeProfile?.protocol ?: "Auto (ATSP0)")
                        }
                    }
                }
                if (raw != OBD_LINK_LOST) {
                    found.addAll(ObdProtocolParser.parseSupportedPids(raw, cmd, base))
                }
            }
        }
        updatedProtoLabel?.let { label ->
            if (expectedGen == sessionGeneration.get()) {
                _connectionState.update { it.copy(protocolLabel = label) }
                appendLog("SYS", "Protocol locked (auto): $label")
            }
        }
        if (expectedGen == sessionGeneration.get() && found.isNotEmpty()) {
            supportedPids.clear()
            supportedPids.addAll(found)
            _telemetry.update { it.copy(supportedPids = found) }
            appendLog("SYS", "ECU reports ${found.size} supported Mode 01 PIDs.")
        }
    }

    private fun cancelAllJobs() {
        connectJob?.cancel()
        connectJob = null
        vehicleInfoJob?.cancel()
        vehicleInfoJob = null
        diagScanJob?.cancel()
        diagScanJob = null
        pollJob?.cancel()
        pollJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        _isScanningDiag.value = false
    }

    private suspend fun openAndInitialize(
        type: TransportType,
        profile: VehicleProfile,
        endpoint: String,
        attempt: Int,
        expectedGen: Long
    ): Boolean = commandMutex.withLock {
        if (expectedGen != sessionGeneration.get()) return@withLock false
        runCatching { transport?.disconnect() }
        if (type != TransportType.SIMULATOR) {
            runCatching { mockTransport.disconnect() }
        }
        val nextTransport: ObdTransport = when (type) {
            TransportType.SIMULATOR -> mockTransport
            TransportType.BLUETOOTH_CLASSIC -> BluetoothClassicTransport(context)
            TransportType.BLUETOOTH_LE -> BleObdTransport(context)
            TransportType.USB_SERIAL -> UsbSerialTransport(context)
            TransportType.TCP_WIFI -> TcpWifiTransport()
        }
        transport = nextTransport

        val epLabel = when {
            type == TransportType.SIMULATOR -> "Built-in ELM327 v2.1 Simulator"
            endpoint.isNotBlank() -> endpoint
            type == TransportType.TCP_WIFI -> "192.168.0.10:35000"
            else -> type.label
        }

        val linkingStatus = if (attempt > 0) ConnectionStatus.RECONNECTING else ConnectionStatus.CONNECTING
        _connectionState.update {
            it.copy(
                status = linkingStatus,
                transportType = type,
                endpointLabel = epLabel,
                lastError = null,
                isDataLive = false,
                reconnectAttempt = attempt,
                initProgress = if (attempt > 0) "Reconnecting ($attempt/$MAX_RECONNECT_ATTEMPTS)..." else "Opening ${type.label}..."
            )
        }
        appendLog(
            "SYS",
            if (attempt > 0) "Auto-reconnect attempt $attempt/$MAX_RECONNECT_ATTEMPTS → $epLabel"
            else "Connecting via ${type.label} ($epLabel)"
        )

        val connectResult = nextTransport.connect(endpoint)
        if (expectedGen != sessionGeneration.get()) {
            runCatching { nextTransport.disconnect() }
            return@withLock false
        }
        if (connectResult.isFailure) {
            val msg = connectResult.exceptionOrNull()?.message ?: "Connection failed"
            appendLog("ERR", msg)
            _connectionState.update {
                it.copy(
                    status = if (attempt in 1 until MAX_RECONNECT_ATTEMPTS) ConnectionStatus.RECONNECTING else ConnectionStatus.ERROR,
                    protocolLabel = "Connection failed",
                    lastError = msg,
                    initProgress = "",
                    isDataLive = false
                )
            }
            return@withLock false
        }

        val initOk = runElmInitSequence(profile)
        if (!initOk || expectedGen != sessionGeneration.get()) {
            if (expectedGen != sessionGeneration.get()) runCatching { nextTransport.disconnect() }
            return@withLock false
        }

        _connectionState.update {
            it.copy(
                status = ConnectionStatus.CONNECTED,
                lastError = null,
                initProgress = "Live stream starting...",
                reconnectAttempt = 0,
                packetsReceived = 0,
                lastDataTimestampMs = 0L,
                isDataLive = false,
                dataAgeMs = 0L
            )
        }
        true
    }

    private suspend fun runElmInitSequence(profile: VehicleProfile): Boolean {
        _connectionState.update {
            it.copy(
                status = ConnectionStatus.INITIALIZING,
                initProgress = "Resetting ELM327 (ATZ)..."
            )
        }
        val atCommands = listOf(
            "ATZ" to "Resetting adapter",
            "ATE0" to "Disabling echo",
            "ATL0" to "Disabling linefeeds",
            "ATS0" to "Compacting spaces",
            "ATH1" to "Enabling CAN headers",
            profile.protocolCode to "Setting ${profile.protocol}",
            "ATSH ${_connectionState.value.activeEcu.txHeader}" to "Targeting ${_connectionState.value.activeEcu.shortName}"
        )

        val optionalCommands = setOf("ATH1", "ATS0", "ATL0")

        for ((cmd, step) in atCommands) {
            _connectionState.update { it.copy(initProgress = "$step ($cmd)...") }
            val timeout = if (cmd == "ATZ") 3500L else 1500L
            val resp = executeLocked(cmd, timeoutMs = timeout)
            if (resp == OBD_LINK_LOST) {
                val errMsg = "Bluetooth/USB link dropped during $cmd initialization."
                appendLog("ERR", errMsg)
                _connectionState.update {
                    it.copy(
                        status = ConnectionStatus.ERROR,
                        protocolLabel = "Link lost",
                        lastError = errMsg,
                        initProgress = "",
                        isDataLive = false
                    )
                }
                return false
            }
            if (cmd == "ATZ") {
                delay(300.milliseconds)
                val cleaned = ObdProtocolParser.stripResponse(resp, cmd)
                if (cleaned.isBlank() || ObdProtocolParser.detectError(cleaned) != null) {
                    appendLog("ERR", "No reply to ATZ — retrying once...")
                    val retryResp = executeLocked("ATZ", 3500L)
                    delay(300.milliseconds)
                    val retryClean = ObdProtocolParser.stripResponse(retryResp, "ATZ")
                    if (retryResp == OBD_LINK_LOST || retryClean.isBlank() || ObdProtocolParser.detectError(retryClean) != null) {
                        val errMsg = "Adapter did not respond to ATZ reset. Check ignition ON and adapter power."
                        appendLog("ERR", errMsg)
                        _connectionState.update {
                            it.copy(
                                status = ConnectionStatus.ERROR,
                                protocolLabel = "Init failed",
                                lastError = errMsg,
                                initProgress = "",
                                isDataLive = false
                            )
                        }
                        return false
                    }
                }
            } else if (cmd in optionalCommands || cmd.startsWith("ATSH")) {
                val cleaned = ObdProtocolParser.stripResponse(resp, cmd)
                if (cleaned.isNotBlank() && ObdProtocolParser.detectError(cleaned) != null) {
                    appendLog("SYS", "Adapter ignored optional command $cmd ($cleaned) — continuing.")
                }
            }
        }

        val proto = resolveProtocolLabel(profile.protocol)
        _connectionState.update { it.copy(protocolLabel = proto) }
        appendLog("SYS", "Protocol locked: $proto")
        consecutiveBusErrors = 0
        return true
    }

    private suspend fun resolveProtocolLabel(fallback: String): String {
        val protoRaw = executeLocked("ATDP", timeoutMs = 1500L)
        if (protoRaw != OBD_LINK_LOST) {
            val proto = ObdProtocolParser.stripResponse(protoRaw, "ATDP")
            if (proto.isNotBlank() && ObdProtocolParser.detectError(proto) == null) return proto
        }
        val dpnRaw = executeLocked("ATDPN", timeoutMs = 1500L)
        if (dpnRaw != OBD_LINK_LOST) {
            val code = ObdProtocolParser.stripResponse(dpnRaw, "ATDPN").uppercase().removePrefix("A")
            val mapped = when (code) {
                "0" -> "Auto Protocol (ATSP0)"
                "1" -> "SAE J1850 PWM"
                "2" -> "SAE J1850 VPW"
                "3" -> "ISO 9141-2"
                "4" -> "ISO 14230-4 KWP (5-baud)"
                "5" -> "ISO 14230-4 KWP (fast)"
                "6" -> "ISO 15765-4 CAN (11-bit, 500 kbps)"
                "7" -> "ISO 15765-4 CAN (29-bit, 500 kbps)"
                "8" -> "ISO 15765-4 CAN (11-bit, 250 kbps)"
                "9" -> "ISO 15765-4 CAN (29-bit, 250 kbps)"
                else -> null
            }
            if (mapped != null) return mapped
        }
        return fallback
    }

    private suspend fun readVehicleInfoInternal(expectedGen: Long = sessionGeneration.get()) {
        if (expectedGen != sessionGeneration.get() || !isActiveTransportConnected()) return
        val vinRaw = commandMutex.withLock { if (expectedGen != sessionGeneration.get()) return@withLock "" else executeLocked("0902", 1800L) }
        val calRaw = commandMutex.withLock { if (expectedGen != sessionGeneration.get()) return@withLock "" else executeLocked("0904", 1800L) }
        val cvnRaw = commandMutex.withLock { if (expectedGen != sessionGeneration.get()) return@withLock "" else executeLocked("0906", 1800L) }
        if (expectedGen != sessionGeneration.get()) return
        val vin = ObdProtocolParser.parseMode09Ascii(vinRaw, "0902", 0x02) ?: "—"
        val calId = ObdProtocolParser.parseMode09Ascii(calRaw, "0904", 0x04) ?: "—"
        val cvn = ObdProtocolParser.parseMode09Cvn(cvnRaw) ?: "—"
        _vehicleInfo.value = VehicleInfo(
            vin = vin,
            calibrationId = calId,
            cvn = cvn,
            ecuName = _connectionState.value.activeEcu.fullName,
            protocol = _connectionState.value.protocolLabel
        )
    }

    private suspend fun scanDiagnosticsInternal(expectedGen: Long = sessionGeneration.get()) {
        if (_isScanningDiag.value || expectedGen != sessionGeneration.get()) return
        val startMs = System.currentTimeMillis()
        _isScanningDiag.value = true
        pausePollingForDiag = true
        _diagScanState.value = DiagScanState(
            isScanning = true,
            stepLabel = "Reading I/M Readiness (Mode $01 $01)...",
            progress = 0.10f
        )

        try {
            if (!isActiveTransportConnected()) {
                throw IllegalStateException("Adapter disconnected before scan started.")
            }

            // Step 1: Readiness
            val r0101 = commandMutex.withLock { executeLocked("0101", 1800L) }
            if (expectedGen != sessionGeneration.get()) return
            if (r0101 == OBD_LINK_LOST) throw IllegalStateException("Adapter connection dropped during scan.")
            val monitors = ObdProtocolParser.parseReadinessMonitors(r0101, "0101")
            if (monitors.isNotEmpty()) _readiness.value = monitors

            // Step 2: Stored, Pending & Permanent DTCs
            _diagScanState.update { it.copy(stepLabel = "Scanning Stored Codes (Mode $03)...", progress = 0.28f) }
            val storedRaw = commandMutex.withLock { executeLocked("03", 2200L) }
            if (storedRaw == OBD_LINK_LOST) throw IllegalStateException("Adapter connection dropped during Mode $03.")
            val stored = ObdProtocolParser.parseDtcs(storedRaw, DtcCategory.STORED)

            _diagScanState.update { it.copy(stepLabel = "Scanning Pending Codes (Mode $07)...", progress = 0.44f) }
            val pendingRaw = commandMutex.withLock { executeLocked("07", 2200L) }
            if (pendingRaw == OBD_LINK_LOST) throw IllegalStateException("Adapter connection dropped during Mode $07.")
            val pending = ObdProtocolParser.parseDtcs(pendingRaw, DtcCategory.PENDING)

            _diagScanState.update { it.copy(stepLabel = "Scanning Permanent Codes (Mode $0A)...", progress = 0.58f) }
            val permRaw = commandMutex.withLock { executeLocked("0A", 2200L) }
            if (permRaw == OBD_LINK_LOST) throw IllegalStateException("Adapter connection dropped during Mode $0A.")
            val permanent = ObdProtocolParser.parseDtcs(permRaw, DtcCategory.PERMANENT)

            val allDtcs = stored + pending + permanent
            _dtcs.value = allDtcs

            // Step 3: Freeze Frame (Mode $02)
            _diagScanState.update { it.copy(stepLabel = "Checking Freeze Frame (Mode $02)...", progress = 0.72f) }
            val ffDtcRaw = commandMutex.withLock { executeLocked("020200", 1600L) }
            if (ffDtcRaw == OBD_LINK_LOST) throw IllegalStateException("Adapter connection dropped during Mode $02.")
            val ffDtc = ObdProtocolParser.parseFreezeFrameDtc(ffDtcRaw)
            _freezeFrame.value = if (ffDtc != null) {
                commandMutex.withLock {
                    ObdProtocolParser.buildFreezeFrame(
                        dtcCode = ffDtc,
                        rpmRaw = executeLocked("020C00", 1400L),
                        speedRaw = executeLocked("020D00", 1400L),
                        coolantRaw = executeLocked("020500", 1400L),
                        loadRaw = executeLocked("020400", 1400L),
                        stftRaw = executeLocked("020600", 1400L),
                        ltftRaw = executeLocked("020700", 1400L),
                        mapRaw = executeLocked("020B00", 1400L),
                        throttleRaw = executeLocked("021100", 1400L),
                        timingRaw = executeLocked("020E00", 1400L)
                    )
                }
            } else {
                null
            }

            // Step 4: Mode $06 Non-Continuous Monitors
            _diagScanState.update { it.copy(stepLabel = "Checking On-Board Tests (Mode $06)...", progress = 0.88f) }
            val mode06Raw = commandMutex.withLock { executeLocked("06", 2600L) }
            if (mode06Raw == OBD_LINK_LOST) throw IllegalStateException("Adapter connection dropped during Mode $06.")
            val m06 = ObdProtocolParser.parseMode06(mode06Raw, "06")
            _mode06Results.value = m06

            val now = System.currentTimeMillis()
            val duration = now - startMs
            val failCount = m06.count { !it.passed }
            _diagScanState.value = DiagScanState(
                isScanning = false,
                stepLabel = "Test finished",
                progress = 1f,
                completedAtMs = now,
                durationMs = duration,
                dtcCount = allDtcs.size,
                mode06FailCount = failCount,
                errorMessage = null,
                hasCompletedRun = true
            )
            appendLog("SYS", "Diagnostic scan finished in ${duration}ms (${allDtcs.size} DTCs, $failCount Mode $06 fails).")

            val snap = _telemetry.value
            val p = activeProfile
            val dtcCodes = allDtcs.map { it.code }.distinct()
            DiagHistoryStore.record(
                DiagHistoryEntry(
                    timestampMs = now,
                    type = if (dtcCodes.isNotEmpty() || failCount > 0) DiagEventType.DTC_DETECTED else DiagEventType.SCAN,
                    vehicleId = p?.id.orEmpty(),
                    vehicleName = p?.name.orEmpty(),
                    ecu = _connectionState.value.activeEcu.shortName,
                    summary = "Scan complete (${duration}ms): ${dtcCodes.size} DTCs, $failCount Mode \$06 fails",
                    dtcCodes = dtcCodes,
                    rpm = snap.rpm,
                    speedKmh = snap.speedKmh,
                    coolantC = snap.coolantTempC,
                    voltage = snap.batteryVoltage.toDouble(),
                    stftPct = snap.stftB1Pct.toDouble(),
                    ltftPct = snap.ltftB1Pct.toDouble(),
                    engineLoadPct = snap.engineLoadPct.toDouble(),
                    mode06FailCount = failCount,
                    details = buildString {
                        if (allDtcs.isNotEmpty()) append("DTCs: ${allDtcs.joinToString { "${it.code}(${it.category.name})" }}. ")
                        val failedM06 = m06.filter { !it.passed }
                        if (failedM06.isNotEmpty()) append("Mode06 fail: ${failedM06.joinToString { "${it.midName}/${it.tidName}" }}. ")
                        _freezeFrame.value?.let { ff -> append("FF ${ff.dtcCode}: ${ff.rpm}rpm, ${ff.coolantTempC}C, LTFT ${ff.ltftB1Pct}%.") }
                    }
                )
            )
        } catch (t: Throwable) {
            val now = System.currentTimeMillis()
            val msg = t.message ?: "Diagnostic scan interrupted"
            appendLog("ERR", msg)
            _diagScanState.value = DiagScanState(
                isScanning = false,
                stepLabel = "",
                progress = 0f,
                completedAtMs = now,
                durationMs = now - startMs,
                errorMessage = msg,
                hasCompletedRun = false
            )
        } finally {
            // ALWAYS resume live telemetry polling immediately
            if (expectedGen == sessionGeneration.get()) {
                pausePollingForDiag = false
                _isScanningDiag.value = false
                ensurePollingAlive()
            }
        }
    }

    private fun ensurePollingAlive() {
        val myGen = sessionGeneration.get()
        if (!userRequestedDisconnect && isActiveTransportConnected() && pollJob?.isActive != true) {
            startPollingLoop(myGen)
        }
        if (!userRequestedDisconnect && watchdogJob?.isActive != true) {
            startWatchdogLoop(myGen)
        }
    }

    private fun startWatchdogLoop(expectedGen: Long) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive && !userRequestedDisconnect && expectedGen == sessionGeneration.get()) {
                val st = _connectionState.value
                val inBg = !appInForeground
                val staleMs = if (inBg) BACKGROUND_STALE_THRESHOLD_MS else STALE_DATA_THRESHOLD_MS
                if (st.status == ConnectionStatus.CONNECTED) {
                    val age = if (st.lastDataTimestampMs == 0L) 0L else (System.currentTimeMillis() - st.lastDataTimestampMs).coerceAtLeast(0L)
                    val isLive = st.lastDataTimestampMs > 0L && (
                        age < staleMs || (inBg && backgroundRefreshMode == BackgroundRefreshMode.PAUSE_BACKGROUND)
                        )
                    if (st.isDataLive != isLive || (age / 1000L) != (st.dataAgeMs / 1000L)) {
                        _connectionState.update { it.copy(isDataLive = isLive, dataAgeMs = age) }
                    }
                }
                val sleepMs = if (inBg) BACKGROUND_WATCHDOG_MS else FOREGROUND_WATCHDOG_MS
                withTimeoutOrNull(sleepMs) { watchdogWake.receive() }
            }
        }
    }

    private fun startPollingLoop(expectedGen: Long) {
        pollJob?.cancel()
        val baseFastPids = listOf("010C", "010D", "0104", "0111")
        val o2CandidatePids = listOf("0114", "0115", "0124", "0125", "0134", "0135")
        val allSlowPids = listOf(
            "0105", "0106", "0107", "010B", "010E", "010F", "0110",
            "0142", "0101", "011F", "0123", "012C",
            "012F", "0131", "0133", "0146", "015C"
        )
        var tick = 0

        pollJob = scope.launch {
            while (isActive && !userRequestedDisconnect && expectedGen == sessionGeneration.get()) {
                if (pausePollingForDiag) {
                    delay(80.milliseconds)
                    continue
                }

                // Battery-saving pause mode when user explicitly disables background polling
                val inBg = !appInForeground
                if (inBg && backgroundRefreshMode == BackgroundRefreshMode.PAUSE_BACKGROUND) {
                    withTimeoutOrNull(2500L) { pollWake.receive() }
                    continue
                }

                if (!isActiveTransportConnected()) {
                    val recovered = handleLinkDropAndReconnect(expectedGen)
                    if (!recovered) break
                    continue
                }

                val isSmartBg = inBg && backgroundRefreshMode == BackgroundRefreshMode.SMART_SAVER
                val loopStart = System.currentTimeMillis()
                var linkLost = false
                var receivedAnyThisCycle = false

                commandMutex.withLock {
                    if (pausePollingForDiag || expectedGen != sessionGeneration.get()) return@withLock
                    val expectedHeader = _connectionState.value.activeEcu.headerHex
                    var updated = _telemetry.value

                    // Include live MAF (0110) or fallback MAP (010B) on fast polling so instant fuel matches the dashboard
                    val fuelFlowFastPid = when {
                        "0110" !in disabledPids && (supportedPids.isEmpty() || "0110" in supportedPids) -> "0110"
                        "010B" !in disabledPids && (supportedPids.isEmpty() || "010B" in supportedPids) -> "010B"
                        else -> null
                    }
                    val fastPids = if (fuelFlowFastPid != null) baseFastPids + fuelFlowFastPid else baseFastPids

                    // In low-power background mode, poll only RPM & Speed to keep socket warm & battery cool
                    val pidsToPoll = if (isSmartBg) listOf("010C", "010D") else fastPids
                    for (pid in pidsToPoll) {
                        if (!isActiveTransportConnected() || pausePollingForDiag || expectedGen != sessionGeneration.get()) break
                        if (supportedPids.isNotEmpty() && pid !in supportedPids) continue
                        val raw = executeLocked(pid, timeoutMs = 1200L, log = false)
                        if (raw == OBD_LINK_LOST) {
                            linkLost = true
                            break
                        }
                        val cleaned = ObdProtocolParser.stripResponse(raw, pid)
                        val err = ObdProtocolParser.detectError(cleaned)
                        if (err == null) {
                            consecutiveBusErrors = 0
                            val before = updated
                            updated = ObdProtocolParser.applyMode01Response(updated, raw, pid, expectedHeader)
                            if (updated != before) receivedAnyThisCycle = true
                        } else if (err == "UNABLE TO CONNECT" || err == "CAN ERROR" || err == "BUS INIT: ERROR") {
                            consecutiveBusErrors++
                        }
                    }

                    // Skip slow PIDs during Smart Saver background mode (except coolant every 4th tick)
                    if (!linkLost && !pausePollingForDiag && isSmartBg && tick % 4 == 0) {
                        if (supportedPids.isEmpty() || "0105" in supportedPids) {
                            val raw = executeLocked("0105", timeoutMs = 1200L, log = false)
                            if (raw == OBD_LINK_LOST) {
                                linkLost = true
                            } else if (ObdProtocolParser.detectError(ObdProtocolParser.stripResponse(raw, "0105")) == null) {
                                val before = updated
                                updated = ObdProtocolParser.applyMode01Response(updated, raw, "0105", expectedHeader)
                                if (updated != before) receivedAnyThisCycle = true
                            }
                        }
                    }

                    // Priority O2 sensor polling every 2nd tick in foreground (narrowband 0114/0115 or wideband 0124/0125/0134/0135)
                    if (!linkLost && !pausePollingForDiag && !isSmartBg && tick % 2 == 0) {
                        val activeO2 = if (supportedPids.isNotEmpty()) {
                            o2CandidatePids.filter { it !in disabledPids && it in supportedPids }
                        } else {
                            // Before/without supported-PID bitmask, probe narrowband first (unsupported PIDs auto-disable after 3 NO DATA replies)
                            listOf("0114", "0115", "0124", "0134").filter { it !in disabledPids }
                        }
                        for (pid in activeO2) {
                            if (!isActiveTransportConnected() || pausePollingForDiag || expectedGen != sessionGeneration.get()) break
                            val raw = executeLocked(pid, timeoutMs = 1200L, log = false)
                            if (raw == OBD_LINK_LOST) {
                                linkLost = true
                                break
                            }
                            val cleaned = ObdProtocolParser.stripResponse(raw, pid)
                            val err = ObdProtocolParser.detectError(cleaned)
                            if (err == null) {
                                unsupportedPidCounts.remove(pid)
                                val before = updated
                                updated = ObdProtocolParser.applyMode01Response(updated, raw, pid, expectedHeader)
                                if (updated != before) receivedAnyThisCycle = true
                            } else if (err == "NO DATA" && autoSkipUnsupported && activeTransportType != TransportType.SIMULATOR) {
                                val count = (unsupportedPidCounts[pid] ?: 0) + 1
                                unsupportedPidCounts[pid] = count
                                if (count >= 3) {
                                    disabledPids.add(pid)
                                    appendLog("SYS", "O2 PID $pid unsupported by ECU — skipped.")
                                }
                            }
                        }
                    }

                    // Round-robin 3 supported slow PIDs per cycle in foreground / Always Fast mode
                    if (!linkLost && !pausePollingForDiag && !isSmartBg) {
                        val activeSlow = allSlowPids.filter { pid ->
                            pid != fuelFlowFastPid && pid !in disabledPids && (supportedPids.isEmpty() || pid in supportedPids)
                        }
                        if (activeSlow.isNotEmpty()) {
                            val batch = (0 until minOf(3, activeSlow.size))
                                .map { offset -> activeSlow[(tick * 2 + offset) % activeSlow.size] }
                                .distinct()
                            for (pid in batch) {
                                if (!isActiveTransportConnected() || pausePollingForDiag || expectedGen != sessionGeneration.get()) break
                                val raw = executeLocked(pid, timeoutMs = 1200L, log = false)
                                if (raw == OBD_LINK_LOST) {
                                    linkLost = true
                                    break
                                }
                                val cleaned = ObdProtocolParser.stripResponse(raw, pid)
                                val err = ObdProtocolParser.detectError(cleaned)
                                if (err == null) {
                                    unsupportedPidCounts.remove(pid)
                                    val before = updated
                                    updated = ObdProtocolParser.applyMode01Response(updated, raw, pid, expectedHeader)
                                    if (updated != before) receivedAnyThisCycle = true
                                } else if (err == "NO DATA" && autoSkipUnsupported && activeTransportType != TransportType.SIMULATOR) {
                                    val count = (unsupportedPidCounts[pid] ?: 0) + 1
                                    unsupportedPidCounts[pid] = count
                                    if (count >= 3) {
                                        disabledPids.add(pid)
                                        appendLog("SYS", "PID $pid unsupported by ECU — skipped for faster polling.")
                                    }
                                }
                            }
                        }
                    }

                    // Refresh adapter voltage via ATRV periodically (less often in background to save battery)
                    val atrvInterval = if (isSmartBg) 12 else 6
                    if (!linkLost && !pausePollingForDiag && tick % atrvInterval == 0) {
                        val rvRaw = executeLocked("ATRV", timeoutMs = 1000L, log = false)
                        if (rvRaw == OBD_LINK_LOST) {
                            linkLost = true
                        } else {
                            ObdProtocolParser.parseAtVoltage(rvRaw)?.let { v ->
                                updated = updated.copy(
                                    batteryVoltage = v,
                                    updatedPids = updated.updatedPids + "ATRV",
                                    timestampMs = System.currentTimeMillis()
                                )
                                receivedAnyThisCycle = true
                            }
                        }
                    }

                    if (receivedAnyThisCycle) {
                        val now = System.currentTimeMillis()
                        _telemetry.value = updated.copy(timestampMs = now)
                        val elapsed = (now - loopStart).toInt()
                        _connectionState.update {
                            it.copy(
                                status = ConnectionStatus.CONNECTED,
                                latencyMs = elapsed,
                                lastDataTimestampMs = now,
                                dataAgeMs = 0L,
                                isDataLive = true,
                                initProgress = "Live",
                                packetsReceived = it.packetsReceived + 1
                            )
                        }
                    }

                    // Protocol recovery if repeated CAN bus errors occur (without socket drop)
                    if (!linkLost && consecutiveBusErrors >= 8) {
                        appendLog("ERR", "Bus fault threshold reached — re-initializing ELM327")
                        consecutiveBusErrors = 0
                        activeProfile?.let { runElmInitSequence(it) }
                    }
                }

                if (linkLost) {
                    val recovered = handleLinkDropAndReconnect(expectedGen)
                    if (!recovered) break
                    continue
                }

                tick++
                val nextDelayMs = if (!appInForeground && backgroundRefreshMode == BackgroundRefreshMode.SMART_SAVER) {
                    BACKGROUND_POLL_DELAY_MS
                } else {
                    pollDelayMs
                }
                withTimeoutOrNull(nextDelayMs) { pollWake.receive() }
            }
        }
    }

    private suspend fun handleLinkDropAndReconnect(expectedGen: Long): Boolean {
        if (userRequestedDisconnect || expectedGen != sessionGeneration.get()) return false
        if (!autoReconnectEnabled) {
            _connectionState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    isDataLive = false,
                    reconnectAttempt = 0,
                    protocolLabel = "Disconnected",
                    initProgress = "",
                    lastError = "Adapter connection lost. Tap RETRY to reconnect."
                )
            }
            return false
        }
        val profile = activeProfile ?: return false

        for (attempt in 1..MAX_RECONNECT_ATTEMPTS) {
            if (userRequestedDisconnect || expectedGen != sessionGeneration.get()) return false
            _connectionState.update {
                it.copy(
                    status = ConnectionStatus.RECONNECTING,
                    isDataLive = false,
                    reconnectAttempt = attempt,
                    initProgress = "Connection dropped — retrying ($attempt/$MAX_RECONNECT_ATTEMPTS)..."
                )
            }
            delay(1400.milliseconds)
            if (userRequestedDisconnect || expectedGen != sessionGeneration.get()) return false

            val ok = openAndInitialize(activeTransportType, profile, activeEndpoint, attempt, expectedGen)
            if (ok) {
                appendLog("SYS", "Reconnected successfully on attempt $attempt.")
                return true
            }
        }

        if (expectedGen == sessionGeneration.get()) {
            _connectionState.update {
                it.copy(
                    status = ConnectionStatus.ERROR,
                    isDataLive = false,
                    reconnectAttempt = 0,
                    protocolLabel = "Disconnected",
                    initProgress = "",
                    lastError = "Adapter connection lost. Check power/ignition and tap CONNECT to retry."
                )
            }
        }
        return false
    }

    private suspend fun executeLocked(cmd: String, timeoutMs: Long = 2000L, log: Boolean = true): String {
        val t = transport ?: return OBD_LINK_LOST
        if (log) appendLog("TX", cmd)
        val raw = t.sendCommand(cmd, timeoutMs)
        if (log) {
            if (raw == OBD_LINK_LOST) {
                appendLog("ERR", "LINK_LOST — socket disconnected")
            } else {
                val cleaned = ObdProtocolParser.stripResponse(raw, cmd).replace("\n", " | ")
                val isErr = ObdProtocolParser.detectError(cleaned) != null
                appendLog(if (isErr) "ERR" else "RX", cleaned.ifBlank { "<empty>" })
            }
        }
        return raw
    }

    private fun appendLog(dir: String, text: String) {
        _terminalLogs.update { list ->
            val next = list + TerminalLogLine(System.currentTimeMillis(), dir, text)
            if (next.size > 160) next.takeLast(160) else next
        }
        when (dir) {
            "ERR" -> AppLogger.error("OBD", text)
            "SYS" -> AppLogger.info("OBD", text)
        }
    }

    fun release() {
        sessionGeneration.incrementAndGet()
        userRequestedDisconnect = true
        ObdKeepAliveService.stop(context)
        cancelAllJobs()
        val oldTransport = transport
        transport = null
        scope.launch {
            runCatching { mockTransport.disconnect() }
            runCatching { oldTransport?.disconnect() }
        }
    }

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 3
        private const val STALE_DATA_THRESHOLD_MS = 3500L
        private const val BACKGROUND_STALE_THRESHOLD_MS = 8500L
        private const val BACKGROUND_POLL_DELAY_MS = 1500L
        private const val FOREGROUND_WATCHDOG_MS = 800L
        private const val BACKGROUND_WATCHDOG_MS = 3000L
    }
}
