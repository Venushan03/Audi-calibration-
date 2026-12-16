package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MicExternalOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiAcousticAdvisor
import com.example.audio.ApexTuneEngineHolder
import com.example.data.CalibrationRepository
import com.example.data.LocalCacheManager
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.AiPermissionApprovalDialog
import com.example.ui.screens.AiPilotScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.MasteringVaultScreen
import com.example.ui.screens.RewAnalyzerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StageConnectScreen
import com.example.ui.screens.UpscaleScreen
import com.example.ui.screens.VocalStudioScreen
import com.example.ui.components.VenushanAnimatedHeader
import com.example.ui.theme.ApexTuneTheme
import com.example.ui.theme.NeonCyan
import com.example.viewmodel.ApexTuneViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class StudioTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STAGE("stage_connect", "Stage", Icons.Rounded.DirectionsCar, Icons.Outlined.DirectionsCar),
    EQ("parametric_eq", "EQ", Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
    REW("rew_analyzer", "REW Lab", Icons.Rounded.Analytics, Icons.Outlined.Analytics),
    AI_PILOT("ai_pilot", "AI Pilot", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    MASTER("mastering_vault", "Master", Icons.Rounded.Tune, Icons.Outlined.Tune),
    VOCAL("vocal_studio", "Vocal", Icons.Rounded.MicExternalOn, Icons.Outlined.MicNone),
    UPSCALE("audio_upscale", "Upscale", Icons.Rounded.HighQuality, Icons.Outlined.HighQuality)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before setContent / ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ApexTuneRoot()
        }
    }
}

private fun isFirebaseInitialized(context: android.content.Context): Boolean =
    runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

@Composable
fun ApexTuneRoot() {
    val context = LocalContext.current
    val firebaseReady = remember { isFirebaseInitialized(context) }
    var currentUser by remember {
        mutableStateOf(
            if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }
    DisposableEffect(firebaseReady) {
        if (!firebaseReady) return@DisposableEffect onDispose {}
        val auth = runCatching { Firebase.auth }.getOrNull()
            ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    val sessionKey = user?.uid ?: "local_offline_session"
    key(sessionKey) {
        ApexTuneStudioHost(
            currentUserId = user?.uid,
            userEmail = user?.email,
            onAuthStateChanged = {
                currentUser = if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
            }
        )
    }
}

@Composable
fun ApexTuneStudioHost(
    currentUserId: String?,
    userEmail: String?,
    onAuthStateChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val firebaseReady = remember { isFirebaseInitialized(context) }

    val viewModel: ApexTuneViewModel = viewModel(
        key = currentUserId ?: "local_offline_session",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = if (firebaseReady) {
                    runCatching {
                        val databaseId = app.getString(R.string.firestore_database_id)
                        FirebaseFirestore.getInstance(databaseId)
                    }.getOrNull()
                } else null
                val auth = if (firebaseReady) {
                    runCatching { Firebase.auth }.getOrNull()
                } else null
                ApexTuneViewModel(
                    appContext = app.applicationContext,
                    repository = CalibrationRepository(db, auth),
                    cacheManager = LocalCacheManager(app),
                    audioEngine = ApexTuneEngineHolder.getOrCreate(app),
                    aiAdvisor = AiAcousticAdvisor(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val workbench by viewModel.workbench.collectAsStateWithLifecycle()
    val presetsState by viewModel.presetsState.collectAsStateWithLifecycle()
    val measurementsState by viewModel.measurementsState.collectAsStateWithLifecycle()
    val engineSettings by viewModel.engineSettings.collectAsStateWithLifecycle()
    val cacheUsedBytes by viewModel.cacheUsedBytes.collectAsStateWithLifecycle()
    val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
    val activeDevice by viewModel.activeOutputDevice.collectAsStateWithLifecycle()
    val micTelemetry by viewModel.micTelemetry.collectAsStateWithLifecycle()
    val activeSignalMode by viewModel.activeSignalMode.collectAsStateWithLifecycle()
    val dspHardwareApplied by viewModel.dspHardwareApplied.collectAsStateWithLifecycle()
    val measuredLatencyMs by viewModel.measuredLatencyMs.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val upscaleActiveSampleRateHz by viewModel.upscaleActiveSampleRateHz.collectAsStateWithLifecycle()
    val upscaleActiveBitDepth by viewModel.upscaleActiveBitDepth.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val pendingAiPlan by viewModel.pendingAiPlan.collectAsStateWithLifecycle()
    val isPlanningAiControl by viewModel.isPlanningAiControl.collectAsStateWithLifecycle()
    val aiControlError by viewModel.aiControlError.collectAsStateWithLifecycle()
    val aiConsoleLogs by viewModel.aiConsoleLogs.collectAsStateWithLifecycle()
    val apiKeyTestStatus by viewModel.apiKeyTestStatus.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(StudioTab.STAGE) }
    var showOptionalSignInScreen by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    if (showOptionalSignInScreen) {
        BackHandler { showOptionalSignInScreen = false }
    } else if (showSettingsScreen) {
        BackHandler { showSettingsScreen = false }
    } else if (currentTab != StudioTab.STAGE) {
        BackHandler { currentTab = StudioTab.STAGE }
    }

    LaunchedEffect(workbench.statusBanner) {
        val msg = workbench.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.audioEngine.startMicRta()
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.audioEngine.refreshDevices()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(workbench.dspMasterEnabled) {
        if (workbench.dspMasterEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val json = viewModel.exportBackupJsonString()
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray())
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (!raw.isNullOrBlank()) {
                viewModel.importBackupJsonString(raw)
            }
        }
    }

    ApexTuneTheme(darkTheme = engineSettings.darkTheme) {
        pendingAiPlan?.let { plan ->
            AiPermissionApprovalDialog(
                plan = plan,
                onToggleAction = { viewModel.togglePendingActionApproval(it) },
                onApproveSelected = {
                    viewModel.approveAndExecuteAiPlan(
                        approveAll = false,
                        onRequestBtPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        },
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                },
                onApproveAll = {
                    viewModel.approveAndExecuteAiPlan(
                        approveAll = true,
                        onRequestBtPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        },
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                },
                onDenyAll = { viewModel.denyPendingAiPlan() }
            )
        }

        if (showOptionalSignInScreen && currentUserId == null) {
            AuthScreen(
                onAuthSuccess = {
                    showOptionalSignInScreen = false
                    onAuthStateChanged()
                },
                onContinueOffline = {
                    showOptionalSignInScreen = false
                }
            )
            return@ApexTuneTheme
        }

        if (showSettingsScreen) {
            SettingsScreen(
                engineSettings = engineSettings,
                cacheUsedBytes = cacheUsedBytes,
                measuredLatencyMs = measuredLatencyMs,
                apiKeyTestStatus = apiKeyTestStatus,
                userEmail = userEmail,
                viewModel = viewModel,
                onAuthSuccess = { onAuthStateChanged() },
                onSignOut = {
                    signOutUser(credentialManager, scope) {
                        onAuthStateChanged()
                    }
                },
                onBack = { showSettingsScreen = false }
            )
            return@ApexTuneTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 700.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
                        ) {
                            VenushanAnimatedHeader(modifier = Modifier.fillMaxWidth())
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "APEXTUNE · ${workbench.activeGenre} · ${activeDevice?.transport?.label ?: "Audio Ready"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.TextButton(
                                        onClick = {
                                            if (currentUserId == null) showOptionalSignInScreen = true
                                            else currentTab = StudioTab.MASTER
                                        },
                                        modifier = Modifier.testTag("header_cloud_status_button")
                                    ) {
                                        Text(
                                            text = if (currentUserId != null) "CLOUD" else "LOCAL · SIGN IN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (currentUserId != null) MaterialTheme.colorScheme.tertiary else NeonCyan
                                        )
                                    }
                                    Text(
                                        text = "${measuredLatencyMs}ms",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                    IconButton(
                                        onClick = { showSettingsScreen = true },
                                        modifier = Modifier.testTag("open_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = "Settings",
                                            tint = if (engineSettings.geminiApiKey.isNotBlank()) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!isWide) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudioTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 54.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { currentTab = tab }
                                            .padding(vertical = 4.dp, horizontal = 2.dp)
                                            .testTag("nav_tab_${tab.route}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (selected) NeonCyan.copy(alpha = 0.16f) else Color.Transparent)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                tint = if (selected) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            ),
                                            color = if (selected) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(innerPadding)
                ) {
                    if (isWide) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            StudioTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_tab_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(modifier = Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                            when (currentTab) {
                                StudioTab.STAGE -> StageConnectScreen(
                                    workbench = workbench,
                                    engineSettings = engineSettings,
                                    cacheUsedBytes = cacheUsedBytes,
                                    devices = devices,
                                    activeDevice = activeDevice,
                                    mediaState = mediaState,
                                    activeSignalMode = activeSignalMode,
                                    measuredLatencyMs = measuredLatencyMs,
                                    dspHardwareApplied = dspHardwareApplied,
                                    viewModel = viewModel,
                                    onRequestBtPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                        }
                                    }
                                )
                                StudioTab.EQ -> EqualizerScreen(
                                    workbench = workbench,
                                    viewModel = viewModel
                                )
                                StudioTab.REW -> RewAnalyzerScreen(
                                    workbench = workbench,
                                    micTelemetry = micTelemetry,
                                    aiState = aiState,
                                    measurementsState = measurementsState,
                                    viewModel = viewModel,
                                    onRequestMicAndStart = {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                )
                                StudioTab.AI_PILOT -> AiPilotScreen(
                                    workbench = workbench,
                                    engineSettings = engineSettings,
                                    devices = devices,
                                    activeDevice = activeDevice,
                                    measuredLatencyMs = measuredLatencyMs,
                                    isPlanning = isPlanningAiControl,
                                    planError = aiControlError,
                                    consoleLogs = aiConsoleLogs,
                                    viewModel = viewModel,
                                    onOpenSettings = { showSettingsScreen = true }
                                )
                                StudioTab.MASTER -> MasteringVaultScreen(
                                    workbench = workbench,
                                    presetsState = presetsState,
                                    engineSettings = engineSettings,
                                    cacheUsedBytes = cacheUsedBytes,
                                    measuredLatencyMs = measuredLatencyMs,
                                    mediaState = mediaState,
                                    micTelemetry = micTelemetry,
                                    userEmail = userEmail,
                                    viewModel = viewModel,
                                    onExportBackup = {
                                        exportBackupLauncher.launch("apextune_presets_backup.json")
                                    },
                                    onImportBackup = {
                                        importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                    onAuthSuccess = {
                                        onAuthStateChanged()
                                    },
                                    onSignOut = {
                                        signOutUser(credentialManager, scope) {
                                            onAuthStateChanged()
                                        }
                                    }
                                )
                                StudioTab.VOCAL -> VocalStudioScreen(
                                    workbench = workbench,
                                    mediaState = mediaState,
                                    micTelemetry = micTelemetry,
                                    viewModel = viewModel
                                )
                                StudioTab.UPSCALE -> UpscaleScreen(
                                    workbench = workbench,
                                    mediaState = mediaState,
                                    activeSampleRateHz = upscaleActiveSampleRateHz,
                                    activeBitDepth = upscaleActiveBitDepth,
                                    viewModel = viewModel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
