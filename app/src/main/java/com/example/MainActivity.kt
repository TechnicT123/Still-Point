package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.system.DateUtils
import com.example.data.system.GrayscaleController
import com.example.data.system.LimitsBackupManager
import com.example.data.system.LimitsBackupSummary
import com.example.data.system.WeeklyReportSummary
import com.example.service.MindfulGateActivity
import com.example.service.SessionTimerService
import com.example.service.StillpointAccessibilityService
import com.example.ui.StillpointUiState
import com.example.ui.StillpointViewModel
import com.example.ui.components.ActiveFocusModeBanner
import com.example.ui.components.BlocksPausedBanner
import com.example.ui.components.EndFocusConfirmationDialog
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LimitsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointAppBackdrop
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ROUTE_SETUP = "setup"

private enum class StillpointDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    FOCUS("focus", "Focus", Icons.Rounded.Timer, Icons.Outlined.Timer),
    LIMITS("limits", "Limits", Icons.Rounded.Tune, Icons.Outlined.Tune),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: StillpointViewModel by viewModels {
        StillpointViewModel.Factory((application as StillpointApp).container.repository)
    }

    private var limitsUnlockedState by mutableStateOf(false)
    private var pauseProtectionUnlockedState by mutableStateOf(false)
    private var screenOffResetCount by mutableIntStateOf(0)
    private var handledScreenOffCycle: Boolean = false
    private var screenOffReceiverRegistered: Boolean = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                handleScreenOffAutoRedirect()
            }
        }
    }

    private fun handleScreenOffAutoRedirect() {
        GrayscaleController.restoreIfAppliedByStillpoint(this)
        if (handledScreenOffCycle) return
        handledScreenOffCycle = true
        limitsUnlockedState = false
        pauseProtectionUnlockedState = false
        screenOffResetCount++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        try {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenOffReceiverRegistered = true
        } catch (_: Exception) {
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            StillpointTheme(
                themePresetId = uiState.settings.themePreset,
                themeDarkModeId = uiState.settings.themeDarkMode,
                customAccentColorArgb = uiState.settings.customAccentColorArgb,
                animationSpeedId = uiState.settings.animationSpeed,
                animationSpeedMultiplier = uiState.settings.animationSpeedMultiplier,
                aeroAnimatedBubbles = uiState.settings.aeroAnimatedBubbles
            ) {
                val isDark = LocalStillpointThemeStyle.current.isDark
                LaunchedEffect(isDark) {
                    val barStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle
                    )
                }
                StillpointAppRoot(
                    viewModel = viewModel,
                    uiState = uiState,
                    isLimitsUnlocked = limitsUnlockedState,
                    onSetLimitsUnlocked = { limitsUnlockedState = it },
                    isPauseProtectionUnlocked = pauseProtectionUnlockedState,
                    onSetPauseProtectionUnlocked = { pauseProtectionUnlockedState = it },
                    screenOffResetSignal = screenOffResetCount
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        GrayscaleController.restoreIfAppliedByStillpoint(this)
        handledScreenOffCycle = false
        viewModel.refreshSystemState()
    }

    override fun onStop() {
        super.onStop()
        limitsUnlockedState = false
        pauseProtectionUnlockedState = false
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) {
            handleScreenOffAutoRedirect()
        }
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: Exception) {
            }
            screenOffReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            viewModel.refreshPermissionsNow()
        }
    }
}

@Composable
private fun StillpointAppRoot(
    viewModel: StillpointViewModel,
    uiState: StillpointUiState,
    isLimitsUnlocked: Boolean,
    onSetLimitsUnlocked: (Boolean) -> Unit,
    isPauseProtectionUnlocked: Boolean,
    onSetPauseProtectionUnlocked: (Boolean) -> Unit,
    screenOffResetSignal: Int = 0
) {
    val context = LocalContext.current
    val app = context.applicationContext as StillpointApp
    val appsProvider = app.container.installedAppsProvider

    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showEndFocusConfirmation by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isOnSetupRoute = currentDestination?.route == ROUTE_SETUP

    // Independently auto-lock Limits and Settings Pause Protection whenever leaving their respective tab
    LaunchedEffect(currentDestination?.route) {
        if (currentDestination?.route != StillpointDestination.LIMITS.route) {
            onSetLimitsUnlocked(false)
        }
        if (currentDestination?.route != StillpointDestination.SETTINGS.route) {
            onSetPauseProtectionUnlocked(false)
        }
    }

    // Automatically return to the Home page whenever the phone screen turns off inside Still Point
    // so pause-blocks countdowns or settings dialogs cannot keep running while the screen is off.
    LaunchedEffect(screenOffResetSignal) {
        if (screenOffResetSignal > 0) {
            showEndFocusConfirmation = false
            onSetLimitsUnlocked(false)
            onSetPauseProtectionUnlocked(false)
            if (uiState.hasLoadedPrefs && uiState.settings.hasCompletedOnboarding) {
                runCatching {
                    val startId = navController.graph.findStartDestination().id
                    navController.navigate(StillpointDestination.HOME.route) {
                        popUpTo(startId) {
                            inclusive = true
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            SessionTimerService.startMonitorIfNeeded(context)
        }
        viewModel.refreshSystemState()
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                }
            } else {
                SessionTimerService.startMonitorIfNeeded(context)
                viewModel.refreshSystemState()
            }
        } else if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        } else {
            SessionTimerService.startMonitorIfNeeded(context)
            viewModel.refreshSystemState()
        }
    }

    val requestUsageAccess: () -> Unit = {
        try {
            context.startActivity(app.container.usageStatsReader.openUsageAccessIntent())
        } catch (_: Exception) {
        }
    }

    val requestAccessibility: () -> Unit = {
        try {
            context.startActivity(StillpointAccessibilityService.openAccessibilitySettingsIntent())
        } catch (_: Exception) {
        }
    }

    val requestBackgroundBattery: () -> Unit = {
        try {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:${context.packageName}".toUri()
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            } catch (_: Exception) {
            }
        }
    }

    val requestOverlayPermission: () -> Unit = {
        if (!SessionTimerService.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:${context.packageName}".toUri()
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    val requestLiveUpdates: () -> Unit = {
        val fallbackAppDetailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri()
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val primaryIntent = when {
            Build.VERSION.SDK_INT >= 36 -> {
                Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS").apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            else -> fallbackAppDetailsIntent
        }
        try {
            context.startActivity(primaryIntent)
        } catch (_: Exception) {
            try {
                val secondaryIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    fallbackAppDetailsIntent
                }
                context.startActivity(secondaryIntent)
            } catch (_: Exception) {
                try {
                    context.startActivity(fallbackAppDetailsIntent)
                } catch (_: Exception) {
                }
            }
        }
    }

    val launchGuardedApp: (String) -> Unit = { pkg ->
        try {
            context.startActivity(MindfulGateActivity.createIntent(context, pkg))
        } catch (_: Exception) {
        }
    }

    val launchGuardedWebsite: (String) -> Unit = { domain ->
        try {
            context.startActivity(
                MindfulGateActivity.createWebsiteInterceptIntent(
                    context = context,
                    domain = domain,
                    launchedFromStillpoint = true
                )
            )
        } catch (_: Exception) {
        }
    }

    val shareReport: (WeeklyReportSummary) -> Unit = { report ->
        val summaryText = buildString {
            appendLine("Still Point Weekly Progress Report")
            appendLine("Total Screen Time: ${DateUtils.formatMinutes(report.totalMinutesThisWeek)}")
            appendLine("Daily Average: ${DateUtils.formatMinutes(report.averageDailyMinutes)}")
            appendLine("Days Under Goal: ${report.daysUnderGoal}/7")
            appendLine("Mindful Pauses Resisted: ${report.totalPausesResisted}")
            appendLine("Distracting Websites Blocked: ${report.totalWebsitesBlocked}")
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, summaryText)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, "Share Weekly Report"))
        } catch (_: Exception) {
        }
    }

    val rootScope = rememberCoroutineScope()
    var pendingRestorePayload by remember { mutableStateOf<Pair<String, LimitsBackupSummary>?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        rootScope.launch {
            runCatching {
                val (json, summary) = viewModel.exportLimitsBackupJson()
                withContext(Dispatchers.IO) {
                    val stream = runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")
                    }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
                    stream?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open destination file for writing")
                }
                summary
            }.onSuccess { summary ->
                viewModel.showStatusMessage("Backed up ${summary.formatCountsLine()}")
            }.onFailure { err ->
                viewModel.showStatusMessage(err.message ?: "Failed to save backup file")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        rootScope.launch {
            runCatching {
                val rawJson = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Unable to read selected backup file")
                }
                val summary = viewModel.parseLimitsBackupSummary(rawJson).getOrThrow()
                rawJson to summary
            }.onSuccess { parsed ->
                pendingRestorePayload = parsed
            }.onFailure { err ->
                viewModel.showStatusMessage(err.message ?: "Selected file is not a valid Still Point backup")
            }
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val navigateToTab: (StillpointDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (!uiState.hasLoadedPrefs) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {}
        return
    }

    if (!uiState.settings.hasCompletedOnboarding) {
        OnboardingScreen(
            permissions = uiState.permissions,
            initialDailyGoalMinutes = uiState.settings.dailyGoalMinutes,
            onRefreshPermissions = { viewModel.refreshSystemState() },
            onRequestAccessibility = requestAccessibility,
            onRequestBackgroundBattery = requestBackgroundBattery,
            onRequestUsageAccess = requestUsageAccess,
            onRequestNotifications = requestNotifications,
            onRequestOverlayPermission = requestOverlayPermission,
            onUpdateDailyGoal = viewModel::setDailyGoalMinutes,
            onCompleteOnboarding = {
                viewModel.completeOnboarding()
                if (uiState.settings.shieldMonitoringEnabled) {
                    SessionTimerService.startMonitorIfNeeded(context)
                }
            },
            settings = uiState.settings,
            installedApps = uiState.installedApps,
            appsProvider = appsProvider,
            onSelectThemePreset = viewModel::setThemePreset,
            onSelectThemeDarkMode = viewModel::setThemeDarkMode,
            onSelectCustomAccentColor = viewModel::setCustomAccentColorArgb,
            onToggleAeroAnimatedBubbles = viewModel::setAeroAnimatedBubbles,
            onSaveFirstGroup = { name, dailyLimitMinutes, fixedSessionMinutes, reopenCooldownSeconds, selectedApps, onSaved ->
                viewModel.saveGroupWithMembers(
                    id = 0L,
                    name = name,
                    dailyLimitMinutes = dailyLimitMinutes,
                    colorArgb = 0xFF4A66E0L,
                    selectedApps = selectedApps,
                    selectedWebsiteIds = emptySet(),
                    newDomains = emptyList(),
                    allAppsExcept = false,
                    excludedPackages = emptySet(),
                    grayscaleEnabled = false,
                    lockAfterDailyGoal = false,
                    fixedSessionMinutes = fixedSessionMinutes,
                    reopenCooldownSeconds = reopenCooldownSeconds,
                    onSaved = { onSaved() }
                )
            }
        )
        return
    }

    val themeStyle = LocalStillpointThemeStyle.current

    StillpointAppBackdrop(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp
            val navBarContainer = if (themeStyle.isSkeuomorphicAero) {
                if (themeStyle.isDark) Color(0xFF0C2236) else Color(0xFFE7F6FF)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding()
                    )
                },
                bottomBar = {
                    if (!useNavRail && !isOnSetupRoute) {
                        Surface(
                            color = if (themeStyle.isSkeuomorphicAero) Color.Transparent else navBarContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = if (themeStyle.isSkeuomorphicAero) {
                                Modifier.drawBehind {
                                    // Playful Wii / Windows Vista sunlit sky-glass bar gradient + crystal specular rim
                                    val barBrush = if (themeStyle.isDark) {
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color(0xFF1A3D5C),
                                                0.44f to Color(0xFF0E253A),
                                                0.50f to Color(0xFF0A1B2C),
                                                1.0f to Color(0xFF0E2A3F)
                                            )
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color(0xFFF8FDFF),
                                                0.44f to Color(0xFFEAF7FF),
                                                0.50f to Color(0xFFD9EFFC),
                                                1.0f to Color(0xFFCEEBF8)
                                            )
                                        )
                                    }
                                    drawRect(brush = barBrush)
                                    drawLine(
                                        color = if (themeStyle.isDark) Color(0x558CE2FF) else Color(0xCCFFFFFF),
                                        start = Offset(0f, 1.5.dp.toPx()),
                                        end = Offset(size.width, 1.5.dp.toPx()),
                                        strokeWidth = 1.2.dp.toPx()
                                    )
                                    drawLine(
                                        color = themeStyle.aeroBorderTop,
                                        start = Offset(0f, 0.5.dp.toPx()),
                                        end = Offset(size.width, 0.5.dp.toPx()),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            } else {
                                Modifier
                            }
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                tonalElevation = 0.dp
                            ) {
                                StillpointDestination.entries.forEach { dest ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                    val iconScale by animateFloatAsState(
                                        targetValue = if (selected) 1.12f else 1f,
                                        animationSpec = StillpointMotion.spatialExpressive(),
                                        label = "nav_icon_${dest.route}"
                                    )
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(dest) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label,
                                                modifier = Modifier.scale(iconScale)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail && !isOnSetupRoute) {
                        NavigationRail(
                            containerColor = navBarContainer,
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            StillpointDestination.entries.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 1f,
                                    animationSpec = StillpointMotion.spatialExpressive(),
                                    label = "rail_icon_${dest.route}"
                                )
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                            modifier = Modifier.scale(iconScale)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .statusBarsPadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                        ) {
                            // Clear persistent visual indicator when all blocks are temporarily paused
                            AnimatedVisibility(
                                visible = uiState.blocksPausedRemainingSeconds > 0L && !isOnSetupRoute,
                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(150))
                            ) {
                                BlocksPausedBanner(
                                    remainingSeconds = uiState.blocksPausedRemainingSeconds,
                                    onResumeNow = {
                                        viewModel.resumeAllBlocksNow {
                                            SessionTimerService.refreshBlocksPause(context)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            }

                            // Clear persistent visual indicator across all tabs whenever Focus Mode is active
                            AnimatedVisibility(
                                visible = uiState.liveFocusMode != null && !isOnSetupRoute,
                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(150))
                            ) {
                                uiState.liveFocusMode?.let { activeFocus ->
                                    ActiveFocusModeBanner(
                                        focusState = activeFocus,
                                        onRequestEndEarly = { showEndFocusConfirmation = true },
                                        onSkipBreak = {
                                            viewModel.skipBreakPhase {
                                                SessionTimerService.skipFocusBreak(context)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 10.dp)
                                    )
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = StillpointDestination.HOME.route,
                                enterTransition = {
                                    fadeIn(StillpointMotion.tweenSpec(240)) + scaleIn(
                                        initialScale = 0.975f,
                                        animationSpec = StillpointMotion.spatialFast()
                                    )
                                },
                                exitTransition = {
                                    fadeOut(StillpointMotion.tweenSpec(160))
                                },
                                popEnterTransition = {
                                    fadeIn(StillpointMotion.tweenSpec(240)) + scaleIn(
                                        initialScale = 0.975f,
                                        animationSpec = StillpointMotion.spatialFast()
                                    )
                                },
                                popExitTransition = {
                                    fadeOut(StillpointMotion.tweenSpec(160))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                            composable(StillpointDestination.HOME.route) {
                                HomeScreen(
                                    uiState = uiState,
                                    appsProvider = appsProvider,
                                    onEndActiveSession = { SessionTimerService.endSession(context) },
                                    onOpenSetup = {
                                        navController.navigate(ROUTE_SETUP) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenSettings = { navigateToTab(StillpointDestination.SETTINGS) },
                                    onNavigateToLimits = { navigateToTab(StillpointDestination.LIMITS) },
                                    onUpdateDailyGoal = viewModel::setDailyGoalMinutes,
                                    onShareWeeklyReport = shareReport,
                                    onRequestUsageAccess = requestUsageAccess
                                )
                            }
                            composable(StillpointDestination.FOCUS.route) {
                                FocusScreen(
                                    uiState = uiState,
                                    appsProvider = appsProvider,
                                    onStartFocusSession = { label, durationMinutes, pkgs, domains, groupIds, timerMode, workMins, breakMins, cycles ->
                                        viewModel.startFocusMode(
                                            label = label,
                                            durationMinutes = durationMinutes,
                                            blockedPackages = pkgs,
                                            blockedDomains = domains,
                                            blockedGroupIds = groupIds,
                                            timerMode = timerMode,
                                            pomodoroWorkMinutes = workMins,
                                            pomodoroBreakMinutes = breakMins,
                                            pomodoroCycles = cycles
                                        ) {
                                            SessionTimerService.startFocusMode(context)
                                        }
                                    },
                                    onStartPreset = { preset ->
                                        viewModel.startFocusFromPreset(preset) {
                                            SessionTimerService.startFocusMode(context)
                                        }
                                    },
                                    onSkipBreak = {
                                        viewModel.skipBreakPhase {
                                            SessionTimerService.skipFocusBreak(context)
                                        }
                                    },
                                    onRequestEndFocusEarly = { showEndFocusConfirmation = true },
                                    onSaveFocusPreset = { preset -> viewModel.saveFocusPreset(preset) },
                                    onDeleteFocusPreset = viewModel::deleteFocusPreset,
                                    onSaveFocusGroupWithMembers = viewModel::saveGroupWithMembers,
                                    onSaveSchedule = viewModel::saveSchedule,
                                    onRefreshApps = viewModel::refreshInstalledApps
                                )
                            }
                            composable(StillpointDestination.LIMITS.route) {
                                LimitsScreen(
                                    uiState = uiState,
                                    appsProvider = appsProvider,
                                    onSaveGroupWithMembers = viewModel::saveGroupWithMembers,
                                    onDeleteGroup = viewModel::deleteGroup,
                                    onApplyAppChecklist = viewModel::applyAppChecklistSelection,
                                    onSaveAppRule = viewModel::addOrUpdateAppRule,
                                    onToggleManualBlock = viewModel::toggleManualBlock,
                                    onRemoveAppRule = viewModel::removeAppRule,
                                    onTestAppGate = launchGuardedApp,
                                    onSaveWebsiteRule = viewModel::saveWebsiteRule,
                                    onToggleWebsiteManualBlock = viewModel::toggleWebsiteManualBlock,
                                    onDeleteWebsite = viewModel::deleteWebsite,
                                    onAddWebsitePack = viewModel::addWebsitePack,
                                    onTestWebsiteGate = launchGuardedWebsite,
                                    onSaveSchedule = viewModel::saveSchedule,
                                    onToggleSchedule = viewModel::toggleSchedule,
                                    onDeleteSchedule = viewModel::deleteSchedule,
                                    onOpenSetup = {
                                        navController.navigate(ROUTE_SETUP) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onRefreshApps = viewModel::refreshInstalledApps,
                                    isLimitsUnlocked = isLimitsUnlocked,
                                    onVerifyPasscode = viewModel::verifySettingsPasscode,
                                    onUnlockLimits = { onSetLimitsUnlocked(true) },
                                    onLockLimits = { onSetLimitsUnlocked(false) },
                                    onPauseAppBlocks = viewModel::pauseAppBlocksForMinutes,
                                    onResumeAppBlocks = viewModel::resumeAppBlocksNow,
                                    screenOffResetSignal = screenOffResetSignal
                                )
                            }
                            composable(StillpointDestination.SETTINGS.route) {
                                SettingsScreen(
                                    uiState = uiState,
                                    onOpenPermissionsSetup = {
                                        navController.navigate(ROUTE_SETUP) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onPauseAllBlocks = { minutes ->
                                        viewModel.pauseAllBlocksForMinutes(minutes) {
                                            SessionTimerService.refreshBlocksPause(context)
                                        }
                                    },
                                    onResumeAllBlocks = {
                                        viewModel.resumeAllBlocksNow {
                                            SessionTimerService.refreshBlocksPause(context)
                                        }
                                    },
                                    onToggleFloatingTimer = viewModel::setFloatingTimerPreferred,
                                    onToggleCompactTimer = viewModel::setCompactTimerOverlay,
                                    onToggleGlobalMindfulPause = viewModel::setMindfulPauseGloballyEnabled,
                                    onSelectMindfulPauseStyle = viewModel::setMindfulPauseVisualStyle,
                                    onToggleMindfulPausePresenceCheck = viewModel::setMindfulPausePresenceCheckEnabled,
                                    onUpdatePresenceCheckIntervalSeconds = viewModel::setMindfulPausePresenceCheckIntervalSeconds,
                                    onSelectThemePreset = viewModel::setThemePreset,
                                    onSelectThemeDarkMode = viewModel::setThemeDarkMode,
                                    onSelectCustomAccentColor = viewModel::setCustomAccentColorArgb,
                                    onSelectAnimationSpeed = viewModel::setAnimationSpeed,
                                    onSelectAnimationSpeedMultiplier = viewModel::setAnimationSpeedMultiplier,
                                    onToggleAeroAnimatedBubbles = viewModel::setAeroAnimatedBubbles,
                                    onUpdateDailyGoal = viewModel::setDailyGoalMinutes,
                                    onReplayOnboarding = viewModel::replayOnboarding,
                                    isSettingsUnlocked = isPauseProtectionUnlocked,
                                    onUnlockSettings = { onSetPauseProtectionUnlocked(true) },
                                    onLockSettings = { onSetPauseProtectionUnlocked(false) },
                                    onSetSettingsPasscode = { newPin ->
                                        viewModel.setSettingsPasscode(newPin)
                                        onSetLimitsUnlocked(false)
                                        onSetPauseProtectionUnlocked(true)
                                    },
                                    onClearSettingsPasscode = {
                                        viewModel.clearSettingsPasscode()
                                        onSetLimitsUnlocked(false)
                                        onSetPauseProtectionUnlocked(false)
                                    },
                                    onVerifySettingsPasscode = viewModel::verifySettingsPasscode,
                                    onSelectPauseBlocksDifficulty = viewModel::setPauseBlocksDifficulty,
                                    onTogglePauseBlocksDisabled = viewModel::setPauseBlocksDisabled,
                                    onTogglePauseRequireWait = viewModel::setPauseRequireWait,
                                    onTogglePauseRequirePhrase = viewModel::setPauseRequirePhrase,
                                    onTogglePauseRequirePasscode = viewModel::setPauseRequirePasscode,
                                    onUpdatePauseWaitSeconds = viewModel::setPauseWaitSeconds,
                                    onUpdatePauseCustomPhrase = viewModel::setPauseCustomPhrase,
                                    appsProvider = appsProvider,
                                    onPauseSelectedLimits = { pkgs, groupIds, mins ->
                                        viewModel.pauseSelectedLimitsForMinutes(pkgs, groupIds, mins)
                                    },
                                    onResumePausedApp = { pkg, appName ->
                                        viewModel.resumeAppBlocksNow(pkg, appName)
                                    },
                                    onResumePausedGroup = { groupId, groupName ->
                                        viewModel.resumeGroupBlocksNow(groupId, groupName)
                                    },
                                    onResumeAllSelectivePauses = {
                                        viewModel.resumeAllSelectivePausesNow()
                                    },
                                    onUpdateIgnoredOverviewPackages = viewModel::setIgnoredOverviewPackages,
                                    onUpdateDefaultMindfulSessionMinutes = viewModel::setDefaultMindfulSessionMinutes,
                                    onUpdateDailyGoalLockedGroups = viewModel::setGroupsLockedAfterDailyGoal,
                                    onToggleMindfulPauseShowOpens = viewModel::setMindfulPauseShowOpens,
                                    onToggleMindfulPauseShowTimeRemaining = viewModel::setMindfulPauseShowTimeRemaining,
                                    onToggleMindfulPauseShowTotalScreenTime = viewModel::setMindfulPauseShowTotalScreenTime,
                                    onExportLimitsBackup = {
                                        exportBackupLauncher.launch(LimitsBackupManager.suggestedBackupFileName())
                                    },
                                    onImportLimitsBackup = {
                                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onPauseGrayscale = { minutes ->
                                        GrayscaleController.restoreIfAppliedByStillpoint(context)
                                        viewModel.pauseGrayscaleForMinutes(minutes)
                                    },
                                    onResumeGrayscale = {
                                        viewModel.resumeGrayscaleNow()
                                    },
                                    onFloatingTimerScaleChange = viewModel::setFloatingTimerScale,
                                    onFloatingTimerOpacityChange = viewModel::setFloatingTimerOpacity,
                                    onResetAllSettings = {
                                        viewModel.resetAllSettings()
                                    },
                                    onDeleteAllLimits = {
                                        GrayscaleController.restoreIfAppliedByStillpoint(context)
                                        viewModel.deleteAllLimits {
                                            SessionTimerService.refreshBlocksPause(context)
                                        }
                                    },
                                    screenOffResetSignal = screenOffResetSignal
                                )
                            }
                            composable(ROUTE_SETUP) {
                                BackHandler {
                                    navController.popBackStack()
                                }
                                SetupScreen(
                                    permissions = uiState.permissions,
                                    onBack = { navController.popBackStack() },
                                    onRefresh = { viewModel.refreshSystemState() },
                                    onRequestAccessibility = requestAccessibility,
                                    onRequestBackgroundBattery = requestBackgroundBattery,
                                    onRequestUsageAccess = requestUsageAccess,
                                    onRequestNotifications = requestNotifications,
                                    onRequestOverlayPermission = requestOverlayPermission,
                                    onRequestLiveUpdates = requestLiveUpdates
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showEndFocusConfirmation) {
        uiState.liveFocusMode?.let { activeFocus ->
            EndFocusConfirmationDialog(
                focusState = activeFocus,
                onDismiss = { showEndFocusConfirmation = false },
                onConfirmEnd = {
                    showEndFocusConfirmation = false
                    viewModel.endFocusModeEarly {
                        SessionTimerService.endFocusMode(context)
                    }
                }
            )
        }
    }

    pendingRestorePayload?.let { (rawJson, summary) ->
        StillpointDialog(
            onDismissRequest = { pendingRestorePayload = null },
            modifier = Modifier.testTag("restore_limits_confirm_dialog"),
            title = { Text("Restore Limits from Backup?") },
            text = {
                Text(
                    "This backup contains ${summary.formatCountsLine()}.\n\n" +
                        "Restoring will replace your current app groups, app limits, website limits, schedules, and focus profiles."
                )
            },
            confirmButton = {
                StillpointButton(
                    onClick = {
                        pendingRestorePayload = null
                        viewModel.restoreLimitsBackupJson(rawJson)
                    },
                    modifier = Modifier.testTag("restore_limits_confirm_button")
                ) {
                    Text("Restore Limits")
                }
            },
            dismissButton = {
                StillpointOutlinedButton(
                    onClick = { pendingRestorePayload = null },
                    modifier = Modifier.testTag("restore_limits_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
