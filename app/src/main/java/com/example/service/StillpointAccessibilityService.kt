package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.StillpointApp
import com.example.data.system.BlockReason
import com.example.data.system.GrayscaleController
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.RuleEvaluation
import com.example.data.system.WebsiteEvaluation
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class StillpointAccessibilityService : AccessibilityService() {

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)
    private val interceptMutex = Mutex()

    @Volatile
    private var lastInterceptedPkg: String? = null

    @Volatile
    private var lastInterceptedAt: Long = 0L

    @Volatile
    private var lastBlockedDomain: String? = null

    @Volatile
    private var lastBlockedDomainAt: Long = 0L

    @Volatile
    private var lastTrackedDomain: String? = null

    @Volatile
    private var lastTrackedDomainMinuteAt: Long = 0L

    @Volatile
    private var lastPassiveOpenPkg: String? = null

    @Volatile
    private var lastPassiveWebsiteDomain: String? = null

    @Volatile
    private var lastObservedBrowserDomain: String? = null

    @Volatile
    private var lastDomainCheckAt: Long = 0L

    @Volatile
    private var closingTabTargetPkg: String? = null

    @Volatile
    private var closingTabUntilMs: Long = 0L

    private var pendingBrowserCheckJob: Job? = null
    private var pendingYouTubeShortsCheckJob: Job? = null
    private var passiveLimitWatcherJob: Job? = null
    private var pendingSessionExitJob: Job? = null
    private var safetyNetWatcherJob: Job? = null

    @Volatile
    private var lastYouTubeShortsCheckAt: Long = 0L

    @Volatile
    private var lastYouTubeShortsVisible: Boolean = false

    @Volatile
    private var lastYouTubeShortsPassiveMinuteAt: Long = 0L

    @Volatile
    private var lastFgsStopDismissAtMs: Long = 0L

    @Volatile
    private var lastServiceReviveCheckAtMs: Long = 0L

    @Volatile
    private var launcherPackages: Set<String> = emptySet()

    @Volatile
    private var inputMethodPackages: Set<String> = emptySet()

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isConnected.value = true
        scope.launch {
            launcherPackages = resolveHomeLauncherPackages()
            inputMethodPackages = resolveInputMethodPackages()
            discoveredBrowserPackages = resolveInstalledBrowserPackages()
        }
        startSafetyNetWatcher()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val evt = event ?: return
        val isWindowsChanged = evt.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        val rawPkg = evt.packageName?.toString()
        val pkg = if (!rawPkg.isNullOrEmpty()) {
            rawPkg
        } else if (isWindowsChanged) {
            resolveActiveApplicationPackage() ?: return
        } else {
            return
        }

        val now = System.currentTimeMillis()
        if (pkg == SYSTEM_UI_PACKAGE) {
            if (evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                evt.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                isWindowsChanged
            ) {
                handleSystemUiStopStillpointGuard(evt, now)
            }
            return
        }

        // Ignore truly transient overlays (permission prompts, resolver, keyboards)
        if (pkg in TRANSIENT_IGNORED_PACKAGES || pkg in inputMethodPackages) {
            return
        }

        if (!SessionTimerService.isRunning() && now - lastServiceReviveCheckAtMs >= SERVICE_REVIVE_CHECK_MS) {
            lastServiceReviveCheckAtMs = now
            scope.launch { ensureSessionTimerServiceAliveIfNeeded() }
        }
        val eventClassName = evt.className?.toString()
        if (pkg == GEMINI_APP_PACKAGE) {
            lastGeminiTrampolineAtMs = now
            lastGoogleAssistantContextAtMs = now
            inGoogleAssistantOrGeminiSession = true
            lastObservedGoogleActivityClassName = null
        } else if (pkg == GOOGLE_LENS_APP_PACKAGE) {
            lastLensOrTranslateTrampolineAtMs = now
            lastLensOrTranslateContextAtMs = now
            inGoogleLensOrTranslateSession = true
            lastObservedGoogleActivityClassName = null
        } else if (pkg == GOOGLE_TRANSLATE_PACKAGE) {
            // Google Translate's camera/photo mode hands off directly into Lens hosted inside
            // com.google.android.googlequicksearchbox, so keep a fresh trampoline timestamp
            // while the user is actively interacting inside Google Translate.
            lastLensOrTranslateTrampolineAtMs = now
            if (inGoogleLensOrTranslateSession) {
                lastLensOrTranslateContextAtMs = now
            }
        } else if ((inGoogleAssistantOrGeminiSession || inGoogleLensOrTranslateSession) &&
            isCameraOrMediaPickerPackage(pkg)
        ) {
            // Keep Gemini/Assistant or Lens/Translate photo session alive while using Camera or Photo Picker
            if (inGoogleAssistantOrGeminiSession) {
                lastGeminiTrampolineAtMs = now
                lastGoogleAssistantContextAtMs = now
            }
            if (inGoogleLensOrTranslateSession) {
                lastLensOrTranslateTrampolineAtMs = now
                lastLensOrTranslateContextAtMs = now
            }
        } else if (pkg == GOOGLE_APP_PACKAGE &&
            evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            isLikelyActivityClassName(eventClassName)
        ) {
            lastObservedGoogleActivityClassName = eventClassName
        }

        // Exempt Google Assistant / Gemini Assistant / Google Lens / Google Translate photo mode /
        // Voice Interaction hosted inside the Google app package so invoking Gemini, Google Lens,
        // or Translate camera mode never triggers Google app's Mindful Pause, while normal Google Search always does.
        if (pkg == GOOGLE_APP_PACKAGE && isGoogleAssistantOrGeminiContext(eventClassName)) {
            return
        }

        if (closingTabTargetPkg != null && now < closingTabUntilMs) {
            return
        } else if (closingTabTargetPkg != null && now >= closingTabUntilMs) {
            closingTabTargetPkg = null
        }

        if (evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pkg == packageName &&
            !isStillpointOwnActivityClass(eventClassName)
        ) {
            // Ignore Still Point's own floating timer overlay (MiniCircularTimerView / LinearLayout)
            // so tapping, dragging, hiding, or restoring the overlay never ends an active session.
            return
        }

        if (evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pkg != packageName &&
            isClosingOrTransientEventClass(eventClassName)
        ) {
            return
        }

        if (evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && isBrowserPackage(pkg)) {
            lastObservedClassNameForBrowser = eventClassName
        }

        val activeWindowPkg = when {
            evt.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val resolvedTop = resolveActiveApplicationPackage()
                // Ignore trailing teardown/closing window events from a dying app (e.g. Chrome, Play Store, Google)
                // when Home Launcher or Still Point is already the active top window, or when pkg was just exited.
                // Never drop Custom Tab / browser launches transitioning over a non-launcher host app (e.g. Messages/Discord).
                val resolvedIsHomeOrSelf = resolvedTop in launcherPackages || resolvedTop == packageName
                if (resolvedTop != null && resolvedTop != pkg && pkg != packageName &&
                    (resolvedIsHomeOrSelf || isRecentlyExited(pkg))
                ) {
                    return
                }
                pkg
            }
            isWindowsChanged -> pkg
            pkg != lastForegroundPackage -> resolveActiveApplicationPackage()
            else -> null
        }
        val isForegroundTransition = shouldTreatEventAsForegroundTransition(
            eventType = evt.eventType,
            eventPkg = pkg,
            activeWindowPkg = activeWindowPkg,
            lastForegroundPkg = lastForegroundPackage
        )

        if (isForegroundTransition) {
            val prevFg = lastForegroundPackage
            lastForegroundPackage = pkg
            if (prevFg != pkg) {
                passiveLimitWatcherJob?.cancel()
                passiveLimitWatcherJob = null
                val exitedPassivePkg = if (lastPassiveOpenPkg != null &&
                    lastPassiveOpenPkg == prevFg &&
                    pkg != packageName
                ) {
                    prevFg
                } else {
                    null
                }
                if (pkg != lastPassiveOpenPkg) {
                    lastPassiveOpenPkg = null
                }
                if (exitedPassivePkg != null) {
                    val app = application as? StillpointApp
                    if (app != null) {
                        scope.launch {
                            runCatching {
                                app.container.repository.armReopenCooldownForPackage(exitedPassivePkg)
                            }
                        }
                    }
                }
                if (!isBrowserPackage(pkg)) {
                    val exitedPassiveWebsite = if (lastPassiveWebsiteDomain != null && pkg != packageName) {
                        lastPassiveWebsiteDomain
                    } else {
                        null
                    }
                    lastPassiveWebsiteDomain = null
                    lastObservedBrowserDomain = null
                    lastObservedClassNameForBrowser = null
                    if (exitedPassiveWebsite != null) {
                        val app = application as? StillpointApp
                        if (app != null) {
                            scope.launch {
                                runCatching {
                                    app.container.repository.armReopenCooldownForWebsite(exitedPassiveWebsite)
                                }
                            }
                        }
                    }
                }
                if (pkg != InstalledAppsProvider.YOUTUBE_PACKAGE) {
                    lastYouTubeShortsVisible = false
                    lastYouTubeShortsPassiveMinuteAt = 0L
                    pendingYouTubeShortsCheckJob?.cancel()
                    pendingYouTubeShortsCheckJob = null
                }
                // User exited a monitored app to Home or Still Point: mark post-exit settle window
                // so trailing close-animation events from Google/Play Store/Chrome cannot re-pop the gate.
                if (prevFg != null &&
                    prevFg != packageName &&
                    prevFg !in launcherPackages &&
                    prevFg != SETTINGS_PACKAGE &&
                    (pkg in launcherPackages || pkg == packageName)
                ) {
                    markRecentlyExited(prevFg)
                }
                if (pkg != packageName &&
                    pkg !in launcherPackages &&
                    pkg != SETTINGS_PACKAGE &&
                    !isBrowserPackage(pkg)
                ) {
                    lastNonBrowserForegroundPackage = pkg
                }
                if (inGoogleAssistantOrGeminiSession &&
                    pkg != GEMINI_APP_PACKAGE &&
                    pkg != GOOGLE_APP_PACKAGE &&
                    !isCameraOrMediaPickerPackage(pkg)
                ) {
                    // Leaving Gemini/Assistant to Home or another app: clear active session and trampoline
                    // window, keeping only a short close grace for trailing voice-assistant teardown events.
                    inGoogleAssistantOrGeminiSession = false
                    lastGeminiTrampolineAtMs = 0L
                    lastGoogleAssistantContextAtMs = now
                }
                if (pkg != GOOGLE_LENS_APP_PACKAGE &&
                    pkg != GOOGLE_TRANSLATE_PACKAGE &&
                    pkg != GOOGLE_APP_PACKAGE &&
                    !isCameraOrMediaPickerPackage(pkg)
                ) {
                    if (inGoogleLensOrTranslateSession) {
                        lastLensOrTranslateContextAtMs = now
                    }
                    inGoogleLensOrTranslateSession = false
                    lastLensOrTranslateTrampolineAtMs = 0L
                }
                if (pkg != GOOGLE_APP_PACKAGE && pkg != packageName) {
                    lastObservedGoogleActivityClassName = null
                }
            }
            val isStillpointMain = pkg == packageName && (
                eventClassName == MainActivity::class.java.name ||
                    (!MindfulGateActivity.isCurrentlyVisible() && evt.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                )
            if (!MindfulGateActivity.isCurrentlyVisible()) {
                if (pkg in launcherPackages || isStillpointMain) {
                    clearInterceptDebounceInternal(null)
                } else if (lastInterceptedPkg != null && lastInterceptedPkg != pkg && pkg != packageName) {
                    clearInterceptDebounceInternal(lastInterceptedPkg)
                }
            }

            val shouldCheckExit = pkg != packageName || isStillpointMain
            val shouldIntercept = pkg != packageName &&
                pkg !in launcherPackages &&
                pkg != SETTINGS_PACKAGE

            if (shouldCheckExit || shouldIntercept) {
                scope.launch {
                    if (shouldCheckExit) {
                        checkActiveSessionExit(pkg)
                    }
                    if (shouldIntercept) {
                        handleWindowStateChangedForApp(pkg)
                    } else {
                        GrayscaleController.setGrayscaleEnabled(this@StillpointAccessibilityService, false)
                    }
                }
            } else {
                scope.launch {
                    GrayscaleController.setGrayscaleEnabled(this@StillpointAccessibilityService, false)
                }
            }
            return
        }

        // Never intercept Still Point itself, Home launcher, or Android Settings
        if (pkg == packageName ||
            pkg in launcherPackages ||
            pkg == SETTINGS_PACKAGE
        ) {
            return
        }

        if (pkg == InstalledAppsProvider.YOUTUBE_PACKAGE) {
            val isYouTubeContentEvent = evt.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                evt.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
                evt.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
                evt.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED ||
                evt.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
                isWindowsChanged
            if (isYouTubeContentEvent) {
                scheduleYouTubeShortsCheck(now)
            }
        }

        val isBrowserOrWebEvent = evt.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            evt.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            evt.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
            evt.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            (evt.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && isBrowserPackage(pkg)) ||
            isWindowsChanged

        if (isBrowserOrWebEvent) {
            val isImmediate = now - lastDomainCheckAt >= DOMAIN_CHECK_DEBOUNCE_MS
            if (isImmediate) {
                lastDomainCheckAt = now
                pendingBrowserCheckJob?.cancel()
                pendingBrowserCheckJob = scope.launch {
                    if (closingTabTargetPkg == null) {
                        evaluateBrowserLocationNow(pkg)
                    }
                }
            } else {
                // Coalesce bursts instead of dropping so final post-navigation URL is always checked
                pendingBrowserCheckJob?.cancel()
                pendingBrowserCheckJob = scope.launch {
                    delay(DOMAIN_CHECK_DEBOUNCE_MS)
                    lastDomainCheckAt = System.currentTimeMillis()
                    if (closingTabTargetPkg == null) {
                        evaluateBrowserLocationNow(pkg)
                    }
                }
            }
        }
    }

    private fun scheduleYouTubeShortsCheck(now: Long) {
        val isImmediate = now - lastYouTubeShortsCheckAt >= YOUTUBE_SHORTS_CHECK_DEBOUNCE_MS
        if (isImmediate) {
            lastYouTubeShortsCheckAt = now
            pendingYouTubeShortsCheckJob?.cancel()
            pendingYouTubeShortsCheckJob = scope.launch {
                evaluateYouTubeShortsNow()
            }
        } else {
            pendingYouTubeShortsCheckJob?.cancel()
            pendingYouTubeShortsCheckJob = scope.launch {
                delay(YOUTUBE_SHORTS_CHECK_DEBOUNCE_MS)
                lastYouTubeShortsCheckAt = System.currentTimeMillis()
                evaluateYouTubeShortsNow()
            }
        }
    }

    private suspend fun syncGrayscaleForForeground(
        pkg: String?,
        activeBrowserDomain: String? = null
    ) {
        if (!GrayscaleController.hasWriteSecureSettingsPermission(this)) {
            return
        }
        if (pkg.isNullOrEmpty() ||
            pkg == packageName ||
            pkg in launcherPackages ||
            pkg == SETTINGS_PACKAGE ||
            MindfulGateActivity.isCurrentlyVisible()
        ) {
            GrayscaleController.setGrayscaleEnabled(this, false)
            return
        }
        val app = application as StillpointApp
        val repo = app.container.repository
        val shouldGrayscale = when {
            pkg == InstalledAppsProvider.YOUTUBE_PACKAGE && lastYouTubeShortsVisible -> {
                repo.shouldApplyGrayscaleForPackage(InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE) ||
                    repo.shouldApplyGrayscaleForPackage(InstalledAppsProvider.YOUTUBE_PACKAGE)
            }
            isBrowserPackage(pkg) -> {
                val domainToCheck = activeBrowserDomain ?: lastObservedBrowserDomain
                if (!domainToCheck.isNullOrBlank()) {
                    repo.shouldApplyGrayscaleForWebsite(domainToCheck, browserPackage = pkg)
                } else {
                    repo.shouldApplyGrayscaleForPackage(pkg)
                }
            }
            else -> {
                if (!activeBrowserDomain.isNullOrBlank()) {
                    repo.shouldApplyGrayscaleForWebsite(activeBrowserDomain, browserPackage = pkg)
                } else {
                    repo.shouldApplyGrayscaleForPackage(pkg)
                }
            }
        }
        GrayscaleController.setGrayscaleEnabled(this, shouldGrayscale)
    }

    private suspend fun handleWindowStateChangedForApp(pkg: String) {
        val app = application as StillpointApp
        val settings = app.container.prefs.getSettingsOnce()
        if (settings.isBlocksPausedAt()) {
            GrayscaleController.setGrayscaleEnabled(this, false)
            return
        }

        if (isBrowserPackage(pkg)) {
            if (isRecentlyExited(pkg)) {
                delay(POST_EXIT_CONFIRM_DELAY_MS)
                val settledTop = resolveActiveApplicationPackage()
                if ((settledTop != null && settledTop != pkg) ||
                    (lastForegroundPackage != null && lastForegroundPackage != pkg)
                ) {
                    GrayscaleController.setGrayscaleEnabled(this, false)
                    return
                }
            }
            lastDomainCheckAt = System.currentTimeMillis()
            pendingBrowserCheckJob?.cancel()
            val location = extractBrowserLocationAcrossWindows(pkg)
            if (location is BrowserLocation.Domain) {
                lastObservedBrowserDomain = location.rawUrl.trim()
                syncGrayscaleForForeground(pkg, activeBrowserDomain = location.rawUrl)
                val webEval = app.container.repository.evaluateWebsite(location.rawUrl)
                if (webEval != null) {
                    // Browser opened onto a managed/guarded website:
                    // only enforce hard blocks on the browser itself; otherwise let website gate handle it
                    // (prevents website + browser Mindful Pause infinite loop).
                    val appEval = app.container.repository.evaluatePackage(pkg)
                    val browserHardBlocked = appEval?.blockReason == BlockReason.FOCUS_MODE_ACTIVE ||
                        appEval?.blockReason == BlockReason.SCHEDULE_BLOCKED ||
                        appEval?.blockReason == BlockReason.MANUALLY_BLOCKED ||
                        appEval?.blockReason == BlockReason.DAILY_GOAL_REACHED
                    if (browserHardBlocked) {
                        checkAndInterceptApp(pkg, skipWebsiteDeferral = true)
                    } else {
                        handleBrowserLocation(location, browserPackage = pkg)
                    }
                    return
                }
            } else {
                if (location is BrowserLocation.NewOrBlankTab) {
                    lastObservedBrowserDomain = null
                }
                syncGrayscaleForForeground(pkg, activeBrowserDomain = null)
            }
            // Browser is not on a guarded website -> check browser app rule & handle location exit if needed
            if (location != null) {
                handleBrowserLocation(location, browserPackage = pkg)
            }
            val isEmbedded = isEmbeddedBrowserContext(pkg)
            val hostAppPkg = resolveHostAppForEmbeddedWeb(pkg, isEmbedded)
            checkAndInterceptApp(
                pkg = pkg,
                skipWebsiteDeferral = true,
                isEmbeddedWeb = isEmbedded,
                hostAppPackage = hostAppPkg
            )
            return
        }

        syncGrayscaleForForeground(pkg, activeBrowserDomain = null)
        checkAndInterceptApp(pkg, skipWebsiteDeferral = true)
        if (pkg == InstalledAppsProvider.YOUTUBE_PACKAGE) {
            evaluateYouTubeShortsNow()
            return
        }
        extractEmbeddedWebLocation(pkg)?.let { embedded ->
            handleBrowserLocation(
                location = embedded.location,
                browserPackage = embedded.browserPackage,
                forcedEmbeddedWeb = true,
                forcedHostAppPackage = embedded.hostAppPackage
            )
        }
    }

    private suspend fun evaluateYouTubeShortsNow() {
        if (closingTabTargetPkg != null && System.currentTimeMillis() < closingTabUntilMs) {
            return
        }
        val activeFg = resolveActiveApplicationPackage() ?: lastForegroundPackage
        if (activeFg != InstalledAppsProvider.YOUTUBE_PACKAGE) {
            lastYouTubeShortsVisible = false
            return
        }
        val roots = collectBrowserRoots(InstalledAppsProvider.YOUTUBE_PACKAGE).ifEmpty {
            listOfNotNull(safeRootInActiveWindow()?.takeIf {
                it.packageName?.toString() == InstalledAppsProvider.YOUTUBE_PACKAGE
            })
        }
        if (roots.isEmpty()) return

        val shortsVisible = isYouTubeShortsVisible(roots)
        lastYouTubeShortsVisible = shortsVisible
        syncGrayscaleForForeground(InstalledAppsProvider.YOUTUBE_PACKAGE, activeBrowserDomain = null)

        val shortsPkg = InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE
        val app = application as StillpointApp
        val settings = app.container.prefs.getSettingsOnce()
        if (shortsVisible) {
            if (settings.isBlocksPausedAt() || settings.isAppPausedAt(shortsPkg)) {
                return
            }
            checkAndInterceptApp(shortsPkg, skipWebsiteDeferral = true)
        } else {
            lastYouTubeShortsPassiveMinuteAt = 0L
            if (!MindfulGateActivity.isCurrentlyVisible()) {
                clearInterceptDebounceInternal(shortsPkg)
            }
            val active = app.container.prefs.getActiveSessionOnce()
            if (active.isActive &&
                active.packageName == shortsPkg &&
                System.currentTimeMillis() - active.startedAtMillis > LAUNCH_GRACE_MS
            ) {
                clearRecentlyAuthorized()
                app.container.repository.finishActiveSession(completedNaturally = false)
                SessionTimerService.endSessionOnAppClosed(this)
            }
        }
    }

    private fun isYouTubeShortsVisible(roots: List<AccessibilityNodeInfo>): Boolean {
        for (root in roots) {
            var visited = 0
            fun scan(node: AccessibilityNodeInfo, depth: Int): Boolean {
                if (depth > 18 || visited >= 220) return false
                visited++
                if (node.isVisibleToUser) {
                    val vid = node.viewIdResourceName.orEmpty()
                    val desc = node.contentDescription?.toString().orEmpty()
                    val txt = node.text?.toString().orEmpty()
                    if (isYouTubeShortsNodeHint(vid, desc, txt, node.isSelected)) {
                        return true
                    }
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    if (scan(child, depth + 1)) return true
                }
                return false
            }
            if (scan(root, 0)) return true
        }
        return false
    }

    private suspend fun performExitYouTubeShortsOrGoHome() {
        closingTabTargetPkg = InstalledAppsProvider.YOUTUBE_PACKAGE
        closingTabUntilMs = System.currentTimeMillis() + 2800L
        pendingYouTubeShortsCheckJob?.cancel()
        try {
            // Wait for MindfulGateActivity.finishAndRemoveTask() to expose YouTube
            var youtubeVisible = false
            for (attempt in 0 until 12) {
                val topPkg = safeRootInActiveWindow()?.packageName?.toString()
                if (topPkg == InstalledAppsProvider.YOUTUBE_PACKAGE) {
                    youtubeVisible = true
                    break
                }
                delay(70L)
            }
            if (youtubeVisible) {
                val roots = collectBrowserRoots(InstalledAppsProvider.YOUTUBE_PACKAGE).ifEmpty {
                    listOfNotNull(safeRootInActiveWindow())
                }
                var clickedHomeTab = false
                for (root in roots) {
                    val homeTab = findNodeRecursive(root, maxDepth = 16) { node ->
                        if (!node.isVisibleToUser) return@findNodeRecursive false
                        val desc = node.contentDescription?.toString()?.trim().orEmpty()
                        val txt = node.text?.toString()?.trim().orEmpty()
                        (desc.equals("Home", ignoreCase = true) || txt.equals("Home", ignoreCase = true)) &&
                            (node.isClickable || node.parent?.isClickable == true)
                    }
                    if (homeTab != null) {
                        val target = if (homeTab.isClickable) homeTab else homeTab.parent
                        if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
                            clickedHomeTab = true
                            break
                        }
                    }
                }
                if (!clickedHomeTab) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                // Wait briefly so YouTube finishes switching to its Home feed, then close YouTube to device Home.
                delay(320L)
            }
        } catch (_: Exception) {
        } finally {
            lastYouTubeShortsVisible = false
            GrayscaleController.restoreIfAppliedByStillpoint(this)
            try {
                performGlobalAction(GLOBAL_ACTION_HOME)
            } catch (_: Exception) {
            }
            delay(250L)
            closingTabTargetPkg = null
            closingTabUntilMs = 0L
        }
    }

    private data class EmbeddedWebMatch(
        val location: BrowserLocation,
        val browserPackage: String,
        val hostAppPackage: String
    )

    private suspend fun evaluateBrowserLocationNow(pkg: String) {
        if (isBrowserPackage(pkg)) {
            val location = try {
                extractBrowserLocationAcrossWindows(pkg)
            } catch (_: Exception) {
                null
            }
            if (location != null) {
                handleBrowserLocation(location, browserPackage = pkg)
            }
            return
        }
        val embedded = try {
            extractEmbeddedWebLocation(pkg)
        } catch (_: Exception) {
            null
        }
        if (embedded != null) {
            handleBrowserLocation(
                location = embedded.location,
                browserPackage = embedded.browserPackage,
                forcedEmbeddedWeb = true,
                forcedHostAppPackage = embedded.hostAppPackage
            )
        }
    }

    private fun hasVisibleBrowserWindow(): Boolean {
        return try {
            windows?.any { win ->
                val winPkg = win.root?.packageName?.toString().orEmpty()
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION && isBrowserPackage(winPkg)
            } == true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun checkActiveSessionExit(currentForegroundPkg: String) {
        val app = application as StillpointApp
        val active = app.container.prefs.getActiveSessionOnce()
        if (!active.isActive) {
            pendingSessionExitJob?.cancel()
            pendingSessionExitJob = null
            return
        }

        val leftTargetApp = if (active.isWebsiteSession) {
            currentForegroundPkg != active.packageName &&
                !isBrowserPackage(currentForegroundPkg) &&
                !hasVisibleBrowserWindow()
        } else if (InstalledAppsProvider.isYouTubeShortsPackage(active.packageName)) {
            currentForegroundPkg != InstalledAppsProvider.YOUTUBE_PACKAGE
        } else if (isBrowserPackage(active.packageName)) {
            currentForegroundPkg != active.packageName && !hasVisibleBrowserWindow()
        } else {
            currentForegroundPkg != active.packageName
        }

        if (!leftTargetApp) {
            pendingSessionExitJob?.cancel()
            pendingSessionExitJob = null
            return
        }

        val elapsedSinceStart = System.currentTimeMillis() - active.startedAtMillis
        if (elapsedSinceStart <= LAUNCH_GRACE_MS) {
            val remainingGraceMs = (LAUNCH_GRACE_MS - elapsedSinceStart + 150L).coerceAtLeast(150L)
            pendingSessionExitJob?.cancel()
            pendingSessionExitJob = scope.launch {
                delay(remainingGraceMs)
                val latestFg = resolveActiveApplicationPackage() ?: lastForegroundPackage ?: return@launch
                checkActiveSessionExit(latestFg)
            }
            return
        }

        pendingSessionExitJob?.cancel()
        pendingSessionExitJob = null
        markRecentlyExited(active.packageName)
        clearRecentlyAuthorized()
        app.container.repository.finishActiveSession(completedNaturally = false)
        SessionTimerService.endSessionOnAppClosed(this)
    }

    private fun clearInterceptDebounceInternal(targetPackage: String? = null) {
        if (targetPackage == null || lastInterceptedPkg == targetPackage) {
            lastInterceptedPkg = null
            lastInterceptedAt = 0L
        }
        if (targetPackage == null) {
            lastBlockedDomain = null
            lastBlockedDomainAt = 0L
        }
    }

    private suspend fun checkAndInterceptApp(
        pkg: String,
        skipWebsiteDeferral: Boolean = false,
        isEmbeddedWeb: Boolean = false,
        hostAppPackage: String = ""
    ) {
        // Guard against ghost/teardown window events when closing Google, Play Store, Chrome, etc.
        if (isRecentlyExited(pkg)) {
            delay(POST_EXIT_CONFIRM_DELAY_MS)
            val settledTop = resolveActiveApplicationPackage()
            val expectedHost = InstalledAppsProvider.hostPackageOf(pkg)
            if ((settledTop != null && settledTop != expectedHost) ||
                (lastForegroundPackage != null && lastForegroundPackage != expectedHost)
            ) {
                return
            }
        }
        if (pkg == GOOGLE_APP_PACKAGE && isGoogleAssistantOrGeminiContext(null)) {
            return
        }

        interceptMutex.withLock {
            val app = application as StillpointApp
            val settings = app.container.prefs.getSettingsOnce()
            if (settings.isBlocksPausedAt() || settings.isAppPausedAt(pkg)) {
                return
            }
            val eval = app.container.repository.evaluatePackage(pkg) ?: return
            if (settings.isGroupPausedAt(eval.rule.groupId)) {
                return
            }

            val isHardBlock = eval.blockReason == BlockReason.FOCUS_MODE_ACTIVE ||
                eval.blockReason == BlockReason.SCHEDULE_BLOCKED ||
                eval.blockReason == BlockReason.MANUALLY_BLOCKED ||
                eval.blockReason == BlockReason.DAILY_GOAL_REACHED

            val shouldLaunchGate = shouldLaunchMindfulGateForApp(
                eval = eval,
                shieldEnabled = settings.shieldMonitoringEnabled,
                globalMindfulPauseEnabled = settings.mindfulPauseGloballyEnabled
            )
            if (!shouldLaunchGate) {
                val passiveLimitsApply = eval.limitsActiveNow &&
                    settings.shieldMonitoringEnabled &&
                    eval.rule.isEnabled &&
                    eval.blockReason == null &&
                    (!eval.rule.mindfulPauseEnabled || !settings.mindfulPauseGloballyEnabled)
                if (passiveLimitsApply) {
                    if (lastPassiveOpenPkg != pkg) {
                        lastPassiveOpenPkg = pkg
                        app.container.repository.recordPassiveAppOpen(pkg, eval.rule.appName)
                    }
                    startPassiveLimitWatcher(pkg)
                }
                return
            }

            val activeSession = app.container.prefs.getActiveSessionOnce()
            if (!isHardBlock && activeSession.isActive) {
                if (!activeSession.isWebsiteSession && activeSession.packageName == pkg) {
                    return
                }
                // While an authorized website session is active inside this browser, never re-intercept the browser app
                if (activeSession.isWebsiteSession && (activeSession.packageName == pkg || isBrowserPackage(pkg))) {
                    return
                }
            }

            if (!isHardBlock && isRecentlyAuthorized(pkg)) {
                return
            }

            if (!skipWebsiteDeferral && !isHardBlock && isBrowserPackage(pkg)) {
                val location = extractBrowserLocationAcrossWindows(pkg)
                if (location is BrowserLocation.Domain && app.container.repository.evaluateWebsite(location.rawUrl) != null) {
                    return
                }
            }

            // Final foreground sanity check right before launching gate (catches closing races during async DB reads)
            val expectedHostPkg = InstalledAppsProvider.hostPackageOf(pkg)
            val topNow = resolveActiveApplicationPackage()
            if (topNow != null && topNow != expectedHostPkg &&
                (topNow in launcherPackages || topNow == packageName)
            ) {
                return
            }
            if (pkg == GOOGLE_APP_PACKAGE && isGoogleAssistantOrGeminiContext(null)) {
                return
            }

            if (MindfulGateActivity.isShowingGateFor(packageName = pkg, mode = MindfulGateActivity.MODE_INTERCEPT)) {
                return
            }

            val now = System.currentTimeMillis()
            if (pkg == lastInterceptedPkg && now - lastInterceptedAt < INTERCEPT_DEBOUNCE_MS) {
                return
            }
            val gateIntent = MindfulGateActivity.createIntent(
                context = this,
                packageName = pkg,
                mode = MindfulGateActivity.MODE_INTERCEPT,
                isEmbeddedWeb = isEmbeddedWeb,
                hostAppPackage = hostAppPackage
            )
            try {
                startActivity(gateIntent)
                lastInterceptedPkg = pkg
                lastInterceptedAt = now
            } catch (_: Exception) {
                lastInterceptedPkg = null
                lastInterceptedAt = 0L
            }
        }
    }

    private fun startPassiveLimitWatcher(pkg: String) {
        passiveLimitWatcherJob?.cancel()
        val isShorts = InstalledAppsProvider.isYouTubeShortsPackage(pkg)
        if (isShorts && lastYouTubeShortsPassiveMinuteAt == 0L) {
            lastYouTubeShortsPassiveMinuteAt = System.currentTimeMillis()
        }
        passiveLimitWatcherJob = scope.launch {
            val app = application as StillpointApp
            val repo = app.container.repository
            while (isActive) {
                val stillForeground = if (isShorts) {
                    lastForegroundPackage == InstalledAppsProvider.YOUTUBE_PACKAGE && lastYouTubeShortsVisible
                } else {
                    lastForegroundPackage == pkg
                }
                if (!stillForeground) break
                delay(PASSIVE_LIMIT_POLL_MS)
                val stillForegroundAfter = if (isShorts) {
                    lastForegroundPackage == InstalledAppsProvider.YOUTUBE_PACKAGE && lastYouTubeShortsVisible
                } else {
                    lastForegroundPackage == pkg
                }
                if (!stillForegroundAfter) break
                val settings = app.container.prefs.getSettingsOnce()
                if (settings.isBlocksPausedAt() || settings.isAppPausedAt(pkg) || !settings.shieldMonitoringEnabled) break
                if (isShorts) {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastYouTubeShortsPassiveMinuteAt >= 60_000L) {
                        lastYouTubeShortsPassiveMinuteAt = nowMs
                        repo.recordPassiveAppMinute(pkg)
                    }
                } else {
                    repo.syncTodayUsageForRulesIfPermitted(force = true)
                }
                val reEval = repo.evaluatePackage(pkg) ?: break
                if (settings.isGroupPausedAt(reEval.rule.groupId)) break
                if (reEval.blockReason != null) {
                    checkAndInterceptApp(pkg, skipWebsiteDeferral = true)
                    break
                }
            }
        }
    }

    private fun isGoogleAssistantOrGeminiContext(eventClassName: String?): Boolean {
        val now = System.currentTimeMillis()
        val activityClass = eventClassName?.takeIf { isLikelyActivityClassName(it) }
            ?: lastObservedGoogleActivityClassName

        // 1. Google Lens / Translate Photo Mode / Camera hosted inside com.google.android.googlequicksearchbox
        //    is ALWAYS exempt from Google app limits (whether launched directly, from Google Lens,
        //    from Google Translate photo mode, or from Gemini).
        if (isGoogleCameraOrLensClassName(eventClassName) ||
            isGoogleCameraOrLensClassName(activityClass)
        ) {
            inGoogleLensOrTranslateSession = true
            lastLensOrTranslateContextAtMs = now
            lastLensOrTranslateTrampolineAtMs = now
            if (inGoogleAssistantOrGeminiSession ||
                (now - lastGeminiTrampolineAtMs <= GEMINI_TRAMPOLINE_WINDOW_MS)
            ) {
                inGoogleAssistantOrGeminiSession = true
                lastGoogleAssistantContextAtMs = now
                lastGeminiTrampolineAtMs = now
            }
            return true
        }

        // 2. Google Assistant / Gemini activity classes
        if (isGoogleAssistantOrGeminiClassName(eventClassName) ||
            isGoogleAssistantOrGeminiClassName(activityClass)
        ) {
            inGoogleAssistantOrGeminiSession = true
            lastGoogleAssistantContextAtMs = now
            lastGeminiTrampolineAtMs = now
            return true
        }

        // Helper lambdas to inspect active Google window / node tree lazily
        val activeRoot = safeRootInActiveWindow()
        val rootIsGoogle = activeRoot != null &&
            activeRoot.packageName?.toString() == GOOGLE_APP_PACKAGE

        // 3. Regular Google Search / Discover Activity explicitly opened -> never exempt unless
        //    Google Lens or Translate photo mode is actually hosted inside that container activity.
        if (isRegularGoogleSearchClassName(activityClass)) {
            val hasLensUi = rootIsGoogle && subtreeHasLensOrTranslateCameraHints(activeRoot!!)
            val launchedFromLensOrTranslate =
                (now - lastLensOrTranslateTrampolineAtMs <= LENS_OR_TRANSLATE_TRAMPOLINE_WINDOW_MS) &&
                    !(rootIsGoogle && subtreeHasRegularGoogleSearchMarkers(activeRoot!!))
            if (hasLensUi || launchedFromLensOrTranslate) {
                inGoogleLensOrTranslateSession = true
                lastLensOrTranslateContextAtMs = now
                return true
            }
            inGoogleAssistantOrGeminiSession = false
            lastGoogleAssistantContextAtMs = 0L
            lastGeminiTrampolineAtMs = 0L
            inGoogleLensOrTranslateSession = false
            lastLensOrTranslateContextAtMs = 0L
            lastLensOrTranslateTrampolineAtMs = 0L
            return false
        }

        // 4. Active Google Lens / Translate Photo Mode session: keep exempt until regular Google Search appears.
        if (inGoogleLensOrTranslateSession) {
            val hasLensUi = rootIsGoogle && subtreeHasLensOrTranslateCameraHints(activeRoot!!)
            val hasRegularGoogleUi = rootIsGoogle && subtreeHasRegularGoogleSearchMarkers(activeRoot!!)
            if (hasRegularGoogleUi && !hasLensUi) {
                inGoogleLensOrTranslateSession = false
                lastLensOrTranslateContextAtMs = 0L
                lastLensOrTranslateTrampolineAtMs = 0L
            } else {
                lastLensOrTranslateContextAtMs = now
                return true
            }
        }

        // 5. Recent Google Lens / Google Translate photo mode handoff or close grace window
        val inLensOrTranslateTrampoline = now - lastLensOrTranslateTrampolineAtMs <= LENS_OR_TRANSLATE_TRAMPOLINE_WINDOW_MS
        val inLensCloseGrace = now - lastLensOrTranslateContextAtMs <= LENS_CLOSE_GRACE_MS
        if (inLensOrTranslateTrampoline || inLensCloseGrace) {
            val hasLensUi = rootIsGoogle && subtreeHasLensOrTranslateCameraHints(activeRoot!!)
            val hasRegularGoogleUi = rootIsGoogle && subtreeHasRegularGoogleSearchMarkers(activeRoot!!)
            if (hasLensUi || !hasRegularGoogleUi) {
                if (inLensOrTranslateTrampoline) {
                    inGoogleLensOrTranslateSession = true
                    lastLensOrTranslateContextAtMs = now
                }
                return true
            }
            lastLensOrTranslateTrampolineAtMs = 0L
            lastLensOrTranslateContextAtMs = 0L
        }

        // 6. Active Gemini / Voice Assistant session
        if (inGoogleAssistantOrGeminiSession) {
            lastGoogleAssistantContextAtMs = now
            return true
        }

        if (now - lastGoogleAssistantContextAtMs <= ASSISTANT_CLOSE_GRACE_MS ||
            now - lastGeminiTrampolineAtMs <= GEMINI_TRAMPOLINE_WINDOW_MS
        ) {
            val hasRegularGoogleUi = rootIsGoogle && subtreeHasRegularGoogleSearchMarkers(activeRoot!!)
            if (!hasRegularGoogleUi) {
                return true
            }
            lastGoogleAssistantContextAtMs = 0L
            lastGeminiTrampolineAtMs = 0L
        }

        try {
            val activeGoogleWindows = windows?.filter { win ->
                (win.isActive || win.isFocused) &&
                    win.root?.packageName?.toString() == GOOGLE_APP_PACKAGE
            }.orEmpty()
            var hasRegularAppWindow = false
            var hasAssistantSystemOverlay = false
            for (win in activeGoogleWindows) {
                val title = win.title?.toString()?.lowercase().orEmpty()
                if (title.contains("lens") || title.contains("translate")) {
                    inGoogleLensOrTranslateSession = true
                    lastLensOrTranslateContextAtMs = now
                    return true
                }
                if (title.contains("gemini") || title.contains("assistant")) {
                    inGoogleAssistantOrGeminiSession = true
                    lastGoogleAssistantContextAtMs = now
                    return true
                }
                if (win.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    hasRegularAppWindow = true
                } else if (win.type == AccessibilityWindowInfo.TYPE_SYSTEM ||
                    win.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
                ) {
                    hasAssistantSystemOverlay = true
                }
            }
            if (hasAssistantSystemOverlay && !hasRegularAppWindow) {
                inGoogleAssistantOrGeminiSession = true
                lastGoogleAssistantContextAtMs = now
                return true
            }

            if (rootIsGoogle) {
                val root = activeRoot!!
                if (subtreeHasLensOrTranslateCameraHints(root)) {
                    inGoogleLensOrTranslateSession = true
                    lastLensOrTranslateContextAtMs = now
                    return true
                }
                if (subtreeHasRegularGoogleSearchMarkers(root)) {
                    return false
                }
                if (subtreeHasGeminiOrAssistantHints(root)) {
                    inGoogleAssistantOrGeminiSession = true
                    lastGoogleAssistantContextAtMs = now
                    return true
                }
            }
        } catch (_: Exception) {
        }
        return false
    }

    private fun isEmbeddedBrowserContext(browserPackage: String): Boolean {
        if (browserPackage.isEmpty()) return false
        if (!isBrowserPackage(browserPackage)) return true
        if (isCustomTabClassName(lastObservedClassNameForBrowser)) return true
        val roots = collectBrowserRoots(browserPackage)
        return roots.isNotEmpty() && findCustomTabCloseButton(roots, browserPackage) != null
    }

    private fun resolveHostAppForEmbeddedWeb(browserPackage: String, isEmbedded: Boolean): String {
        if (!isEmbedded) return ""
        if (!isBrowserPackage(browserPackage)) return browserPackage
        val candidate = lastNonBrowserForegroundPackage.orEmpty()
        return if (candidate.isNotEmpty() && candidate != packageName && candidate !in launcherPackages) {
            candidate
        } else {
            ""
        }
    }

    private fun subtreeHasRegularGoogleSearchMarkers(root: AccessibilityNodeInfo): Boolean {
        var visited = 0
        fun scan(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 6 || visited >= 60) return false
            visited++
            val vid = node.viewIdResourceName?.lowercase().orEmpty()
            if (GOOGLE_REGULAR_SEARCH_VIEW_ID_HINTS.any { vid.contains(it) }) {
                return true
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (scan(child, depth + 1)) return true
            }
            return false
        }
        return scan(root, 0)
    }

    private fun subtreeHasLensOrTranslateCameraHints(root: AccessibilityNodeInfo): Boolean {
        var visited = 0
        fun scan(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 6 || visited >= 70) return false
            visited++
            val vid = node.viewIdResourceName?.lowercase().orEmpty()
            if (GOOGLE_LENS_VIEW_ID_HINTS.any { vid.contains(it) }) {
                return true
            }
            val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
            val txt = node.text?.toString()?.lowercase()?.trim().orEmpty()
            if (GOOGLE_LENS_TEXT_HINTS.any { hint ->
                    desc == hint || desc.startsWith(hint) || txt == hint || txt.startsWith(hint)
                }
            ) {
                return true
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (scan(child, depth + 1)) return true
            }
            return false
        }
        return scan(root, 0)
    }

    private fun subtreeHasGeminiOrAssistantHints(root: AccessibilityNodeInfo): Boolean {
        var visited = 0
        fun scan(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 6 || visited >= 60) return false
            visited++
            val vid = node.viewIdResourceName?.lowercase().orEmpty()
            if (GOOGLE_ASSISTANT_VIEW_ID_HINTS.any { vid.contains(it) }) {
                return true
            }
            val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
            val txt = node.text?.toString()?.lowercase()?.trim().orEmpty()
            if (GOOGLE_ASSISTANT_TEXT_HINTS.any { hint ->
                    desc == hint || desc.startsWith(hint) || txt == hint || txt.startsWith(hint)
                }
            ) {
                return true
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (scan(child, depth + 1)) return true
            }
            return false
        }
        return scan(root, 0)
    }

    private suspend fun handleBrowserLocation(
        location: BrowserLocation,
        browserPackage: String,
        forcedEmbeddedWeb: Boolean = false,
        forcedHostAppPackage: String = ""
    ) {
        val app = application as StillpointApp
        val repo = app.container.repository
        val settings = app.container.prefs.getSettingsOnce()
        if (settings.isBlocksPausedAt()) {
            GrayscaleController.setGrayscaleEnabled(this, false)
            return
        }
        val activeSession = app.container.prefs.getActiveSessionOnce()

        if (location is BrowserLocation.NewOrBlankTab) {
            val prevPassiveDomain = lastPassiveWebsiteDomain
            lastPassiveWebsiteDomain = null
            lastObservedBrowserDomain = null
            if (prevPassiveDomain != null) {
                repo.armReopenCooldownForWebsite(prevPassiveDomain)
            }
            syncGrayscaleForForeground(browserPackage, activeBrowserDomain = null)
            if (activeSession.isActive && activeSession.isWebsiteSession &&
                System.currentTimeMillis() - activeSession.startedAtMillis > WEBSITE_SWITCH_GRACE_MS
            ) {
                repo.finishActiveSession(completedNaturally = false)
                SessionTimerService.endSessionOnAppClosed(this)
                clearInterceptDebounceInternal(browserPackage)
                val topNow = resolveActiveApplicationPackage()
                if (isBrowserPackage(browserPackage) &&
                    !isEmbeddedBrowserContext(browserPackage) &&
                    !isRecentlyExited(browserPackage) &&
                    (topNow == null || topNow == browserPackage)
                ) {
                    checkAndInterceptApp(browserPackage, skipWebsiteDeferral = true)
                }
            }
            return
        }

        val trimmed = (location as BrowserLocation.Domain).rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ") || !trimmed.contains(".")) return

        lastObservedBrowserDomain = trimmed
        syncGrayscaleForForeground(browserPackage, activeBrowserDomain = trimmed)
        val eval = repo.evaluateWebsite(trimmed)

        if (eval == null) {
            val prevPassiveDomain = lastPassiveWebsiteDomain
            lastPassiveWebsiteDomain = null
            if (prevPassiveDomain != null) {
                repo.armReopenCooldownForWebsite(prevPassiveDomain)
            }
            // User navigated away from the guarded website to an unguarded site:
            // end the website session & re-check browser app Mindful Pause!
            if (activeSession.isActive && activeSession.isWebsiteSession &&
                System.currentTimeMillis() - activeSession.startedAtMillis > WEBSITE_SWITCH_GRACE_MS
            ) {
                val clean = repo.normalizeDomain(trimmed)
                val stillOnTarget = clean.isNotEmpty() && isSameDomain(clean, activeSession.targetDomain)
                if (!stillOnTarget) {
                    repo.finishActiveSession(completedNaturally = false)
                    SessionTimerService.endSessionOnAppClosed(this)
                    clearInterceptDebounceInternal(browserPackage)
                    val topNow = resolveActiveApplicationPackage()
                    if (isBrowserPackage(browserPackage) &&
                        !isEmbeddedBrowserContext(browserPackage) &&
                        !isRecentlyExited(browserPackage) &&
                        (topNow == null || topNow == browserPackage)
                    ) {
                        checkAndInterceptApp(browserPackage, skipWebsiteDeferral = true)
                    }
                }
            }
            return
        }

        if (settings.isGroupPausedAt(eval.site.groupId)) {
            return
        }

        val matchedDomain = eval.site.domain
        val isHardBlock = eval.blockReason == BlockReason.FOCUS_MODE_ACTIVE ||
            eval.blockReason == BlockReason.SCHEDULE_BLOCKED ||
            eval.blockReason == BlockReason.MANUALLY_BLOCKED ||
            eval.blockReason == BlockReason.DAILY_GOAL_REACHED
        val isEmbeddedWeb = forcedEmbeddedWeb || isEmbeddedBrowserContext(browserPackage)
        val hostAppPkg = forcedHostAppPackage.ifEmpty {
            resolveHostAppForEmbeddedWeb(browserPackage, isEmbeddedWeb)
        }

        if (eval.blockReason != null) {
            if (activeSession.isActive && activeSession.isWebsiteSession) {
                SessionTimerService.endSessionOnAppClosed(this)
            }
            if (MindfulGateActivity.isShowingGateFor(domain = matchedDomain, mode = MindfulGateActivity.MODE_INTERCEPT)) {
                return
            }
            val now = System.currentTimeMillis()
            if (matchedDomain == lastBlockedDomain && now - lastBlockedDomainAt < DOMAIN_DEBOUNCE_MS) {
                return
            }
            lastBlockedDomain = matchedDomain
            lastBlockedDomainAt = now

            repo.recordBlockedWebsiteHit(matchedDomain)
            val blockedIntent = MindfulGateActivity.createWebsiteInterceptIntent(
                context = this,
                domain = matchedDomain,
                browserPackage = browserPackage,
                isEmbeddedWeb = isEmbeddedWeb,
                hostAppPackage = hostAppPkg
            )
            try {
                startActivity(blockedIntent)
            } catch (_: Exception) {
            }
            return
        }

        // If user currently has an authorized timed session for this domain, allow browsing
        if (activeSession.isActive && activeSession.isWebsiteSession &&
            isSameDomain(matchedDomain, activeSession.targetDomain)
        ) {
            return
        }

        if (!isHardBlock && isRecentlyAuthorized(browserPackage, matchedDomain)) {
            return
        }

        // Switched from another website session to a different managed website -> close previous session first
        val leftPreviousWebsiteSession = activeSession.isActive && activeSession.isWebsiteSession &&
            System.currentTimeMillis() - activeSession.startedAtMillis > WEBSITE_SWITCH_GRACE_MS
        if (leftPreviousWebsiteSession) {
            repo.finishActiveSession(completedNaturally = false)
            SessionTimerService.endSessionOnAppClosed(this)
        }

        val needsMindfulGate = shouldLaunchMindfulGateForWebsite(
            eval = eval,
            shieldEnabled = settings.shieldMonitoringEnabled,
            globalMindfulPauseEnabled = settings.mindfulPauseGloballyEnabled
        )

        if (needsMindfulGate && !isHardBlock) {
            if (MindfulGateActivity.isShowingGateFor(domain = matchedDomain, mode = MindfulGateActivity.MODE_INTERCEPT)) {
                return
            }
            val now = System.currentTimeMillis()
            if (matchedDomain == lastBlockedDomain && now - lastBlockedDomainAt < DOMAIN_DEBOUNCE_MS) {
                return
            }
            lastBlockedDomain = matchedDomain
            lastBlockedDomainAt = now

            val gateIntent = MindfulGateActivity.createWebsiteInterceptIntent(
                context = this,
                domain = matchedDomain,
                browserPackage = browserPackage,
                isEmbeddedWeb = isEmbeddedWeb,
                hostAppPackage = hostAppPkg
            )
            try {
                startActivity(gateIntent)
            } catch (_: Exception) {
            }
            return
        }

        if (leftPreviousWebsiteSession && isBrowserPackage(browserPackage) && !isEmbeddedWeb) {
            clearInterceptDebounceInternal(browserPackage)
            checkAndInterceptApp(browserPackage, skipWebsiteDeferral = true)
            return
        }

        // Mindful pause is OFF for this website (or globally), so passively track opens and active browse minutes
        // and immediately enforce when daily time limit, group limit, or max opens is crossed.
        if (eval.limitsActiveNow && settings.shieldMonitoringEnabled && eval.site.isEnabled) {
            if (lastPassiveWebsiteDomain != matchedDomain) {
                val prevPassiveDomain = lastPassiveWebsiteDomain
                if (prevPassiveDomain != null) {
                    repo.armReopenCooldownForWebsite(prevPassiveDomain)
                }
                lastPassiveWebsiteDomain = matchedDomain
                repo.recordPassiveWebsiteOpen(matchedDomain)
            }
            if (eval.site.individualLimitMinutes > 0 || eval.group != null) {
                val now = System.currentTimeMillis()
                val clean = repo.normalizeDomain(trimmed)
                if (clean.isNotEmpty() &&
                    (clean != lastTrackedDomain || now - lastTrackedDomainMinuteAt >= 60_000L)
                ) {
                    lastTrackedDomain = clean
                    lastTrackedDomainMinuteAt = now
                    repo.recordWebsiteBrowseMinute(clean)
                    val refreshed = repo.evaluateWebsite(matchedDomain)
                    if (refreshed?.blockReason != null &&
                        !MindfulGateActivity.isShowingGateFor(domain = matchedDomain, mode = MindfulGateActivity.MODE_INTERCEPT)
                    ) {
                        lastBlockedDomain = matchedDomain
                        lastBlockedDomainAt = now
                        val blockedIntent = MindfulGateActivity.createWebsiteInterceptIntent(
                            context = this,
                            domain = matchedDomain,
                            browserPackage = browserPackage,
                            isEmbeddedWeb = isEmbeddedWeb,
                            hostAppPackage = hostAppPkg
                        )
                        try {
                            startActivity(blockedIntent)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    private fun safeRootInActiveWindow(): AccessibilityNodeInfo? {
        return try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun performCloseBrowserTabAndGoHome(browserPackage: String, domain: String) {
        closingTabTargetPkg = browserPackage
        closingTabUntilMs = System.currentTimeMillis() + 3000L
        pendingBrowserCheckJob?.cancel()

        try {
            // Wait for MindfulGateActivity.finish() (or floating overlay click) to expose the browser window
            var browserVisible = false
            for (attempt in 0 until 12) {
                val topPkg = safeRootInActiveWindow()?.packageName?.toString()
                if (topPkg == browserPackage || (browserPackage.isEmpty() && topPkg != null && isBrowserPackage(topPkg))) {
                    browserVisible = true
                    break
                }
                delay(70L)
            }

            val resolvedBrowserPkg = browserPackage.ifEmpty {
                safeRootInActiveWindow()?.packageName?.toString().orEmpty()
            }

            if (browserVisible && resolvedBrowserPkg.isNotEmpty()) {
                val roots = collectBrowserRoots(resolvedBrowserPkg)

                // 1. Single-tab privacy browsers (Firefox Focus / Klar) with an Erase button
                val eraseBtn = findSingleTabEraseButton(roots, resolvedBrowserPkg)
                if (eraseBtn != null) {
                    performClickableAction(eraseBtn)
                    delay(180L)
                } else {
                    // 2. Custom Tabs toolbar close button (no tab switcher present)
                    val customTabClose = findCustomTabCloseButton(roots, resolvedBrowserPkg)
                    if (customTabClose != null) {
                        performClickableAction(customTabClose)
                        delay(180L)
                    } else {
                        // 3. Standard tabbed browsers (Chrome, Firefox, Brave, Edge, Samsung, Opera, Vivaldi, DuckDuckGo, etc.)
                        val activePageTitle = extractActiveBrowserPageTitle(roots, resolvedBrowserPkg)
                        val tabSwitcherBtn = findTabSwitcherButton(roots, resolvedBrowserPkg)
                        var closedSingleTab = false

                        if (tabSwitcherBtn != null) {
                            // 3a. Preferred fast & exact path (Chrome & Chromium browsers):
                            // Long-press the tab switcher button to open the active-tab context menu -> tap "Close tab".
                            // This closes ONLY the currently active blocked tab regardless of tab order.
                            if (performLongClickableAction(tabSwitcherBtn)) {
                                var sawContextMenu = false
                                for (attempt in 0 until 5) {
                                    delay(75L)
                                    val menuRoots = collectBrowserRoots(resolvedBrowserPkg)
                                    val closeActiveItem = findCloseActiveTabMenuItem(menuRoots)
                                    if (closeActiveItem != null) {
                                        if (performClickableAction(closeActiveItem)) {
                                            closedSingleTab = true
                                            delay(180L)
                                        }
                                        break
                                    }
                                    if (hasNewTabMenuItem(menuRoots)) {
                                        sawContextMenu = true
                                    }
                                }
                                if (!closedSingleTab && sawContextMenu) {
                                    // Dismiss the long-press menu cleanly before trying the tab grid
                                    performGlobalAction(GLOBAL_ACTION_BACK)
                                    delay(120L)
                                }
                            }

                            // 3b. Tab switcher grid/tray fallback: match by domain, page title, or selected tab state.
                            // NEVER blindly click Tab #0 if no tab matches!
                            if (!closedSingleTab) {
                                val freshRoots = collectBrowserRoots(resolvedBrowserPkg)
                                val freshTabBtn = findTabSwitcherButton(freshRoots, resolvedBrowserPkg) ?: tabSwitcherBtn
                                performClickableAction(freshTabBtn)
                                for (attempt in 0 until 10) {
                                    delay(90L)
                                    val updatedRoots = collectBrowserRoots(resolvedBrowserPkg)
                                    val closeBtn = findTabCloseButton(updatedRoots, domain, activePageTitle)
                                    if (closeBtn != null) {
                                        performClickableAction(closeBtn)
                                        closedSingleTab = true
                                        delay(180L)
                                        break
                                    }
                                }
                                if (!closedSingleTab) {
                                    // Switcher opened but couldn't positively identify the blocked tab: back out cleanly
                                    performGlobalAction(GLOBAL_ACTION_BACK)
                                    delay(140L)
                                }
                            }
                        }

                        // 4. Safe fallback if we couldn't close the exact tab: navigate the active tab itself away
                        if (!closedSingleTab) {
                            val currentRoots = collectBrowserRoots(resolvedBrowserPkg).ifEmpty { roots }
                            val urlNode = findUrlBarNode(currentRoots, resolvedBrowserPkg)
                            if (urlNode != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                performClickableAction(urlNode)
                                delay(60L)
                                val args = android.os.Bundle().apply {
                                    putCharSequence(
                                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                        "about:blank"
                                    )
                                }
                                urlNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                                urlNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                                delay(150L)
                            } else {
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                delay(120L)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            if (browserPackage.isNotEmpty()) {
                markRecentlyExited(browserPackage)
            }
            lastBlockedDomain = null
            lastBlockedDomainAt = 0L
            try {
                performGlobalAction(GLOBAL_ACTION_HOME)
            } catch (_: Exception) {
            }
            delay(250L)
            closingTabTargetPkg = null
            closingTabUntilMs = 0L
        }
    }

    /**
     * Closes an embedded webpage (Chrome/Firefox Custom Tab or in-app WebView) opened inside
     * another app like Messages or Discord, returning the user cleanly to the host app with
     * the blocked webpage dismissed.
     */
    private suspend fun performCloseEmbeddedWebsite(browserPackage: String, hostAppPackage: String) {
        val targetPkg = browserPackage.ifEmpty { hostAppPackage }
        closingTabTargetPkg = targetPkg
        closingTabUntilMs = System.currentTimeMillis() + 3000L
        pendingBrowserCheckJob?.cancel()

        try {
            // Wait for MindfulGateActivity.finishAndRemoveTask() to uncover the embedded webpage
            var visibleRootPkg: String? = null
            for (attempt in 0 until 12) {
                val topPkg = resolveActiveApplicationPackage() ?: safeRootInActiveWindow()?.packageName?.toString()
                if (!topPkg.isNullOrEmpty() && topPkg != packageName && topPkg !in launcherPackages) {
                    visibleRootPkg = topPkg
                    break
                }
                delay(70L)
            }

            val resolvedPkg = browserPackage.ifEmpty { visibleRootPkg.orEmpty() }
            val candidateRoots = buildList {
                if (resolvedPkg.isNotEmpty()) addAll(collectBrowserRoots(resolvedPkg))
                if (hostAppPackage.isNotEmpty() && hostAppPackage != resolvedPkg) {
                    addAll(collectBrowserRoots(hostAppPackage))
                }
                safeRootInActiveWindow()?.let { if (it !in this) add(it) }
            }

            var closedEmbedded = false
            val closeBtn = findEmbeddedWebCloseButton(candidateRoots, resolvedPkg)
            if (closeBtn != null && performClickableAction(closeBtn)) {
                closedEmbedded = true
                delay(200L)
            }

            // If no explicit toolbar close button was found (or the embedded browser / WebView is still on top),
            // dismiss it cleanly via Back so the host app (Messages/Discord) stays open with the website closed.
            val stillInBrowserWindow = {
                val topNow = resolveActiveApplicationPackage() ?: safeRootInActiveWindow()?.packageName?.toString()
                (isBrowserPackage(resolvedPkg) && (topNow == resolvedPkg || hasVisibleBrowserWindow())) ||
                    (!isBrowserPackage(resolvedPkg) && safeRootInActiveWindow()?.let { containsWebViewNode(it) } == true)
            }

            if (!closedEmbedded || stillInBrowserWindow()) {
                for (backAttempt in 0 until 2) {
                    if (!stillInBrowserWindow()) {
                        closedEmbedded = true
                        break
                    }
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    delay(180L)
                }
            }

            // Safety fallback: if an isolated browser task couldn't be closed back into the host app, go Home
            val finalTop = resolveActiveApplicationPackage() ?: safeRootInActiveWindow()?.packageName?.toString()
            if (isBrowserPackage(resolvedPkg) && finalTop == resolvedPkg) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                delay(150L)
            }
        } catch (_: Exception) {
        } finally {
            if (browserPackage.isNotEmpty()) {
                markRecentlyExited(browserPackage)
            }
            lastBlockedDomain = null
            lastBlockedDomainAt = 0L
            lastObservedBrowserDomain = null
            lastObservedClassNameForBrowser = null
            delay(250L)
            closingTabTargetPkg = null
            closingTabUntilMs = 0L
        }
    }

    private fun performClickableAction(node: AccessibilityNodeInfo): Boolean {
        val target = findClickableSelfOrParent(node) ?: node
        return try {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) {
            false
        }
    }

    private fun performLongClickableAction(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops <= 3) {
            if (current.isLongClickable) {
                return try {
                    current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                } catch (_: Exception) {
                    false
                }
            }
            current = current.parent
            hops++
        }
        return false
    }

    private fun extractActiveBrowserPageTitle(roots: List<AccessibilityNodeInfo>, pkg: String): String {
        try {
            windows?.forEach { window ->
                val root = window.root
                if (root?.packageName?.toString() == pkg) {
                    val winTitle = window.title?.toString()?.trim().orEmpty()
                    if (winTitle.length >= 3 &&
                        !winTitle.equals("Chrome", ignoreCase = true) &&
                        !winTitle.equals("Firefox", ignoreCase = true) &&
                        !winTitle.equals("Browser", ignoreCase = true) &&
                        !winTitle.equals("Brave", ignoreCase = true) &&
                        !winTitle.equals("Edge", ignoreCase = true)
                    ) {
                        return winTitle
                    }
                }
            }
        } catch (_: Exception) {
        }
        for (root in roots) {
            val webViewNode = findNodeRecursive(root, maxDepth = 10) { node ->
                val cls = node.className?.toString()?.lowercase().orEmpty()
                cls.contains("webview") && !node.text.isNullOrBlank()
            }
            val wvText = webViewNode?.text?.toString()?.trim().orEmpty()
            if (wvText.length >= 3 && !wvText.startsWith("http", ignoreCase = true)) {
                return wvText
            }
        }
        return ""
    }

    private fun findCloseActiveTabMenuItem(roots: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
        for (root in roots) {
            val match = findNodeRecursive(root, maxDepth = 12) { node ->
                if (!node.isVisibleToUser) return@findNodeRecursive false
                val txt = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val vid = node.viewIdResourceName.orEmpty()
                isCloseActiveTabMenuLabel(txt, desc, vid) && findClickableSelfOrParent(node) != null
            }
            if (match != null) return findClickableSelfOrParent(match) ?: match
        }
        return null
    }

    private fun hasNewTabMenuItem(roots: List<AccessibilityNodeInfo>): Boolean {
        for (root in roots) {
            val match = findNodeRecursive(root, maxDepth = 10) { node ->
                if (!node.isVisibleToUser) return@findNodeRecursive false
                val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
                txt == "new tab" || txt == "new incognito tab" || txt == "new private tab"
            }
            if (match != null) return true
        }
        return false
    }

    private fun findClickableSelfOrParent(node: AccessibilityNodeInfo, maxHops: Int = 3): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops <= maxHops) {
            if (current.isClickable) return current
            current = current.parent
            hops++
        }
        return null
    }

    private fun collectBrowserRoots(pkg: String): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            windows?.forEach { window ->
                window.root?.let { root ->
                    if (root.packageName?.toString() == pkg) {
                        roots.add(root)
                    }
                }
            }
        } catch (_: Exception) {
        }
        if (roots.isEmpty()) {
            safeRootInActiveWindow()?.let { root ->
                if (root.packageName?.toString() == pkg) {
                    roots.add(root)
                }
            }
        }
        return roots
    }

    private fun findUrlBarNode(roots: List<AccessibilityNodeInfo>, pkg: String): AccessibilityNodeInfo? {
        val knownIds = BROWSER_URL_BAR_IDS[pkg].orEmpty()
        for (root in roots) {
            for (viewId in knownIds) {
                val found = try {
                    root.findAccessibilityNodeInfosByViewId(viewId)?.firstOrNull()
                } catch (_: Exception) {
                    null
                }
                if (found != null) return found
            }
        }
        return null
    }

    private fun findSingleTabEraseButton(roots: List<AccessibilityNodeInfo>, pkg: String): AccessibilityNodeInfo? {
        if (pkg != "org.mozilla.focus" && pkg != "org.mozilla.klar") return null
        val eraseIds = listOf(
            "$pkg:id/erase",
            "$pkg:id/erase_button",
            "$pkg:id/mozac_browser_toolbar_erase"
        )
        for (root in roots) {
            for (id in eraseIds) {
                val node = try {
                    root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull()
                } catch (_: Exception) {
                    null
                }
                if (node != null) return findClickableSelfOrParent(node) ?: node
            }
        }
        return null
    }

    private fun findCustomTabCloseButton(roots: List<AccessibilityNodeInfo>, pkg: String): AccessibilityNodeInfo? {
        // Custom Tabs do not have a tab switcher button, only a toolbar close_button
        if (findTabSwitcherButton(roots, pkg) != null) return null
        val customCloseIds = listOf(
            "$pkg:id/close_button",
            "com.android.chrome:id/close_button",
            "$pkg:id/mozac_browser_toolbar_close_button",
            "org.mozilla.firefox:id/mozac_browser_toolbar_close_button",
            "org.mozilla.firefox_beta:id/mozac_browser_toolbar_close_button",
            "org.mozilla.fenix:id/mozac_browser_toolbar_close_button"
        )
        for (root in roots) {
            for (id in customCloseIds) {
                val node = try {
                    root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull { findClickableSelfOrParent(it) != null }
                } catch (_: Exception) {
                    null
                }
                if (node != null) return findClickableSelfOrParent(node) ?: node
            }
        }
        return null
    }

    private fun findEmbeddedWebCloseButton(
        roots: List<AccessibilityNodeInfo>,
        pkg: String
    ): AccessibilityNodeInfo? {
        findCustomTabCloseButton(roots, pkg)?.let { return it }
        val genericCloseIds = listOf(
            "$pkg:id/close_button",
            "$pkg:id/close_btn",
            "$pkg:id/btn_close",
            "$pkg:id/toolbar_close",
            "$pkg:id/custom_tab_close_button",
            "$pkg:id/close"
        )
        for (root in roots) {
            for (id in genericCloseIds) {
                val node = try {
                    root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull {
                        it.isVisibleToUser && findClickableSelfOrParent(it) != null
                    }
                } catch (_: Exception) {
                    null
                }
                if (node != null) return findClickableSelfOrParent(node) ?: node
            }
            val topClose = findNodeRecursive(root, maxDepth = 10) { node ->
                if (!node.isVisibleToUser || isWebContentContainer(node)) return@findNodeRecursive false
                val clickable = findClickableSelfOrParent(node) ?: return@findNodeRecursive false
                if (!isInTopOrBottomBarRegion(clickable)) return@findNodeRecursive false
                val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
                val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
                val vid = node.viewIdResourceName?.lowercase().orEmpty()
                isEmbeddedWebCloseLabel(desc, txt, vid)
            }
            if (topClose != null) return findClickableSelfOrParent(topClose) ?: topClose
        }
        return null
    }

    private fun containsWebViewNode(root: AccessibilityNodeInfo): Boolean {
        var visited = 0
        fun scan(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 14 || visited >= 140) return false
            visited++
            if (node.isVisibleToUser && isWebContentContainer(node)) return true
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (scan(child, depth + 1)) return true
            }
            return false
        }
        return scan(root, 0)
    }

    private fun findTabSwitcherButton(roots: List<AccessibilityNodeInfo>, pkg: String): AccessibilityNodeInfo? {
        val candidateIds = listOf(
            "$pkg:id/tab_switcher_button",
            "com.android.chrome:id/tab_switcher_button",
            "$pkg:id/counter_root",
            "$pkg:id/counter_box",
            "$pkg:id/tab_button",
            "$pkg:id/tabs_tray_button",
            "$pkg:id/tabs_button",
            "$pkg:id/tabsButton",
            "$pkg:id/tabs_counter",
            "$pkg:id/tab_manager_button",
            "$pkg:id/tabsMenu",
            "$pkg:id/tab_count_button",
            "$pkg:id/toolbar_tab_button",
            "$pkg:id/omnibarTabSwitcher"
        )
        for (root in roots) {
            for (id in candidateIds) {
                val node = try {
                    root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull { findClickableSelfOrParent(it) != null }
                } catch (_: Exception) {
                    null
                }
                if (node != null) return findClickableSelfOrParent(node) ?: node
            }
            val heuristic = findNodeRecursive(root, maxDepth = 10) { node ->
                if (!node.isClickable) return@findNodeRecursive false
                val vid = node.viewIdResourceName?.lowercase().orEmpty()
                val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
                if (desc.contains("close") || desc.contains("new tab") || desc.contains("add tab")) {
                    return@findNodeRecursive false
                }
                vid.contains("tab_switcher") ||
                    vid.contains("tabs_tray") ||
                    vid.contains("tab_button") ||
                    vid.contains("tabs_button") ||
                    vid.contains("counter_root") ||
                    vid.contains("tab_manager") ||
                    desc.contains("switch or close tabs") ||
                    desc.contains("open tab") ||
                    desc.contains("switch tab") ||
                    desc.contains("tabs tray") ||
                    desc.contains("tab switcher") ||
                    desc.contains("show tabs")
            }
            if (heuristic != null) return heuristic
        }
        return null
    }

    private fun findTabCloseButton(
        roots: List<AccessibilityNodeInfo>,
        domain: String,
        activePageTitle: String = ""
    ): AccessibilityNodeInfo? {
        val domainKeywords = extractDomainMatchKeywords(domain)
        val primaryHint = domainKeywords.lastOrNull().orEmpty()
        val normalizedTitle = activePageTitle.trim().lowercase()
        val titleKeywords = buildList {
            if (normalizedTitle.length >= 3) {
                add(normalizedTitle)
                normalizedTitle.split(" - ", " | ", " • ", " — ", ":")
                    .map { it.trim() }
                    .filter { it.length >= 4 }
                    .forEach { if (it !in this) add(it) }
            }
        }

        val candidates = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()

        for (root in roots) {
            collectMatchingNodes(root, maxDepth = 16, out = mutableListOf()).forEach { node ->
                val vid = node.viewIdResourceName?.lowercase().orEmpty()
                val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
                val text = node.text?.toString()?.lowercase().orEmpty()

                if (!isSingleTabCloseCandidate(vid, desc, text, primaryHint)) {
                    return@forEach
                }

                var score = 1
                val matchesDomain = domainKeywords.any { kw ->
                    desc.contains(kw) || ancestorSubtreeContainsText(node, kw, maxAncestorHops = 4)
                }
                if (matchesDomain) {
                    score += 120
                }

                val matchesTitle = titleKeywords.any { kw ->
                    desc.contains(kw) || ancestorSubtreeContainsText(node, kw, maxAncestorHops = 4)
                }
                if (matchesTitle) {
                    score += 100
                }

                val isSelectedTab = ancestorIsSelectedTab(node, maxAncestorHops = 5) ||
                    desc.contains("selected") ||
                    desc.contains("current")
                if (isSelectedTab) {
                    score += 60
                }
                candidates.add(score to node)
            }
        }
        if (candidates.isEmpty()) return null
        val best = candidates.maxByOrNull { it.first } ?: return null
        // CRITICAL: Never blindly close Tab #0 when multiple tabs are visible and none matched domain/title/selection!
        if (candidates.size > 1 && best.first <= 1) {
            return null
        }
        return best.second
    }

    private fun ancestorIsSelectedTab(
        node: AccessibilityNodeInfo,
        maxAncestorHops: Int = 5
    ): Boolean {
        var current: AccessibilityNodeInfo? = node
        var hop = 0
        while (current != null && hop <= maxAncestorHops) {
            if (current.isSelected) return true
            val desc = current.contentDescription?.toString()?.lowercase().orEmpty()
            if (desc.contains("selected") || desc.contains("current tab")) return true
            current = current.parent
            hop++
        }
        return false
    }

    private fun ancestorSubtreeContainsText(
        node: AccessibilityNodeInfo,
        needle: String,
        maxAncestorHops: Int = 4
    ): Boolean {
        if (needle.length < 3) return false
        var ancestor = node.parent
        var hop = 0
        while (ancestor != null && hop < maxAncestorHops) {
            val found = findNodeRecursive(ancestor, maxDepth = 4) { child ->
                val txt = child.text?.toString()?.lowercase().orEmpty()
                val desc = child.contentDescription?.toString()?.lowercase().orEmpty()
                txt.contains(needle) || desc.contains(needle)
            } != null
            if (found) return true
            ancestor = ancestor.parent
            hop++
        }
        return false
    }

    private fun findNodeRecursive(
        node: AccessibilityNodeInfo,
        maxDepth: Int,
        depth: Int = 0,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (depth > maxDepth) return null
        if (predicate(node)) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findNodeRecursive(child, maxDepth, depth + 1, predicate)
            if (match != null) return match
        }
        return null
    }

    private fun collectMatchingNodes(
        node: AccessibilityNodeInfo,
        maxDepth: Int,
        depth: Int = 0,
        out: MutableList<AccessibilityNodeInfo>
    ): List<AccessibilityNodeInfo> {
        if (depth > maxDepth) return out
        if (node.isClickable) out.add(node)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectMatchingNodes(child, maxDepth, depth + 1, out)
        }
        return out
    }

    private fun extractEmbeddedWebLocation(hostPkg: String): EmbeddedWebMatch? {
        return try {
            // 1. Check if a browser Custom Tab window (e.g. Chrome/Firefox Custom Tab or Partial Custom Tab)
            // is layered over the host app (Messages, Discord, etc.) in accessibility windows.
            val browserWindows = try {
                windows
                    ?.asSequence()
                    ?.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                    ?.sortedByDescending { it.layer }
                    ?.mapNotNull { it.root?.packageName?.toString() }
                    ?.filter { it.isNotEmpty() && isBrowserPackage(it) }
                    ?.distinct()
                    ?.toList()
                    .orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            for (browserPkg in browserWindows) {
                val loc = extractBrowserLocationAcrossWindows(browserPkg)
                if (loc is BrowserLocation.Domain) {
                    return EmbeddedWebMatch(
                        location = loc,
                        browserPackage = browserPkg,
                        hostAppPackage = hostPkg
                    )
                }
            }

            // 2. Check known Custom Tab URL bar IDs inside the active window
            extractCustomTabUrl()?.let { url ->
                return EmbeddedWebMatch(
                    location = BrowserLocation.Domain(url),
                    browserPackage = hostPkg,
                    hostAppPackage = hostPkg
                )
            }

            // 3. If the host app is displaying an in-app WebView browser (e.g. Discord/Instagram/Reddit WebView),
            // read the domain from its top toolbar chrome (strictly gated by containsWebViewNode so normal
            // chat messages containing links never falsely trigger website limits!).
            val roots = collectBrowserRoots(hostPkg).ifEmpty {
                listOfNotNull(safeRootInActiveWindow()?.takeIf { it.packageName?.toString() == hostPkg })
            }
            val webViewRoots = roots.filter { containsWebViewNode(it) }
            if (webViewRoots.isEmpty()) return null

            val imeVisible = try {
                windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
            } catch (_: Exception) {
                false
            }
            val allowFocusedDisplay = !imeVisible
            for (root in webViewRoots) {
                val fallback = findFallbackUrlLocation(root, depth = 0, allowFocusedDisplay = allowFocusedDisplay)
                if (fallback is BrowserLocation.Domain) {
                    return EmbeddedWebMatch(
                        location = fallback,
                        browserPackage = hostPkg,
                        hostAppPackage = hostPkg
                    )
                }
                val chromeBudget = IntArray(1)
                val chrome = findBrowserChromeUrlLocation(
                    node = root,
                    depth = 0,
                    inToolbarChrome = false,
                    allowFocusedDisplay = allowFocusedDisplay,
                    visitedCounter = chromeBudget
                )
                if (chrome is BrowserLocation.Domain) {
                    return EmbeddedWebMatch(
                        location = chrome,
                        browserPackage = hostPkg,
                        hostAppPackage = hostPkg
                    )
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractCustomTabUrl(): String? {
        return try {
            val candidateRoots = buildList {
                safeRootInActiveWindow()?.let { add(it) }
                try {
                    windows
                        ?.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                        ?.sortedByDescending { it.layer }
                        ?.mapNotNull { it.root }
                        ?.forEach { root -> if (root !in this) add(root) }
                } catch (_: Exception) {
                }
            }
            for (root in candidateRoots) {
                for (viewId in CUSTOM_TAB_URL_BAR_IDS) {
                    val nodes = try {
                        root.findAccessibilityNodeInfosByViewId(viewId)
                    } catch (_: Exception) {
                        null
                    }
                    val candidate = nodes?.firstOrNull { it.isVisibleToUser } ?: nodes?.firstOrNull() ?: continue
                    val text = candidate.text?.toString()?.trim()
                    if (!text.isNullOrEmpty() && !text.contains(" ") && text.contains(".") && isReadyToEvaluateUrl(candidate, text)) {
                        return text
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractBrowserLocationAcrossWindows(pkg: String): BrowserLocation? {
        return try {
            extractBrowserLocationAcrossWindowsInternal(pkg)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractBrowserLocationAcrossWindowsInternal(pkg: String): BrowserLocation? {
        val roots = collectBrowserRoots(pkg).ifEmpty {
            listOfNotNull(safeRootInActiveWindow())
        }
        if (roots.isEmpty()) return null

        val imeVisible = try {
            windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
        } catch (_: Exception) {
            false
        }

        // CRITICAL: If the user is actively typing/editing in the address bar or viewing search/autocomplete suggestions
        // (especially in Firefox's edit-toolbar / AwesomeBar), never intercept prematurely!
        // Skip for Custom Tabs (non-editable toolbar) so an underlying chat composer never suppresses URL detection.
        val isCustomTab = isCustomTabClassName(lastObservedClassNameForBrowser) ||
            findCustomTabCloseButton(roots, pkg) != null
        if (!isCustomTab && isUserActivelyEditingUrl(roots, pkg, imeVisible)) {
            return null
        }

        val allowFocusedDisplay = !imeVisible
        val knownIds = BROWSER_URL_BAR_IDS[pkg].orEmpty()
        var sawNewOrBlankTab = false
        for (root in roots) {
            // 1. Exact known display-mode URL bar viewId lookup
            for (viewId in knownIds) {
                val nodes = try {
                    root.findAccessibilityNodeInfosByViewId(viewId)
                } catch (_: Exception) {
                    null
                }
                val candidate = nodes?.firstOrNull { it.isVisibleToUser } ?: nodes?.firstOrNull()
                if (candidate != null) {
                    if (candidate.isFocused && (!allowFocusedDisplay || candidate.isEditable)) return null
                    val rawText = candidate.text?.toString()?.trim().orEmpty()
                    val fallbackDesc = candidate.contentDescription?.toString()?.trim().orEmpty()
                    val vid = candidate.viewIdResourceName.orEmpty()
                    val classifiedPrimary = if (rawText.isNotEmpty()) {
                        classifyUrlBarText(
                            viewId = vid,
                            text = rawText,
                            isFocused = candidate.isFocused,
                            isEditable = candidate.isEditable,
                            allowFocusedDisplay = allowFocusedDisplay
                        )
                    } else null
                    val classified = if (classifiedPrimary is BrowserLocation.Domain) {
                        classifiedPrimary
                    } else if (fallbackDesc.isNotEmpty()) {
                        val descResult = classifyUrlBarText(
                            viewId = vid,
                            text = fallbackDesc,
                            isFocused = candidate.isFocused,
                            isEditable = candidate.isEditable,
                            allowFocusedDisplay = allowFocusedDisplay
                        )
                        descResult ?: classifiedPrimary
                    } else {
                        classifiedPrimary
                    }
                    when (classified) {
                        is BrowserLocation.Domain -> return classified
                        BrowserLocation.NewOrBlankTab -> sawNewOrBlankTab = true
                        null -> Unit
                    }
                }
            }

            // 2. Fallback heuristic scan by viewId hints across unfamiliar browser versions
            when (val fallback = findFallbackUrlLocation(root, depth = 0, allowFocusedDisplay = allowFocusedDisplay)) {
                is BrowserLocation.Domain -> return fallback
                BrowserLocation.NewOrBlankTab -> sawNewOrBlankTab = true
                null -> Unit
            }

            // 3. Browser-chrome-only fallback for Compose-based toolbars (e.g. modern Firefox Fenix toolbar)
            val chromeBudget = IntArray(1)
            when (
                val chrome = findBrowserChromeUrlLocation(
                    node = root,
                    depth = 0,
                    inToolbarChrome = false,
                    allowFocusedDisplay = allowFocusedDisplay,
                    visitedCounter = chromeBudget
                )
            ) {
                is BrowserLocation.Domain -> return chrome
                BrowserLocation.NewOrBlankTab -> sawNewOrBlankTab = true
                null -> Unit
            }
        }
        return if (sawNewOrBlankTab) BrowserLocation.NewOrBlankTab else null
    }

    private fun isUserActivelyEditingUrl(
        roots: List<AccessibilityNodeInfo>,
        pkg: String,
        imeVisible: Boolean
    ): Boolean {
        val editInputIds = listOf(
            "$pkg:id/mozac_browser_toolbar_edit_url_view",
            "$pkg:id/url_bar_edit"
        )
        val activeSuggestionIds = listOf(
            "$pkg:id/awesomeBar",
            "$pkg:id/awesome_bar",
            "$pkg:id/search_suggestions",
            "$pkg:id/omnibox_results_container"
        )

        for (root in roots) {
            // 1. Check if the browser chrome's input focus is currently on an editable address bar
            // (Skip inputs inside WebView/GeckoView so typing in a webpage search box does NOT suppress URL detection.
            // Also skip non-editable display toolbar nodes when the soft keyboard is closed — Firefox often leaves
            // focus on its display URL node after pressing Enter.)
            val focusedInput = try {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (_: Exception) {
                null
            }
            if (focusedInput != null && !hasWebContentAncestor(focusedInput)) {
                val vid = focusedInput.viewIdResourceName?.lowercase().orEmpty()
                val cls = focusedInput.className?.toString()?.lowercase().orEmpty()
                if (focusedInput.isEditable ||
                    cls.contains("edittext") ||
                    isEditModeUrlBarId(vid) ||
                    (imeVisible && URL_BAR_ID_HINTS.any { vid.contains(it) })
                ) {
                    return true
                }
            }

            // 2. Explicit edit-mode URL input: only active when genuinely focused or IME keyboard is open
            for (editId in editInputIds) {
                val found = try {
                    root.findAccessibilityNodeInfosByViewId(editId)?.firstOrNull { node ->
                        node.isVisibleToUser && (node.isFocused || imeVisible)
                    }
                } catch (_: Exception) {
                    null
                }
                if (found != null) return true
            }

            // 3. Suggestion / AwesomeBar containers: only suppress when visible with items AND keyboard is open
            if (imeVisible) {
                for (suggestionId in activeSuggestionIds) {
                    val found = try {
                        root.findAccessibilityNodeInfosByViewId(suggestionId)?.firstOrNull { node ->
                            node.isVisibleToUser && node.childCount > 0
                        }
                    } catch (_: Exception) {
                        null
                    }
                    if (found != null) return true
                }
            }
        }

        // 4. If soft keyboard (IME) is visible and a non-webpage editable input in browser chrome is focused, wait
        if (imeVisible) {
            for (root in roots) {
                val editingToolbar = findNodeRecursive(root, maxDepth = 8) { node ->
                    if (isWebContentContainer(node) || hasWebContentAncestor(node)) return@findNodeRecursive false
                    val vid = node.viewIdResourceName?.lowercase().orEmpty()
                    val cls = node.className?.toString()?.lowercase().orEmpty()
                    node.isVisibleToUser && (
                        (isEditModeUrlBarId(vid) && (node.isFocused || node.isEditable || cls.contains("edittext"))) ||
                            (node.isFocused && (node.isEditable || cls.contains("edittext")))
                        )
                }
                if (editingToolbar != null) return true
            }
        }
        return false
    }

    private fun hasWebContentAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops <= 12) {
            if (isWebContentContainer(current)) return true
            current = current.parent
            hops++
        }
        return false
    }

    private fun isReadyToEvaluateUrl(node: AccessibilityNodeInfo, text: String): Boolean {
        if (node.isFocused) return false
        val vid = node.viewIdResourceName.orEmpty()
        if (isEditModeUrlBarId(vid)) return false
        return looksLikeDomainOrUrl(text)
    }

    private fun findFallbackUrlLocation(
        node: AccessibilityNodeInfo,
        depth: Int,
        allowFocusedDisplay: Boolean
    ): BrowserLocation? {
        if (depth > 16 || isWebContentContainer(node) || isSuggestionOrAutocompleteContainer(node)) return null
        val viewId = node.viewIdResourceName?.lowercase().orEmpty()
        if (isEditModeUrlBarId(viewId)) return null
        val looksLikeUrlBar = URL_BAR_ID_HINTS.any { hint -> viewId.contains(hint) }
        if (looksLikeUrlBar) {
            if (node.isFocused && (!allowFocusedDisplay || node.isEditable)) return null
            val rawText = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
            val primary = if (rawText.isNotEmpty()) {
                classifyUrlBarText(
                    viewId = viewId,
                    text = rawText,
                    isFocused = node.isFocused,
                    isEditable = node.isEditable,
                    allowFocusedDisplay = allowFocusedDisplay
                )
            } else null
            val classified = if (primary is BrowserLocation.Domain) {
                primary
            } else if (rawDesc.isNotEmpty()) {
                classifyUrlBarText(
                    viewId = viewId,
                    text = rawDesc,
                    isFocused = node.isFocused,
                    isEditable = node.isEditable,
                    allowFocusedDisplay = allowFocusedDisplay
                ) ?: primary
            } else {
                primary
            }
            if (classified is BrowserLocation.Domain) return classified
            if (classified is BrowserLocation.NewOrBlankTab) {
                // Keep scanning children in case this is a container wrapping the real TextView
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    val childFound = findFallbackUrlLocation(child, depth + 1, allowFocusedDisplay)
                    if (childFound is BrowserLocation.Domain) return childFound
                }
                return BrowserLocation.NewOrBlankTab
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFallbackUrlLocation(child, depth + 1, allowFocusedDisplay)
            if (found != null) return found
        }
        return null
    }

    private fun findBrowserChromeUrlLocation(
        node: AccessibilityNodeInfo,
        depth: Int,
        inToolbarChrome: Boolean,
        allowFocusedDisplay: Boolean,
        visitedCounter: IntArray
    ): BrowserLocation? {
        if (depth > 24 || visitedCounter[0] >= 280 || isWebContentContainer(node) || isSuggestionOrAutocompleteContainer(node)) {
            return null
        }
        visitedCounter[0]++
        val vid = node.viewIdResourceName?.lowercase().orEmpty()
        if (isEditModeUrlBarId(vid)) return null
        val cls = node.className?.toString()?.lowercase().orEmpty()
        val nowInToolbar = inToolbarChrome ||
            vid.contains("toolbar") ||
            vid.contains("address") ||
            vid.contains("omnibox") ||
            vid.contains("omnibar") ||
            vid.contains("origin") ||
            vid.contains("url")

        val isTextLike = cls.contains("textview") ||
            cls.contains("edittext") ||
            cls.contains("button") ||
            cls.contains("view")
        val focusAllowed = !node.isFocused || (allowFocusedDisplay && !node.isEditable)
        if (isTextLike && focusAllowed && !node.isEditable && node.isVisibleToUser) {
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val descLower = desc.lowercase()
            val isAddressBarDesc = descLower.contains("search or enter") ||
                descLower.contains("address bar") ||
                descLower.contains("url") ||
                descLower.contains("website") ||
                descLower.contains("site info") ||
                descLower.contains("tracking protection")
            val extractedDomain = extractDomainCandidateFromText(text)
                ?: extractDomainCandidateFromText(desc)
            if (extractedDomain != null && (isAddressBarDesc || nowInToolbar || isInTopOrBottomBarRegion(node))) {
                return BrowserLocation.Domain(extractedDomain)
            }
            val combinedLower = "$text $desc".lowercase()
            if ((text.isNotEmpty() || desc.isNotEmpty()) &&
                (isAddressBarDesc || nowInToolbar || isInTopOrBottomBarRegion(node)) &&
                NEW_TAB_HINTS.any { combinedLower.contains(it) }
            ) {
                return BrowserLocation.NewOrBlankTab
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findBrowserChromeUrlLocation(
                node = child,
                depth = depth + 1,
                inToolbarChrome = nowInToolbar,
                allowFocusedDisplay = allowFocusedDisplay,
                visitedCounter = visitedCounter
            )
            if (found != null) return found
        }
        return null
    }

    private fun isInTopOrBottomBarRegion(node: AccessibilityNodeInfo): Boolean {
        val screenHeight = resources.displayMetrics?.heightPixels ?: return false
        if (screenHeight <= 0) return false
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return false
        val topThreshold = (screenHeight * 0.24f).toInt()
        val bottomThreshold = (screenHeight * 0.76f).toInt()
        return rect.bottom <= topThreshold || rect.top >= bottomThreshold
    }

    private fun isSuggestionOrAutocompleteContainer(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString()?.lowercase().orEmpty()
        val vid = node.viewIdResourceName?.lowercase().orEmpty()
        return cls.contains("recyclerview") ||
            cls.contains("listview") ||
            cls.contains("gridview") ||
            vid.contains("awesomebar") ||
            vid.contains("awesome_bar") ||
            vid.contains("suggestion") ||
            vid.contains("autocomplete") ||
            vid.contains("omnibox_results") ||
            vid.contains("top_site") ||
            vid.contains("shortcut") ||
            vid.contains("history") ||
            vid.contains("bookmark")
    }

    private fun isWebContentContainer(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString()?.lowercase().orEmpty()
        val vid = node.viewIdResourceName?.lowercase().orEmpty()
        return cls.contains("webview") ||
            cls.contains("geckoview") ||
            vid.contains("engineview") ||
            vid.contains("engine_view") ||
            vid.contains("geckoview") ||
            vid.contains("web_contents") ||
            vid.contains("webview")
    }

    private fun looksLikeDomainOrUrl(text: String): Boolean = looksLikeDomainOrUrlStatic(text)

    private fun resolveInstalledBrowserPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_VIEW, "https://example.com".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
        return try {
            val resolved = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }
            resolved.mapNotNull { it.activityInfo?.packageName }
                .filter { it != packageName && it != SETTINGS_PACKAGE && it !in TRANSIENT_IGNORED_PACKAGES }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun resolveHomeLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return try {
            val defaultHomePkg = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )?.activityInfo?.packageName
            } else {
                @Suppress("DEPRECATION")
                packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            }
            val resolved = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }
            resolved.mapNotNull { it.activityInfo?.packageName }
                // Never treat the Google App as a Home launcher unless it is literally the active default Home app
                .filter { it != GOOGLE_APP_PACKAGE || it == defaultHomePkg }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun resolveInputMethodPackages(): Set<String> {
        return try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun resolveActiveApplicationPackage(): String? {
        val activeRoot = safeRootInActiveWindow()
        val rootPkg = activeRoot?.packageName?.toString()
        val rootWindowType = try {
            activeRoot?.window?.type
        } catch (_: Exception) {
            null
        }
        val isOwnOverlayWindow = rootPkg == packageName &&
            rootWindowType != null &&
            rootWindowType != AccessibilityWindowInfo.TYPE_APPLICATION
        if (!isOwnOverlayWindow &&
            !rootPkg.isNullOrEmpty() &&
            rootPkg !in TRANSIENT_IGNORED_PACKAGES &&
            rootPkg !in inputMethodPackages
        ) {
            return rootPkg
        }
        val appWindowPkg = try {
            windows
                ?.asSequence()
                ?.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                ?.sortedByDescending { it.layer }
                ?.mapNotNull { win -> win.root?.packageName?.toString() }
                ?.firstOrNull { pkg ->
                    pkg.isNotEmpty() &&
                        pkg !in TRANSIENT_IGNORED_PACKAGES &&
                        pkg !in inputMethodPackages
                }
        } catch (_: Exception) {
            null
        }
        return appWindowPkg?.takeIf { it.isNotEmpty() }
    }

    private fun startSafetyNetWatcher() {
        safetyNetWatcherJob?.cancel()
        safetyNetWatcherJob = scope.launch {
            while (isActive) {
                delay(SAFETY_NET_POLL_MS)
                try {
                    ensureSessionTimerServiceAliveIfNeeded()
                    if (!SessionTimerService.isRunning()) {
                        val app = application as? StillpointApp ?: continue
                        val settings = app.container.prefs.getSettingsOnce()
                        if (settings.shieldMonitoringEnabled && !settings.isBlocksPausedAt()) {
                            verifyCurrentForegroundApp()
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private suspend fun ensureSessionTimerServiceAliveIfNeeded() {
        if (SessionTimerService.isRunning()) return
        val app = application as? StillpointApp ?: return
        try {
            val activeSession = app.container.prefs.getActiveSessionOnce()
            val focus = app.container.prefs.getFocusModeOnce()
            val settings = app.container.prefs.getSettingsOnce()
            when {
                activeSession.isActive -> SessionTimerService.startSession(this)
                focus.isActive -> SessionTimerService.startFocusMode(this)
                settings.isBlocksPausedAt() -> SessionTimerService.refreshBlocksPause(this)
            }
        } catch (_: Exception) {
        }
    }

    private fun handleSystemUiStopStillpointGuard(event: AccessibilityEvent, nowMs: Long) {
        if (nowMs - lastFgsStopDismissAtMs < FGS_STOP_DISMISS_DEBOUNCE_MS) return

        val texts = mutableListOf<String>()
        val viewIds = mutableListOf<String>()

        fun collectFromNode(root: AccessibilityNodeInfo?, maxNodes: Int = 140) {
            if (root == null) return
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            stack.add(root)
            var visited = 0
            while (stack.isNotEmpty() && visited < maxNodes) {
                val node = stack.removeLast()
                visited++
                node.text?.toString()?.takeIf { it.isNotBlank() }?.let { texts.add(it) }
                node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { texts.add(it) }
                node.viewIdResourceName?.takeIf { it.isNotBlank() }?.let { viewIds.add(it) }
                val count = node.childCount
                for (i in 0 until count) {
                    val child = node.getChild(i) ?: continue
                    stack.add(child)
                }
            }
        }

        try {
            val eventSrc = event.source
            if (eventSrc != null && eventSrc.packageName?.toString() == SYSTEM_UI_PACKAGE) {
                collectFromNode(eventSrc)
            }
            val activeRoot = rootInActiveWindow
            if (activeRoot != null && activeRoot.packageName?.toString() == SYSTEM_UI_PACKAGE) {
                collectFromNode(activeRoot)
            }
            if (texts.isEmpty() && viewIds.isEmpty()) {
                windows?.forEach { win ->
                    val root = win.root ?: return@forEach
                    if (root.packageName?.toString() == SYSTEM_UI_PACKAGE) {
                        collectFromNode(root, maxNodes = 80)
                    }
                }
            }
        } catch (_: Exception) {
            return
        }

        if (!isSystemUiStopStillpointDialogContent(texts, viewIds)) return

        lastFgsStopDismissAtMs = nowMs
        scope.launch {
            val app = application as? StillpointApp ?: return@launch
            try {
                val settings = app.container.prefs.getSettingsOnce()
                val focus = app.container.prefs.getFocusModeOnce()
                val activeSession = app.container.prefs.getActiveSessionOnce()
                val protectionActive = (settings.shieldMonitoringEnabled && !settings.isBlocksPausedAt()) ||
                    focus.isActive ||
                    activeSession.isActive
                if (protectionActive) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            } catch (_: Exception) {
            }
        }
    }

    override fun onInterrupt() {
        GrayscaleController.restoreIfAppliedByStillpoint(this)
        safetyNetWatcherJob?.cancel()
        activeInstance = null
        _isConnected.value = false
    }

    override fun onDestroy() {
        GrayscaleController.restoreIfAppliedByStillpoint(this)
        safetyNetWatcherJob?.cancel()
        activeInstance = null
        _isConnected.value = false
        scope.cancel()
        super.onDestroy()
    }

    sealed interface BrowserLocation {
        data class Domain(val rawUrl: String) : BrowserLocation
        data object NewOrBlankTab : BrowserLocation
    }

    companion object {
        const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"
        const val GEMINI_APP_PACKAGE = "com.google.android.apps.bard"
        const val GOOGLE_LENS_APP_PACKAGE = "com.google.ar.lens"
        const val GOOGLE_TRANSLATE_PACKAGE = "com.google.android.apps.translate"

        private const val INTERCEPT_DEBOUNCE_MS = 2000L
        private const val RECENT_AUTH_GRACE_MS = 3500L
        private const val POST_EXIT_SETTLE_WINDOW_MS = 2400L
        private const val POST_EXIT_CONFIRM_DELAY_MS = 320L
        private const val VERIFY_POST_EXIT_SKIP_MS = 1600L
        private const val DOMAIN_DEBOUNCE_MS = 2000L
        private const val DOMAIN_CHECK_DEBOUNCE_MS = 200L
        private const val YOUTUBE_SHORTS_CHECK_DEBOUNCE_MS = 250L
        private const val LAUNCH_GRACE_MS = 2500L
        private const val WEBSITE_SWITCH_GRACE_MS = 900L
        private const val GEMINI_TRAMPOLINE_WINDOW_MS = 12_000L
        private const val ASSISTANT_CLOSE_GRACE_MS = 2_000L
        private const val LENS_OR_TRANSLATE_TRAMPOLINE_WINDOW_MS = 10_000L
        private const val LENS_CLOSE_GRACE_MS = 2_000L
        private const val PASSIVE_LIMIT_POLL_MS = 15_000L
        private const val SAFETY_NET_POLL_MS = 3_000L
        private const val SERVICE_REVIVE_CHECK_MS = 2_500L
        private const val FGS_STOP_DISMISS_DEBOUNCE_MS = 450L
        private const val SETTINGS_PACKAGE = "com.android.settings"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

        internal fun isSystemUiStopStillpointDialogContent(
            texts: List<String>,
            viewIds: List<String>,
            appLabel: String = "Still Point"
        ): Boolean {
            val lowerTexts = texts.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val lowerIds = viewIds.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val labelLower = appLabel.trim().lowercase()

            val hasStillpoint = lowerTexts.any {
                (labelLower.isNotEmpty() && it.contains(labelLower)) || it.contains("stillpoint")
            }
            if (!hasStillpoint) return false

            val hasFgsViewId = lowerIds.any { id ->
                id.contains("fgs_manager") ||
                    id.contains("fgs_dialog") ||
                    id.contains("fgs_app") ||
                    id.contains("fgs_stop") ||
                    id.contains("active_apps_dialog")
            }
            if (hasFgsViewId) return true

            val hasActiveAppsHeader = lowerTexts.any { t ->
                t.contains("active apps") ||
                    t.contains("apps are active") ||
                    t.contains("app is active") ||
                    t.contains("running apps") ||
                    t.contains("background apps") ||
                    t.contains("active in background") ||
                    t.contains("foreground service")
            }
            val hasStopAction = lowerTexts.any { t ->
                t == "stop" || t == "stop app" || t == "force stop" || t.startsWith("stop ")
            } || lowerIds.any { id ->
                id.contains("stop_button") || id.contains("stop_btn") || id.contains("fgs_stop")
            }

            return hasActiveAppsHeader && hasStopAction
        }

        private val GOOGLE_ASSISTANT_CLASS_TOKENS = listOf(
            "robin",
            "assistant",
            "gemini",
            "bard",
            ".opa.",
            "opaactivity",
            "opaservice",
            "voiceinteraction",
            "voiceplate",
            "voice_plate",
            "voicesearch",
            "omnient",
            ".nga.",
            "ngaactivity",
            "morris",
            "assistlayer",
            "assistactivity",
            "assistoverlay",
            "hotword",
            "soundsearch",
            "liveconversation",
            "maestro",
            "speech",
            "dictation"
        )

        private val GOOGLE_CAMERA_OR_LENS_CLASS_TOKENS = listOf(
            ".lens.",
            ".lens$",
            "lensactivity",
            "lensexportedactivity",
            "lensmainactivity",
            "lenscamera",
            "lenshost",
            "lenstranslate",
            "lenstrampoline",
            "lensoverlay",
            "lenspicker",
            "lensshare",
            "search.lens",
            "libraries.lens",
            "visualsearch",
            "phototranslate",
            "translatecamera",
            "wordlens",
            "cameraactivity",
            "imagecapture",
            "viewfinder",
            "lvf",
            "gleam",
            "multimodal",
            "photopicker",
            "mediapicker"
        )

        private val GOOGLE_LENS_VIEW_ID_HINTS = listOf(
            "lens_",
            "_lens",
            "lvf_",
            "gleam",
            "viewfinder",
            "shutter_button",
            "capture_button",
            "camera_preview",
            "visual_search",
            "translate_camera",
            "photo_translate",
            "lens_camera",
            "lens_overlay",
            "lens_mode",
            "lens_result"
        )

        private val GOOGLE_LENS_TEXT_HINTS = listOf(
            "google lens",
            "search with your camera",
            "search with camera",
            "search with lens",
            "lens camera",
            "take a photo",
            "shutter",
            "turn on flash",
            "turn off flash",
            "toggle flash",
            "translate with camera",
            "camera translate",
            "instant translate",
            "point camera"
        )

        private val GOOGLE_REGULAR_SEARCH_CLASS_TOKENS = listOf(
            "searchactivity",
            "searchnow",
            "searchwidget",
            "velvet",
            "googleappactivity",
            "googleapp",
            "discoveractivity",
            "searchresults",
            "websearch",
            "googlesearch",
            "googlehome"
        )

        private val GOOGLE_REGULAR_SEARCH_VIEW_ID_HINTS = listOf(
            "googleapp_",
            "search_plate",
            "search_box",
            "discover_",
            "feed_recycler",
            "google_feed",
            "search_widget"
        )

        private val GOOGLE_ASSISTANT_VIEW_ID_HINTS = listOf(
            "voice_plate",
            "omnient_overlay",
            "live_conversation",
            "assistant_voice_plate",
            "opa_voice_plate",
            "robin_chat",
            "robin_composer"
        )

        private val GOOGLE_ASSISTANT_TEXT_HINTS = listOf(
            "gemini live",
            "google assistant",
            "hey google",
            "talk live",
            "listening",
            "speak now",
            "hi, how can i help"
        )

        @Volatile
        private var lastGeminiTrampolineAtMs: Long = 0L

        @Volatile
        private var lastGoogleAssistantContextAtMs: Long = 0L

        @Volatile
        private var inGoogleAssistantOrGeminiSession: Boolean = false

        @Volatile
        private var lastLensOrTranslateTrampolineAtMs: Long = 0L

        @Volatile
        private var lastLensOrTranslateContextAtMs: Long = 0L

        @Volatile
        private var inGoogleLensOrTranslateSession: Boolean = false

        @Volatile
        private var lastObservedGoogleActivityClassName: String? = null

        @Volatile
        private var lastNonBrowserForegroundPackage: String? = null

        @Volatile
        private var lastObservedClassNameForBrowser: String? = null

        @Volatile
        private var recentlyExitedPkg: String? = null

        @Volatile
        private var recentlyExitedAtMs: Long = 0L

        @Volatile
        private var recentlyExitedUntilMs: Long = 0L

        @Volatile
        private var recentlyAuthorizedPkg: String? = null

        @Volatile
        private var recentlyAuthorizedSecondaryPkg: String? = null

        @Volatile
        private var recentlyAuthorizedDomain: String? = null

        @Volatile
        private var recentlyAuthorizedUntilMs: Long = 0L

        internal fun isLikelyActivityClassName(className: String?): Boolean {
            if (className.isNullOrBlank()) return false
            val cls = className.lowercase()
            if (cls.startsWith("android.widget.") ||
                cls.startsWith("android.view.") ||
                cls.startsWith("androidx.")
            ) {
                return false
            }
            return cls.contains(".")
        }

        internal fun isGoogleAssistantOrGeminiClassName(className: String?): Boolean {
            val cls = className?.lowercase().orEmpty()
            if (cls.isEmpty()) return false
            return GOOGLE_ASSISTANT_CLASS_TOKENS.any { cls.contains(it) }
        }

        internal fun isGoogleCameraOrLensClassName(className: String?): Boolean {
            val cls = className?.lowercase().orEmpty()
            if (cls.isEmpty()) return false
            return GOOGLE_CAMERA_OR_LENS_CLASS_TOKENS.any { cls.contains(it) }
        }

        internal fun isRegularGoogleSearchClassName(className: String?): Boolean {
            val cls = className?.lowercase().orEmpty()
            if (cls.isEmpty()) return false
            if (isGoogleAssistantOrGeminiClassName(cls) || isGoogleCameraOrLensClassName(cls)) return false
            return GOOGLE_REGULAR_SEARCH_CLASS_TOKENS.any { cls.contains(it) }
        }

        internal fun isGoogleLensOrTranslateHostPackage(packageName: String?): Boolean {
            return packageName == GOOGLE_LENS_APP_PACKAGE || packageName == GOOGLE_TRANSLATE_PACKAGE
        }

        internal fun isGoogleExemptFeatureSessionActive(nowMs: Long = System.currentTimeMillis()): Boolean {
            return inGoogleAssistantOrGeminiSession ||
                inGoogleLensOrTranslateSession ||
                (nowMs - lastLensOrTranslateTrampolineAtMs <= LENS_OR_TRANSLATE_TRAMPOLINE_WINDOW_MS) ||
                (nowMs - lastLensOrTranslateContextAtMs <= LENS_CLOSE_GRACE_MS) ||
                (nowMs - lastGeminiTrampolineAtMs <= GEMINI_TRAMPOLINE_WINDOW_MS) ||
                (nowMs - lastGoogleAssistantContextAtMs <= ASSISTANT_CLOSE_GRACE_MS)
        }

        internal fun isCameraOrMediaPickerPackage(packageName: String?): Boolean {
            val pkg = packageName?.lowercase().orEmpty()
            if (pkg.isEmpty()) return false
            return pkg.contains("camera") ||
                pkg.contains("photopicker") ||
                pkg.contains("providers.media") ||
                pkg.contains("documentsui") ||
                pkg.contains("gallery") ||
                pkg == "com.google.android.apps.photos"
        }

        internal fun isCustomTabClassName(className: String?): Boolean {
            val cls = className?.lowercase().orEmpty()
            if (cls.isEmpty()) return false
            return cls.contains("customtab") ||
                cls.contains("authtab") ||
                cls.contains("externalappbrowser") ||
                cls.contains("inappbrowser")
        }

        internal fun isClosingOrTransientEventClass(className: String?): Boolean {
            val cls = className?.lowercase().orEmpty()
            if (cls.isEmpty()) return false
            return cls == "android.widget.toast" ||
                cls.contains("popupwindow") ||
                cls.contains("snackbar") ||
                cls.contains("softinputwindow") ||
                cls.contains("inputmethod")
        }

        fun markRecentlyExited(packageName: String?, durationMs: Long = POST_EXIT_SETTLE_WINDOW_MS) {
            if (packageName.isNullOrBlank()) return
            val hostPkg = InstalledAppsProvider.hostPackageOf(packageName)
            val now = System.currentTimeMillis()
            recentlyExitedPkg = hostPkg
            recentlyExitedAtMs = now
            recentlyExitedUntilMs = now + durationMs
        }

        internal fun isRecentlyExited(
            packageName: String,
            nowMs: Long = System.currentTimeMillis(),
            maxAgeMs: Long = POST_EXIT_SETTLE_WINDOW_MS
        ): Boolean {
            if (packageName.isEmpty()) return false
            val hostPkg = InstalledAppsProvider.hostPackageOf(packageName)
            if (recentlyExitedPkg != hostPkg) return false
            return nowMs < recentlyExitedUntilMs && (nowMs - recentlyExitedAtMs) <= maxAgeMs
        }

        internal fun resetAssistantAndExitTrackingForTests() {
            lastGeminiTrampolineAtMs = 0L
            lastGoogleAssistantContextAtMs = 0L
            inGoogleAssistantOrGeminiSession = false
            lastLensOrTranslateTrampolineAtMs = 0L
            lastLensOrTranslateContextAtMs = 0L
            inGoogleLensOrTranslateSession = false
            lastObservedGoogleActivityClassName = null
            recentlyExitedPkg = null
            recentlyExitedAtMs = 0L
            recentlyExitedUntilMs = 0L
            lastNonBrowserForegroundPackage = null
            lastObservedClassNameForBrowser = null
        }

        internal fun markTranslateOrLensTrampolineForTests(
            fromPackage: String,
            nowMs: Long = System.currentTimeMillis()
        ) {
            if (fromPackage == GOOGLE_LENS_APP_PACKAGE) {
                lastLensOrTranslateTrampolineAtMs = nowMs
                lastLensOrTranslateContextAtMs = nowMs
                inGoogleLensOrTranslateSession = true
                lastObservedGoogleActivityClassName = null
            } else if (fromPackage == GOOGLE_TRANSLATE_PACKAGE) {
                lastLensOrTranslateTrampolineAtMs = nowMs
            }
        }

        internal fun shouldExemptGoogleAppClass(
            eventClassName: String?,
            nowMs: Long = System.currentTimeMillis(),
            hasLensUiMarkers: Boolean = false,
            hasRegularGoogleSearchMarkers: Boolean = false
        ): Boolean {
            val activityClass = eventClassName?.takeIf { isLikelyActivityClassName(it) }
                ?: lastObservedGoogleActivityClassName
            if (isGoogleCameraOrLensClassName(eventClassName) || isGoogleCameraOrLensClassName(activityClass)) {
                return true
            }
            if (isGoogleAssistantOrGeminiClassName(eventClassName) || isGoogleAssistantOrGeminiClassName(activityClass)) {
                return true
            }
            if (isRegularGoogleSearchClassName(activityClass)) {
                if (hasLensUiMarkers) return true
                val launchedFromLensOrTranslate =
                    (nowMs - lastLensOrTranslateTrampolineAtMs <= LENS_OR_TRANSLATE_TRAMPOLINE_WINDOW_MS) &&
                        !hasRegularGoogleSearchMarkers
                return launchedFromLensOrTranslate
            }
            if (hasLensUiMarkers) return true
            if (inGoogleLensOrTranslateSession && !hasRegularGoogleSearchMarkers) return true
            val inTrampoline = nowMs - lastLensOrTranslateTrampolineAtMs <= LENS_OR_TRANSLATE_TRAMPOLINE_WINDOW_MS
            val inGrace = nowMs - lastLensOrTranslateContextAtMs <= LENS_CLOSE_GRACE_MS
            if ((inTrampoline || inGrace) && !hasRegularGoogleSearchMarkers) return true
            return false
        }

        fun markRecentlyAuthorized(
            packageName: String,
            domain: String = "",
            secondaryPackageName: String = ""
        ) {
            recentlyAuthorizedPkg = packageName.ifEmpty { null }
            recentlyAuthorizedSecondaryPkg = secondaryPackageName.ifEmpty { null }
            recentlyAuthorizedDomain = domain.ifEmpty { null }
            recentlyAuthorizedUntilMs = System.currentTimeMillis() + RECENT_AUTH_GRACE_MS
        }

        fun clearRecentlyAuthorized() {
            recentlyAuthorizedPkg = null
            recentlyAuthorizedSecondaryPkg = null
            recentlyAuthorizedDomain = null
            recentlyAuthorizedUntilMs = 0L
        }

        internal fun isRecentlyAuthorized(packageName: String, domain: String = ""): Boolean {
            val now = System.currentTimeMillis()
            if (now >= recentlyAuthorizedUntilMs) return false
            if (domain.isNotEmpty() && !recentlyAuthorizedDomain.isNullOrEmpty()) {
                return isSameDomain(domain, recentlyAuthorizedDomain!!)
            }
            return packageName.isNotEmpty() && (
                recentlyAuthorizedPkg == packageName ||
                    recentlyAuthorizedSecondaryPkg == packageName
                )
        }

        internal fun shouldTreatEventAsForegroundTransition(
            eventType: Int,
            eventPkg: String,
            activeWindowPkg: String?,
            lastForegroundPkg: String?
        ): Boolean {
            if (eventPkg.isEmpty()) return false
            return when (eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> true
                AccessibilityEvent.TYPE_WINDOWS_CHANGED -> eventPkg != lastForegroundPkg
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.TYPE_VIEW_FOCUSED,
                AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                    eventPkg != lastForegroundPkg && activeWindowPkg == eventPkg
                }
                else -> false
            }
        }

        private val NEW_TAB_HINTS = listOf(
            "search or type",
            "search or enter",
            "search with ",
            "search google",
            "search duckduckgo",
            "new tab",
            "chrome://newtab",
            "about:blank",
            "about:newtab",
            "about:home",
            "start page"
        )

        private val TRANSIENT_IGNORED_PACKAGES = setOf(
            "com.android.systemui",
            "android",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )

        @Volatile
        private var lastForegroundPackage: String? = null

        @Volatile
        private var discoveredBrowserPackages: Set<String> = emptySet()

        private val URL_BAR_ID_HINTS = listOf(
            "url_bar",
            "location_bar",
            "omnibox",
            "omnibar",
            "address_bar",
            "url_field",
            "toolbar_url",
            "mozac_browser_toolbar_url_view",
            "url_bar_title",
            "display_url",
            "urlview",
            "search_box_text"
        )

        private val CUSTOM_TAB_URL_BAR_IDS = listOf(
            "com.android.chrome:id/url_bar",
            "com.android.chrome:id/url_bar_title",
            "com.android.chrome:id/origin",
            "com.brave.browser:id/url_bar",
            "com.brave.browser:id/url_bar_title",
            "com.microsoft.emmx:id/url_bar",
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.firefox:id/mozac_browser_toolbar_origin_view",
            "org.mozilla.firefox_beta:id/mozac_browser_toolbar_url_view",
            "org.mozilla.fenix:id/mozac_browser_toolbar_url_view",
            "com.vivaldi.browser:id/url_bar",
            "com.opera.browser:id/url_field",
            "com.duckduckgo.mobile.android:id/omnibarTextInput"
        )

        private fun firefoxUrlIds(pkg: String): List<String> = listOf(
            "$pkg:id/mozac_browser_toolbar_url_view",
            "$pkg:id/mozac_browser_toolbar_origin_view",
            "$pkg:id/mozac_browser_toolbar_url_display",
            "$pkg:id/mozac_browser_toolbar_display_toolbar",
            "$pkg:id/url_bar_title",
            "$pkg:id/display_url",
            "$pkg:id/toolbar_url",
            "$pkg:id/origin_view"
        )

        private val YOUTUBE_SHORTS_PLAYER_VIEW_ID_HINTS = listOf(
            "reel_recycler",
            "reel_watch_fragment",
            "reel_player_page_container",
            "reel_watch_player",
            "reel_progress_bar",
            "reel_time_bar",
            "reel_like_button",
            "reel_dislike_button",
            "reel_comment_button",
            "reel_share_button",
            "reel_channel_bar",
            "reel_pivot_button",
            "reel_dyn_remix",
            "shorts_player",
            "shorts_video_view",
            "shorts_container"
        )

        internal fun isYouTubeShortsNodeHint(
            viewId: String,
            contentDesc: String,
            text: String,
            isSelected: Boolean
        ): Boolean {
            val vid = viewId.lowercase()
            if (vid.isNotEmpty() && YOUTUBE_SHORTS_PLAYER_VIEW_ID_HINTS.any { vid.contains(it) }) {
                return true
            }
            if (isSelected) {
                val descTrim = contentDesc.trim()
                val textTrim = text.trim()
                if (descTrim.equals("shorts", ignoreCase = true) ||
                    textTrim.equals("shorts", ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }

        internal fun shouldLaunchMindfulGateForApp(
            eval: RuleEvaluation,
            shieldEnabled: Boolean,
            globalMindfulPauseEnabled: Boolean = true
        ): Boolean {
            val isHardBlock = eval.blockReason == BlockReason.FOCUS_MODE_ACTIVE ||
                eval.blockReason == BlockReason.SCHEDULE_BLOCKED ||
                eval.blockReason == BlockReason.MANUALLY_BLOCKED
            if (isHardBlock) return true
            if (!eval.limitsActiveNow || !shieldEnabled) return false
            if (eval.blockReason != null) return true
            return eval.rule.isEnabled && eval.rule.mindfulPauseEnabled && globalMindfulPauseEnabled
        }

        internal fun shouldLaunchMindfulGateForWebsite(
            eval: WebsiteEvaluation,
            shieldEnabled: Boolean,
            globalMindfulPauseEnabled: Boolean = true
        ): Boolean {
            val isHardBlock = eval.blockReason == BlockReason.FOCUS_MODE_ACTIVE ||
                eval.blockReason == BlockReason.SCHEDULE_BLOCKED ||
                eval.blockReason == BlockReason.MANUALLY_BLOCKED
            if (isHardBlock) return true
            if (!eval.limitsActiveNow || !shieldEnabled) return false
            if (eval.blockReason != null) return true
            return eval.site.isEnabled && eval.site.mindfulPauseEnabled && globalMindfulPauseEnabled
        }

        internal fun isEditModeUrlBarId(viewId: String): Boolean {
            if (viewId.isEmpty()) return false
            val lower = viewId.lowercase()
            return lower.contains("edit_url") ||
                lower.contains("url_edit") ||
                lower.contains("url_bar_edit") ||
                lower.contains("awesomebar") ||
                lower.contains("awesome_bar") ||
                lower.contains("search_suggestions") ||
                lower.contains("omnibox_results")
        }

        internal fun looksLikeDomainOrUrlStatic(text: String): Boolean {
            if (text.length < 4 || text.length > 260 || text.contains(" ")) return false
            val stripped = text.lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .substringBefore(":")
            if (!stripped.contains(".") || stripped.startsWith(".") || stripped.endsWith(".")) return false
            val tld = stripped.substringAfterLast(".")
            if (tld.length < 2 || tld.length > 16 || !tld.all { it.isLetter() }) return false
            return stripped.all { it.isLetterOrDigit() || it == '.' || it == '-' }
        }

        /**
         * Extracts a domain/URL token from raw URL bar text or merged Compose accessibility labels
         * (e.g. modern Firefox Fenix `"reddit.com, Search or enter address"` or
         * `"https://m.youtube.com • Search or enter address"`).
         */
        internal fun extractDomainCandidateFromText(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (looksLikeDomainOrUrlStatic(trimmed)) return trimmed
            val tokens = trimmed.split(',', ';', '\n', '\r', '|', '•', '·', '—', '–', ' ', '\t')
            for (token in tokens) {
                val cleaned = token.trim().trim('(', ')', '[', ']', '"', '\'', '.', ':', '!', '?')
                if (cleaned.length >= 4 && looksLikeDomainOrUrlStatic(cleaned)) {
                    return cleaned
                }
            }
            return null
        }

        internal fun classifyUrlBarText(
            viewId: String,
            text: String,
            isFocused: Boolean,
            isEditable: Boolean,
            allowFocusedDisplay: Boolean = false
        ): BrowserLocation? {
            if (isEditModeUrlBarId(viewId)) return null
            if (isFocused && !(allowFocusedDisplay && !isEditable)) return null
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return BrowserLocation.NewOrBlankTab
            val extractedDomain = extractDomainCandidateFromText(trimmed)
            if (extractedDomain != null) {
                return BrowserLocation.Domain(extractedDomain)
            }
            val lower = trimmed.lowercase()
            if (NEW_TAB_HINTS.any { lower.contains(it) }) return BrowserLocation.NewOrBlankTab
            if (!isEditable && !trimmed.contains(".")) {
                return BrowserLocation.NewOrBlankTab
            }
            return null
        }

        private val BROWSER_URL_BAR_IDS = mapOf(
            "com.android.chrome" to listOf(
                "com.android.chrome:id/url_bar",
                "com.android.chrome:id/url_bar_title",
                "com.android.chrome:id/origin"
            ),
            "com.chrome.beta" to listOf(
                "com.chrome.beta:id/url_bar",
                "com.chrome.beta:id/url_bar_title"
            ),
            "com.chrome.dev" to listOf(
                "com.chrome.dev:id/url_bar",
                "com.chrome.dev:id/url_bar_title"
            ),
            "com.chrome.canary" to listOf(
                "com.chrome.canary:id/url_bar",
                "com.chrome.canary:id/url_bar_title"
            ),
            "com.brave.browser" to listOf(
                "com.brave.browser:id/url_bar",
                "com.brave.browser:id/url_bar_title"
            ),
            "com.brave.browser_beta" to listOf("com.brave.browser_beta:id/url_bar"),
            "com.brave.browser_nightly" to listOf("com.brave.browser_nightly:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "com.microsoft.emmx.beta" to listOf("com.microsoft.emmx.beta:id/url_bar"),
            "com.microsoft.emmx.canary" to listOf("com.microsoft.emmx.canary:id/url_bar"),
            "com.microsoft.emmx.dev" to listOf("com.microsoft.emmx.dev:id/url_bar"),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            "com.sec.android.app.sbrowser.beta" to listOf("com.sec.android.app.sbrowser.beta:id/location_bar_edit_text"),
            "org.mozilla.firefox" to firefoxUrlIds("org.mozilla.firefox"),
            "org.mozilla.firefox_beta" to firefoxUrlIds("org.mozilla.firefox_beta"),
            "org.mozilla.firefox_nightly" to firefoxUrlIds("org.mozilla.firefox_nightly"),
            "org.mozilla.fenix" to firefoxUrlIds("org.mozilla.fenix"),
            "org.mozilla.fenix.debug" to firefoxUrlIds("org.mozilla.fenix.debug"),
            "org.mozilla.fennec_fdroid" to firefoxUrlIds("org.mozilla.fennec_fdroid"),
            "io.github.forkmaintainers.iceraven" to firefoxUrlIds("io.github.forkmaintainers.iceraven"),
            "org.ironfoxoss.ironfox" to firefoxUrlIds("org.ironfoxoss.ironfox"),
            "net.waterfox.android.release" to firefoxUrlIds("net.waterfox.android.release"),
            "org.torproject.torbrowser" to firefoxUrlIds("org.torproject.torbrowser"),
            "org.torproject.torbrowser_alpha" to firefoxUrlIds("org.torproject.torbrowser_alpha"),
            "org.mozilla.focus" to listOf("org.mozilla.focus:id/display_url", "org.mozilla.focus:id/urlView"),
            "org.mozilla.klar" to listOf("org.mozilla.klar:id/display_url", "org.mozilla.klar:id/urlView"),
            "com.duckduckgo.mobile.android" to listOf(
                "com.duckduckgo.mobile.android:id/omnibarTextInput",
                "com.duckduckgo.mobile.android:id/url_bar"
            ),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
            "com.opera.browser.beta" to listOf("com.opera.browser.beta:id/url_field"),
            "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
            "com.opera.gx" to listOf("com.opera.gx:id/url_field"),
            "com.opera.touch" to listOf("com.opera.touch:id/url_field", "com.opera.touch:id/addressbarEdit"),
            "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
            "com.vivaldi.browser.snapshot" to listOf("com.vivaldi.browser.snapshot:id/url_bar"),
            "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
            "com.ecosia.android" to listOf("com.ecosia.android:id/url_bar"),
            "com.qwant.liberty" to firefoxUrlIds("com.qwant.liberty"),
            "com.startpage.app" to listOf("com.startpage.app:id/url_bar"),
            "app.vanadium.browser" to listOf("app.vanadium.browser:id/url_bar"),
            "org.cromite.cromite" to listOf("org.cromite.cromite:id/url_bar"),
            "mark.via.gp" to listOf("mark.via.gp:id/url_bar", "mark.via.gp:id/an"),
            "com.mycompany.app.soulbrowser" to listOf("com.mycompany.app.soulbrowser:id/editText"),
            "com.naver.whale" to listOf("com.naver.whale:id/url_bar"),
            "com.yandex.browser" to listOf("com.yandex.browser:id/bro_omnibar_address_title_text"),
            "com.android.browser" to listOf("com.android.browser:id/url"),
            "com.mi.globalbrowser" to listOf("com.mi.globalbrowser:id/url"),
            "com.heytap.browser" to listOf("com.heytap.browser:id/url_bar"),
            "com.coloros.browser" to listOf("com.coloros.browser:id/url_bar"),
            "com.vivo.browser" to listOf("com.vivo.browser:id/url_bar"),
            "com.huawei.browser" to listOf("com.huawei.browser:id/url_bar"),
            "com.UCMobile.intl" to listOf("com.UCMobile.intl:id/url_bar")
        )

        val KNOWN_BROWSER_PACKAGES: Set<String> = BROWSER_URL_BAR_IDS.keys

        fun isBrowserPackage(pkg: String): Boolean {
            if (pkg.isEmpty()) return false
            return pkg in KNOWN_BROWSER_PACKAGES ||
                pkg in discoveredBrowserPackages ||
                pkg.startsWith("org.mozilla.")
        }

        internal fun extractDomainMatchKeywords(domain: String): List<String> {
            val clean = domain.trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .substringBefore(":")
            if (clean.isEmpty()) return emptyList()

            val ignorableSubdomains = setOf("www", "m", "mobile", "en", "old", "new", "app", "web", "amp")
            val commonTlds = setOf("com", "org", "net", "edu", "gov", "io", "co", "ai", "tv", "me", "uk", "de", "jp", "fr", "ca", "au", "in", "gg", "be")
            val labels = clean.split('.').filter { it.isNotBlank() }

            val result = mutableListOf<String>()
            if (clean.length >= 4) result.add(clean)

            val stripped = labels.dropWhile { it in ignorableSubdomains }
            if (stripped.isNotEmpty()) {
                val strippedHost = stripped.joinToString(".")
                if (strippedHost.length >= 4 && strippedHost !in result) {
                    result.add(strippedHost)
                }
                val brand = stripped.firstOrNull { it.length >= 3 && it !in commonTlds }
                    ?: stripped.firstOrNull { it.length >= 2 && it !in commonTlds }
                if (brand != null && brand.length >= 3 && brand !in result) {
                    result.add(brand)
                }
            }
            return result
        }

        internal fun isCloseActiveTabMenuLabel(
            text: String,
            contentDesc: String = "",
            viewId: String = ""
        ): Boolean {
            val txt = text.trim().lowercase()
            val desc = contentDesc.trim().lowercase()
            val vid = viewId.lowercase()
            val combined = "$txt $desc $vid"
            if (combined.contains("all") || combined.contains("other") || combined.contains("group")) {
                return false
            }
            return txt == "close tab" ||
                txt == "close current tab" ||
                desc == "close tab" ||
                desc == "close current tab" ||
                vid.endsWith(":id/close_tab")
        }

        internal fun isSingleTabCloseCandidate(
            viewId: String,
            contentDesc: String,
            text: String = "",
            domainHint: String = ""
        ): Boolean {
            val vid = viewId.lowercase()
            val desc = contentDesc.lowercase()
            val txt = text.lowercase()
            val combined = "$vid $desc $txt"

            // Strictly forbid any bulk / destructive / menu / search buttons (prevents "Close all tabs")
            val forbiddenTokens = listOf(
                "close all",
                "all tabs",
                "close_all",
                "clear all",
                "delete all",
                "remove all",
                "tabs_all",
                "find in page",
                "find_in_page",
                "search",
                "menu",
                "more options",
                "tab group",
                "new tab",
                "add tab"
            )
            if (forbiddenTokens.any { combined.contains(it) }) return false
            if (vid.contains("find") || vid.contains("clear") || desc.contains("clear")) return false

            val isKnownSingleCloseId = vid.endsWith(":id/close_button") ||
                vid.endsWith(":id/tab_close_button") ||
                vid.endsWith(":id/mozac_browser_tabstray_close") ||
                vid.endsWith(":id/close_tab_button") ||
                vid.endsWith(":id/tab_item_close") ||
                vid.endsWith(":id/tab_close") ||
                vid.endsWith(":id/close_tab") ||
                vid.endsWith(":id/btn_close_tab") ||
                (vid.endsWith(":id/action_button") && desc.startsWith("close") && !desc.contains(" all"))

            val isSingleCloseDesc = desc.startsWith("close") &&
                !desc.contains(" all") &&
                (desc.contains("tab") || (domainHint.length >= 3 && desc.contains(domainHint.lowercase())))

            return isKnownSingleCloseId || isSingleCloseDesc
        }

        @Volatile
        private var activeInstance: StillpointAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isSameDomain(candidateClean: String, targetDomain: String): Boolean {
            if (candidateClean.isEmpty() || targetDomain.isEmpty()) return false
            return candidateClean == targetDomain || candidateClean.endsWith(".$targetDomain")
        }

        fun getActiveBrowserLocation(browserPackage: String): BrowserLocation? {
            val inst = activeInstance ?: return null
            if (!isBrowserPackage(browserPackage)) return null
            return try {
                inst.extractBrowserLocationAcrossWindows(browserPackage)
            } catch (_: Exception) {
                null
            }
        }

        internal fun isEmbeddedWebCloseLabel(
            contentDesc: String,
            text: String = "",
            viewId: String = ""
        ): Boolean {
            val desc = contentDesc.trim().lowercase()
            val txt = text.trim().lowercase()
            val vid = viewId.lowercase()
            val combined = "$desc $txt $vid"
            if (combined.contains("all") || combined.contains("search") || combined.contains("clear")) {
                return false
            }
            return desc == "close tab" ||
                desc == "close custom tab" ||
                desc == "close" ||
                desc == "close browser" ||
                desc == "dismiss" ||
                txt == "close" ||
                txt == "done" ||
                vid.endsWith(":id/close_button") ||
                vid.endsWith(":id/mozac_browser_toolbar_close_button")
        }

        fun closeBlockedTabAndGoHome(browserPackage: String, domain: String): Boolean {
            val inst = activeInstance ?: return false
            if (browserPackage.isEmpty() && domain.isEmpty()) return false
            inst.closingTabTargetPkg = browserPackage
            inst.closingTabUntilMs = System.currentTimeMillis() + 3200L
            inst.scope.launch {
                inst.performCloseBrowserTabAndGoHome(browserPackage, domain)
            }
            return true
        }

        fun closeEmbeddedWebsite(browserPackage: String, hostAppPackage: String = ""): Boolean {
            val inst = activeInstance ?: return false
            val target = browserPackage.ifEmpty { hostAppPackage }
            if (target.isEmpty()) return false
            inst.closingTabTargetPkg = target
            inst.closingTabUntilMs = System.currentTimeMillis() + 3200L
            inst.scope.launch {
                inst.performCloseEmbeddedWebsite(browserPackage, hostAppPackage)
            }
            return true
        }

        internal fun isStillpointOwnActivityClass(className: String?): Boolean {
            if (className.isNullOrBlank()) return false
            return className == MainActivity::class.java.name ||
                className == MindfulGateActivity::class.java.name
        }

        fun getActiveForegroundPackage(): String? {
            val inst = activeInstance ?: return null
            return inst.resolveActiveApplicationPackage() ?: lastForegroundPackage
        }

        fun isAnyBrowserWindowVisible(): Boolean =
            activeInstance?.hasVisibleBrowserWindow() == true

        fun verifyCurrentForegroundApp() {
            val inst = activeInstance ?: return
            inst.scope.launch {
                val now = System.currentTimeMillis()
                if (inst.closingTabTargetPkg != null && now < inst.closingTabUntilMs) {
                    return@launch
                }
                val fgPkg = inst.resolveActiveApplicationPackage() ?: return@launch
                if (fgPkg == inst.packageName ||
                    fgPkg in inst.launcherPackages ||
                    fgPkg == SETTINGS_PACKAGE
                ) {
                    GrayscaleController.setGrayscaleEnabled(inst, false)
                    if (!MindfulGateActivity.isCurrentlyVisible() &&
                        (fgPkg in inst.launcherPackages || fgPkg == inst.packageName)
                    ) {
                        inst.clearInterceptDebounceInternal(null)
                    }
                    if (fgPkg != inst.packageName) {
                        lastForegroundPackage = fgPkg
                        inst.checkActiveSessionExit(fgPkg)
                    }
                    return@launch
                }
                if (fgPkg == GOOGLE_APP_PACKAGE && inst.isGoogleAssistantOrGeminiContext(null)) {
                    return@launch
                }
                if (isRecentlyExited(fgPkg, now, maxAgeMs = VERIFY_POST_EXIT_SKIP_MS)) {
                    return@launch
                }
                val prevFg = lastForegroundPackage
                if (prevFg != fgPkg) {
                    lastForegroundPackage = fgPkg
                    if (!MindfulGateActivity.isCurrentlyVisible() &&
                        inst.lastInterceptedPkg != null &&
                        inst.lastInterceptedPkg != fgPkg
                    ) {
                        inst.clearInterceptDebounceInternal(inst.lastInterceptedPkg)
                    }
                }
                inst.checkActiveSessionExit(fgPkg)
                inst.handleWindowStateChangedForApp(fgPkg)
            }
        }

        fun isYouTubeShortsCurrentlyActive(): Boolean {
            val inst = activeInstance ?: return false
            val roots = inst.collectBrowserRoots(InstalledAppsProvider.YOUTUBE_PACKAGE)
            if (roots.isEmpty()) return inst.lastYouTubeShortsVisible
            val visible = inst.isYouTubeShortsVisible(roots)
            inst.lastYouTubeShortsVisible = visible
            return visible
        }

        fun exitYouTubeShortsOrGoHome(): Boolean {
            val inst = activeInstance ?: return false
            inst.closingTabTargetPkg = InstalledAppsProvider.YOUTUBE_PACKAGE
            inst.closingTabUntilMs = System.currentTimeMillis() + 2800L
            inst.scope.launch {
                inst.performExitYouTubeShortsOrGoHome()
            }
            return true
        }

        fun navigateToHome(): Boolean {
            return try {
                activeInstance?.performGlobalAction(GLOBAL_ACTION_HOME) == true
            } catch (_: Exception) {
                false
            }
        }

        fun clearAppInterceptDebounce(packageName: String? = null) {
            activeInstance?.clearInterceptDebounceInternal(packageName)
        }

        fun onWebsiteSessionExitedInsideBrowser(browserPackage: String) {
            val inst = activeInstance ?: return
            if (browserPackage.isEmpty() || !isBrowserPackage(browserPackage)) return
            inst.clearInterceptDebounceInternal(browserPackage)
            inst.scope.launch {
                inst.checkAndInterceptApp(browserPackage, skipWebsiteDeferral = true)
            }
        }

        fun isServiceEnabled(context: Context): Boolean {
            if (_isConnected.value) return true

            val expected = ComponentName(context, StillpointAccessibilityService::class.java)
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabledList = try {
                am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            } catch (_: Exception) {
                null
            }
            if (enabledList != null) {
                val matched = enabledList.any { info ->
                    val si = info.resolveInfo?.serviceInfo
                    si != null &&
                        si.packageName.equals(expected.packageName, ignoreCase = true) &&
                        si.name.equals(expected.className, ignoreCase = true)
                }
                if (matched) return true
            }

            val enabledServices = try {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            } catch (_: Exception) {
                null
            } ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component != null &&
                    component.packageName.equals(expected.packageName, ignoreCase = true) &&
                    component.className.equals(expected.className, ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }

        fun openAccessibilitySettingsIntent(): Intent {
            return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
