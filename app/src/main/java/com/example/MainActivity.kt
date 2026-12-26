package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppLogger
import com.example.data.DiagHistorySummary
import com.example.data.AppLogSummary
import com.example.ui.AccelTimerState
import com.example.ui.AppDestination
import com.example.ui.MainViewModel
import com.example.ui.TripRecordingState
import com.example.ui.components.HudOverlay
import com.example.domain.model.MaintenanceStatus
import com.example.ui.screens.AllSensorsScreen
import com.example.ui.screens.BatteryTestScreen
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.CustomPidsScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.FuelEconomyScreen
import com.example.ui.screens.GarageScreen
import com.example.ui.screens.LiveChartsScreen
import com.example.ui.screens.MaintenanceScreen
import com.example.ui.screens.MenuHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.TripsScreen
import com.example.ui.theme.ApexObdTheme
import com.example.ui.theme.CockpitDeep
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanGlow
import com.example.ui.theme.TextMuted

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
            LaunchedEffect(appSettings.keepScreenOn) {
                if (appSettings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            ApexObdTheme(fontScaleMultiplier = appSettings.textScale.multiplier) {
                ApexObdApp(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLogger.info("LIFECYCLE", "App foregrounded")
        viewModel.setAppInForeground(true)
    }

    override fun onStop() {
        AppLogger.info("LIFECYCLE", "App backgrounded")
        viewModel.setAppInForeground(false)
        super.onStop()
    }
}

@Composable
private fun ApexObdApp(viewModel: MainViewModel) {
    val context = LocalContext.current

    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val dtcs by viewModel.dtcs.collectAsStateWithLifecycle()
    val freezeFrame by viewModel.freezeFrame.collectAsStateWithLifecycle()
    val readiness by viewModel.readiness.collectAsStateWithLifecycle()
    val mode06 by viewModel.mode06Results.collectAsStateWithLifecycle()
    val vehicleInfo by viewModel.vehicleInfo.collectAsStateWithLifecycle()
    val terminalLogs by viewModel.terminalLogs.collectAsStateWithLifecycle()
    val diagScanState by viewModel.diagScanState.collectAsStateWithLifecycle()
    val profiles by viewModel.vehicleProfiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val currentDest by viewModel.currentDestination.collectAsStateWithLifecycle()
    val hudEnabled by viewModel.hudEnabled.collectAsStateWithLifecycle()
    val gaugeOrder by viewModel.gaugeOrder.collectAsStateWithLifecycle()
    val chartPaused by viewModel.chartPaused.collectAsStateWithLifecycle()
    val chartSamples by viewModel.chartSamples.collectAsStateWithLifecycle()
    val simDriveMode by viewModel.simDriveMode.collectAsStateWithLifecycle()
    val tripRecording by viewModel.tripRecording.collectAsStateWithLifecycle()
    val accelTimer by viewModel.accelTimer.collectAsStateWithLifecycle()
    val savedTrips by viewModel.savedTrips.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isScanningDevices by viewModel.isScanningDevices.collectAsStateWithLifecycle()
    val deviceScanMessage by viewModel.deviceScanMessage.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val fuelStats by viewModel.fuelStats.collectAsStateWithLifecycle()
    val appLogSummary by viewModel.appLogSummary.collectAsStateWithLifecycle()
    val diagHistorySummary by viewModel.diagHistorySummary.collectAsStateWithLifecycle()

    LaunchedEffect(statusToast) {
        statusToast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    // Android 12–17 runtime Bluetooth permissions
    val btPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyArray()
        }
    }

    var hasBtPermissions by remember {
        mutableStateOf(
            btPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        )
    }

    val btLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasBtPermissions = results.values.all { it }
    }

    // Back handling for HUD, Menu sub-screens & secondary tabs
    val isMenuChild = currentDest == AppDestination.GARAGE ||
        currentDest == AppDestination.FUEL ||
        currentDest == AppDestination.BATTERY_TEST ||
        currentDest == AppDestination.CUSTOM_PIDS ||
        currentDest == AppDestination.MAINTENANCE ||
        currentDest == AppDestination.SENSORS ||
        currentDest == AppDestination.SETTINGS ||
        currentDest == AppDestination.TERMINAL

    BackHandler(enabled = hudEnabled) { viewModel.toggleHud(false) }
    BackHandler(enabled = !hudEnabled && isMenuChild) {
        viewModel.navigateTo(AppDestination.MENU)
    }
    BackHandler(enabled = !hudEnabled && currentDest != AppDestination.COCKPIT && !isMenuChild) {
        viewModel.navigateTo(AppDestination.COCKPIT)
    }

    if (hudEnabled) {
        HudOverlay(
            telemetry = telemetry,
            connection = connection,
            fuelStats = fuelStats,
            settings = appSettings,
            shiftLightRpm = activeProfile.shiftLightRpm,
            onExit = { viewModel.toggleHud(false) }
        )
        return
    }

    val navItems = remember {
        listOf(
            AppDestination.COCKPIT to Icons.Rounded.Speed,
            AppDestination.DIAGNOSTICS to Icons.Rounded.MedicalServices,
            AppDestination.CHARTS to Icons.AutoMirrored.Rounded.ShowChart,
            AppDestination.TRIPS to Icons.Rounded.Route,
            AppDestination.MENU to Icons.Rounded.Menu
        )
    }
    val mainTabs = remember { navItems.map { it.first } }
    val pagerState = rememberPagerState(
        initialPage = mainTabs.indexOf(currentDest).coerceAtLeast(0),
        pageCount = { mainTabs.size }
    )

    val latestDest by rememberUpdatedState(currentDest)
    val latestIsMenuChild by rememberUpdatedState(isMenuChild)
    var comingFromSubScreen by remember { mutableStateOf(false) }

    // Keep ViewModel destination synced only when an actual swipe/scroll finishes
    LaunchedEffect(pagerState) {
        var wasScrolling = false
        snapshotFlow { pagerState.isScrollInProgress to pagerState.currentPage }
            .collect { (scrolling, page) ->
                if (scrolling) {
                    wasScrolling = true
                } else if (wasScrolling) {
                    wasScrolling = false
                    if (!latestIsMenuChild && page in mainTabs.indices && latestDest != mainTabs[page]) {
                        viewModel.navigateTo(mainTabs[page])
                    }
                }
            }
    }

    // Keep pager synced when user taps a bottom bar / rail item or returns from a Menu sub-screen
    LaunchedEffect(currentDest, isMenuChild) {
        if (isMenuChild) {
            comingFromSubScreen = true
        } else {
            val target = mainTabs.indexOf(currentDest)
            if (target >= 0 && pagerState.currentPage != target) {
                if (comingFromSubScreen) {
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(target)
                }
            }
            comingFromSubScreen = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(containerColor = CockpitDeep) {
                    navItems.forEach { (dest, icon) ->
                        val selected = currentDest == dest || (dest == AppDestination.MENU && isMenuChild)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.navigateTo(dest) },
                            icon = { Icon(icon, contentDescription = dest.label) },
                            label = {
                                Text(
                                    dest.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = NeonCyan,
                                selectedTextColor = NeonCyan,
                                indicatorColor = NeonCyanGlow,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (isMenuChild) {
                        ScreenHost(
                            currentDest = currentDest,
                            viewModel = viewModel,
                            connection = connection,
                            telemetry = telemetry,
                            dtcs = dtcs,
                            freezeFrame = freezeFrame,
                            readiness = readiness,
                            mode06 = mode06,
                            vehicleInfo = vehicleInfo,
                            terminalLogs = terminalLogs,
                            diagScanState = diagScanState,
                            profiles = profiles,
                            activeProfile = activeProfile,
                            gaugeOrder = gaugeOrder,
                            chartPaused = chartPaused,
                            chartSamples = chartSamples,
                            simDriveMode = simDriveMode,
                            tripRecording = tripRecording,
                            accelTimer = accelTimer,
                            savedTrips = savedTrips,
                            discoveredDevices = discoveredDevices,
                            isScanningDevices = isScanningDevices,
                            deviceScanMessage = deviceScanMessage,
                            appSettings = appSettings,
                            fuelStats = fuelStats,
                            appLogSummary = appLogSummary,
                            diagHistorySummary = diagHistorySummary,
                            hasBtPermissions = hasBtPermissions,
                            onRequestBt = { btLauncher.launch(btPermissions) }
                        )
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 0,
                            userScrollEnabled = true,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            ScreenHost(
                                currentDest = mainTabs[page],
                                viewModel = viewModel,
                                connection = connection,
                                telemetry = telemetry,
                                dtcs = dtcs,
                                freezeFrame = freezeFrame,
                                readiness = readiness,
                                mode06 = mode06,
                                vehicleInfo = vehicleInfo,
                                terminalLogs = terminalLogs,
                                diagScanState = diagScanState,
                                profiles = profiles,
                                activeProfile = activeProfile,
                                gaugeOrder = gaugeOrder,
                                chartPaused = chartPaused,
                                chartSamples = chartSamples,
                                simDriveMode = simDriveMode,
                                tripRecording = tripRecording,
                                accelTimer = accelTimer,
                                savedTrips = savedTrips,
                                discoveredDevices = discoveredDevices,
                                isScanningDevices = isScanningDevices,
                                deviceScanMessage = deviceScanMessage,
                                appSettings = appSettings,
                                fuelStats = fuelStats,
                                appLogSummary = appLogSummary,
                                diagHistorySummary = diagHistorySummary,
                                hasBtPermissions = hasBtPermissions,
                                onRequestBt = { btLauncher.launch(btPermissions) }
                            )
                        }
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = CockpitVoid,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = CockpitDeep,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (dest, icon) ->
                            val selected = currentDest == dest || (dest == AppDestination.MENU && isMenuChild)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = { Icon(icon, contentDescription = dest.label) },
                                label = {
                                    Text(
                                        dest.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = NeonCyanGlow,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(Color.Transparent)
                ) {
                    if (isMenuChild) {
                        ScreenHost(
                            currentDest = currentDest,
                            viewModel = viewModel,
                            connection = connection,
                            telemetry = telemetry,
                            dtcs = dtcs,
                            freezeFrame = freezeFrame,
                            readiness = readiness,
                            mode06 = mode06,
                            vehicleInfo = vehicleInfo,
                            terminalLogs = terminalLogs,
                            diagScanState = diagScanState,
                            profiles = profiles,
                            activeProfile = activeProfile,
                            gaugeOrder = gaugeOrder,
                            chartPaused = chartPaused,
                            chartSamples = chartSamples,
                            simDriveMode = simDriveMode,
                            tripRecording = tripRecording,
                            accelTimer = accelTimer,
                            savedTrips = savedTrips,
                            discoveredDevices = discoveredDevices,
                            isScanningDevices = isScanningDevices,
                            deviceScanMessage = deviceScanMessage,
                            appSettings = appSettings,
                            fuelStats = fuelStats,
                            appLogSummary = appLogSummary,
                            diagHistorySummary = diagHistorySummary,
                            hasBtPermissions = hasBtPermissions,
                            onRequestBt = { btLauncher.launch(btPermissions) }
                        )
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 0,
                            userScrollEnabled = true,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            ScreenHost(
                                currentDest = mainTabs[page],
                                viewModel = viewModel,
                                connection = connection,
                                telemetry = telemetry,
                                dtcs = dtcs,
                                freezeFrame = freezeFrame,
                                readiness = readiness,
                                mode06 = mode06,
                                vehicleInfo = vehicleInfo,
                                terminalLogs = terminalLogs,
                                diagScanState = diagScanState,
                                profiles = profiles,
                                activeProfile = activeProfile,
                                gaugeOrder = gaugeOrder,
                                chartPaused = chartPaused,
                                chartSamples = chartSamples,
                                simDriveMode = simDriveMode,
                                tripRecording = tripRecording,
                                accelTimer = accelTimer,
                                savedTrips = savedTrips,
                                discoveredDevices = discoveredDevices,
                                isScanningDevices = isScanningDevices,
                                deviceScanMessage = deviceScanMessage,
                                appSettings = appSettings,
                                fuelStats = fuelStats,
                                appLogSummary = appLogSummary,
                                diagHistorySummary = diagHistorySummary,
                                hasBtPermissions = hasBtPermissions,
                                onRequestBt = { btLauncher.launch(btPermissions) }
                            )
                        }
                    }

                }
            }
        }

        val pendingPdf by viewModel.pendingPdfReport.collectAsStateWithLifecycle()
        val pdfCtx = LocalContext.current
        val pdfScope = rememberCoroutineScope()
        var pdfSaveStatus by remember(pendingPdf) { mutableStateOf<String?>(null) }
        var pdfSaveIsError by remember(pendingPdf) { mutableStateOf(false) }

        fun doSavePdf(report: MainViewModel.PendingPdfReport) {
            pdfSaveIsError = false
            pdfSaveStatus = "Saving PDF..."
            pdfScope.launch {
                val res = withContext(Dispatchers.IO) {
                    viewModel.savePdfToStorage(pdfCtx, report.file)
                }
                res.fold(
                    onSuccess = { msg ->
                        pdfSaveIsError = false
                        pdfSaveStatus = msg
                    },
                    onFailure = { err ->
                        pdfSaveIsError = true
                        pdfSaveStatus = "Save error: ${err.message ?: err.javaClass.simpleName}"
                    }
                )
            }
        }

        val pdfPermLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            val report = pendingPdf
            if (granted && report != null) {
                doSavePdf(report)
            } else {
                pdfSaveIsError = true
                pdfSaveStatus = "Storage permission denied — cannot write to /sdcard/Download/ApexOBD/."
            }
        }

        pendingPdf?.let { report ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingPdf() },
                containerColor = com.example.ui.theme.CockpitSurface,
                title = {
                    Text(
                        report.title,
                        color = com.example.ui.theme.TextPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${report.file.name} (${report.file.length() / 1024} KB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = com.example.ui.theme.TextSecondary
                        )
                        Text(
                            "Save directly to /sdcard/Download/ApexOBD/ (and USB drive if attached) or share to another app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = com.example.ui.theme.TextSecondary
                        )
                        if (!pdfSaveStatus.isNullOrBlank()) {
                            Text(
                                text = pdfSaveStatus.orEmpty(),
                                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = if (pdfSaveIsError) com.example.ui.theme.NeonAmber else com.example.ui.theme.NeonEmerald
                            )
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        pdfCtx,
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) doSavePdf(report)
                                    else pdfPermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                } else {
                                    doSavePdf(report)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.NeonEmerald),
                            modifier = Modifier.height(48.dp).testTag("pdf_dialog_save_button")
                        ) {
                            Text("SAVE", color = com.example.ui.theme.CockpitVoid, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { viewModel.sharePendingPdf(report) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                            modifier = Modifier.height(48.dp).testTag("pdf_dialog_share_button")
                        ) {
                            Text("SHARE", color = com.example.ui.theme.CockpitVoid, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.dismissPendingPdf() },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("CLOSE", color = com.example.ui.theme.TextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun ScreenHost(
    currentDest: AppDestination,
    viewModel: MainViewModel,
    connection: com.example.domain.model.ObdConnectionState,
    telemetry: com.example.domain.model.TelemetrySnapshot,
    dtcs: List<com.example.domain.model.DtcRecord>,
    freezeFrame: com.example.domain.model.FreezeFrame?,
    readiness: List<com.example.domain.model.ReadinessMonitor>,
    mode06: List<com.example.domain.model.Mode06Result>,
    vehicleInfo: com.example.domain.model.VehicleInfo,
    terminalLogs: List<com.example.domain.model.TerminalLogLine>,
    diagScanState: com.example.domain.model.DiagScanState,
    profiles: List<com.example.domain.model.VehicleProfile>,
    activeProfile: com.example.domain.model.VehicleProfile,
    gaugeOrder: List<com.example.domain.model.GaugeCardId>,
    chartPaused: Boolean,
    chartSamples: List<com.example.domain.model.ChartSample>,
    simDriveMode: com.example.domain.model.SimDriveMode,
    tripRecording: TripRecordingState,
    accelTimer: AccelTimerState,
    savedTrips: List<com.example.domain.model.TripRecord>,
    discoveredDevices: List<com.example.obd.DiscoveredObdDevice>,
    isScanningDevices: Boolean,
    deviceScanMessage: String?,
    appSettings: com.example.domain.model.AppSettings,
    fuelStats: com.example.ui.FuelStatsState,
    appLogSummary: AppLogSummary,
    diagHistorySummary: DiagHistorySummary,
    hasBtPermissions: Boolean,
    onRequestBt: () -> Unit
) {
    Crossfade(targetState = currentDest, label = "screen_crossfade") { dest ->
        when (dest) {
            AppDestination.COCKPIT -> CockpitScreen(
                telemetry = telemetry,
                connection = connection,
                profile = activeProfile,
                settings = appSettings,
                gaugeOrder = gaugeOrder,
                simDriveMode = simDriveMode,
                dtcCount = dtcs.size,
                onMoveGauge = viewModel::moveGauge,
                onToggleHud = { viewModel.toggleHud(true) },
                onSetDriveMode = viewModel::setSimDriveMode,
                onTriggerWot = viewModel::triggerWotLaunch,
                onOpenDiagnostics = { viewModel.navigateTo(AppDestination.DIAGNOSTICS) },
                onOpenSensors = { viewModel.navigateTo(AppDestination.SENSORS) },
                onToggleMatchSpeedometer = { enabled ->
                    viewModel.updateSettings(appSettings.copy(matchCarSpeedometer = enabled))
                },
                onRetryConnection = viewModel::retryConnection,
                onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
            )

            AppDestination.DIAGNOSTICS -> DiagnosticsScreen(
                connection = connection,
                telemetry = telemetry,
                settings = appSettings,
                dtcs = dtcs,
                freezeFrame = freezeFrame,
                readiness = readiness,
                mode06 = mode06,
                scanState = diagScanState,
                onSelectEcu = viewModel::setEcuTarget,
                onRefresh = viewModel::refreshDiagnostics,
                onClearDtcs = viewModel::clearDtcs,
                onInjectFault = viewModel::injectDemoFault,
                onExportPdfReport = viewModel::exportHealthReportPdf,
                onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
            )

            AppDestination.CHARTS -> LiveChartsScreen(
                connection = connection,
                samples = chartSamples,
                isPaused = chartPaused,
                onTogglePause = viewModel::toggleChartPause,
                onClear = viewModel::clearCharts,
                onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
            )

            AppDestination.TRIPS -> TripsScreen(
                connection = connection,
                telemetry = telemetry,
                settings = appSettings,
                recording = tripRecording,
                accel = accelTimer,
                trips = savedTrips,
                diagHistorySummary = diagHistorySummary,
                onToggleRecording = viewModel::toggleTripRecording,
                onArmAccel = viewModel::armAccelTimer,
                onTriggerWotLaunch = viewModel::triggerWotLaunch,
                onResetAccel = viewModel::resetAccelTimer,
                onExportPeriodPdf = { period -> viewModel.exportFullReportPdf(period, null) },
                onExportPeriodCsv = { period -> viewModel.exportPeriodCsv(period, null) },
                onExportPeriodJson = { period -> viewModel.exportPeriodJson(period, null) },
                onExportAiDiagMarkdown = viewModel::exportAiDiagnosticMarkdown,
                onExportAiDiagJson = viewModel::exportAiDiagnosticJson,
                onExportTripPdf = { trip -> viewModel.exportFullReportPdf(com.example.domain.model.ReportPeriod.TRIP, trip) },
                onExportCsv = viewModel::exportTripCsv,
                onExportJson = viewModel::exportTripJson,
                onDeleteTrip = viewModel::deleteTrip,
                onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
            )

            AppDestination.MENU -> {
                val maintList by viewModel.maintenanceItems.collectAsStateWithLifecycle()
                val odoKm by viewModel.odometerKm.collectAsStateWithLifecycle()
                val customPidsList by viewModel.customPids.collectAsStateWithLifecycle()
                val dueCount = maintList.count { it.evaluateStatus(odoKm) != MaintenanceStatus.OK }
                MenuHubScreen(
                    connection = connection,
                    activeProfile = activeProfile,
                    settings = appSettings,
                    activeSensorCount = telemetry.updatedPids.size,
                    terminalLineCount = terminalLogs.size,
                    dtcCount = dtcs.size,
                    fuelEcoScore = fuelStats.ecoScore,
                    overdueServiceCount = dueCount,
                    customPidCount = customPidsList.size,
                    onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) },
                    onOpenFuel = { viewModel.navigateTo(AppDestination.FUEL) },
                    onOpenBatteryTest = { viewModel.navigateTo(AppDestination.BATTERY_TEST) },
                    onOpenCustomPids = { viewModel.navigateTo(AppDestination.CUSTOM_PIDS) },
                    onOpenMaintenance = { viewModel.navigateTo(AppDestination.MAINTENANCE) },
                    onOpenSensors = { viewModel.navigateTo(AppDestination.SENSORS) },
                    onOpenDiagnostics = { viewModel.navigateTo(AppDestination.DIAGNOSTICS) },
                    onOpenTerminal = { viewModel.navigateTo(AppDestination.TERMINAL) },
                    onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) },
                    onSaveUnifiedLog = { viewModel.saveUnifiedLog(viewModel.getApplication()) },
                    onRetryConnection = viewModel::retryConnection,
                    onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) }
                )
            }

            AppDestination.FUEL -> {
                val fillUpsList by viewModel.fillUps.collectAsStateWithLifecycle()
                val odoKm by viewModel.odometerKm.collectAsStateWithLifecycle()
                FuelEconomyScreen(
                    connection = connection,
                    telemetry = telemetry,
                    settings = appSettings,
                    fuelStats = fuelStats,
                    fillUps = fillUpsList,
                    currentOdometerKm = odoKm,
                    onUpdateFuelPrice = viewModel::updateFuelPrice,
                    onUpdateFuelCalibration = viewModel::updateFuelCalibration,
                    onMatchDashboard = viewModel::matchFuelToDashboard,
                    onAddFillUp = viewModel::addFillUp,
                    onDeleteFillUp = viewModel::deleteFillUp,
                    onResetFuelStats = viewModel::resetFuelStats,
                    onBack = { viewModel.navigateTo(AppDestination.MENU) },
                    onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                    onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
                )
            }

            AppDestination.BATTERY_TEST -> {
                val battState by viewModel.batteryTest.collectAsStateWithLifecycle()
                BatteryTestScreen(
                    connection = connection,
                    telemetry = telemetry,
                    testState = battState,
                    onStartTest = viewModel::startBatteryTest,
                    onCancelTest = viewModel::cancelBatteryTest,
                    onBack = { viewModel.navigateTo(AppDestination.MENU) },
                    onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                    onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
                )
            }

            AppDestination.CUSTOM_PIDS -> {
                val pidsList by viewModel.customPids.collectAsStateWithLifecycle()
                CustomPidsScreen(
                    connection = connection,
                    customPids = pidsList,
                    onAddPid = viewModel::addCustomPid,
                    onDeletePid = viewModel::deleteCustomPid,
                    onTestPid = viewModel::testCustomPid,
                    onBack = { viewModel.navigateTo(AppDestination.MENU) },
                    onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                    onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
                )
            }

            AppDestination.MAINTENANCE -> {
                val maintList by viewModel.maintenanceItems.collectAsStateWithLifecycle()
                val odoKm by viewModel.odometerKm.collectAsStateWithLifecycle()
                MaintenanceScreen(
                    connection = connection,
                    settings = appSettings,
                    currentOdometerKm = odoKm,
                    items = maintList,
                    onUpdateOdometerKm = viewModel::updateOdometerKm,
                    onMarkDone = viewModel::markMaintenanceDone,
                    onAddItem = viewModel::addMaintenanceItem,
                    onDeleteItem = viewModel::deleteMaintenanceItem,
                    onBack = { viewModel.navigateTo(AppDestination.MENU) },
                    onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                    onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
                )
            }

            AppDestination.SENSORS -> AllSensorsScreen(
                connection = connection,
                telemetry = telemetry,
                settings = appSettings,
                onBack = { viewModel.navigateTo(AppDestination.MENU) },
                onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
            )

            AppDestination.SETTINGS -> SettingsScreen(
                connection = connection,
                settings = appSettings,
                appLogSummary = appLogSummary,
                diagHistorySummary = diagHistorySummary,
                onUpdateSettings = viewModel::updateSettings,
                onToggleDemoMode = viewModel::setDemoModeEnabled,
                onExportErrorLog = viewModel::exportAppErrorLog,
                onSaveUnifiedLog = { viewModel.saveUnifiedLog(viewModel.getApplication()) },
                onClearErrorLog = viewModel::clearAppErrorLog,
                onGetRecentLogLines = { viewModel.getUnifiedLogLines().takeLast(500) },
                onExportAiDiagMarkdown = viewModel::exportAiDiagnosticMarkdown,
                onClearDiagHistory = viewModel::clearDiagHistory,
                onClearCharts = viewModel::clearCharts,
                onResetGaugeLayout = viewModel::resetGaugeOrder,
                onBack = { viewModel.navigateTo(AppDestination.MENU) },
                onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) },
                onOpenGarage = { viewModel.navigateTo(AppDestination.GARAGE) }
            )

            AppDestination.GARAGE -> {
                val catalogCount by viewModel.catalogCount.collectAsStateWithLifecycle()
                val isCatalogImporting by viewModel.isCatalogImporting.collectAsStateWithLifecycle()
                val catalogKindFilter by viewModel.catalogKindFilter.collectAsStateWithLifecycle()
                val catalogSelectedMakeSlug by viewModel.catalogSelectedMakeSlug.collectAsStateWithLifecycle()
                val catalogSearchQuery by viewModel.catalogSearchQuery.collectAsStateWithLifecycle()
                val catalogMakes by viewModel.catalogMakes.collectAsStateWithLifecycle()
                val catalogModels by viewModel.catalogModels.collectAsStateWithLifecycle()
                GarageScreen(
                    connection = connection,
                    activeProfile = activeProfile,
                    profiles = profiles,
                    vehicleInfo = vehicleInfo,
                    terminalLogs = terminalLogs,
                    discoveredDevices = discoveredDevices,
                    isScanningDevices = isScanningDevices,
                    deviceScanMessage = deviceScanMessage,
                    hasBluetoothPermissions = hasBtPermissions,
                    catalogCount = catalogCount,
                    isCatalogImporting = isCatalogImporting,
                    catalogKindFilter = catalogKindFilter,
                    catalogSelectedMakeSlug = catalogSelectedMakeSlug,
                    catalogSearchQuery = catalogSearchQuery,
                    catalogMakes = catalogMakes,
                    catalogModels = catalogModels,
                    onCatalogKindChange = viewModel::setCatalogKindFilter,
                    onCatalogMakeChange = viewModel::setCatalogSelectedMake,
                    onCatalogSearchChange = viewModel::setCatalogSearchQuery,
                    onClearCatalogFilters = viewModel::clearCatalogFilters,
                    onSelectCatalogVehicle = viewModel::selectCatalogVehicle,
                    onRequestBluetoothPermissions = onRequestBt,
                    onRefreshPairedDevices = viewModel::refreshPairedClassicDevices,
                    onStartBleScan = viewModel::startBleScan,
                    onStopBleScan = viewModel::stopBleScan,
                    onClearDiscoveredDevices = viewModel::clearDiscoveredDevices,
                    onSelectProfile = viewModel::selectVehicleProfile,
                    onAddProfile = viewModel::addVehicleProfile,
                    onConnect = viewModel::connectAdapter,
                    onRetry = viewModel::retryConnection,
                    onDisconnect = viewModel::disconnectAdapter,
                    onOpenTerminal = { viewModel.navigateTo(AppDestination.TERMINAL) },
                    onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) }
                )
            }

            AppDestination.TERMINAL -> TerminalScreen(
                connection = connection,
                terminalLogs = terminalLogs,
                onSendRawCommand = viewModel::sendRawCommand,
                onClearLogs = viewModel::clearTerminalLogs,
                onBackToGarage = { viewModel.navigateTo(AppDestination.MENU) },
                onGoHome = { viewModel.navigateTo(AppDestination.COCKPIT) }
            )
        }
    }
}
