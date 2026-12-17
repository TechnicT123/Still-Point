package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.StillpointApp
import com.example.data.local.StillpointSettings
import com.example.data.system.BlockReason
import com.example.data.system.GrayscaleController
import com.example.data.system.DateUtils
import com.example.data.system.RuleEvaluation
import com.example.data.system.WebsiteEvaluation
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialPickerConfig
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointAppBackdrop
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointGlossPill
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTheme
import com.example.ui.theme.TimerDisplayStyle
import com.example.ui.theme.aeroGlossSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class GateEvaluation(
    val displayName: String,
    val targetPackage: String,
    val targetDomain: String,
    val mindfulPauseSeconds: Int,
    val maxDailyOpens: Int,
    val effectiveOpensToday: Int,
    val individualLimitMinutes: Int,
    val effectiveIndividualUsedMinutes: Int,
    val remainingAllowedMinutes: Int,
    val groupName: String?,
    val groupDailyLimitMinutes: Int,
    val groupUsedMinutes: Int,
    val groupOpensToday: Int = 0,
    val blockReason: BlockReason?,
    val activeScheduleName: String?,
    val activeScheduleEndTime: String?,
    val fixedSessionMinutes: Int = 0,
    val reopenCooldownRemainingSeconds: Long = 0L
) {
    val isWebsite: Boolean get() = targetDomain.isNotEmpty()
}

private fun RuleEvaluation.toGateEvaluation(): GateEvaluation = GateEvaluation(
    displayName = rule.appName,
    targetPackage = rule.packageName,
    targetDomain = "",
    mindfulPauseSeconds = rule.mindfulPauseSeconds,
    maxDailyOpens = rule.maxDailyOpens,
    effectiveOpensToday = effectiveOpensToday,
    individualLimitMinutes = rule.individualLimitMinutes,
    effectiveIndividualUsedMinutes = effectiveIndividualUsedMinutes,
    remainingAllowedMinutes = remainingAllowedMinutes,
    groupName = group?.name,
    groupDailyLimitMinutes = group?.dailyLimitMinutes ?: 0,
    groupUsedMinutes = groupUsedMinutes,
    groupOpensToday = groupOpensToday,
    blockReason = blockReason,
    activeScheduleName = activeScheduleName,
    activeScheduleEndTime = activeScheduleEndTime,
    fixedSessionMinutes = effectiveFixedSessionMinutes,
    reopenCooldownRemainingSeconds = reopenCooldownRemainingSeconds
)

private fun WebsiteEvaluation.toGateEvaluation(browserPackage: String): GateEvaluation = GateEvaluation(
    displayName = site.domain,
    targetPackage = browserPackage,
    targetDomain = site.domain,
    mindfulPauseSeconds = site.mindfulPauseSeconds,
    maxDailyOpens = site.maxDailyOpens,
    effectiveOpensToday = site.opensToday,
    individualLimitMinutes = site.individualLimitMinutes,
    effectiveIndividualUsedMinutes = site.minutesUsedToday,
    remainingAllowedMinutes = remainingAllowedMinutes,
    groupName = group?.name,
    groupDailyLimitMinutes = group?.dailyLimitMinutes ?: 0,
    groupUsedMinutes = groupUsedMinutes,
    groupOpensToday = groupOpensToday,
    blockReason = blockReason,
    activeScheduleName = activeScheduleName,
    activeScheduleEndTime = activeScheduleEndTime,
    fixedSessionMinutes = effectiveFixedSessionMinutes,
    reopenCooldownRemainingSeconds = reopenCooldownRemainingSeconds
)

class MindfulGateActivity : ComponentActivity() {

    private fun openWebsiteOrBrowser(browserPackage: String, domain: String) {
        val cleanDomain = domain.trim().removePrefix("https://").removePrefix("http://")
        val viewIntent = Intent(
            Intent.ACTION_VIEW,
            "https://$cleanDomain".toUri()
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        if (browserPackage.isNotEmpty() && browserPackage != packageName) {
            val resumeBrowserIntent = if (StillpointAccessibilityService.isBrowserPackage(browserPackage)) {
                packageManager.getLaunchIntentForPackage(browserPackage)?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                }
            } else {
                null
            }
            val targetIntent = resumeBrowserIntent ?: viewIntent
            try {
                startActivity(targetIntent)
                return
            } catch (_: Exception) {
            }
        }
        try {
            startActivity(viewIntent)
        } catch (_: Exception) {
        }
    }

    private var launchedTimedSession: Boolean = false
    private var guardedPackageForDebounce: String = ""
    private var activeBlockedDomain: String = ""
    private var activeBrowserPackage: String = ""
    private var activeIsEmbeddedWeb: Boolean = false
    private var activeHostAppPackage: String = ""
    private var activeGateModeLocal: String = MODE_INTERCEPT
    private var gateInstanceToken: Long = 0L
    private var handledScreenOffRedirect: Boolean = false
    private var isScreenInteractiveState by mutableStateOf(true)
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
        isScreenInteractiveState = false
        if (handledScreenOffRedirect || launchedTimedSession || isFinishing || isDestroyed) return
        handledScreenOffRedirect = true
        if (activeBlockedDomain.isNotEmpty()) {
            exitWebsiteAndCloseTab(
                browserPackage = activeBrowserPackage.ifEmpty { guardedPackageForDebounce },
                domain = activeBlockedDomain
            )
        } else {
            exitToHomeScreen(guardedPackageForDebounce)
        }
    }

    private fun openStillPointApp() {
        StillpointAccessibilityService.clearAppInterceptDebounce(null)
        SessionTimerService.clearPromptDebounce(null)
        try {
            val mainIntent = Intent(this, com.example.MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            startActivity(mainIntent)
        } catch (_: Exception) {
        }
        finishAndRemoveTask()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val incomingMode = intent.getStringExtra(EXTRA_MODE) ?: MODE_INTERCEPT
        val incomingPkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val incomingDomain = intent.getStringExtra(EXTRA_BLOCKED_DOMAIN).orEmpty()
        if (isCurrentlyVisible() &&
            isDuplicateGateTarget(
                currentMode = activeGateModeLocal,
                currentPackage = guardedPackageForDebounce,
                currentDomain = activeBlockedDomain,
                incomingMode = incomingMode,
                incomingPackage = incomingPkg,
                incomingDomain = incomingDomain
            )
        ) {
            setIntent(intent)
            return
        }
        setIntent(intent)
        recreate()
    }

    override fun onResume() {
        super.onResume()
        GrayscaleController.restoreIfAppliedByStillpoint(this)
        updateActiveGateTracking(
            token = gateInstanceToken,
            mode = activeGateModeLocal,
            packageName = guardedPackageForDebounce,
            domain = activeBlockedDomain,
            visible = true
        )
    }

    override fun onPause() {
        if (isFinishing) {
            clearActiveGateTracking(gateInstanceToken)
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) {
            handleScreenOffAutoRedirect()
        }
        if (!isChangingConfigurations) {
            clearActiveGateTracking(gateInstanceToken)
            if (!launchedTimedSession) {
                val pkg = guardedPackageForDebounce.ifEmpty { intent.getStringExtra(EXTRA_PACKAGE).orEmpty() }
                if (pkg.isNotEmpty()) {
                    StillpointAccessibilityService.markRecentlyExited(pkg)
                    SessionTimerService.clearPromptDebounce(pkg)
                }
                if (activeBrowserPackage.isNotEmpty() && activeBrowserPackage != pkg) {
                    StillpointAccessibilityService.markRecentlyExited(activeBrowserPackage)
                    SessionTimerService.clearPromptDebounce(activeBrowserPackage)
                }
                if (activeHostAppPackage.isNotEmpty() && activeHostAppPackage != pkg) {
                    StillpointAccessibilityService.markRecentlyExited(activeHostAppPackage)
                }
                if (!isFinishing) {
                    finishAndRemoveTask()
                }
            }
        }
    }

    override fun onDestroy() {
        clearActiveGateTracking(gateInstanceToken)
        if (screenOffReceiverRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: Exception) {
            }
            screenOffReceiverRegistered = false
        }
        if (!launchedTimedSession && !isChangingConfigurations) {
            val pkg = guardedPackageForDebounce.ifEmpty { intent.getStringExtra(EXTRA_PACKAGE).orEmpty() }
            if (pkg.isNotEmpty()) {
                StillpointAccessibilityService.markRecentlyExited(pkg)
                SessionTimerService.clearPromptDebounce(pkg)
            }
            if (activeBrowserPackage.isNotEmpty() && activeBrowserPackage != pkg) {
                StillpointAccessibilityService.markRecentlyExited(activeBrowserPackage)
                SessionTimerService.clearPromptDebounce(activeBrowserPackage)
            }
        }
        super.onDestroy()
    }

    private fun exitToHomeScreen(targetPkg: String = "") {
        val pkg = targetPkg.ifEmpty { guardedPackageForDebounce }
        if (pkg.isNotEmpty()) {
            StillpointAccessibilityService.markRecentlyExited(pkg)
            SessionTimerService.clearPromptDebounce(pkg)
        }
        if (activeBrowserPackage.isNotEmpty() && activeBrowserPackage != pkg) {
            StillpointAccessibilityService.markRecentlyExited(activeBrowserPackage)
            SessionTimerService.clearPromptDebounce(activeBrowserPackage)
        }
        if (activeHostAppPackage.isNotEmpty() && activeHostAppPackage != pkg) {
            StillpointAccessibilityService.markRecentlyExited(activeHostAppPackage)
        }
        if (activeIsEmbeddedWeb) {
            val delegated = StillpointAccessibilityService.closeEmbeddedWebsite(
                browserPackage = activeBrowserPackage.ifEmpty { pkg },
                hostAppPackage = activeHostAppPackage
            )
            if (delegated) {
                finishAndRemoveTask()
                return
            }
        }
        if (com.example.data.system.InstalledAppsProvider.isYouTubeShortsPackage(pkg)) {
            if (StillpointAccessibilityService.exitYouTubeShortsOrGoHome()) {
                finishAndRemoveTask()
                return
            }
        }
        if (!StillpointAccessibilityService.navigateToHome()) {
            try {
                startActivity(
                    Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    }
                )
            } catch (_: Exception) {
            }
        }
        finishAndRemoveTask()
    }

    private fun exitWebsiteAndCloseTab(browserPackage: String, domain: String) {
        if (browserPackage.isNotEmpty()) {
            StillpointAccessibilityService.markRecentlyExited(browserPackage)
            SessionTimerService.clearPromptDebounce(browserPackage)
        }
        if (activeHostAppPackage.isNotEmpty()) {
            StillpointAccessibilityService.markRecentlyExited(activeHostAppPackage)
        }
        // When opened inside another app (Messages, Discord, etc.), close the embedded Custom Tab /
        // in-app webpage so the user returns cleanly to the host app with the website closed.
        if (activeIsEmbeddedWeb) {
            val delegated = StillpointAccessibilityService.closeEmbeddedWebsite(
                browserPackage = browserPackage,
                hostAppPackage = activeHostAppPackage
            )
            if (delegated) {
                finishAndRemoveTask()
                return
            }
        }
        if (browserPackage.isNotEmpty() && browserPackage != packageName) {
            val delegated = StillpointAccessibilityService.closeBlockedTabAndGoHome(
                browserPackage = browserPackage,
                domain = domain
            )
            if (delegated) {
                finishAndRemoveTask()
                return
            }
        }
        exitToHomeScreen(activeHostAppPackage.ifEmpty { browserPackage })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_INTERCEPT
        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        activeGateModeLocal = mode
        guardedPackageForDebounce = targetPackage
        val appNameExtra = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
        val plannedMinutesExtra = intent.getIntExtra(EXTRA_PLANNED_MINUTES, 0)
        val blockedDomainExtra = intent.getStringExtra(EXTRA_BLOCKED_DOMAIN).orEmpty()
        val browserPackageExtra = intent.getStringExtra(EXTRA_BROWSER_PACKAGE).orEmpty()
        val isEmbeddedWebExtra = intent.getBooleanExtra(EXTRA_IS_EMBEDDED_WEB, false)
        val hostAppPackageExtra = intent.getStringExtra(EXTRA_HOST_APP_PACKAGE).orEmpty()
        val launchedFromStillpointExtra = intent.getBooleanExtra(EXTRA_LAUNCHED_FROM_STILLPOINT, false)
        activeBlockedDomain = blockedDomainExtra
        activeBrowserPackage = browserPackageExtra
        activeIsEmbeddedWeb = isEmbeddedWebExtra
        activeHostAppPackage = hostAppPackageExtra
        gateInstanceToken = nextGateToken()
        updateActiveGateTracking(
            token = gateInstanceToken,
            mode = mode,
            packageName = targetPackage,
            domain = blockedDomainExtra,
            visible = true
        )
        handledScreenOffRedirect = false
        isScreenInteractiveState = (getSystemService(PowerManager::class.java)?.isInteractive != false)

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

        val container = (application as StillpointApp).container
        val repo = container.repository

        setContent {
            val settings by container.prefs.settingsFlow.collectAsStateWithLifecycle(
                initialValue = StillpointSettings()
            )
            StillpointTheme(
                themePresetId = settings.themePreset,
                themeDarkModeId = settings.themeDarkMode,
                customAccentColorArgb = settings.customAccentColorArgb,
                animationSpeedId = settings.animationSpeed,
                animationSpeedMultiplier = settings.animationSpeedMultiplier,
                aeroAnimatedBubbles = settings.aeroAnimatedBubbles
            ) {
                val activeThemeStyle = LocalStillpointThemeStyle.current
                LaunchedEffect(activeThemeStyle.isDark) {
                    val barStyle = if (activeThemeStyle.isDark) {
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

                var evaluation by remember { mutableStateOf<GateEvaluation?>(null) }
                var appIcon by remember { mutableStateOf<ImageBitmap?>(null) }
                var focusModeRemainingMins by remember { mutableIntStateOf(0) }
                var focusModeIsIndefinite by remember { mutableStateOf(false) }
                var focusModeLabel by remember { mutableStateOf("Focus Mode") }
                var todayTotalScreenTimeMinutes by remember { mutableIntStateOf(0) }
                var loaded by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(targetPackage, blockedDomainExtra, mode) {
                    if (blockedDomainExtra.isNotEmpty()) {
                        evaluation = repo.evaluateWebsite(blockedDomainExtra)?.toGateEvaluation(browserPackageExtra)
                    } else if (targetPackage.isNotEmpty()) {
                        appIcon = repo.installedAppsProvider.getAppIcon(targetPackage)
                        evaluation = repo.evaluatePackage(targetPackage)?.toGateEvaluation()
                    }
                    todayTotalScreenTimeMinutes = repo.getTodayTotalScreenTimeMinutes()
                    val focus = repo.getFocusModeOnce()
                    if (focus.isActive) {
                        focusModeLabel = focus.label
                        focusModeIsIndefinite = focus.isIndefinite && !focus.isPomodoro
                        focusModeRemainingMins = if (focusModeIsIndefinite) {
                            0
                        } else {
                            (((focus.endsAtMillis - System.currentTimeMillis()) + 59_999L) / 60_000L)
                                .toInt()
                                .coerceAtLeast(1)
                        }
                    }
                    loaded = true
                }

                BackHandler(enabled = true) {
                    if (blockedDomainExtra.isNotEmpty()) {
                        exitWebsiteAndCloseTab(browserPackageExtra.ifEmpty { targetPackage }, blockedDomainExtra)
                    } else {
                        exitToHomeScreen(targetPackage)
                    }
                }

                StillpointAppBackdrop(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0)
                    ) { padding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .statusBarsPadding()
                                .navigationBarsPadding(),
                            contentAlignment = Alignment.Center
                        ) {
                        if (mode == MODE_BLOCKED_WEBSITE && evaluation == null) {
                            WebsiteBlockedContent(
                                domain = blockedDomainExtra.ifEmpty { "Blocked website" },
                                focusActive = focusModeIsIndefinite || focusModeRemainingMins > 0,
                                focusLabel = focusModeLabel,
                                onReturnHome = {
                                    exitWebsiteAndCloseTab(
                                        browserPackageExtra.ifEmpty { targetPackage },
                                        blockedDomainExtra
                                    )
                                }
                            )
                        } else if (mode == MODE_SESSION_ENDED) {
                            SessionEndedContent(
                                appName = blockedDomainExtra.ifEmpty {
                                    appNameExtra.ifEmpty { evaluation?.displayName ?: "App" }
                                },
                                appIcon = if (blockedDomainExtra.isNotEmpty()) null else appIcon,
                                isWebsite = blockedDomainExtra.isNotEmpty(),
                                plannedMinutes = plannedMinutesExtra,
                                onReturnHome = {
                                    if (blockedDomainExtra.isNotEmpty()) {
                                        exitWebsiteAndCloseTab(
                                            browserPackageExtra.ifEmpty { targetPackage },
                                            blockedDomainExtra
                                        )
                                    } else {
                                        exitToHomeScreen()
                                    }
                                },
                                onOpenAgain = {
                                    val relaunchIntent = if (blockedDomainExtra.isNotEmpty()) {
                                        createWebsiteInterceptIntent(
                                            context = this@MindfulGateActivity,
                                            domain = blockedDomainExtra,
                                            browserPackage = browserPackageExtra.ifEmpty { targetPackage },
                                            isEmbeddedWeb = isEmbeddedWebExtra,
                                            hostAppPackage = hostAppPackageExtra
                                        )
                                    } else {
                                        createIntent(this@MindfulGateActivity, targetPackage, MODE_INTERCEPT)
                                    }
                                    startActivity(relaunchIntent)
                                    finish()
                                }
                            )
                        } else if (loaded) {
                            val eval = evaluation
                            if (eval == null) {
                                LaunchedEffect(Unit) {
                                    if (blockedDomainExtra.isNotEmpty()) {
                                        if (shouldLaunchExternalBrowserOnWebsiteResume(
                                                isEmbeddedWeb = isEmbeddedWebExtra,
                                                launchedFromStillpoint = launchedFromStillpointExtra,
                                                browserPackage = browserPackageExtra
                                            )
                                        ) {
                                            openWebsiteOrBrowser(browserPackageExtra, blockedDomainExtra)
                                        }
                                        finishAndRemoveTask()
                                    } else {
                                        if (shouldLaunchStandaloneAppOnResume(targetPackage, isEmbeddedWebExtra)) {
                                            repo.installedAppsProvider.launchApp(targetPackage)
                                        }
                                        finishAndRemoveTask()
                                    }
                                }
                            } else if (eval.blockReason != null) {
                                LimitReachedContent(
                                    evaluation = eval,
                                    appIcon = if (eval.isWebsite) null else appIcon,
                                    focusModeLabel = focusModeLabel,
                                    focusRemainingMinutes = focusModeRemainingMins,
                                    focusIsIndefinite = focusModeIsIndefinite,
                                    totalScreenTimeTodayMinutes = todayTotalScreenTimeMinutes,
                                    dailyGoalMinutes = settings.dailyGoalMinutes,
                                    showOpensMetric = settings.mindfulPauseShowOpens,
                                    showTimeRemainingMetric = settings.mindfulPauseShowTimeRemaining,
                                    showTotalScreenTimeMetric = settings.mindfulPauseShowTotalScreenTime,
                                    isEmbeddedWeb = isEmbeddedWebExtra,
                                    onGoHome = {
                                        if (eval.isWebsite) {
                                            exitWebsiteAndCloseTab(
                                                browserPackageExtra.ifEmpty { eval.targetPackage },
                                                eval.targetDomain
                                            )
                                        } else {
                                            exitToHomeScreen()
                                        }
                                    }
                                )
                            } else {
                                MindfulPauseFlowContent(
                                    evaluation = eval,
                                    appIcon = if (eval.isWebsite) null else appIcon,
                                    isScreenInteractive = isScreenInteractiveState,
                                    pauseVisualStyle = settings.mindfulPauseVisualStyle,
                                    presenceCheckEnabled = settings.mindfulPausePresenceCheckEnabled,
                                    presenceCheckIntervalSeconds = settings.mindfulPausePresenceCheckIntervalSeconds,
                                    defaultSessionMinutes = settings.defaultMindfulSessionMinutes,
                                    totalScreenTimeTodayMinutes = todayTotalScreenTimeMinutes,
                                    dailyGoalMinutes = settings.dailyGoalMinutes,
                                    showOpensMetric = settings.mindfulPauseShowOpens,
                                    showTimeRemainingMetric = settings.mindfulPauseShowTimeRemaining,
                                    showTotalScreenTimeMetric = settings.mindfulPauseShowTotalScreenTime,
                                    topBarEndContent = {
                                        GateOpenStillpointButton(onClick = { openStillPointApp() })
                                    },
                                    onResistAndClose = {
                                        scope.launch {
                                            if (eval.isWebsite) {
                                                repo.recordWebsitePauseResisted(eval.targetDomain)
                                                exitWebsiteAndCloseTab(
                                                    browserPackageExtra.ifEmpty { eval.targetPackage },
                                                    eval.targetDomain
                                                )
                                            } else {
                                                repo.recordPauseResisted(eval.targetPackage)
                                                exitToHomeScreen(eval.targetPackage)
                                            }
                                        }
                                    },
                                    onStartTimedSession = { minutes ->
                                        launchedTimedSession = true
                                        scope.launch {
                                            if (eval.isWebsite) {
                                                val viewIntent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    "https://${eval.targetDomain}".toUri()
                                                )
                                                val resolvedBrowser = browserPackageExtra.ifEmpty {
                                                    try {
                                                        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                            packageManager.resolveActivity(
                                                                viewIntent,
                                                                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                                                            )
                                                        } else {
                                                            @Suppress("DEPRECATION")
                                                            packageManager.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
                                                        }
                                                        resolved?.activityInfo?.packageName.orEmpty()
                                                    } catch (_: Exception) {
                                                        ""
                                                    }.ifEmpty { "com.android.chrome" }
                                                }
                                                repo.startWebsiteTimedSession(
                                                    domain = eval.targetDomain,
                                                    browserPackage = resolvedBrowser,
                                                    plannedMinutes = minutes
                                                )
                                                StillpointAccessibilityService.markRecentlyAuthorized(
                                                    packageName = resolvedBrowser,
                                                    domain = eval.targetDomain,
                                                    secondaryPackageName = hostAppPackageExtra
                                                )
                                                SessionTimerService.startSession(this@MindfulGateActivity)
                                                if (shouldLaunchExternalBrowserOnWebsiteResume(
                                                        isEmbeddedWeb = isEmbeddedWebExtra,
                                                        launchedFromStillpoint = launchedFromStillpointExtra,
                                                        browserPackage = browserPackageExtra
                                                    )
                                                ) {
                                                    openWebsiteOrBrowser(browserPackageExtra, eval.targetDomain)
                                                }
                                                finishAndRemoveTask()
                                            } else {
                                                repo.startTimedSession(
                                                    packageName = eval.targetPackage,
                                                    appName = eval.displayName,
                                                    plannedMinutes = minutes
                                                )
                                                StillpointAccessibilityService.markRecentlyAuthorized(
                                                    packageName = eval.targetPackage,
                                                    secondaryPackageName = hostAppPackageExtra
                                                )
                                                SessionTimerService.startSession(this@MindfulGateActivity)
                                                if (shouldLaunchStandaloneAppOnResume(eval.targetPackage, isEmbeddedWebExtra)) {
                                                    repo.installedAppsProvider.launchApp(eval.targetPackage)
                                                }
                                                finishAndRemoveTask()
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        val showingMindfulPauseInlineTopBar =
                            mode != MODE_BLOCKED_WEBSITE &&
                                mode != MODE_SESSION_ENDED &&
                                loaded &&
                                evaluation != null &&
                                evaluation?.blockReason == null

                        // Top-right button to open Still Point directly from non-pause gate screens
                        // (MindfulPauseFlowContent embeds it inside its header row so long app names never collide)
                        if (!showingMindfulPauseInlineTopBar) {
                            GateOpenStillpointButton(
                                onClick = { openStillPointApp() },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 12.dp, end = 16.dp)
                            )
                        }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_PACKAGE = "extra_package"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_PLANNED_MINUTES = "extra_planned_minutes"
        const val EXTRA_BLOCKED_DOMAIN = "extra_blocked_domain"
        const val EXTRA_BROWSER_PACKAGE = "extra_browser_package"
        const val EXTRA_IS_EMBEDDED_WEB = "extra_is_embedded_web"
        const val EXTRA_HOST_APP_PACKAGE = "extra_host_app_package"
        const val EXTRA_LAUNCHED_FROM_STILLPOINT = "extra_launched_from_stillpoint"

        const val MODE_INTERCEPT = "intercept"
        const val MODE_SESSION_ENDED = "session_ended"
        const val MODE_BLOCKED_WEBSITE = "blocked_website"

        @Volatile
        private var activeGateToken: Long = 0L

        @Volatile
        private var activeGateMode: String? = null

        @Volatile
        private var activeGatePackage: String? = null

        @Volatile
        private var activeGateDomain: String? = null

        @Volatile
        private var isGateVisible: Boolean = false

        private fun nextGateToken(): Long = System.nanoTime().let { if (it == 0L) 1L else it }

        internal fun updateActiveGateTracking(
            token: Long,
            mode: String,
            packageName: String,
            domain: String,
            visible: Boolean
        ) {
            activeGateToken = token
            activeGateMode = mode
            activeGatePackage = packageName
            activeGateDomain = domain
            isGateVisible = visible
        }

        internal fun clearActiveGateTracking(token: Long) {
            if (activeGateToken == token) {
                isGateVisible = false
                activeGateMode = null
                activeGatePackage = null
                activeGateDomain = null
            }
        }

        internal fun resetActiveGateTrackingForTests() {
            activeGateToken = 0L
            isGateVisible = false
            activeGateMode = null
            activeGatePackage = null
            activeGateDomain = null
        }

        internal fun isCurrentlyVisible(): Boolean = isGateVisible

        internal fun isShowingGateFor(
            packageName: String? = null,
            domain: String? = null,
            mode: String? = null
        ): Boolean {
            if (!isGateVisible) return false
            if (mode != null && activeGateMode != mode) return false
            if (!domain.isNullOrEmpty()) {
                return activeGateDomain.equals(domain, ignoreCase = true)
            }
            if (!packageName.isNullOrEmpty()) {
                return activeGatePackage == packageName && activeGateDomain.isNullOrEmpty()
            }
            return true
        }

        internal fun isDuplicateGateTarget(
            currentMode: String,
            currentPackage: String,
            currentDomain: String,
            incomingMode: String,
            incomingPackage: String,
            incomingDomain: String
        ): Boolean {
            if (currentMode != incomingMode) return false
            if (currentDomain.isNotEmpty() || incomingDomain.isNotEmpty()) {
                return currentDomain.equals(incomingDomain, ignoreCase = true)
            }
            return currentPackage.isNotEmpty() && currentPackage == incomingPackage
        }

        fun createIntent(
            context: Context,
            packageName: String,
            mode: String = MODE_INTERCEPT,
            isEmbeddedWeb: Boolean = false,
            hostAppPackage: String = ""
        ): Intent {
            return Intent(context, MindfulGateActivity::class.java).apply {
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_IS_EMBEDDED_WEB, isEmbeddedWeb)
                putExtra(EXTRA_HOST_APP_PACKAGE, hostAppPackage)
                if (isEmbeddedWeb) {
                    putExtra(EXTRA_BROWSER_PACKAGE, packageName)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }

        /**
         * Returns true ONLY when MindfulGateActivity should explicitly launch the standalone
         * browser app upon resuming a website session (e.g. triggered from Still Point's own
         * Test Gate button, or when no underlying browser/in-app host task exists).
         *
         * For links opened inside Messages, Discord, or other apps (Custom Tabs / in-app browsers)
         * as well as live standalone browser tabs, returning false allows finishAndRemoveTask()
         * to uncover the exact underlying webpage immediately without jumping to the browser app.
         */
        internal fun shouldLaunchExternalBrowserOnWebsiteResume(
            isEmbeddedWeb: Boolean,
            launchedFromStillpoint: Boolean,
            browserPackage: String
        ): Boolean {
            if (launchedFromStillpoint) return true
            if (isEmbeddedWeb) return false
            return browserPackage.isEmpty()
        }

        /**
         * Returns false for embedded browser contexts (Custom Tabs inside Messages/Discord)
         * and virtual YouTube Shorts limits so finishAndRemoveTask() returns directly to the
         * host app's active screen rather than launching standalone Chrome/YouTube.
         */
        internal fun shouldLaunchStandaloneAppOnResume(
            targetPackage: String,
            isEmbeddedWeb: Boolean
        ): Boolean {
            if (isEmbeddedWeb) return false
            return !com.example.data.system.InstalledAppsProvider.isYouTubeShortsPackage(targetPackage)
        }

        fun createWebsiteInterceptIntent(
            context: Context,
            domain: String,
            browserPackage: String = "",
            isEmbeddedWeb: Boolean = false,
            hostAppPackage: String = "",
            launchedFromStillpoint: Boolean = false
        ): Intent {
            return Intent(context, MindfulGateActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_INTERCEPT)
                putExtra(EXTRA_BLOCKED_DOMAIN, domain)
                putExtra(EXTRA_BROWSER_PACKAGE, browserPackage)
                putExtra(EXTRA_IS_EMBEDDED_WEB, isEmbeddedWeb)
                putExtra(EXTRA_HOST_APP_PACKAGE, hostAppPackage)
                putExtra(EXTRA_LAUNCHED_FROM_STILLPOINT, launchedFromStillpoint)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }

        fun createBlockedWebsiteIntent(context: Context, domain: String): Intent {
            return Intent(context, MindfulGateActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_BLOCKED_WEBSITE)
                putExtra(EXTRA_BLOCKED_DOMAIN, domain)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }

        fun createSessionEndedIntent(
            context: Context,
            packageName: String,
            appName: String,
            plannedMinutes: Int
        ): Intent {
            return Intent(context, MindfulGateActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_SESSION_ENDED)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_PLANNED_MINUTES, plannedMinutes)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }

        fun createWebsiteSessionEndedIntent(
            context: Context,
            domain: String,
            browserPackage: String,
            plannedMinutes: Int
        ): Intent {
            return Intent(context, MindfulGateActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_SESSION_ENDED)
                putExtra(EXTRA_BLOCKED_DOMAIN, domain)
                putExtra(EXTRA_BROWSER_PACKAGE, browserPackage)
                putExtra(EXTRA_APP_NAME, domain)
                putExtra(EXTRA_PLANNED_MINUTES, plannedMinutes)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }
    }
}

internal fun shouldRunMindfulPresenceCheck(
    presenceCheckEnabled: Boolean,
    totalPauseSeconds: Int,
    intervalSeconds: Int = StillpointSettings.DEFAULT_PRESENCE_CHECK_INTERVAL_SECONDS
): Boolean {
    val safeInterval = intervalSeconds.coerceIn(
        StillpointSettings.MIN_PRESENCE_CHECK_INTERVAL_SECONDS,
        StillpointSettings.MAX_PRESENCE_CHECK_INTERVAL_SECONDS
    )
    return presenceCheckEnabled && totalPauseSeconds > safeInterval
}

@Composable
internal fun GateOpenStillpointButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topColorScheme = MaterialTheme.colorScheme
    val topAccent = topColorScheme.primary
    val gateThemeStyle = LocalStillpointThemeStyle.current
    if (gateThemeStyle.isSkeuomorphicAero) {
        StillpointGlossPill(
            containerColor = topColorScheme.surfaceContainerLow,
            contentColor = topColorScheme.onSurface,
            cornerRadius = 50.dp,
            onClick = onClick,
            modifier = modifier
                .height(48.dp)
                .testTag("gate_open_stillpoint_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SelfImprovement,
                    contentDescription = "Open Still Point",
                    tint = topAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Still Point",
                    style = MaterialTheme.typography.labelLarge,
                    color = topColorScheme.onSurface,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = topColorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = topColorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, topColorScheme.outlineVariant.copy(alpha = 0.75f)),
            modifier = modifier
                .height(48.dp)
                .testTag("gate_open_stillpoint_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SelfImprovement,
                    contentDescription = "Open Still Point",
                    tint = topAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Still Point",
                    style = MaterialTheme.typography.labelLarge,
                    color = topColorScheme.onSurface,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = topColorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun MindfulPauseFlowContent(
    evaluation: GateEvaluation,
    appIcon: ImageBitmap?,
    isScreenInteractive: Boolean = true,
    pauseVisualStyle: String = StillpointSettings.PAUSE_STYLE_PULSING_RING,
    presenceCheckEnabled: Boolean = false,
    presenceCheckIntervalSeconds: Int = StillpointSettings.DEFAULT_PRESENCE_CHECK_INTERVAL_SECONDS,
    defaultSessionMinutes: Int = StillpointSettings.DEFAULT_MINDFUL_SESSION_MINUTES,
    totalScreenTimeTodayMinutes: Int = 0,
    dailyGoalMinutes: Int = 120,
    showOpensMetric: Boolean = true,
    showTimeRemainingMetric: Boolean = true,
    showTotalScreenTimeMetric: Boolean = true,
    topBarEndContent: (@Composable () -> Unit)? = null,
    onResistAndClose: () -> Unit,
    onStartTimedSession: (Int) -> Unit
) {
    val totalPauseSeconds = evaluation.mindfulPauseSeconds.coerceAtLeast(0)
    val totalPauseMillis = totalPauseSeconds * 1000L
    val safePresenceIntervalSeconds = presenceCheckIntervalSeconds.coerceIn(
        StillpointSettings.MIN_PRESENCE_CHECK_INTERVAL_SECONDS,
        StillpointSettings.MAX_PRESENCE_CHECK_INTERVAL_SECONDS
    )
    val presenceIntervalMillis = safePresenceIntervalSeconds * 1000L
    val activePresenceCheckEnabled = shouldRunMindfulPresenceCheck(
        presenceCheckEnabled = presenceCheckEnabled,
        totalPauseSeconds = totalPauseSeconds,
        intervalSeconds = safePresenceIntervalSeconds
    )
    var remainingMillis by remember { mutableLongStateOf(totalPauseMillis) }
    val remainingPause = ((remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(0)
    val progress = if (totalPauseMillis > 0L) {
        (remainingMillis.toFloat() / totalPauseMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var stage by remember {
        mutableStateOf(if (totalPauseSeconds <= 0) PauseStage.SELECT_DURATION else PauseStage.BREATHING)
    }
    var presenceCheckPromptVisible by remember { mutableStateOf(false) }
    var presenceCheckRemainingMillis by remember { mutableLongStateOf(3_000L) }
    var elapsedSincePresenceCheckMillis by remember { mutableLongStateOf(0L) }
    var autoClosedByPresenceTimeout by remember { mutableStateOf(false) }

    val maxSelectableMinutes = evaluation.remainingAllowedMinutes.coerceIn(1, 240)
    val hasPresetSession = evaluation.fixedSessionMinutes > 0
    val lockedPresetMinutes = if (hasPresetSession) {
        evaluation.fixedSessionMinutes.coerceIn(1, maxSelectableMinutes)
    } else {
        0
    }
    var userEditedDuration by remember { mutableStateOf(false) }
    var selectedMinutes by remember {
        mutableIntStateOf(
            if (hasPresetSession) lockedPresetMinutes
            else defaultSessionMinutes.coerceIn(1, maxSelectableMinutes.coerceAtMost(60))
        )
    }
    LaunchedEffect(defaultSessionMinutes, maxSelectableMinutes, lockedPresetMinutes) {
        if (hasPresetSession) {
            selectedMinutes = lockedPresetMinutes
        } else if (!userEditedDuration) {
            selectedMinutes = defaultSessionMinutes.coerceIn(1, maxSelectableMinutes.coerceAtMost(60))
        } else if (selectedMinutes > maxSelectableMinutes) {
            selectedMinutes = maxSelectableMinutes
        }
    }
    val effectiveOpenMinutes = if (hasPresetSession) lockedPresetMinutes else selectedMinutes
    var showDurationDial by remember { mutableStateOf(false) }

    LaunchedEffect(stage, isScreenInteractive, presenceCheckPromptVisible, activePresenceCheckEnabled) {
        if (isScreenInteractive &&
            stage == PauseStage.BREATHING &&
            remainingMillis > 0L &&
            !presenceCheckPromptVisible &&
            !autoClosedByPresenceTimeout
        ) {
            var lastTick = SystemClock.elapsedRealtime()
            while (remainingMillis > 0L) {
                delay(50L)
                val nowTick = SystemClock.elapsedRealtime()
                val delta = (nowTick - lastTick).coerceAtLeast(0L)
                lastTick = nowTick
                remainingMillis = (remainingMillis - delta).coerceAtLeast(0L)
                if (activePresenceCheckEnabled && remainingMillis > 500L) {
                    elapsedSincePresenceCheckMillis += delta
                    if (elapsedSincePresenceCheckMillis >= presenceIntervalMillis) {
                        elapsedSincePresenceCheckMillis = 0L
                        presenceCheckRemainingMillis = 3_000L
                        presenceCheckPromptVisible = true
                        return@LaunchedEffect
                    }
                }
            }
            if (remainingMillis <= 0L) {
                stage = PauseStage.SELECT_DURATION
            }
        }
    }

    LaunchedEffect(presenceCheckPromptVisible, isScreenInteractive, stage) {
        if (presenceCheckPromptVisible &&
            isScreenInteractive &&
            stage == PauseStage.BREATHING &&
            !autoClosedByPresenceTimeout
        ) {
            val deadline = SystemClock.elapsedRealtime() + presenceCheckRemainingMillis
            while (presenceCheckRemainingMillis > 0L) {
                delay(50L)
                presenceCheckRemainingMillis = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            }
            if (presenceCheckPromptVisible && !autoClosedByPresenceTimeout) {
                autoClosedByPresenceTimeout = true
                presenceCheckPromptVisible = false
                onResistAndClose()
            }
        }
    }

    val themeStyle = LocalStillpointThemeStyle.current
    val isDark = themeStyle.isDark
    val colorScheme = MaterialTheme.colorScheme
    val accentPrimary = colorScheme.primary
    val accentOnPrimary = colorScheme.onPrimary
    val accentTertiary = colorScheme.tertiary
    val isCountdownStyle = pauseVisualStyle == StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (topBarEndContent != null) 12.dp else 56.dp,
                    bottom = 16.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top: Current App / Website Pill + optional Still Point button side-by-side (never overlapping)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                val headerPillShape = RoundedCornerShape(50)
                val renderHeaderPill: @Composable (Modifier) -> Unit = { pillModifier ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = pillModifier
                            .clip(headerPillShape)
                            .then(
                                if (themeStyle.isSkeuomorphicAero) {
                                    Modifier.aeroGlossSurface(
                                        shape = headerPillShape,
                                        containerColor = colorScheme.surfaceContainerLow,
                                        isTonalOrOutlined = true,
                                        isDark = isDark,
                                        enabled = true
                                    )
                                } else {
                                    Modifier
                                        .background(colorScheme.surfaceContainerLow)
                                        .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.72f), headerPillShape)
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("gate_app_header_pill")
                    ) {
                        if (appIcon != null) {
                            Image(
                                bitmap = appIcon,
                                contentDescription = evaluation.displayName,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            )
                        } else {
                            Icon(
                                imageVector = if (evaluation.isWebsite) Icons.Rounded.Language else Icons.Rounded.SelfImprovement,
                                contentDescription = null,
                                tint = accentPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = evaluation.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (topBarEndContent != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            renderHeaderPill(Modifier)
                        }
                        topBarEndContent()
                    }
                } else {
                    renderHeaderPill(Modifier)
                }

                if (showOpensMetric || showTimeRemainingMetric || showTotalScreenTimeMetric) {
                    Spacer(modifier = Modifier.height(10.dp))
                    MindfulGateStatsPanel(
                        evaluation = evaluation,
                        totalScreenTimeTodayMinutes = totalScreenTimeTodayMinutes,
                        dailyGoalMinutes = dailyGoalMinutes,
                        showOpensMetric = showOpensMetric,
                        showTimeRemainingMetric = showTimeRemainingMetric,
                        showTotalScreenTimeMetric = showTotalScreenTimeMetric,
                        accentPrimary = accentPrimary,
                        isAeroStyle = themeStyle.isSkeuomorphicAero,
                        isBlockedView = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Center: Breathing Visual or Session Duration Picker (fills available vertical space without scrolling)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val targetVisualSize = if (presenceCheckPromptVisible) {
                    minOf(maxWidth - 32.dp, maxHeight - 178.dp).coerceIn(156.dp, 224.dp)
                } else {
                    minOf(maxWidth - 16.dp, maxHeight - 98.dp).coerceIn(204.dp, 312.dp)
                }
                val visualSize by animateDpAsState(
                    targetValue = targetVisualSize,
                    animationSpec = StillpointMotion.tweenSpec(240),
                    label = "pause_visual_size"
                )

                AnimatedContent(
                    targetState = stage,
                    transitionSpec = {
                        (fadeIn(StillpointMotion.tweenSpec(260)) + slideInVertically(StillpointMotion.spatialFast()) { it / 8 } + scaleIn(
                            initialScale = 0.96f,
                            animationSpec = StillpointMotion.spatialFast()
                        )) togetherWith (fadeOut(StillpointMotion.tweenSpec(180)) + slideOutVertically(StillpointMotion.tweenSpec(180)) { -it / 10 } + scaleOut(
                            targetScale = 0.96f,
                            animationSpec = StillpointMotion.tweenSpec(180)
                        ))
                    },
                    label = "pause_stage_transition"
                ) { currentStage ->
                    if (currentStage == PauseStage.BREATHING) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AnimatedContent(
                                targetState = isCountdownStyle,
                                transitionSpec = {
                                    (fadeIn(StillpointMotion.tweenSpec(220)) + scaleIn(
                                        initialScale = 0.92f,
                                        animationSpec = StillpointMotion.spatialFast()
                                    )) togetherWith (fadeOut(StillpointMotion.tweenSpec(160)) + scaleOut(
                                        targetScale = 0.92f,
                                        animationSpec = StillpointMotion.tweenSpec(160)
                                    ))
                                },
                                label = "pause_visual_style_transition"
                            ) { showCountdownView ->
                                if (showCountdownView) {
                                    CountdownTimerPauseVisual(
                                        remainingSeconds = remainingPause,
                                        progress = progress,
                                        accentColor = accentPrimary,
                                        secondaryColor = accentTertiary,
                                        isAeroStyle = themeStyle.isSkeuomorphicAero,
                                        visualSize = visualSize
                                    )
                                } else {
                                    PulsingRingPauseVisual(
                                        remainingSeconds = remainingPause,
                                        accentColor = accentPrimary,
                                        tertiaryColor = accentTertiary,
                                        isAeroStyle = themeStyle.isSkeuomorphicAero,
                                        visualSize = visualSize
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (presenceCheckPromptVisible) {
                                val checkSeconds = ((presenceCheckRemainingMillis + 999L) / 1000L)
                                    .toInt()
                                    .coerceIn(1, 3)
                                val checkProgress = (presenceCheckRemainingMillis / 3000f).coerceIn(0f, 1f)
                                val checkCardShape = RoundedCornerShape(22.dp)
                                Surface(
                                    shape = checkCardShape,
                                    color = if (themeStyle.isSkeuomorphicAero) Color.Transparent else colorScheme.errorContainer,
                                    border = if (themeStyle.isSkeuomorphicAero) {
                                        null
                                    } else {
                                        BorderStroke(1.5.dp, colorScheme.error.copy(alpha = 0.72f))
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(checkCardShape)
                                        .then(
                                            if (themeStyle.isSkeuomorphicAero) {
                                                Modifier.aeroGlossSurface(
                                                    shape = checkCardShape,
                                                    containerColor = colorScheme.errorContainer,
                                                    isTonalOrOutlined = true,
                                                    isDark = isDark,
                                                    enabled = true
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .testTag("mindful_presence_check_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Still waiting here?",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "Tap within ${checkSeconds}s or ${evaluation.displayName} closes automatically.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onErrorContainer.copy(alpha = 0.86f),
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        LinearProgressIndicator(
                                            progress = { checkProgress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(50)),
                                            color = colorScheme.error,
                                            trackColor = colorScheme.error.copy(alpha = 0.22f)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        StillpointButton(
                                            onClick = {
                                                presenceCheckPromptVisible = false
                                                elapsedSincePresenceCheckMillis = 0L
                                                presenceCheckRemainingMillis = 3_000L
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("mindful_presence_check_button"),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colorScheme.error,
                                                contentColor = colorScheme.onError
                                            )
                                        ) {
                                            Icon(Icons.Rounded.TouchApp, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "I'm still here (${checkSeconds}s)",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "Take a mindful pause",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onBackground,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Check in before opening ${evaluation.displayName}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (activePresenceCheckEnabled) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Presence check active every ${safePresenceIntervalSeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else if (hasPresetSession) {
                        // Locked Preset Session Length (no picker allowed)
                        val presetCardShape = RoundedCornerShape(24.dp)
                        StillpointSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gate_preset_session_card"),
                            shape = presetCardShape,
                            containerColor = colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primaryContainer)
                                        .border(1.dp, accentPrimary.copy(alpha = 0.42f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LockClock,
                                        contentDescription = null,
                                        tint = colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = "Preset Session Length",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Duration is fixed in your limit settings for ${evaluation.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = colorScheme.primaryContainer.copy(alpha = 0.78f),
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.48f)),
                                    modifier = Modifier.testTag("gate_preset_session_badge")
                                ) {
                                    Text(
                                        text = "$effectiveOpenMinutes min",
                                        style = TimerDisplayStyle,
                                        color = colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        // Session Duration Picker after Mindful Pause completes
                        val durationCardShape = RoundedCornerShape(24.dp)
                        val pickerCapMinutes = maxSelectableMinutes.coerceAtMost(60)
                        StillpointSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = durationCardShape,
                            containerColor = colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primaryContainer)
                                        .border(1.dp, accentPrimary.copy(alpha = 0.42f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = "How long for ${evaluation.displayName}?",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Pick a preset or tap the time to dial",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                val dialBtnShape = RoundedCornerShape(22.dp)
                                Surface(
                                    shape = dialBtnShape,
                                    color = if (themeStyle.isSkeuomorphicAero) {
                                        Color.Transparent
                                    } else {
                                        colorScheme.primaryContainer.copy(alpha = 0.72f)
                                    },
                                    border = if (themeStyle.isSkeuomorphicAero) {
                                        null
                                    } else {
                                        BorderStroke(1.dp, accentPrimary.copy(alpha = 0.48f))
                                    },
                                    modifier = Modifier
                                        .clip(dialBtnShape)
                                        .then(
                                            if (themeStyle.isSkeuomorphicAero) {
                                                Modifier.aeroGlossSurface(
                                                    shape = dialBtnShape,
                                                    containerColor = colorScheme.primaryContainer,
                                                    isTonalOrOutlined = true,
                                                    isDark = isDark,
                                                    enabled = true
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(enabled = pickerCapMinutes > 1) { showDurationDial = true }
                                        .testTag("session_duration_dial_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "$selectedMinutes min",
                                            style = TimerDisplayStyle,
                                            color = colorScheme.onPrimaryContainer
                                        )
                                        if (pickerCapMinutes > 1) {
                                            Icon(
                                                imageVector = Icons.Rounded.TouchApp,
                                                contentDescription = "Open circular dial",
                                                tint = colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                val presets = listOf(2, 5, 10, 15, 20, 30)
                                    .filter { it <= pickerCapMinutes }
                                    .ifEmpty { listOf(pickerCapMinutes) }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    presets.forEach { preset ->
                                        val isSelected = selectedMinutes == preset
                                        val chipShape = RoundedCornerShape(50)
                                        Surface(
                                            shape = chipShape,
                                            color = if (themeStyle.isSkeuomorphicAero) {
                                                Color.Transparent
                                            } else if (isSelected) {
                                                accentPrimary
                                            } else {
                                                colorScheme.surfaceContainerHigh
                                            },
                                            modifier = Modifier
                                                .testTag("duration_chip_$preset")
                                                .clip(chipShape)
                                                .then(
                                                    if (themeStyle.isSkeuomorphicAero) {
                                                        Modifier.aeroGlossSurface(
                                                            shape = chipShape,
                                                            containerColor = if (isSelected) accentPrimary else colorScheme.surfaceContainerHigh,
                                                            isTonalOrOutlined = !isSelected,
                                                            isDark = isDark,
                                                            enabled = true
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .clickable {
                                                    userEditedDuration = true
                                                    selectedMinutes = preset
                                                }
                                        ) {
                                            Text(
                                                text = "${preset}m",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isSelected) accentOnPrimary else colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom: Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stage == PauseStage.SELECT_DURATION) {
                    StillpointButton(
                        onClick = { onStartTimedSession(effectiveOpenMinutes) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("start_timed_session_button"),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = accentOnPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Open for $effectiveOpenMinutes min",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    StillpointButton(
                        onClick = { stage = PauseStage.SELECT_DURATION },
                        enabled = remainingPause == 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pause_continue_button"),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                            disabledContainerColor = colorScheme.surfaceContainerHighest.copy(
                                alpha = if (isDark) 0.72f else 0.88f
                            ),
                            disabledContentColor = colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Rounded.HourglassTop, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                remainingPause > 0 -> "Wait ${remainingPause}s to unlock"
                                hasPresetSession -> "Continue ($effectiveOpenMinutes min)"
                                else -> "Choose Session Length"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }

                StillpointOutlinedButton(
                    onClick = onResistAndClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("resist_close_button"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Stay Focused & Close", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }

    if (showDurationDial) {
        val cycleUnits = minOf(30, maxSelectableMinutes).coerceAtLeast(12)
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Session Duration",
                subtitle = "Drag dial per minute or tap numbers to type",
                initialValue = selectedMinutes,
                minValue = 1,
                maxValue = maxSelectableMinutes,
                step = 1,
                dialCycleUnits = cycleUnits,
                unitSuffix = "min",
                quickPresets = listOf(2, 5, 10, 15, 20, 30).filter { it <= maxSelectableMinutes },
                valueFormatter = { mins -> "$mins min" }
            ),
            onDismiss = { showDurationDial = false },
            onConfirm = { mins ->
                userEditedDuration = true
                selectedMinutes = mins
                showDurationDial = false
            }
        )
    }
}

internal data class GoverningTimeMetric(
    val label: String,
    val primaryValue: String,
    val subtitle: String,
    val isExhausted: Boolean,
    val hasTimeLimit: Boolean = false,
    val appUsedValue: String = "0m"
)

/**
 * Resolves the governing time metric for the current app/website:
 * always provides today's app/site usage time AND follows whichever limit governs remaining
 * availability (the group daily time limit or the individual time limit), or falls back to
 * today's usage alone if no time limit is set.
 */
internal fun resolveGoverningTimeMetric(evaluation: GateEvaluation): GoverningTimeMetric {
    val usedFormatted = DateUtils.formatMinutes(evaluation.effectiveIndividualUsedMinutes)
    val indivRem = if (evaluation.individualLimitMinutes > 0) {
        (evaluation.individualLimitMinutes - evaluation.effectiveIndividualUsedMinutes).coerceAtLeast(0)
    } else {
        null
    }
    val groupRem = if (evaluation.groupName != null && evaluation.groupDailyLimitMinutes > 0) {
        (evaluation.groupDailyLimitMinutes - evaluation.groupUsedMinutes).coerceAtLeast(0)
    } else {
        null
    }

    return when {
        groupRem != null && (indivRem == null || groupRem <= indivRem) -> {
            GoverningTimeMetric(
                label = "TIME LEFT",
                primaryValue = DateUtils.formatMinutes(groupRem),
                subtitle = "${evaluation.groupName} limit",
                isExhausted = groupRem == 0,
                hasTimeLimit = true,
                appUsedValue = usedFormatted
            )
        }
        indivRem != null -> {
            GoverningTimeMetric(
                label = "TIME LEFT",
                primaryValue = DateUtils.formatMinutes(indivRem),
                subtitle = "of ${DateUtils.formatMinutes(evaluation.individualLimitMinutes)}",
                isExhausted = indivRem == 0,
                hasTimeLimit = true,
                appUsedValue = usedFormatted
            )
        }
        else -> {
            GoverningTimeMetric(
                label = if (evaluation.isWebsite) "SITE TIME" else "APP TIME",
                primaryValue = usedFormatted,
                subtitle = "Used today",
                isExhausted = false,
                hasTimeLimit = false,
                appUsedValue = usedFormatted
            )
        }
    }
}

private data class CompactStatCell(
    val testTag: String,
    val label: String,
    val value: String,
    val subtext: String,
    val subtextColor: Color
)

@Composable
private fun MindfulGateStatsPanel(
    evaluation: GateEvaluation,
    totalScreenTimeTodayMinutes: Int,
    dailyGoalMinutes: Int,
    showOpensMetric: Boolean = true,
    showTimeRemainingMetric: Boolean = true,
    showTotalScreenTimeMetric: Boolean = true,
    accentPrimary: Color,
    isAeroStyle: Boolean,
    isBlockedView: Boolean,
    modifier: Modifier = Modifier
) {
    val themeStyle = LocalStillpointThemeStyle.current
    val colorScheme = MaterialTheme.colorScheme
    val isDark = themeStyle.isDark
    val panelShape = RoundedCornerShape(20.dp)
    val panelTileColor = colorScheme.surfaceContainerLow
    val panelBorderColor = colorScheme.outlineVariant.copy(alpha = 0.72f)
    val mutedTextColor = colorScheme.onSurfaceVariant
    val valueTextColor = colorScheme.onSurface
    val dividerColor = colorScheme.outlineVariant.copy(alpha = 0.55f)
    val warnAccent = colorScheme.error

    val cells = buildList {
        if (showOpensMetric) {
            val opensValue = if (evaluation.maxDailyOpens > 0) {
                "${evaluation.effectiveOpensToday}/${evaluation.maxDailyOpens}"
            } else {
                "${evaluation.effectiveOpensToday}"
            }
            val opensExhausted = evaluation.maxDailyOpens > 0 && evaluation.effectiveOpensToday >= evaluation.maxDailyOpens
            val opensSub = when {
                isBlockedView && opensExhausted -> "Limit reached"
                evaluation.maxDailyOpens > 0 -> "${(evaluation.maxDailyOpens - evaluation.effectiveOpensToday).coerceAtLeast(0)} left"
                else -> "Today"
            }
            add(
                CompactStatCell(
                    testTag = "gate_stat_opens",
                    label = "OPENS",
                    value = opensValue,
                    subtext = opensSub,
                    subtextColor = if (opensExhausted) warnAccent else accentPrimary
                )
            )
        }

        if (showTimeRemainingMetric) {
            val timeMetric = resolveGoverningTimeMetric(evaluation)
            if (timeMetric.hasTimeLimit) {
                add(
                    CompactStatCell(
                        testTag = "gate_stat_app_used",
                        label = if (evaluation.isWebsite) "SITE USED" else "APP USED",
                        value = timeMetric.appUsedValue,
                        subtext = "Today",
                        subtextColor = accentPrimary
                    )
                )
                add(
                    CompactStatCell(
                        testTag = "gate_stat_time",
                        label = timeMetric.label,
                        value = timeMetric.primaryValue,
                        subtext = timeMetric.subtitle,
                        subtextColor = if (timeMetric.isExhausted) warnAccent else accentPrimary
                    )
                )
            } else {
                add(
                    CompactStatCell(
                        testTag = "gate_stat_time",
                        label = timeMetric.label,
                        value = timeMetric.primaryValue,
                        subtext = timeMetric.subtitle,
                        subtextColor = accentPrimary
                    )
                )
            }
        }

        if (showTotalScreenTimeMetric) {
            val overGoal = dailyGoalMinutes > 0 && totalScreenTimeTodayMinutes > dailyGoalMinutes
            add(
                CompactStatCell(
                    testTag = "gate_stat_total_screen_time",
                    label = "TODAY",
                    value = DateUtils.formatMinutes(totalScreenTimeTodayMinutes),
                    subtext = if (dailyGoalMinutes > 0) "/ ${DateUtils.formatMinutes(dailyGoalMinutes)} goal" else "Screen time",
                    subtextColor = if (overGoal) warnAccent else accentPrimary
                )
            )
        }
    }

    if (cells.isEmpty()) return

    val isDenseRow = cells.size >= 4
    val valueStyle = if (isDenseRow) {
        MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp)
    } else {
        MaterialTheme.typography.titleLarge
    }

    Box(
        modifier = modifier
            .clip(panelShape)
            .then(
                if (isAeroStyle) {
                    Modifier.aeroGlossSurface(
                        shape = panelShape,
                        containerColor = panelTileColor,
                        isTonalOrOutlined = true,
                        isDark = isDark,
                        enabled = true
                    )
                } else {
                    Modifier
                        .background(panelTileColor)
                        .border(1.dp, panelBorderColor, panelShape)
                }
            )
            .padding(horizontal = if (isDenseRow) 6.dp else 10.dp, vertical = 10.dp)
            .testTag("gate_stats_panel")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            cells.forEachIndexed { index, cell ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(40.dp)
                            .background(dividerColor)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = if (isDenseRow) 3.dp else 6.dp)
                        .testTag(cell.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = cell.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isDenseRow) 10.sp else 11.sp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = mutedTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = cell.value,
                        style = valueStyle,
                        fontWeight = FontWeight.Bold,
                        color = valueTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = cell.subtext,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isDenseRow) 10.sp else 11.sp
                        ),
                        color = cell.subtextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LimitReachedContent(
    evaluation: GateEvaluation,
    appIcon: ImageBitmap?,
    focusModeLabel: String,
    focusRemainingMinutes: Int,
    focusIsIndefinite: Boolean = false,
    totalScreenTimeTodayMinutes: Int = 0,
    dailyGoalMinutes: Int = 120,
    showOpensMetric: Boolean = true,
    showTimeRemainingMetric: Boolean = true,
    showTotalScreenTimeMetric: Boolean = true,
    isEmbeddedWeb: Boolean = false,
    onGoHome: () -> Unit
) {
    val themeStyle = LocalStillpointThemeStyle.current
    val colorScheme = MaterialTheme.colorScheme
    val accentPrimary = colorScheme.primary
    val subjectLabel = if (evaluation.isWebsite) "Website" else "App"
    val isCooldown = evaluation.blockReason == BlockReason.REOPEN_COOLDOWN
    var liveCooldownSeconds by remember(evaluation.reopenCooldownRemainingSeconds) {
        mutableLongStateOf(evaluation.reopenCooldownRemainingSeconds)
    }
    LaunchedEffect(isCooldown, evaluation.reopenCooldownRemainingSeconds) {
        if (isCooldown && liveCooldownSeconds > 0L) {
            while (liveCooldownSeconds > 0L) {
                delay(1000L)
                liveCooldownSeconds = (liveCooldownSeconds - 1L).coerceAtLeast(0L)
            }
        }
    }

    val reasonTitle = when (evaluation.blockReason) {
        BlockReason.FOCUS_MODE_ACTIVE -> "$focusModeLabel Active"
        BlockReason.SCHEDULE_BLOCKED -> "${evaluation.activeScheduleName ?: "Scheduled"} Lock Active"
        BlockReason.DAILY_GOAL_REACHED -> "Daily Screen Time Goal Reached"
        BlockReason.DAILY_OPENS_REACHED -> "Daily Open Limit Reached"
        BlockReason.INDIVIDUAL_TIME_REACHED -> "$subjectLabel Time Limit Reached"
        BlockReason.GROUP_TIME_REACHED -> "${evaluation.groupName ?: "Group"} Time Limit Reached"
        BlockReason.REOPEN_COOLDOWN -> "Reopen Cooldown Active"
        BlockReason.MANUALLY_BLOCKED, null -> "$subjectLabel Completely Blocked"
    }

    val reasonDetail = when (evaluation.blockReason) {
        BlockReason.FOCUS_MODE_ACTIVE ->
            if (focusIsIndefinite) {
                "${evaluation.displayName} is blocked while $focusModeLabel is active (until disabled)."
            } else {
                "${evaluation.displayName} is blocked during your $focusModeLabel session ($focusRemainingMinutes min remaining)."
            }
        BlockReason.SCHEDULE_BLOCKED ->
            "${evaluation.displayName} is locked by your \"${evaluation.activeScheduleName ?: "Scheduled"}\" schedule until ${evaluation.activeScheduleEndTime ?: "the window ends"}."
        BlockReason.DAILY_GOAL_REACHED ->
            "Your ${evaluation.groupName ?: "selected"} group is locked for the rest of today after reaching your ${DateUtils.formatMinutes(dailyGoalMinutes)} daily screen time goal."
        BlockReason.DAILY_OPENS_REACHED ->
            "You've opened ${evaluation.displayName} ${evaluation.effectiveOpensToday} of ${evaluation.maxDailyOpens} allowed times today."
        BlockReason.INDIVIDUAL_TIME_REACHED ->
            "You've used ${DateUtils.formatMinutes(evaluation.effectiveIndividualUsedMinutes)} of your ${DateUtils.formatMinutes(evaluation.individualLimitMinutes)} daily limit for ${evaluation.displayName}."
        BlockReason.GROUP_TIME_REACHED ->
            "Your ${evaluation.groupName} group has reached ${DateUtils.formatMinutes(evaluation.groupUsedMinutes)} of its ${DateUtils.formatMinutes(evaluation.groupDailyLimitMinutes)} combined daily budget."
        BlockReason.REOPEN_COOLDOWN ->
            "Take a breather before opening ${evaluation.displayName} again. Cooldown ends in ${DateUtils.formatCountdown(liveCooldownSeconds)}."
        BlockReason.MANUALLY_BLOCKED, null ->
            "${evaluation.displayName} is set to Completely Blocked (24/7) in your Still Point Limits."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = 72.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(if (isCooldown) colorScheme.tertiaryContainer else colorScheme.errorContainer)
                .border(
                    2.dp,
                    (if (isCooldown) colorScheme.tertiary else colorScheme.error).copy(alpha = 0.72f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = evaluation.displayName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.LockClock,
                    contentDescription = null,
                    tint = if (isCooldown) colorScheme.onTertiaryContainer else colorScheme.onErrorContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = reasonTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = reasonDetail,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (isCooldown) {
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, colorScheme.tertiary.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("cooldown_countdown_text")
            ) {
                Text(
                    text = DateUtils.formatCountdown(liveCooldownSeconds),
                    style = TimerDisplayStyle,
                    color = colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                )
            }
        }
        if (showOpensMetric || showTimeRemainingMetric || showTotalScreenTimeMetric) {
            Spacer(modifier = Modifier.height(18.dp))
            MindfulGateStatsPanel(
                evaluation = evaluation,
                totalScreenTimeTodayMinutes = totalScreenTimeTodayMinutes,
                dailyGoalMinutes = dailyGoalMinutes,
                showOpensMetric = showOpensMetric,
                showTimeRemainingMetric = showTimeRemainingMetric,
                showTotalScreenTimeMetric = showTotalScreenTimeMetric,
                accentPrimary = accentPrimary,
                isAeroStyle = themeStyle.isSkeuomorphicAero,
                isBlockedView = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(22.dp))
        StillpointButton(
            onClick = onGoHome,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("limit_back_button"),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accentPrimary,
                contentColor = colorScheme.onPrimary
            )
        ) {
            Text(
                text = if (isEmbeddedWeb) "Close Website" else "Go to Home Screen",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun SessionEndedContent(
    appName: String,
    appIcon: ImageBitmap?,
    isWebsite: Boolean,
    plannedMinutes: Int,
    onReturnHome: () -> Unit,
    onOpenAgain: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(colorScheme.primaryContainer)
                .border(1.5.dp, colorScheme.primary.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = appName,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Icon(
                    imageVector = if (isWebsite) Icons.Rounded.Language else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Time's Up for $appName",
            style = MaterialTheme.typography.headlineLarge,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Your ${plannedMinutes}-minute mindful session has finished. Ready to return to your day?",
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))
        StillpointButton(
            onClick = onReturnHome,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("session_ended_home_button"),
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary
            )
        ) {
            Text("Done • Go Home", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(12.dp))
        StillpointOutlinedButton(
            onClick = onOpenAgain,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface)
        ) {
            Text("Request Another Session")
        }
    }
}

@Composable
private fun WebsiteBlockedContent(
    domain: String,
    focusActive: Boolean,
    focusLabel: String,
    onReturnHome: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(colorScheme.errorContainer)
                .border(2.dp, colorScheme.error.copy(alpha = 0.72f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.LockClock,
                contentDescription = null,
                tint = colorScheme.onErrorContainer,
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "$domain Blocked",
            style = MaterialTheme.typography.headlineLarge,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (focusActive) {
                "$domain is blocked while $focusLabel is active."
            } else {
                "$domain is currently restricted by your Still Point limits or schedules."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        StillpointButton(
            onClick = onReturnHome,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary
            )
        ) {
            Text("Go to Home Screen", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PulsingRingPauseVisual(
    remainingSeconds: Int,
    accentColor: Color,
    tertiaryColor: Color,
    isAeroStyle: Boolean,
    visualSize: Dp = 264.dp
) {
    val isDark = LocalStillpointThemeStyle.current.isDark
    val colorScheme = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition(label = "breath")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val innerDiameter = visualSize * 0.88f
    val haloDiameter = visualSize * 0.95f
    val timerFontSize = if (visualSize >= 248.dp) 58.sp else if (visualSize >= 200.dp) 48.sp else 38.sp

    val orbGradientColors = when {
        isAeroStyle && !isDark -> listOf(
            Color.White.copy(alpha = 0.92f),
            accentColor.copy(alpha = 0.24f),
            tertiaryColor.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.42f)
        )
        isAeroStyle -> listOf(
            Color.White.copy(alpha = 0.26f),
            accentColor.copy(alpha = 0.30f),
            tertiaryColor.copy(alpha = 0.14f),
            Color.Transparent
        )
        !isDark -> listOf(
            colorScheme.primaryContainer.copy(alpha = 0.80f),
            accentColor.copy(alpha = 0.20f),
            colorScheme.surfaceContainerLow.copy(alpha = 0.48f)
        )
        else -> listOf(
            tertiaryColor.copy(alpha = 0.26f),
            accentColor.copy(alpha = 0.16f),
            Color.Transparent
        )
    }

    Box(
        modifier = Modifier
            .size(visualSize)
            .testTag("gate_visual_pulsing_ring"),
        contentAlignment = Alignment.Center
    ) {
        // Subtle outer ambient breathing halo
        Box(
            modifier = Modifier
                .size(haloDiameter)
                .scale(pulseScale)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    color = accentColor.copy(alpha = if (isAeroStyle) (if (isDark) 0.34f else 0.42f) else 0.26f),
                    shape = CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(innerDiameter)
                .scale(pulseScale)
                .clip(CircleShape)
                .background(Brush.radialGradient(orbGradientColors))
                .border(
                    width = 2.5.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            if (isAeroStyle) Color.White.copy(alpha = if (isDark) 0.88f else 0.96f) else accentColor.copy(alpha = 0.88f),
                            accentColor.copy(alpha = if (isDark) 0.62f else 0.76f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${remainingSeconds}s",
                style = TimerDisplayStyle.copy(fontSize = timerFontSize),
                color = colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CountdownTimerPauseVisual(
    remainingSeconds: Int,
    progress: Float,
    accentColor: Color,
    secondaryColor: Color,
    isAeroStyle: Boolean,
    visualSize: Dp = 264.dp
) {
    val isDark = LocalStillpointThemeStyle.current.isDark
    val colorScheme = MaterialTheme.colorScheme
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "pause_countdown_progress"
    )
    val isLarge = visualSize >= 248.dp
    val timerFontSize = if (isLarge) 54.sp else if (visualSize >= 200.dp) 44.sp else 36.sp
    val majorTickColor = colorScheme.onSurface.copy(alpha = if (isDark) 0.38f else 0.32f)
    val minorTickColor = colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.14f)
    val ringTrackColor = colorScheme.onSurface.copy(alpha = if (isDark) 0.12f else 0.11f)
    val tipDotColor = if (isDark) Color.White else colorScheme.surface

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.testTag("gate_visual_countdown_timer")
    ) {
        Box(
            modifier = Modifier.size(visualSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = (if (isLarge) 12.dp else 10.dp).toPx()
                val inset = strokeWidth / 2f + (if (isLarge) 16.dp else 12.dp).toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = ((size.minDimension / 2f) - 2.dp.toPx()).coerceAtLeast(1f)

                // Subtle glossy glass dome when Frutiger Aero theme is active
                if (isAeroStyle) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    accentColor.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.88f),
                                    accentColor.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.24f)
                                )
                            },
                            center = Offset(center.x, center.y - outerRadius * 0.28f),
                            radius = outerRadius
                        ),
                        radius = (outerRadius - 10.dp.toPx()).coerceAtLeast(1f),
                        center = center
                    )
                }

                // 60 precision clock ticks around the rim
                for (i in 0 until 60) {
                    val angleRad = ((i * 6f) - 90f) * (PI / 180.0)
                    val isMajor = i % 5 == 0
                    val tickOuter = outerRadius
                    val majorLen = if (isLarge) 9.dp.toPx() else 7.dp.toPx()
                    val minorLen = if (isLarge) 4.5.dp.toPx() else 3.5.dp.toPx()
                    val tickInner = outerRadius - if (isMajor) majorLen else minorLen
                    val start = Offset(
                        x = center.x + (cos(angleRad) * tickInner).toFloat(),
                        y = center.y + (sin(angleRad) * tickInner).toFloat()
                    )
                    val end = Offset(
                        x = center.x + (cos(angleRad) * tickOuter).toFloat(),
                        y = center.y + (sin(angleRad) * tickOuter).toFloat()
                    )
                    drawLine(
                        color = if (isMajor) majorTickColor else minorTickColor,
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Circular track
                drawArc(
                    color = ringTrackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Active sweeping countdown arc
                val sweep = 360f * smoothProgress
                if (sweep > 0.5f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(accentColor, secondaryColor, accentColor)
                        ),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    // Luminous tip indicator
                    val tipRad = (-90f + sweep) * (PI / 180.0)
                    val arcRadius = arcSize.width / 2f
                    val tipOffset = Offset(
                        x = center.x + (cos(tipRad) * arcRadius).toFloat(),
                        y = center.y + (sin(tipRad) * arcRadius).toFloat()
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.45f),
                        radius = (if (isLarge) 7.dp else 5.5.dp).toPx(),
                        center = tipOffset
                    )
                    drawCircle(
                        color = tipDotColor,
                        radius = (if (isLarge) 4.5.dp else 3.5.dp).toPx(),
                        center = tipOffset
                    )
                }
            }

            Text(
                text = DateUtils.formatCountdown(remainingSeconds.toLong()),
                style = TimerDisplayStyle.copy(fontSize = timerFontSize),
                color = colorScheme.onSurface
            )
        }
    }
}

private enum class PauseStage {
    BREATHING,
    SELECT_DURATION
}
