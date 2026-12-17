package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import com.example.MainActivity
import com.example.R
import com.example.StillpointApp
import com.example.data.local.FocusModePrefs
import com.example.data.local.FocusPresetEntity
import com.example.data.local.StillpointSettings
import com.example.data.system.BlockReason
import com.example.data.system.DateUtils
import com.example.data.system.FocusTransitionEvent
import com.example.data.system.GrayscaleController
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LiveSessionState(
    val packageName: String,
    val appName: String,
    val remainingSeconds: Long,
    val totalSeconds: Long
) {
    val progress: Float
        get() = if (totalSeconds > 0) (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
}

data class LiveFocusModeState(
    val label: String,
    val remainingSeconds: Long,
    val totalSeconds: Long,
    val blockedPackagesCount: Int,
    val blockedDomainsCount: Int,
    val timerMode: String = FocusPresetEntity.TIMER_MODE_FIXED,
    val isBreakPhase: Boolean = false,
    val currentCycle: Int = 1,
    val totalCycles: Int = 1,
    val pomodoroWorkMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
    val isIndefinite: Boolean = false,
    val elapsedSeconds: Long = 0L
) {
    val progress: Float
        get() = if (totalSeconds > 0) (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 1f

    val isPomodoro: Boolean
        get() = timerMode == FocusPresetEntity.TIMER_MODE_POMODORO
}

class SessionTimerService : Service() {

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private var tickerJob: Job? = null
    private var monitorJob: Job? = null
    private var overlayRestoreJob: Job? = null

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayLayoutParams: WindowManager.LayoutParams? = null
    private var miniClockView: MiniCircularTimerView? = null
    private var overlayTimerText: TextView? = null
    private var overlayAppText: TextView? = null
    private var overlayDot: View? = null
    private var currentOverlayIsCompact: Boolean? = null
    private var currentOverlayIsAero: Boolean? = null
    private var currentOverlayScale: Float = StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE
    private var currentOverlayOpacity: Float = StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY
    private var savedOverlayX: Int? = null
    private var savedOverlayY: Int? = null
    private var lastActiveOverlaySessionKey: String = ""
    private var overlayHiddenUntilElapsedMs: Long = 0L
    private var overlayIsTemporarilyHidden: Boolean = false
    private var lastOverlayTapMs: Long = 0L
    private var currentForegroundNotifId: Int = 0
    private var lastPrimaryNotifKey: String? = null
    private var lastPrimaryNotifAtMs: Long = 0L
    private var lastFocusNotifKey: String? = null
    private var lastFocusNotifAtMs: Long = 0L
    private var lastPauseNotifKey: String? = null
    private var lastPauseNotifAtMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_END_SESSION, ACTION_APP_CLOSED -> {
                val closeToHome = intent.action == ACTION_END_SESSION &&
                    intent.getBooleanExtra(EXTRA_CLOSE_TO_HOME, false)
                handleEndSessionInternal(closeToHome = closeToHome)
                return START_NOT_STICKY
            }
            ACTION_STOP_MONITOR -> {
                _liveSession.value = null
                removeOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_END_FOCUS -> {
                ensureForegroundStarted()
                serviceScope.launch {
                    val app = application as StillpointApp
                    app.container.repository.endFocusMode()
                    _liveFocusMode.value = null
                    val activeSession = app.container.prefs.getActiveSessionOnce()
                    val settings = app.container.prefs.getSettingsOnce()
                    val pauseRem = if (settings.isBlocksPausedAt()) {
                        ((settings.blocksPausedUntilMillis - System.currentTimeMillis()) + 999L) / 1000L
                    } else {
                        0L
                    }
                    if (!activeSession.isActive && !shouldKeepIdleMonitorForeground(settings.shieldMonitoringEnabled) && pauseRem <= 0L) {
                        cancelFocusModeNotification()
                        cancelBlocksPausedNotification()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else if (!activeSession.isActive && pauseRem > 0L) {
                        val pauseTotal = computeBlocksPausedTotalSeconds(settings, pauseRem)
                        val pauseNotif = buildBlocksPausedNotification(pauseRem.coerceAtLeast(1L), pauseTotal)
                        startForegroundSafe(pauseNotif, BLOCKS_PAUSED_NOTIFICATION_ID)
                        cancelFocusModeNotification()
                        cancelNotificationById(NOTIFICATION_ID)
                    } else if (!activeSession.isActive) {
                        startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
                        cancelFocusModeNotification()
                    } else {
                        cancelFocusModeNotification()
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_SKIP_FOCUS_BREAK, ACTION_SKIP_POMODORO_PHASE -> {
                ensureForegroundStarted()
                val skipAnyPhase = intent.action == ACTION_SKIP_POMODORO_PHASE
                serviceScope.launch {
                    val app = application as StillpointApp
                    val repo = app.container.repository
                    val transition = if (skipAnyPhase) repo.skipPomodoroPhase() else repo.skipBreakPhase()
                    handleFocusTransitionNotification(transition)
                    val refreshed = app.container.prefs.getFocusModeOnce()
                    val activeSession = app.container.prefs.getActiveSessionOnce()
                    val settings = app.container.prefs.getSettingsOnce()
                    if (refreshed.isActive) {
                        val (pkgCount, domCount) = repo.resolveEffectiveFocusCount(refreshed)
                        val remainingSec = ((refreshed.endsAtMillis - System.currentTimeMillis()) + 999L) / 1000L
                        val totalSec = (refreshed.durationMinutes * 60L).coerceAtLeast(1L)
                        _liveFocusMode.value = LiveFocusModeState(
                            label = refreshed.label,
                            remainingSeconds = remainingSec.coerceAtLeast(1L),
                            totalSeconds = totalSec,
                            blockedPackagesCount = pkgCount,
                            blockedDomainsCount = domCount,
                            timerMode = refreshed.timerMode,
                            isBreakPhase = refreshed.isBreakPhase,
                            currentCycle = refreshed.currentCycle,
                            totalCycles = refreshed.totalCycles,
                            pomodoroWorkMinutes = refreshed.pomodoroWorkMinutes,
                            pomodoroBreakMinutes = refreshed.pomodoroBreakMinutes,
                            isIndefinite = refreshed.isIndefinite
                        )
                        val focusNotif = buildFocusModeNotification(refreshed, remainingSec.coerceAtLeast(1L))
                        if (!activeSession.isActive) {
                            startForegroundSafe(focusNotif, FOCUS_MODE_NOTIFICATION_ID)
                            cancelNotificationById(NOTIFICATION_ID)
                        } else {
                            notifySafely(FOCUS_MODE_NOTIFICATION_ID, focusNotif)
                        }
                        lastFocusNotifKey = "focus:${refreshed.label}:${refreshed.isBreakPhase}:${refreshed.currentCycle}:${refreshed.endsAtMillis}"
                        lastFocusNotifAtMs = System.currentTimeMillis()
                        startSessionTicker()
                        startForegroundMonitor()
                    } else {
                        _liveFocusMode.value = null
                        val pauseActive = settings.isBlocksPausedAt()
                        if (!activeSession.isActive && !shouldKeepIdleMonitorForeground(settings.shieldMonitoringEnabled) && !pauseActive) {
                            cancelFocusModeNotification()
                            cancelBlocksPausedNotification()
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        } else {
                            if (!activeSession.isActive && pauseActive) {
                                val rem = ((settings.blocksPausedUntilMillis - System.currentTimeMillis()) + 999L) / 1000L
                                val total = computeBlocksPausedTotalSeconds(settings, rem)
                                startForegroundSafe(
                                    buildBlocksPausedNotification(rem.coerceAtLeast(1L), total),
                                    BLOCKS_PAUSED_NOTIFICATION_ID
                                )
                                cancelNotificationById(NOTIFICATION_ID)
                            } else if (!activeSession.isActive) {
                                startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
                            }
                            cancelFocusModeNotification()
                            startSessionTicker()
                            startForegroundMonitor()
                        }
                    }
                }
                return START_STICKY
            }
            ACTION_RESUME_BLOCKS -> {
                ensureForegroundStarted()
                serviceScope.launch {
                    val app = application as StillpointApp
                    app.container.repository.resumeAllBlocksNow()
                    val activeSession = app.container.prefs.getActiveSessionOnce()
                    val focus = app.container.prefs.getFocusModeOnce()
                    val settings = app.container.prefs.getSettingsOnce()
                    if (!activeSession.isActive && !focus.isActive && !shouldKeepIdleMonitorForeground(settings.shieldMonitoringEnabled)) {
                        cancelBlocksPausedNotification()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        if (!activeSession.isActive && focus.isActive) {
                            val rem = if (focus.isIndefinite && !focus.isPomodoro) {
                                ((System.currentTimeMillis() - focus.startedAtMillis) / 1000L).coerceAtLeast(0L)
                            } else {
                                ((focus.endsAtMillis - System.currentTimeMillis()) + 999L) / 1000L
                            }
                            startForegroundSafe(buildFocusModeNotification(focus, rem.coerceAtLeast(1L)), FOCUS_MODE_NOTIFICATION_ID)
                            cancelNotificationById(NOTIFICATION_ID)
                        } else if (!activeSession.isActive) {
                            startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
                        }
                        cancelBlocksPausedNotification()
                        startSessionTicker()
                        startForegroundMonitor()
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_REFRESH_BLOCKS_PAUSE -> {
                ensureForegroundStarted()
                startSessionTicker()
                startForegroundMonitor()
            }
            ACTION_START_SESSION, ACTION_START_FOCUS -> {
                ensureForegroundStarted()
                startSessionTicker()
                startForegroundMonitor()
            }
            else -> {
                ensureForegroundStarted()
                startSessionTicker()
                startForegroundMonitor()
            }
        }
        return START_STICKY
    }

    private fun shouldKeepIdleMonitorForeground(shieldMonitoringEnabled: Boolean): Boolean {
        // When StillpointAccessibilityService is connected, Android binds it directly as a system
        // AccessibilityService (it does NOT appear in Android 13+'s "Active apps -> Stop" FGS list).
        // Avoid holding an idle foreground service while Accessibility is active so Still Point
        // cannot be stopped from the notification drawer during normal monitoring.
        return shieldMonitoringEnabled && !StillpointAccessibilityService.isConnected.value
    }

    private fun ensureForegroundStarted() {
        if (currentForegroundNotifId == 0) {
            startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
        }
    }

    private fun startForegroundSafe(notification: Notification, notifId: Int = NOTIFICATION_ID) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    notifId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(notifId, notification)
            }
            currentForegroundNotifId = notifId
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun startSessionTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            val app = application as StillpointApp
            val repo = app.container.repository
            while (isActive) {
                val active = app.container.prefs.getActiveSessionOnce()
                if (active.packageName.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    val elapsedSinceStart = now - active.startedAtMillis

                    // Check if user already closed/left the limited app (after brief launch grace window)
                    if (elapsedSinceStart > LAUNCH_GRACE_MS) {
                        val fgPkg = withContext(Dispatchers.IO) {
                            if (StillpointAccessibilityService.isConnected.value) {
                                StillpointAccessibilityService.getActiveForegroundPackage()
                            } else {
                                repo.usageStatsReader.getCurrentForegroundPackage(windowMs = 4000L)
                            }
                        }
                        if (fgPkg != null) {
                            var stillInTarget = if (active.isWebsiteSession) {
                                fgPkg == active.packageName ||
                                    StillpointAccessibilityService.isBrowserPackage(fgPkg) ||
                                    StillpointAccessibilityService.isAnyBrowserWindowVisible()
                            } else if (com.example.data.system.InstalledAppsProvider.isYouTubeShortsPackage(active.packageName)) {
                                fgPkg == com.example.data.system.InstalledAppsProvider.YOUTUBE_PACKAGE
                            } else if (StillpointAccessibilityService.isBrowserPackage(active.packageName)) {
                                fgPkg == active.packageName ||
                                    StillpointAccessibilityService.isAnyBrowserWindowVisible()
                            } else {
                                fgPkg == active.packageName
                            }
                            if (stillInTarget &&
                                com.example.data.system.InstalledAppsProvider.isYouTubeShortsPackage(active.packageName) &&
                                StillpointAccessibilityService.isConnected.value
                            ) {
                                val shortsActive = withContext(Dispatchers.IO) {
                                    StillpointAccessibilityService.isYouTubeShortsCurrentlyActive()
                                }
                                if (!shortsActive) {
                                    stillInTarget = false
                                }
                            }
                            if (stillInTarget && active.isWebsiteSession &&
                                StillpointAccessibilityService.isConnected.value
                            ) {
                                val browserLoc = withContext(Dispatchers.IO) {
                                    StillpointAccessibilityService.getActiveBrowserLocation(fgPkg)
                                }
                                when (browserLoc) {
                                    is StillpointAccessibilityService.BrowserLocation.NewOrBlankTab -> {
                                        stillInTarget = false
                                    }
                                    is StillpointAccessibilityService.BrowserLocation.Domain -> {
                                        val clean = repo.normalizeDomain(browserLoc.rawUrl)
                                        if (clean.isNotEmpty() &&
                                            !StillpointAccessibilityService.isSameDomain(clean, active.targetDomain)
                                        ) {
                                            stillInTarget = false
                                        }
                                    }
                                    null -> Unit
                                }
                            }
                            if (!stillInTarget) {
                                val wasWebsiteInBrowser = active.isWebsiteSession &&
                                    (fgPkg == active.packageName || StillpointAccessibilityService.isBrowserPackage(fgPkg))
                                _liveSession.value = null
                                removeOverlay()
                                StillpointAccessibilityService.clearRecentlyAuthorized()
                                repo.finishActiveSession(completedNaturally = false)
                                if (wasWebsiteInBrowser) {
                                    StillpointAccessibilityService.onWebsiteSessionExitedInsideBrowser(fgPkg)
                                }
                                val settings = app.container.prefs.getSettingsOnce()
                                val focusNow = app.container.prefs.getFocusModeOnce()
                                val pauseNow = settings.isBlocksPausedAt()
                                if (!focusNow.isActive && !pauseNow && !shouldKeepIdleMonitorForeground(settings.shieldMonitoringEnabled)) {
                                    stopForeground(STOP_FOREGROUND_REMOVE)
                                    stopSelf()
                                    break
                                } else if (!focusNow.isActive && !pauseNow) {
                                    updateMonitorNotification()
                                }
                                delay(1000L)
                                continue
                            }
                        }
                    }

                    val remainingMs = active.endsAtMillis - now
                    if (remainingMs <= 0L) {
                        val pkg = active.packageName
                        val appName = active.appName
                        val planned = active.plannedMinutes
                        val targetDomain = active.targetDomain
                        repo.finishActiveSession(completedNaturally = true)
                        _liveSession.value = null
                        removeOverlay()
                        launchSessionEndedGate(pkg, appName, planned, targetDomain)
                        val settings = app.container.prefs.getSettingsOnce()
                        if (!settings.shieldMonitoringEnabled) {
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                            break
                        } else {
                            updateMonitorNotification()
                        }
                    } else {
                        val remainingSec = (remainingMs + 999L) / 1000L
                        val totalSec = (active.plannedMinutes * 60L).coerceAtLeast(1L)
                        _liveSession.value = LiveSessionState(
                            packageName = active.packageName,
                            appName = active.appName,
                            remainingSeconds = remainingSec,
                            totalSeconds = totalSec
                        )
                        val formatted = DateUtils.formatCountdown(remainingSec)
                        val sessionNotifKey = "session:${active.packageName}:${active.endsAtMillis}"
                        notifyPrimaryIfNeeded(sessionNotifKey) {
                            buildSessionNotification(active.appName, "$formatted remaining", remainingSec)
                        }

                        val sessionKey = "${active.packageName}|${active.targetDomain}|${active.startedAtMillis}"
                        if (sessionKey != lastActiveOverlaySessionKey) {
                            lastActiveOverlaySessionKey = sessionKey
                            overlayRestoreJob?.cancel()
                            overlayRestoreJob = null
                            overlayHiddenUntilElapsedMs = 0L
                            overlayIsTemporarilyHidden = false
                            lastOverlayTapMs = 0L
                        }

                        val settings = app.container.prefs.getSettingsOnce()
                        if (settings.floatingTimerPreferred && canDrawOverlays(this@SessionTimerService)) {
                            val nowElapsed = SystemClock.elapsedRealtime()
                            val progress = (remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
                            val isAero = settings.themePreset == StillpointSettings.THEME_PRESET_FRUTIGER_AERO
                            val accentColor = resolveOverlayAccentColor(settings)
                            val overlayScale = settings.floatingTimerScale
                            val overlayOpacity = settings.floatingTimerOpacity
                            if (shouldHideOverlayAt(nowElapsed, overlayHiddenUntilElapsedMs)) {
                                // Keep countdown content fresh while hidden; do not re-show until 10s expires
                                updateOverlayContentOnly(
                                    appName = active.appName,
                                    countdown = formatted,
                                    progress = progress,
                                    isWarning = remainingSec <= 30L,
                                    compact = settings.compactTimerOverlay,
                                    accentColor = accentColor,
                                    isAeroStyle = isAero,
                                    scale = overlayScale,
                                    opacity = overlayOpacity
                                )
                            } else {
                                if (overlayIsTemporarilyHidden) {
                                    restoreOverlayFromTemporaryHide()
                                }
                                showOrUpdateOverlay(
                                    appName = active.appName,
                                    countdown = formatted,
                                    progress = progress,
                                    isWarning = remainingSec <= 30L,
                                    compact = settings.compactTimerOverlay,
                                    accentColor = accentColor,
                                    isAeroStyle = isAero,
                                    scale = overlayScale,
                                    opacity = overlayOpacity
                                )
                            }
                        } else {
                            removeOverlay()
                        }
                    }
                } else {
                    _liveSession.value = null
                    lastActiveOverlaySessionKey = ""
                    overlayRestoreJob?.cancel()
                    overlayRestoreJob = null
                    overlayHiddenUntilElapsedMs = 0L
                    overlayIsTemporarilyHidden = false
                    lastOverlayTapMs = 0L
                    removeOverlay()
                }

                // Auto-clear expired timed Pause All Blocks / Pause Grayscale and keep notification accurate
                repo.clearExpiredBlocksPauseIfNeeded()
                repo.clearExpiredGrayscalePauseIfNeeded()
                val currentSettings = app.container.prefs.getSettingsOnce()
                val pauseRemainingSec = if (currentSettings.isBlocksPausedAt()) {
                    ((currentSettings.blocksPausedUntilMillis - System.currentTimeMillis()) + 999L) / 1000L
                } else {
                    0L
                }

                // Focus Mode / Pomodoro ticker (always uses dedicated FOCUS_MODE_NOTIFICATION_ID)
                val focus = app.container.prefs.getFocusModeOnce()
                var activeFocusForNotif: Pair<FocusModePrefs, Long>? = null
                var forceFocusNotif = false
                if (focus.isActive) {
                    val nowMs = System.currentTimeMillis()
                    if (!focus.isPomodoro && focus.isIndefinite) {
                        val elapsedSec = ((nowMs - focus.startedAtMillis) / 1000L).coerceAtLeast(0L)
                        val (pkgCount, domCount) = repo.resolveEffectiveFocusCount(focus)
                        _liveFocusMode.value = LiveFocusModeState(
                            label = focus.label,
                            remainingSeconds = 0L,
                            totalSeconds = 0L,
                            blockedPackagesCount = pkgCount,
                            blockedDomainsCount = domCount,
                            timerMode = focus.timerMode,
                            isBreakPhase = false,
                            currentCycle = 1,
                            totalCycles = 0,
                            pomodoroWorkMinutes = focus.pomodoroWorkMinutes,
                            pomodoroBreakMinutes = focus.pomodoroBreakMinutes,
                            isIndefinite = true,
                            elapsedSeconds = elapsedSec
                        )
                        activeFocusForNotif = focus to elapsedSec
                    } else {
                        val focusRemainingMs = focus.endsAtMillis - nowMs
                        if (focusRemainingMs <= 0L) {
                            val transition = repo.advanceOrCompleteFocusPhase()
                            handleFocusTransitionNotification(transition)
                            val refreshed = app.container.prefs.getFocusModeOnce()
                            if (refreshed.isActive) {
                                val (pkgCount, domCount) = repo.resolveEffectiveFocusCount(refreshed)
                                val newRemSec = ((refreshed.endsAtMillis - System.currentTimeMillis()) + 999L) / 1000L
                                val newTotalSec = (refreshed.durationMinutes * 60L).coerceAtLeast(1L)
                                _liveFocusMode.value = LiveFocusModeState(
                                    label = refreshed.label,
                                    remainingSeconds = newRemSec.coerceAtLeast(1L),
                                    totalSeconds = newTotalSec,
                                    blockedPackagesCount = pkgCount,
                                    blockedDomainsCount = domCount,
                                    timerMode = refreshed.timerMode,
                                    isBreakPhase = refreshed.isBreakPhase,
                                    currentCycle = refreshed.currentCycle,
                                    totalCycles = refreshed.totalCycles,
                                    pomodoroWorkMinutes = refreshed.pomodoroWorkMinutes,
                                    pomodoroBreakMinutes = refreshed.pomodoroBreakMinutes,
                                    isIndefinite = refreshed.isIndefinite
                                )
                                activeFocusForNotif = refreshed to newRemSec.coerceAtLeast(1L)
                                forceFocusNotif = true
                            } else {
                                _liveFocusMode.value = null
                            }
                        } else {
                            val focusRemainingSec = (focusRemainingMs + 999L) / 1000L
                            val focusTotalSec = (focus.durationMinutes * 60L).coerceAtLeast(1L)
                            val (pkgCount, domCount) = repo.resolveEffectiveFocusCount(focus)
                            _liveFocusMode.value = LiveFocusModeState(
                                label = focus.label,
                                remainingSeconds = focusRemainingSec,
                                totalSeconds = focusTotalSec,
                                blockedPackagesCount = pkgCount,
                                blockedDomainsCount = domCount,
                                timerMode = focus.timerMode,
                                isBreakPhase = focus.isBreakPhase,
                                currentCycle = focus.currentCycle,
                                totalCycles = focus.totalCycles,
                                pomodoroWorkMinutes = focus.pomodoroWorkMinutes,
                                pomodoroBreakMinutes = focus.pomodoroBreakMinutes,
                                isIndefinite = focus.isIndefinite
                            )
                            activeFocusForNotif = focus to focusRemainingSec
                        }
                    }
                } else {
                    _liveFocusMode.value = null
                }

                // Keep Focus Mode (ID 4104) and Pause All Blocks (ID 4103) completely separate!
                val focusNowActive = activeFocusForNotif != null
                val pauseNowActive = pauseRemainingSec > 0L

                if (!active.isActive && !focusNowActive && !pauseNowActive && !shouldKeepIdleMonitorForeground(currentSettings.shieldMonitoringEnabled)) {
                    cancelFocusModeNotification()
                    cancelBlocksPausedNotification()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                // 1. Focus Mode dedicated Live Activity notification (always FOCUS_MODE_NOTIFICATION_ID on CHANNEL_FOCUS_MODE)
                if (activeFocusForNotif != null) {
                    val (fPrefs, fSec) = activeFocusForNotif
                    val focusKey = if (!fPrefs.isPomodoro && fPrefs.isIndefinite) {
                        "focus_indef:${fPrefs.label}:${fPrefs.startedAtMillis}"
                    } else {
                        "focus:${fPrefs.label}:${fPrefs.isBreakPhase}:${fPrefs.currentCycle}:${fPrefs.endsAtMillis}"
                    }
                    val promoteAsForeground = !active.isActive && currentForegroundNotifId != FOCUS_MODE_NOTIFICATION_ID
                    notifyFocusIfNeeded(focusKey, force = forceFocusNotif || promoteAsForeground) {
                        val notif = buildFocusModeNotification(fPrefs, fSec)
                        if (promoteAsForeground) {
                            startForegroundSafe(notif, FOCUS_MODE_NOTIFICATION_ID)
                            cancelNotificationById(NOTIFICATION_ID)
                        }
                        notif
                    }
                } else {
                    if (currentForegroundNotifId == FOCUS_MODE_NOTIFICATION_ID) {
                        if (pauseNowActive) {
                            val pauseTotal = computeBlocksPausedTotalSeconds(currentSettings, pauseRemainingSec)
                            startForegroundSafe(
                                buildBlocksPausedNotification(pauseRemainingSec, pauseTotal),
                                BLOCKS_PAUSED_NOTIFICATION_ID
                            )
                        } else {
                            startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
                        }
                    }
                    cancelFocusModeNotification()
                }

                // 2. Blocks Paused dedicated Live Activity notification (always BLOCKS_PAUSED_NOTIFICATION_ID on CHANNEL_BLOCKS_PAUSED)
                if (pauseNowActive) {
                    val pauseTotalSec = computeBlocksPausedTotalSeconds(currentSettings, pauseRemainingSec)
                    val pauseKey = "pause:${currentSettings.blocksPausedUntilMillis}"
                    val promoteAsForeground = !active.isActive && !focusNowActive &&
                        currentForegroundNotifId != BLOCKS_PAUSED_NOTIFICATION_ID
                    notifyBlocksPausedIfNeeded(pauseKey, force = promoteAsForeground) {
                        val notif = buildBlocksPausedNotification(pauseRemainingSec, pauseTotalSec)
                        if (promoteAsForeground) {
                            startForegroundSafe(notif, BLOCKS_PAUSED_NOTIFICATION_ID)
                            cancelNotificationById(NOTIFICATION_ID)
                        }
                        notif
                    }
                } else {
                    if (currentForegroundNotifId == BLOCKS_PAUSED_NOTIFICATION_ID) {
                        if (activeFocusForNotif != null) {
                            startForegroundSafe(
                                buildFocusModeNotification(activeFocusForNotif.first, activeFocusForNotif.second),
                                FOCUS_MODE_NOTIFICATION_ID
                            )
                        } else {
                            startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
                        }
                    }
                    cancelBlocksPausedNotification()
                }

                // 3. Idle Shield Monitor notification (only when Accessibility is off and neither session, focus, nor pause owns foreground)
                if (!active.isActive && !focusNowActive && !pauseNowActive && shouldKeepIdleMonitorForeground(currentSettings.shieldMonitoringEnabled)) {
                    if (currentForegroundNotifId != NOTIFICATION_ID) {
                        startForegroundSafe(buildMonitorNotification(), NOTIFICATION_ID)
                    } else if (lastPrimaryNotifKey != "monitor") {
                        updateMonitorNotification()
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun startForegroundMonitor() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch(Dispatchers.IO) {
            val app = application as StillpointApp
            val repo = app.container.repository
            while (isActive) {
                val settings = app.container.prefs.getSettingsOnce()
                val shieldActive = settings.shieldMonitoringEnabled && !settings.isBlocksPausedAt()
                if (shieldActive) {
                    val accessibilityConnected = StillpointAccessibilityService.isConnected.value
                    if (accessibilityConnected) {
                        // Lightweight safety-net check in case an OEM / Recents / splash transition
                        // skipped delivering a clean AccessibilityEvent.
                        StillpointAccessibilityService.verifyCurrentForegroundApp()
                    } else if (repo.usageStatsReader.hasUsageStatsPermission()) {
                        val fgPkg = repo.usageStatsReader.getCurrentForegroundPackage(windowMs = 6000L)
                        if (GrayscaleController.hasWriteSecureSettingsPermission(this@SessionTimerService)) {
                            val shouldGray = !fgPkg.isNullOrEmpty() &&
                                fgPkg != packageName &&
                                !MindfulGateActivity.isCurrentlyVisible() &&
                                repo.shouldApplyGrayscaleForPackage(fgPkg)
                            GrayscaleController.setGrayscaleEnabled(this@SessionTimerService, shouldGray)
                        }
                        if (fgPkg != null &&
                            fgPkg != packageName &&
                            !settings.isAppPausedAt(fgPkg) &&
                            !StillpointAccessibilityService.isRecentlyExited(fgPkg, maxAgeMs = 2_000L) &&
                            !(fgPkg == StillpointAccessibilityService.GOOGLE_APP_PACKAGE &&
                                StillpointAccessibilityService.isGoogleExemptFeatureSessionActive())
                        ) {
                            if (lastPromptedPkgGlobal != null && lastPromptedPkgGlobal != fgPkg &&
                                !MindfulGateActivity.isCurrentlyVisible()
                            ) {
                                clearPromptDebounce(lastPromptedPkgGlobal)
                            }
                            val eval = repo.evaluatePackage(fgPkg)
                            val isHardBlock = eval?.blockReason == BlockReason.FOCUS_MODE_ACTIVE ||
                                eval?.blockReason == BlockReason.SCHEDULE_BLOCKED ||
                                eval?.blockReason == BlockReason.MANUALLY_BLOCKED ||
                                eval?.blockReason == BlockReason.DAILY_GOAL_REACHED
                            val active = app.container.prefs.getActiveSessionOnce()
                            val isAuthorized = !isHardBlock && (
                                StillpointAccessibilityService.isRecentlyAuthorized(fgPkg) ||
                                    (active.isActive &&
                                        (active.packageName == fgPkg ||
                                            (active.isWebsiteSession && StillpointAccessibilityService.isBrowserPackage(fgPkg))))
                                )
                            if (!isAuthorized && eval != null &&
                                !settings.isGroupPausedAt(eval.rule.groupId) &&
                                StillpointAccessibilityService.shouldLaunchMindfulGateForApp(
                                    eval = eval,
                                    shieldEnabled = settings.shieldMonitoringEnabled,
                                    globalMindfulPauseEnabled = settings.mindfulPauseGloballyEnabled
                                ) &&
                                !MindfulGateActivity.isShowingGateFor(
                                    packageName = fgPkg,
                                    mode = MindfulGateActivity.MODE_INTERCEPT
                                )
                            ) {
                                val now = System.currentTimeMillis()
                                if (fgPkg != lastPromptedPkgGlobal || now - lastPromptedTimeGlobal > 2500L) {
                                    val gateIntent = MindfulGateActivity.createIntent(
                                        context = this@SessionTimerService,
                                        packageName = fgPkg,
                                        mode = MindfulGateActivity.MODE_INTERCEPT
                                    )
                                    try {
                                        startActivity(gateIntent)
                                        lastPromptedPkgGlobal = fgPkg
                                        lastPromptedTimeGlobal = now
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                    }
                    delay(1200L)
                } else {
                    GrayscaleController.restoreIfAppliedByStillpoint(this@SessionTimerService)
                    delay(2000L)
                }
            }
        }
    }

    private fun handleFocusTransitionNotification(transition: FocusTransitionEvent) {
        if (transition is FocusTransitionEvent.None) return
        if (!canPostNotifications()) {
            return
        }
        val (title, body) = when (transition) {
            is FocusTransitionEvent.StartedBreak -> {
                val roundText = if (transition.totalCycles > 0) {
                    "Round ${transition.currentCycle}/${transition.totalCycles}"
                } else {
                    "Round ${transition.currentCycle}"
                }
                "Break Time • $roundText" to
                    "${transition.label}: ${transition.breakMinutes}m break started — guarded apps unlocked."
            }
            is FocusTransitionEvent.StartedWork -> {
                val roundText = if (transition.totalCycles > 0) {
                    "Round ${transition.currentCycle}/${transition.totalCycles}"
                } else {
                    "Round ${transition.currentCycle}"
                }
                "Focus $roundText" to
                    "${transition.label}: ${transition.workMinutes}m work block started — distractions shielded."
            }
            is FocusTransitionEvent.Completed ->
                "${transition.label} Complete" to
                    "Great work! Your focus session finished and guarded apps are unlocked."
            FocusTransitionEvent.None -> return
        }
        val openIntent = PendingIntent.getActivity(
            this,
            14,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val alertNotification = NotificationCompat.Builder(this, StillpointApp.CHANNEL_SESSION_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_stillpoint)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(FOCUS_ALERT_NOTIFICATION_ID, alertNotification)
        } catch (_: Exception) {
        }
    }

    private fun launchSessionEndedGate(
        packageName: String,
        appName: String,
        plannedMinutes: Int,
        targetDomain: String = ""
    ) {
        val intent = if (targetDomain.isNotEmpty()) {
            MindfulGateActivity.createWebsiteSessionEndedIntent(
                context = this,
                domain = targetDomain,
                browserPackage = packageName,
                plannedMinutes = plannedMinutes
            )
        } else {
            MindfulGateActivity.createSessionEndedIntent(
                context = this,
                packageName = packageName,
                appName = appName,
                plannedMinutes = plannedMinutes
            )
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun handleEndSessionInternal(closeToHome: Boolean) {
        _liveSession.value = null
        removeOverlay()
        serviceScope.launch {
            val app = application as StillpointApp
            val activeBeforeEnd = app.container.prefs.getActiveSessionOnce()
            StillpointAccessibilityService.clearRecentlyAuthorized()
            app.container.repository.finishActiveSession(completedNaturally = false)
            if (closeToHome) {
                if (activeBeforeEnd.packageName.isNotEmpty()) {
                    StillpointAccessibilityService.markRecentlyExited(activeBeforeEnd.packageName)
                }
                clearPromptDebounce(null)
            } else {
                StillpointAccessibilityService.clearAppInterceptDebounce(null)
                clearPromptDebounce(null)
            }

            if (closeToHome) {
                if (activeBeforeEnd.isWebsiteSession) {
                    val browserPkg = activeBeforeEnd.packageName.ifEmpty {
                        StillpointAccessibilityService.getActiveForegroundPackage().orEmpty()
                    }
                    val handledByTabClose = StillpointAccessibilityService.closeBlockedTabAndGoHome(
                        browserPackage = browserPkg,
                        domain = activeBeforeEnd.targetDomain
                    )
                    if (!handledByTabClose) {
                        exitToDeviceHomeScreen()
                    }
                } else {
                    exitToDeviceHomeScreen()
                }
            }
            val settings = app.container.prefs.getSettingsOnce()
            val focus = app.container.prefs.getFocusModeOnce()
            val pauseActive = settings.isBlocksPausedAt()
            if (!shouldKeepIdleMonitorForeground(settings.shieldMonitoringEnabled) && !focus.isActive && !pauseActive) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else if (!focus.isActive && !pauseActive) {
                updateMonitorNotification()
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return try {
            NotificationManagerCompat.from(this).areNotificationsEnabled()
        } catch (_: Exception) {
            true
        }
    }

    private fun canRequestPromotedOngoing(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.canPostPromotedNotifications() == true
        } catch (_: Exception) {
            false
        }
    }

    private fun notifySafely(id: Int, notification: Notification) {
        if (!canPostNotifications()) return
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(id, notification)
        } catch (_: Exception) {
        }
    }

    private fun notifyPrimaryIfNeeded(
        key: String,
        force: Boolean = false,
        builder: () -> Notification
    ) {
        val now = System.currentTimeMillis()
        if (!force && key == lastPrimaryNotifKey && now - lastPrimaryNotifAtMs < NOTIFICATION_REFRESH_INTERVAL_MS) {
            return
        }
        lastPrimaryNotifKey = key
        lastPrimaryNotifAtMs = now
        notifySafely(NOTIFICATION_ID, builder())
    }

    private fun notifyFocusIfNeeded(
        key: String,
        force: Boolean = false,
        builder: () -> Notification
    ) {
        val now = System.currentTimeMillis()
        if (!force && key == lastFocusNotifKey && now - lastFocusNotifAtMs < LIVE_UPDATE_REFRESH_INTERVAL_MS) {
            return
        }
        lastFocusNotifKey = key
        lastFocusNotifAtMs = now
        notifySafely(FOCUS_MODE_NOTIFICATION_ID, builder())
    }

    private fun notifyBlocksPausedIfNeeded(
        key: String,
        force: Boolean = false,
        builder: () -> Notification
    ) {
        val now = System.currentTimeMillis()
        if (!force && key == lastPauseNotifKey && now - lastPauseNotifAtMs < LIVE_UPDATE_REFRESH_INTERVAL_MS) {
            return
        }
        lastPauseNotifKey = key
        lastPauseNotifAtMs = now
        notifySafely(BLOCKS_PAUSED_NOTIFICATION_ID, builder())
    }

    private fun updateMonitorNotification() {
        lastPrimaryNotifKey = "monitor"
        lastPrimaryNotifAtMs = System.currentTimeMillis()
        notifySafely(NOTIFICATION_ID, buildMonitorNotification())
    }

    private fun cancelNotificationById(id: Int) {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(id)
        } catch (_: Exception) {
        }
    }

    private fun cancelFocusModeNotification() {
        lastFocusNotifKey = null
        lastFocusNotifAtMs = 0L
        cancelNotificationById(FOCUS_MODE_NOTIFICATION_ID)
    }

    private fun cancelBlocksPausedNotification() {
        lastPauseNotifKey = null
        lastPauseNotifAtMs = 0L
        cancelNotificationById(BLOCKS_PAUSED_NOTIFICATION_ID)
    }

    internal fun computeBlocksPausedTotalSeconds(settings: StillpointSettings, remainingSec: Long): Long {
        val started = settings.blocksPausedStartedAtMillis
        val until = settings.blocksPausedUntilMillis
        val computed = if (started > 0L && until > started) {
            ((until - started) + 999L) / 1000L
        } else {
            remainingSec
        }
        return maxOf(computed, remainingSec, 1L)
    }

    internal fun buildBlocksPausedNotification(
        remainingSec: Long,
        totalDurationSec: Long = remainingSec.coerceAtLeast(1L)
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            16,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val resumeIntent = PendingIntent.getService(
            this,
            18,
            Intent(this, SessionTimerService::class.java).apply { action = ACTION_RESUME_BLOCKS },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val safeTotal = maxOf(totalDurationSec, remainingSec, 1L)
        val elapsedSec = (safeTotal - remainingSec.coerceAtLeast(0L)).coerceIn(0L, safeTotal)
        val progressUnits = ((elapsedSec * 1000L) / safeTotal).toInt().coerceIn(0, 1000)
        val formatted = DateUtils.formatCountdown(remainingSec)

        val pauseStyle = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(progressUnits)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(1000)
                        .setColor("#F59E0B".toColorInt())
                )
            )

        return NotificationCompat.Builder(this, StillpointApp.CHANNEL_BLOCKS_PAUSED)
            .setSmallIcon(R.drawable.ic_stat_stillpoint)
            .setSubText("Blocks Paused")
            .setContentTitle("All Blocks Paused")
            .setContentText("$formatted left • Tap Enable Blocks to resume now")
            .setContentIntent(openIntent)
            .addAction(0, "Enable Blocks", resumeIntent)
            .setGroup(GROUP_BLOCKS_PAUSED)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setColor("#D97706".toColorInt())
            .setStyle(pauseStyle)
            .apply {
                if (canRequestPromotedOngoing()) {
                    setRequestPromotedOngoing(true)
                    setShortCriticalText("Paused")
                }
                if (remainingSec > 0L) {
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    setShowWhen(true)
                    setWhen(System.currentTimeMillis() + remainingSec * 1000L)
                }
            }
            .build()
    }

    internal fun buildFocusModeNotification(focus: FocusModePrefs, timerSec: Long): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            13,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val formatted = DateUtils.formatCountdown(timerSec)
        val roundSuffix = if (focus.isIndefinite || focus.totalCycles <= 0) {
            "Round ${focus.currentCycle} • Ongoing"
        } else {
            "Round ${focus.currentCycle}/${focus.totalCycles}"
        }
        val title = when {
            focus.isPomodoro && focus.isBreakPhase ->
                "${focus.label} • Break ($roundSuffix)"
            focus.isPomodoro ->
                "${focus.label} • Focus ($roundSuffix)"
            focus.isIndefinite ->
                "${focus.label} • Active Until Disabled"
            else -> "${focus.label} Active"
        }
        val text = when {
            focus.isBreakPhase -> "$formatted break left • Apps unlocked"
            !focus.isPomodoro && focus.isIndefinite -> "Active for $formatted • Distractions shielded"
            else -> "$formatted remaining • Distractions shielded"
        }
        val subText = when {
            focus.isPomodoro && focus.isBreakPhase -> "Pomodoro Break"
            focus.isPomodoro -> "Pomodoro Focus"
            focus.isIndefinite -> "Focus Live"
            else -> "Focus Session"
        }

        val focusProgressStyle = buildFocusLiveProgressStyle(focus, timerSec)
        val accentColor = if (focus.isBreakPhase) "#D97706".toColorInt() else "#0F766E".toColorInt()

        val builder = NotificationCompat.Builder(this, StillpointApp.CHANNEL_FOCUS_MODE)
            .setSmallIcon(R.drawable.ic_stat_stillpoint)
            .setSubText(subText)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setGroup(GROUP_FOCUS_MODE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setColor(accentColor)
            .setStyle(focusProgressStyle)
            .apply {
                if (canRequestPromotedOngoing()) {
                    setRequestPromotedOngoing(true)
                    setShortCriticalText(if (focus.isBreakPhase) "Break" else "Focus")
                }
                if (!focus.isPomodoro && focus.isIndefinite) {
                    setUsesChronometer(true)
                    setChronometerCountDown(false)
                    setShowWhen(true)
                    setWhen(System.currentTimeMillis() - timerSec * 1000L)
                } else if (timerSec > 0L) {
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    setShowWhen(true)
                    setWhen(System.currentTimeMillis() + timerSec * 1000L)
                }
            }
        // Only allow skipping a Pomodoro Break back into Focus Work from the notification drawer.
        // Never expose "Stop Focus" or work-phase skip buttons so Focus Mode cannot be bypassed.
        if (focus.isPomodoro && focus.isBreakPhase) {
            val skipToFocusIntent = PendingIntent.getService(
                this,
                15,
                Intent(this, SessionTimerService::class.java).apply { action = ACTION_SKIP_FOCUS_BREAK },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "Skip to Focus", skipToFocusIntent)
        }
        return builder.build()
    }

    private fun buildFocusLiveProgressStyle(
        focus: FocusModePrefs,
        timerSec: Long
    ): NotificationCompat.ProgressStyle {
        val workColor = "#10B981".toColorInt()
        val breakColor = "#F59E0B".toColorInt()
        val milestoneColor = "#047857".toColorInt()

        if (!focus.isPomodoro && focus.isIndefinite) {
            return NotificationCompat.ProgressStyle()
                .setProgressIndeterminate(true)
        }

        if (focus.isPomodoro && !focus.isIndefinite && focus.totalCycles in 1..12) {
            val workSec = (focus.pomodoroWorkMinutes * 60).coerceAtLeast(60)
            val breakSec = (focus.pomodoroBreakMinutes * 60).coerceAtLeast(0)
            val segments = mutableListOf<NotificationCompat.ProgressStyle.Segment>()
            val points = mutableListOf<NotificationCompat.ProgressStyle.Point>()
            var offset = 0
            for (cycle in 1..focus.totalCycles) {
                segments.add(NotificationCompat.ProgressStyle.Segment(workSec).setColor(workColor))
                offset += workSec
                if (breakSec > 0 && cycle < focus.totalCycles) {
                    points.add(NotificationCompat.ProgressStyle.Point(offset).setColor(milestoneColor))
                    segments.add(NotificationCompat.ProgressStyle.Segment(breakSec).setColor(breakColor))
                    offset += breakSec
                    points.add(NotificationCompat.ProgressStyle.Point(offset).setColor(breakColor))
                } else if (cycle < focus.totalCycles) {
                    points.add(NotificationCompat.ProgressStyle.Point(offset).setColor(milestoneColor))
                }
            }
            val completedCycles = (focus.currentCycle - 1).coerceIn(0, focus.totalCycles - 1)
            var currentPos = completedCycles * (workSec + breakSec)
            if (focus.isBreakPhase && breakSec > 0) {
                currentPos += workSec
                val breakElapsed = (breakSec - timerSec.toInt()).coerceIn(0, breakSec)
                currentPos += breakElapsed
            } else {
                val workElapsed = (workSec - timerSec.toInt()).coerceIn(0, workSec)
                currentPos += workElapsed
            }
            return NotificationCompat.ProgressStyle()
                .setStyledByProgress(true)
                .setProgress(currentPos.coerceIn(0, offset.coerceAtLeast(1)))
                .setProgressSegments(segments)
                .setProgressPoints(points)
        }

        val phaseTotalSec = if (focus.isPomodoro) {
            val mins = if (focus.isBreakPhase) focus.pomodoroBreakMinutes else focus.pomodoroWorkMinutes
            (mins * 60L).coerceAtLeast(1L)
        } else {
            (focus.durationMinutes * 60L).coerceAtLeast(1L)
        }
        val elapsed = (phaseTotalSec - timerSec.coerceAtLeast(0L)).coerceIn(0L, phaseTotalSec)
        val progressUnits = ((elapsed * 1000L) / phaseTotalSec).toInt().coerceIn(0, 1000)
        val segColor = if (focus.isBreakPhase) breakColor else workColor

        return NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(progressUnits)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(1000).setColor(segColor)
                )
            )
    }

    private fun buildMonitorNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, StillpointApp.CHANNEL_SESSION_TIMER)
            .setSmallIcon(R.drawable.ic_stat_stillpoint)
            .setContentTitle("Still Point Shield Active")
            .setContentText("Mindful app guards and timers are ready")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .build()
    }

    private fun buildSessionNotification(
        appName: String,
        contentText: String,
        remainingSec: Long
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            11,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val endIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, SessionTimerService::class.java).apply {
                action = ACTION_END_SESSION
                putExtra(EXTRA_CLOSE_TO_HOME, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, StillpointApp.CHANNEL_SESSION_TIMER)
            .setSmallIcon(R.drawable.ic_stat_stillpoint)
            .setContentTitle("$appName • Mindful Session")
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .addAction(0, "End Session", endIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (remainingSec > 0L) {
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    setWhen(System.currentTimeMillis() + remainingSec * 1000L)
                }
            }
            .build()
    }

    private fun resolveOverlayAccentColor(settings: StillpointSettings): Int {
        if (settings.customAccentColorArgb != 0L) {
            return settings.customAccentColorArgb.toInt() or (0xFF shl 24)
        }
        return when (settings.themePreset) {
            StillpointSettings.THEME_PRESET_FRUTIGER_AERO -> "#38D4FF".toColorInt()
            StillpointSettings.THEME_PRESET_MIDNIGHT_AURORA -> "#2DD4BF".toColorInt()
            StillpointSettings.THEME_PRESET_SUNSET_CLAY -> "#F59E6C".toColorInt()
            else -> "#7BE0C2".toColorInt()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOrUpdateOverlay(
        appName: String,
        countdown: String,
        progress: Float,
        isWarning: Boolean,
        compact: Boolean,
        accentColor: Int = "#7BE0C2".toColorInt(),
        isAeroStyle: Boolean = false,
        scale: Float = StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE,
        opacity: Float = StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY
    ) {
        val wm = windowManager ?: return
        val safeScale = scale.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_SCALE,
            StillpointSettings.MAX_FLOATING_TIMER_SCALE
        )
        val safeOpacity = opacity.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
            StillpointSettings.MAX_FLOATING_TIMER_OPACITY
        )
        val pillScaleChanged = !compact && abs(currentOverlayScale - safeScale) > 0.01f
        if (overlayView != null &&
            (currentOverlayIsCompact != compact ||
                currentOverlayIsAero != isAeroStyle ||
                pillScaleChanged ||
                overlayView?.isAttachedToWindow == false)
        ) {
            removeOverlay()
        }

        if (overlayView == null) {
            val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = savedOverlayX ?: dp(16)
                y = savedOverlayY ?: dp(48)
            }

            val targetView: View = if (compact) {
                MiniCircularTimerView(this).also { miniClockView = it }
            } else {
                buildStandardPillOverlay(
                    accentColor = accentColor,
                    isAeroStyle = isAeroStyle,
                    scale = safeScale
                )
            }

            attachDragAndDoubleTapListener(targetView, wm, params)
            targetView.alpha = 0f
            targetView.scaleX = 0.85f
            targetView.scaleY = 0.85f

            try {
                wm.addView(targetView, params)
                overlayView = targetView
                overlayLayoutParams = params
                currentOverlayIsCompact = compact
                currentOverlayIsAero = isAeroStyle
                currentOverlayScale = safeScale
                currentOverlayOpacity = safeOpacity
                overlayIsTemporarilyHidden = false
                targetView.animate()
                    .alpha(safeOpacity)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(OvershootInterpolator(1.1f))
                    .start()
            } catch (_: Exception) {
                miniClockView = null
                overlayLayoutParams = null
                overlayDot = null
                overlayAppText = null
                overlayTimerText = null
                return
            }
        }

        updateOverlayContentOnly(
            appName = appName,
            countdown = countdown,
            progress = progress,
            isWarning = isWarning,
            compact = compact,
            accentColor = accentColor,
            isAeroStyle = isAeroStyle,
            scale = safeScale,
            opacity = safeOpacity
        )
    }

    private fun updateOverlayContentOnly(
        appName: String,
        countdown: String,
        progress: Float,
        isWarning: Boolean,
        compact: Boolean,
        accentColor: Int,
        isAeroStyle: Boolean,
        scale: Float = currentOverlayScale,
        opacity: Float = currentOverlayOpacity
    ) {
        val safeScale = scale.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_SCALE,
            StillpointSettings.MAX_FLOATING_TIMER_SCALE
        )
        val safeOpacity = opacity.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
            StillpointSettings.MAX_FLOATING_TIMER_OPACITY
        )
        currentOverlayScale = safeScale
        currentOverlayOpacity = safeOpacity

        if (!overlayIsTemporarilyHidden) {
            overlayView?.let { v ->
                if (abs(v.alpha - safeOpacity) > 0.01f) {
                    v.alpha = safeOpacity
                }
            }
        }

        if (compact) {
            miniClockView?.update(
                countdown = countdown,
                progress = progress,
                isWarning = isWarning,
                accentColor = accentColor,
                isAeroStyle = isAeroStyle,
                scale = safeScale
            )
        } else {
            overlayAppText?.text = appName.take(14)
            overlayTimerText?.text = countdown
            val dotColor = if (isWarning) "#FF9E64".toColorInt() else accentColor
            (overlayDot?.background as? GradientDrawable)?.setColor(dotColor)
            overlayTimerText?.setTextColor(if (isWarning) "#FFB591".toColorInt() else Color.WHITE)
        }
    }

    private fun buildStandardPillOverlay(
        accentColor: Int = "#7BE0C2".toColorInt(),
        isAeroStyle: Boolean = false,
        scale: Float = 1.0f
    ): LinearLayout {
        val s = scale.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_SCALE,
            StillpointSettings.MAX_FLOATING_TIMER_SCALE
        )
        fun sdp(value: Float): Int = dp((value * s).toInt().coerceAtLeast(1))

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = sdp(14f)
            val padV = sdp(8f)
            setPadding(padH, padV, padH, padV)
            background = if (isAeroStyle) {
                val topBg = ColorUtils.blendARGB("#E80B78B8".toColorInt(), accentColor, 0.35f)
                val bottomBg = ColorUtils.blendARGB("#F0053152".toColorInt(), accentColor, 0.2f)
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(topBg, bottomBg)
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = sdp(24f).toFloat()
                    setStroke(dp(1), Color.argb(200, 255, 255, 255))
                }
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = sdp(24f).toFloat()
                    setColor(ColorUtils.blendARGB("#EE0E1C18".toColorInt(), accentColor, 0.12f))
                    setStroke(dp(1), ColorUtils.setAlphaComponent(accentColor, 110))
                }
            }
            elevation = dp(8).toFloat()
        }

        val dot = View(this).apply {
            val size = sdp(9f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = sdp(8f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
        }

        val rubikTypeface = try {
            ResourcesCompat.getFont(this, R.font.rubik)
        } catch (_: Exception) {
            null
        }
        val manropeTypeface = try {
            ResourcesCompat.getFont(this, R.font.manrope)
        } catch (_: Exception) {
            null
        }

        val nameView = TextView(this).apply {
            setTextColor("#E2EFEA".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * s)
            typeface = Typeface.create(manropeTypeface ?: Typeface.SANS_SERIF, Typeface.NORMAL)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = sdp(10f)
            }
        }

        val timerView = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * s)
            typeface = Typeface.create(rubikTypeface ?: Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = sdp(10f)
            }
        }

        val stopView = TextView(this).apply {
            setText(R.string.overlay_end_button)
            setTextColor("#FFB591".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * s)
            typeface = Typeface.create(manropeTypeface ?: Typeface.SANS_SERIF, Typeface.BOLD)
            isClickable = true
            isFocusable = true
            setPadding(sdp(12f), sdp(8f), sdp(8f), sdp(8f))
            setOnClickListener {
                handleEndSessionInternal(closeToHome = true)
            }
        }

        container.addView(dot)
        container.addView(nameView)
        container.addView(timerView)
        container.addView(stopView)

        overlayDot = dot
        overlayAppText = nameView
        overlayTimerText = timerView
        miniClockView = null
        return container
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndDoubleTapListener(
        targetView: View,
        wm: WindowManager,
        params: WindowManager.LayoutParams
    ) {
        val touchSlop = try {
            ViewConfiguration.get(this).scaledTouchSlop
        } catch (_: Exception) {
            16
        }
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        targetView.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        params.x = initX - dx.toInt()
                        params.y = initY + dy.toInt()
                        savedOverlayX = params.x
                        savedOverlayY = params.y
                        if (view.isAttachedToWindow) {
                            try {
                                wm.updateViewLayout(view, params)
                            } catch (_: Exception) {
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val nowElapsed = SystemClock.elapsedRealtime()
                        if (isDoubleTapWithinWindow(lastOverlayTapMs, nowElapsed)) {
                            lastOverlayTapMs = 0L
                            hideOverlayTemporarily()
                        } else {
                            lastOverlayTapMs = nowElapsed
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun hideOverlayTemporarily() {
        val nowElapsed = SystemClock.elapsedRealtime()
        overlayHiddenUntilElapsedMs = nowElapsed + OVERLAY_DOUBLE_TAP_HIDE_MS
        overlayIsTemporarilyHidden = true

        val view = overlayView
        val params = overlayLayoutParams
        val wm = windowManager
        if (view != null && params != null && wm != null && view.isAttachedToWindow) {
            // Immediately allow touches to pass straight through to the app underneath
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            try {
                wm.updateViewLayout(view, params)
            } catch (_: Exception) {
            }
            view.animate().cancel()
            view.animate()
                .alpha(0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(150L)
                .withEndAction {
                    if (overlayIsTemporarilyHidden && view === overlayView) {
                        view.visibility = View.GONE
                    }
                }
                .start()
        }

        overlayRestoreJob?.cancel()
        overlayRestoreJob = serviceScope.launch {
            delay(OVERLAY_DOUBLE_TAP_HIDE_MS)
            restoreOverlayFromTemporaryHide()
        }
    }

    private fun restoreOverlayFromTemporaryHide() {
        overlayRestoreJob?.cancel()
        overlayRestoreJob = null
        overlayHiddenUntilElapsedMs = 0L
        if (!overlayIsTemporarilyHidden) return
        overlayIsTemporarilyHidden = false

        val view = overlayView
        val params = overlayLayoutParams
        val wm = windowManager
        if (view != null && params != null && wm != null && view.isAttachedToWindow) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view.scaleX = 0.82f
            view.scaleY = 0.82f
            try {
                wm.updateViewLayout(view, params)
            } catch (_: Exception) {
            }
            view.animate().cancel()
            view.animate()
                .alpha(currentOverlayOpacity)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(OvershootInterpolator(1.15f))
                .start()
        }
    }

    private fun removeOverlay() {
        overlayRestoreJob?.cancel()
        overlayRestoreJob = null
        overlayIsTemporarilyHidden = false
        val view = overlayView ?: return
        overlayView = null
        overlayLayoutParams = null
        miniClockView = null
        overlayTimerText = null
        overlayAppText = null
        overlayDot = null
        currentOverlayIsCompact = null
        currentOverlayIsAero = null
        view.animate().cancel()
        if (view.isAttachedToWindow) {
            try {
                windowManager?.removeViewImmediate(view)
            } catch (_: Exception) {
                try {
                    windowManager?.removeView(view)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun exitToDeviceHomeScreen() {
        val handledByA11y = StillpointAccessibilityService.navigateToHome()
        if (!handledByA11y) {
            try {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                startActivity(homeIntent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onDestroy() {
        GrayscaleController.restoreIfAppliedByStillpoint(this)
        if (activeInstance === this) {
            activeInstance = null
        }
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        internal const val NOTIFICATION_ID = 4101
        internal const val FOCUS_ALERT_NOTIFICATION_ID = 4102
        internal const val BLOCKS_PAUSED_NOTIFICATION_ID = 4103
        internal const val FOCUS_MODE_NOTIFICATION_ID = 4104
        private const val GROUP_FOCUS_MODE = "stillpoint_group_focus"
        private const val GROUP_BLOCKS_PAUSED = "stillpoint_group_pause"
        private const val NOTIFICATION_REFRESH_INTERVAL_MS = 30_000L
        private const val LIVE_UPDATE_REFRESH_INTERVAL_MS = 5_000L
        private const val LAUNCH_GRACE_MS = 2500L
        const val OVERLAY_DOUBLE_TAP_HIDE_MS = 10_000L
        const val OVERLAY_DOUBLE_TAP_WINDOW_MS = 350L

        internal fun isDoubleTapWithinWindow(
            previousTapMs: Long,
            currentTapMs: Long,
            windowMs: Long = OVERLAY_DOUBLE_TAP_WINDOW_MS
        ): Boolean {
            if (previousTapMs <= 0L || currentTapMs < previousTapMs) return false
            return (currentTapMs - previousTapMs) <= windowMs
        }

        internal fun shouldHideOverlayAt(nowMs: Long, hiddenUntilMs: Long): Boolean {
            return hiddenUntilMs > 0L && nowMs < hiddenUntilMs
        }
        const val ACTION_START_SESSION = "com.example.action.START_SESSION"
        const val ACTION_END_SESSION = "com.example.action.END_SESSION"
        const val ACTION_APP_CLOSED = "com.example.action.APP_CLOSED"
        const val ACTION_START_MONITOR = "com.example.action.START_MONITOR"
        const val ACTION_STOP_MONITOR = "com.example.action.STOP_MONITOR"
        const val ACTION_START_FOCUS = "com.example.action.START_FOCUS"
        const val ACTION_END_FOCUS = "com.example.action.END_FOCUS"
        const val ACTION_SKIP_FOCUS_BREAK = "com.example.action.SKIP_FOCUS_BREAK"
        const val ACTION_SKIP_POMODORO_PHASE = "com.example.action.SKIP_POMODORO_PHASE"
        const val ACTION_RESUME_BLOCKS = "com.example.action.RESUME_BLOCKS"
        const val ACTION_REFRESH_BLOCKS_PAUSE = "com.example.action.REFRESH_BLOCKS_PAUSE"
        const val EXTRA_CLOSE_TO_HOME = "extra_close_to_home"

        @Volatile
        private var activeInstance: SessionTimerService? = null

        @Volatile
        private var lastPromptedPkgGlobal: String? = null

        @Volatile
        private var lastPromptedTimeGlobal: Long = 0L

        private val _liveSession = MutableStateFlow<LiveSessionState?>(null)
        val liveSession: StateFlow<LiveSessionState?> = _liveSession.asStateFlow()

        private val _liveFocusMode = MutableStateFlow<LiveFocusModeState?>(null)
        val liveFocusMode: StateFlow<LiveFocusModeState?> = _liveFocusMode.asStateFlow()

        fun clearPromptDebounce(packageName: String? = null) {
            if (packageName == null || packageName == lastPromptedPkgGlobal) {
                lastPromptedPkgGlobal = null
                lastPromptedTimeGlobal = 0L
            }
        }

        fun canDrawOverlays(context: Context): Boolean {
            return Settings.canDrawOverlays(context)
        }

        private fun startForegroundServiceSafely(context: Context, intent: Intent) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        private fun startServiceSafely(context: Context, intent: Intent) {
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun startFocusMode(context: Context) {
            val intent = Intent(context, SessionTimerService::class.java).apply {
                action = ACTION_START_FOCUS
            }
            startForegroundServiceSafely(context, intent)
        }

        fun endFocusMode(context: Context) {
            if (activeInstance == null) {
                _liveFocusMode.value = null
                return
            }
            val intent = Intent(context, SessionTimerService::class.java).apply {
                action = ACTION_END_FOCUS
            }
            startServiceSafely(context, intent)
        }

        fun skipFocusBreak(context: Context) {
            val intent = Intent(context, SessionTimerService::class.java).apply {
                action = ACTION_SKIP_FOCUS_BREAK
            }
            if (activeInstance != null) {
                startServiceSafely(context, intent)
            } else {
                startForegroundServiceSafely(context, intent)
            }
        }

        fun startSession(context: Context) {
            val intent = Intent(context, SessionTimerService::class.java).apply {
                action = ACTION_START_SESSION
            }
            startForegroundServiceSafely(context, intent)
        }

        fun endSession(context: Context) {
            val inst = activeInstance
            if (inst != null) {
                inst.handleEndSessionInternal(closeToHome = false)
                return
            }
            _liveSession.value = null
            val app = context.applicationContext as? StillpointApp ?: return
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.repository.finishActiveSession(completedNaturally = false)
                } catch (_: Exception) {
                }
            }
        }

        fun endSessionOnAppClosed(context: Context) {
            val inst = activeInstance
            if (inst != null) {
                inst.handleEndSessionInternal(closeToHome = false)
                return
            }
            _liveSession.value = null
            val app = context.applicationContext as? StillpointApp ?: return
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.repository.finishActiveSession(completedNaturally = false)
                } catch (_: Exception) {
                }
            }
        }

        fun isRunning(): Boolean = activeInstance != null

        fun startMonitorIfNeeded(context: Context) {
            val app = context.applicationContext as? StillpointApp
            if (app == null) {
                val intent = Intent(context, SessionTimerService::class.java).apply {
                    action = ACTION_START_MONITOR
                }
                startForegroundServiceSafely(context, intent)
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val active = app.container.prefs.getActiveSessionOnce()
                    val focus = app.container.prefs.getFocusModeOnce()
                    val settings = app.container.prefs.getSettingsOnce()
                    val needsForeground = active.isActive ||
                        focus.isActive ||
                        settings.isBlocksPausedAt() ||
                        (settings.shieldMonitoringEnabled && !StillpointAccessibilityService.isConnected.value)
                    if (needsForeground) {
                        val intent = Intent(context, SessionTimerService::class.java).apply {
                            action = ACTION_START_MONITOR
                        }
                        startForegroundServiceSafely(context, intent)
                    }
                } catch (_: Exception) {
                }
            }
        }

        fun refreshBlocksPause(context: Context) {
            val intent = Intent(context, SessionTimerService::class.java).apply {
                action = ACTION_REFRESH_BLOCKS_PAUSE
            }
            if (activeInstance != null) {
                startServiceSafely(context, intent)
            } else {
                startForegroundServiceSafely(context, intent)
            }
        }
    }
}
