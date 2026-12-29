package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.LogSeverity
import com.example.data.remote.TelegramBotManager
import com.example.data.repository.DeviceRepository
import com.example.security.SecureVault
import com.example.service.ScreenShareService
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromAccount
import com.example.ui.screens.BotLogsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.PermissionsConsentScreen
import com.example.ui.theme.NeonBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceLevel1
import com.example.ui.theme.SurfaceLevel2
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XVideoAppTheme
import com.example.ui.viewmodel.ConsoleViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class ConsoleTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    DASHBOARD("Console", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_console"),
    DEVICES("Devices", Icons.Rounded.Devices, Icons.Outlined.Devices, "nav_devices"),
    PERMISSIONS("Consent", Icons.Rounded.Security, Icons.Outlined.Security, "nav_permissions"),
    BOT_LOGS("Bot & Logs", Icons.Rounded.Send, Icons.Outlined.Send, "nav_bot_logs"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ScreenShareService.createNotificationChannels(this)
        setContent {
            XVideoAppTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedConsole(
                currentUserId = user.uid,
                currentUserEmail = user.email.orEmpty(),
            )
        }
    }
}

@Composable
private fun AuthenticatedConsole(
    currentUserId: String,
    currentUserEmail: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ConsoleViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val vault = SecureVault(app)
                val repository = DeviceRepository(db)
                val botManager = TelegramBotManager(vault)
                ConsoleViewModel(
                    appContext = app,
                    repository = repository,
                    vault = vault,
                    botManager = botManager,
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                )
            }
        }
    )

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val screenShareStatus by viewModel.screenShareStatus.collectAsStateWithLifecycle()
    val accessibilityState by viewModel.accessibilityState.collectAsStateWithLifecycle()
    val localPairingCode by viewModel.localPairingCode.collectAsStateWithLifecycle()
    val localFingerprint by viewModel.localFingerprint.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val accessLogsState by viewModel.accessLogsState.collectAsStateWithLifecycle()
    val botConfigState by viewModel.botConfigState.collectAsStateWithLifecycle()
    val botUiStatus by viewModel.botUiStatus.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(ConsoleTab.DASHBOARD) }

    BackHandler(enabled = currentTab != ConsoleTab.DASHBOARD) {
        currentTab = ConsoleTab.DASHBOARD
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Refresh permissions & telemetry whenever user returns from Android Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTelemetryAndPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenShareService.start(context, result.resultCode, data)
            viewModel.logConsentEvent(
                summary = "Owner approved Android MediaProjection screen capture prompt",
                severity = LogSeverity.WARN,
            )
        } else {
            viewModel.logConsentEvent(
                summary = "Owner declined Android screen capture request",
                severity = LogSeverity.INFO,
            )
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshTelemetryAndPermissions()
        viewModel.logConsentEvent(
            summary = if (granted) "Notifications permission granted" else "Notifications permission denied",
            severity = if (granted) LogSeverity.SUCCESS else LogSeverity.WARN,
        )
    }

    val requestScreenCapture: () -> Unit = {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        if (manager != null) {
            mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
        }
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val openAccessibilitySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    val requestBatteryOptimization: () -> Unit = {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
    }

    val handleSignOut: () -> Unit = {
        if (screenShareStatus.active) {
            ScreenShareService.stop(context)
        }
        signOutFromAccount(credentialManager = credentialManager, scope = scope)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SurfaceLevel1,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        ConsoleTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonBlue,
                                    selectedTextColor = NeonBlue,
                                    indicatorColor = SurfaceLevel2,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SurfaceLevel1,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        ConsoleTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonBlue,
                                    selectedTextColor = NeonBlue,
                                    indicatorColor = SurfaceLevel2,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(targetState = currentTab, label = "tabCrossfade") { tab ->
                        when (tab) {
                            ConsoleTab.DASHBOARD -> DashboardScreen(
                                userEmail = currentUserEmail,
                                telemetry = telemetry,
                                screenShareStatus = screenShareStatus,
                                remoteControlAuthorized = accessibilityState.ownerConsentEnabled && telemetry.accessibilityGranted,
                                localFingerprint = localFingerprint,
                                devicesState = devicesState,
                                accessLogsState = accessLogsState,
                                botUiStatus = botUiStatus,
                                onRequestScreenShare = requestScreenCapture,
                                onStopScreenShare = { viewModel.stopScreenSharing() },
                                onRunQuickCommand = { cmd ->
                                    viewModel.executeRemoteCommand(
                                        targetDeviceId = viewModel.localDeviceId,
                                        commandType = cmd,
                                        onNeedScreenCaptureConsent = requestScreenCapture,
                                    )
                                },
                                onRefresh = { viewModel.refreshTelemetryAndPermissions() },
                                onNavigateToDevices = { currentTab = ConsoleTab.DEVICES },
                                onNavigateToPermissions = { currentTab = ConsoleTab.PERMISSIONS },
                                onNavigateToBotLogs = { currentTab = ConsoleTab.BOT_LOGS },
                                onSignOut = handleSignOut,
                            )

                            ConsoleTab.DEVICES -> DevicesScreen(
                                localPairingCode = localPairingCode,
                                localFingerprint = localFingerprint,
                                devicesState = devicesState,
                                onRotatePairingCode = { viewModel.rotateLocalPairingCode() },
                                onPairController = { name, model, code ->
                                    viewModel.pairControllerDevice(name, model, code)
                                },
                                onExecuteCommand = { deviceId, type ->
                                    viewModel.executeRemoteCommand(
                                        targetDeviceId = deviceId,
                                        commandType = type,
                                        onNeedScreenCaptureConsent = requestScreenCapture,
                                    )
                                },
                                onDisconnectDevice = { viewModel.disconnectDevice(it) },
                                onRemoveDevice = { viewModel.removeDevice(it) },
                            )

                            ConsoleTab.PERMISSIONS -> PermissionsConsentScreen(
                                telemetry = telemetry,
                                screenShareStatus = screenShareStatus,
                                accessibilityState = accessibilityState,
                                onRequestScreenCapture = requestScreenCapture,
                                onStopScreenCapture = { viewModel.stopScreenSharing() },
                                onOpenAccessibilitySettings = openAccessibilitySettings,
                                onRequestNotifications = requestNotifications,
                                onRequestBatteryOptimization = requestBatteryOptimization,
                                onToggleRemoteConsent = { viewModel.setRemoteControlConsent(it) },
                                onTestNavigationAction = { action, label ->
                                    viewModel.testRemoteNavigationAction(action, label)
                                },
                            )

                            ConsoleTab.BOT_LOGS -> BotLogsScreen(
                                botConfigState = botConfigState,
                                botUiStatus = botUiStatus,
                                accessLogsState = accessLogsState,
                                onConnectBot = { token, chatId, webhook, enable ->
                                    viewModel.connectAndVerifyTelegramBot(token, chatId, webhook, enable)
                                },
                                onTogglePolling = { enable, chatId, webhook ->
                                    viewModel.toggleBotPolling(enable, chatId, webhook)
                                },
                                onSendTestPing = { viewModel.sendBotTestPing(it) },
                                onClearBot = { viewModel.clearSavedTelegramBot() },
                                onClearLogs = { viewModel.clearAllAccessLogs(it) },
                            )
                        }
                    }
                }
            }
        }
    }
}
