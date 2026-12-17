package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppGroupEntity
import com.example.data.local.AppRuleEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.DailyStatEntity
import com.example.data.local.FocusModePrefs
import com.example.data.local.FocusPresetEntity
import com.example.data.local.SessionLogEntity
import com.example.data.local.StillpointSettings
import com.example.data.system.DateUtils
import com.example.data.system.GroupWithUsage
import com.example.data.system.InstalledAppInfo
import com.example.data.system.RuleEvaluation
import com.example.data.system.StillpointRepository
import com.example.data.system.WebsiteEvaluation
import com.example.data.system.WebsitePack
import com.example.data.system.WeeklyReportSummary
import com.example.service.LiveFocusModeState
import com.example.service.LiveSessionState
import com.example.service.SessionTimerService
import com.example.service.StillpointAccessibilityService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionSnapshot(
    val hasUsageAccess: Boolean = false,
    val hasAccessibility: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasBackgroundBattery: Boolean = false,
    val hasNotifications: Boolean = false,
    val supportsLiveUpdates: Boolean = false,
    val hasPromotedNotifications: Boolean = true,
    val hasWriteSecureSettings: Boolean = false
) {
    val readinessCount: Int
        get() = listOf(
            hasAccessibility,
            hasBackgroundBattery,
            hasUsageAccess,
            hasNotifications,
            hasOverlayPermission
        ).count { it }

    val corePermissionsReady: Boolean
        get() = hasAccessibility && hasBackgroundBattery && hasUsageAccess
}

data class StillpointUiState(
    val hasLoadedPrefs: Boolean = false,
    val settings: StillpointSettings = StillpointSettings(),
    val todayStat: DailyStatEntity = DailyStatEntity(dateKey = DateUtils.todayKey()),
    val groups: List<GroupWithUsage> = emptyList(),
    val allRules: List<RuleEvaluation> = emptyList(),
    val blockedWebsites: List<BlockedWebsiteEntity> = emptyList(),
    val websiteEvaluations: List<WebsiteEvaluation> = emptyList(),
    val schedules: List<BlockingScheduleEntity> = emptyList(),
    val weeklyReport: WeeklyReportSummary? = null,
    val recentSessions: List<SessionLogEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val liveSession: LiveSessionState? = null,
    val liveFocusMode: LiveFocusModeState? = null,
    val focusModePrefs: FocusModePrefs = FocusModePrefs(),
    val focusPresets: List<FocusPresetEntity> = emptyList(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val websitePacks: List<WebsitePack> = emptyList(),
    val domainTestResult: String? = null,
    val blocksPausedRemainingSeconds: Long = 0L,
    val grayscalePausedRemainingSeconds: Long = 0L,
    val pausedAppRemainingSeconds: Map<String, Long> = emptyMap(),
    val pausedGroupRemainingSeconds: Map<Long, Long> = emptyMap()
)

class StillpointViewModel(
    private val repository: StillpointRepository
) : ViewModel() {

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _permissions = MutableStateFlow(
        repository.permissionChecker?.readSnapshot() ?: PermissionSnapshot()
    )
    private val _domainTestResult = MutableStateFlow<String?>(null)

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val effectiveFocusModeFlow: kotlinx.coroutines.flow.Flow<Pair<FocusModePrefs, LiveFocusModeState?>> =
        repository.focusModeFlow
            .distinctUntilChanged()
            .flatMapLatest { prefs ->
                if (prefs.isActiveAt()) {
                    combine(
                        SessionTimerService.liveFocusMode,
                        repository.observeGroupsWithUsage(),
                        tickerFlow
                    ) { serviceLive, groups, nowMs ->
                        if (prefs.isActiveAt(nowMs)) {
                            val isIndefiniteFixed = prefs.isIndefinite && !prefs.isPomodoro
                            val remSec = if (isIndefiniteFixed) {
                                0L
                            } else {
                                ((prefs.endsAtMillis - nowMs) + 999L) / 1000L
                            }
                            val elapsedSec = if (prefs.startedAtMillis > 0L) {
                                ((nowMs - prefs.startedAtMillis).coerceAtLeast(0L)) / 1000L
                            } else {
                                0L
                            }
                            val totalSec = if (isIndefiniteFixed) {
                                0L
                            } else {
                                (prefs.durationMinutes * 60L).coerceAtLeast(1L)
                            }
                            val groupedPkgs = groups
                                .filter { it.group.id in prefs.blockedGroupIds }
                                .flatMap { grp -> grp.apps.map { it.rule.packageName } }
                            val groupedDoms = groups
                                .filter { it.group.id in prefs.blockedGroupIds }
                                .flatMap { grp -> grp.websites.map { it.domain.lowercase() } }
                            val pkgCount = (prefs.blockedPackages + groupedPkgs).size
                            val domCount = (prefs.blockedDomains + groupedDoms).size

                            val live = serviceLive ?: LiveFocusModeState(
                                label = prefs.label,
                                remainingSeconds = remSec,
                                totalSeconds = totalSec,
                                blockedPackagesCount = if (prefs.isBreakPhase) 0 else pkgCount,
                                blockedDomainsCount = if (prefs.isBreakPhase) 0 else domCount,
                                timerMode = prefs.timerMode,
                                isBreakPhase = prefs.isBreakPhase,
                                currentCycle = prefs.currentCycle,
                                totalCycles = prefs.totalCycles,
                                pomodoroWorkMinutes = prefs.pomodoroWorkMinutes,
                                pomodoroBreakMinutes = prefs.pomodoroBreakMinutes,
                                isIndefinite = prefs.isIndefinite || (prefs.isPomodoro && prefs.totalCycles <= 0),
                                elapsedSeconds = elapsedSec
                            )
                            prefs to live
                        } else {
                            FocusModePrefs() to null
                        }
                    }
                } else {
                    flowOf(FocusModePrefs() to null)
                }
            }
            .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val blocksPausedRemainingFlow: kotlinx.coroutines.flow.Flow<Long> =
        repository.settingsFlow
            .map { it.blocksPausedUntilMillis }
            .distinctUntilChanged()
            .flatMapLatest { until ->
                if (until > System.currentTimeMillis()) {
                    tickerFlow.map { nowMs ->
                        if (until > nowMs) ((until - nowMs) + 999L) / 1000L else 0L
                    }.distinctUntilChanged()
                } else {
                    flowOf(0L)
                }
            }
            .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val grayscalePausedRemainingFlow: kotlinx.coroutines.flow.Flow<Long> =
        repository.settingsFlow
            .map { it.grayscalePausedUntilMillis }
            .distinctUntilChanged()
            .flatMapLatest { until ->
                if (until > System.currentTimeMillis()) {
                    tickerFlow.map { nowMs ->
                        if (until > nowMs) ((until - nowMs) + 999L) / 1000L else 0L
                    }.distinctUntilChanged()
                } else {
                    flowOf(0L)
                }
            }
            .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val pausedAppsRemainingFlow: kotlinx.coroutines.flow.Flow<Map<String, Long>> =
        repository.settingsFlow
            .map { it.pausedAppsUntilMillis }
            .distinctUntilChanged()
            .flatMapLatest { pausedMap ->
                val nowInit = System.currentTimeMillis()
                if (pausedMap.values.any { it > nowInit }) {
                    tickerFlow.map { nowMs ->
                        pausedMap.mapNotNull { (pkg, until) ->
                            if (until > nowMs) pkg to (((until - nowMs) + 999L) / 1000L) else null
                        }.toMap()
                    }.distinctUntilChanged()
                } else {
                    flowOf(emptyMap())
                }
            }
            .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val pausedGroupsRemainingFlow: kotlinx.coroutines.flow.Flow<Map<Long, Long>> =
        repository.settingsFlow
            .map { it.pausedGroupsUntilMillis }
            .distinctUntilChanged()
            .flatMapLatest { pausedMap ->
                val nowInit = System.currentTimeMillis()
                if (pausedMap.values.any { it > nowInit }) {
                    tickerFlow.map { nowMs ->
                        pausedMap.mapNotNull { (gid, until) ->
                            if (until > nowMs) gid to (((until - nowMs) + 999L) / 1000L) else null
                        }.toMap()
                    }.distinctUntilChanged()
                } else {
                    flowOf(emptyMap())
                }
            }
            .distinctUntilChanged()

    private val baseDataFlow = combine(
        repository.settingsFlow,
        repository.observeTodayStat(),
        repository.observeGroupsWithUsage(),
        repository.observeAllEvaluatedRules(),
        repository.observeAllEvaluatedWebsites()
    ) { settings, today, groups, rules, websiteEvals ->
        BaseTuple(settings, today, groups, rules, websiteEvals.map { it.site }, websiteEvals)
    }

    private val analyticsFlow = combine(
        repository.observeWeeklyReport(),
        repository.recentSessionsFlow,
        SessionTimerService.liveSession,
        _installedApps,
        combine(
            blocksPausedRemainingFlow,
            grayscalePausedRemainingFlow,
            pausedAppsRemainingFlow,
            pausedGroupsRemainingFlow
        ) { allSec, graySec, appMap, groupMap -> PauseTimings(allSec, graySec, appMap, groupMap) }
    ) { report, sessions, live, installed, pauses ->
        AnalyticsTuple(
            report = report,
            sessions = sessions,
            live = live,
            installed = installed,
            blocksPausedRemainingSeconds = pauses.blocksPausedRemainingSeconds,
            grayscalePausedRemainingSeconds = pauses.grayscalePausedRemainingSeconds,
            pausedAppRemainingSeconds = pauses.pausedAppRemainingSeconds,
            pausedGroupRemainingSeconds = pauses.pausedGroupRemainingSeconds
        )
    }

    private val secondaryFlow = combine(
        repository.schedulesFlow,
        effectiveFocusModeFlow,
        repository.focusPresetsFlow,
        combine(_permissions, StillpointAccessibilityService.isConnected) { perms, a11yConnected ->
            perms.copy(hasAccessibility = perms.hasAccessibility || a11yConnected)
        },
        _domainTestResult
    ) { schedules, focusPair, presets, perms, domainTest ->
        SecondaryTuple(schedules, focusPair, presets, perms, domainTest)
    }

    val uiState: StateFlow<StillpointUiState> = combine(
        baseDataFlow,
        analyticsFlow,
        secondaryFlow
    ) { base, analytics, secondary ->
        StillpointUiState(
            hasLoadedPrefs = true,
            settings = base.settings,
            todayStat = base.today,
            groups = base.groups,
            allRules = base.rules,
            blockedWebsites = base.websites,
            websiteEvaluations = base.websiteEvals,
            schedules = secondary.schedules,
            weeklyReport = analytics.report,
            recentSessions = analytics.sessions,
            installedApps = analytics.installed,
            liveSession = analytics.live,
            liveFocusMode = secondary.focusPair.second,
            focusModePrefs = secondary.focusPair.first,
            focusPresets = secondary.presets,
            permissions = secondary.perms,
            websitePacks = repository.websitePacks,
            domainTestResult = secondary.domainTest,
            blocksPausedRemainingSeconds = analytics.blocksPausedRemainingSeconds,
            grayscalePausedRemainingSeconds = analytics.grayscalePausedRemainingSeconds,
            pausedAppRemainingSeconds = analytics.pausedAppRemainingSeconds,
            pausedGroupRemainingSeconds = analytics.pausedGroupRemainingSeconds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StillpointUiState(websitePacks = repository.websitePacks)
    )

    init {
        refreshSystemState()
    }

    fun refreshPermissionsNow() {
        val snapshot = repository.permissionChecker?.readSnapshot() ?: return
        _permissions.value = snapshot.copy(
            hasAccessibility = snapshot.hasAccessibility || StillpointAccessibilityService.isConnected.value
        )
    }

    fun refreshSystemState() {
        refreshPermissionsNow()
        viewModelScope.launch {
            repository.ensureDailyResetAndSyncUsage()
            _installedApps.value = repository.installedAppsProvider.getLaunchableApps()
            refreshPermissionsNow()
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = repository.installedAppsProvider.getLaunchableApps()
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun saveSchedule(schedule: BlockingScheduleEntity) {
        val trimmed = schedule.name.trim()
        if (trimmed.isEmpty()) {
            _snackbarMessage.value = "Please enter a schedule name"
            return
        }
        viewModelScope.launch {
            repository.saveSchedule(schedule.copy(name = trimmed))
            _snackbarMessage.value = "Saved schedule \"$trimmed\""
        }
    }

    fun toggleSchedule(schedule: BlockingScheduleEntity) {
        viewModelScope.launch {
            repository.toggleSchedule(schedule)
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            repository.deleteSchedule(scheduleId)
            _snackbarMessage.value = "Schedule deleted"
        }
    }

    fun startFocusMode(
        label: String,
        durationMinutes: Int,
        blockedPackages: Set<String>,
        blockedDomains: Set<String>,
        blockedGroupIds: Set<Long> = emptySet(),
        timerMode: String = FocusPresetEntity.TIMER_MODE_FIXED,
        pomodoroWorkMinutes: Int = 25,
        pomodoroBreakMinutes: Int = 5,
        pomodoroCycles: Int = 4,
        isIndefinite: Boolean = false,
        onStarted: (hasBlockedDomains: Boolean) -> Unit
    ) {
        if (blockedPackages.isEmpty() && blockedDomains.isEmpty() && blockedGroupIds.isEmpty()) {
            _snackbarMessage.value = "Select at least one group, app, or website to focus"
            return
        }
        val resolvedIndefinite = isIndefinite ||
            (timerMode == FocusPresetEntity.TIMER_MODE_POMODORO && pomodoroCycles <= 0) ||
            (timerMode != FocusPresetEntity.TIMER_MODE_POMODORO && durationMinutes <= 0)
        viewModelScope.launch {
            val started = repository.startFocusMode(
                label = label,
                durationMinutes = durationMinutes,
                blockedPackages = blockedPackages,
                blockedDomains = blockedDomains,
                blockedGroupIds = blockedGroupIds,
                timerMode = timerMode,
                pomodoroWorkMinutes = pomodoroWorkMinutes,
                pomodoroBreakMinutes = pomodoroBreakMinutes,
                pomodoroCycles = pomodoroCycles,
                isIndefinite = resolvedIndefinite
            )
            _snackbarMessage.value = when {
                started.isPomodoro && started.isIndefinite ->
                    "${started.label} started • ${started.pomodoroWorkMinutes}m/${started.pomodoroBreakMinutes}m (Indefinite)"
                started.isPomodoro ->
                    "${started.label} started • ${started.pomodoroWorkMinutes}m/${started.pomodoroBreakMinutes}m × ${started.totalCycles}"
                started.isIndefinite ->
                    "${started.label} enabled until you disable it"
                else ->
                    "${started.label} started for ${DateUtils.formatMinutes(started.durationMinutes)}"
            }
            onStarted(blockedDomains.isNotEmpty() || blockedGroupIds.isNotEmpty())
        }
    }

    fun startFocusFromPreset(
        preset: FocusPresetEntity,
        onStarted: (hasBlockedDomains: Boolean) -> Unit
    ) {
        val pkgs = DateUtils.parseStringCsv(preset.targetPackagesCsv)
        val domains = DateUtils.parseStringCsv(preset.targetDomainsCsv)
        val groupIds = DateUtils.parseLongCsv(preset.targetGroupIdsCsv)
        if (pkgs.isEmpty() && domains.isEmpty() && groupIds.isEmpty()) {
            _snackbarMessage.value = "Edit \"${preset.name}\" to choose groups, apps, or websites first"
            return
        }
        startFocusMode(
            label = preset.name,
            durationMinutes = preset.durationMinutes,
            blockedPackages = pkgs,
            blockedDomains = domains,
            blockedGroupIds = groupIds,
            timerMode = preset.timerMode,
            pomodoroWorkMinutes = preset.pomodoroWorkMinutes,
            pomodoroBreakMinutes = preset.pomodoroBreakMinutes,
            pomodoroCycles = preset.pomodoroCycles,
            isIndefinite = preset.isIndefinite,
            onStarted = onStarted
        )
    }

    fun skipBreakPhase(onSkipped: () -> Unit) {
        viewModelScope.launch {
            repository.skipBreakPhase()
            _snackbarMessage.value = "Break skipped — Focus resumed"
            onSkipped()
        }
    }

    fun saveFocusPreset(
        preset: FocusPresetEntity,
        onSaved: () -> Unit = {}
    ) {
        val trimmed = preset.name.trim()
        if (trimmed.isEmpty()) {
            _snackbarMessage.value = "Enter a Focus profile name"
            return
        }
        viewModelScope.launch {
            repository.saveFocusPreset(preset.copy(name = trimmed))
            _snackbarMessage.value = if (preset.id == 0L) "Saved Focus profile \"$trimmed\"" else "Updated \"$trimmed\""
            onSaved()
        }
    }

    fun deleteFocusPreset(presetId: Long) {
        viewModelScope.launch {
            repository.deleteFocusPreset(presetId)
            _snackbarMessage.value = "Focus profile deleted"
        }
    }

    fun endFocusModeEarly(onEnded: () -> Unit) {
        viewModelScope.launch {
            repository.endFocusMode()
            _snackbarMessage.value = "Focus Mode ended"
            onEnded()
        }
    }

    fun saveGroup(id: Long = 0L, name: String, dailyLimitMinutes: Int, colorArgb: Long) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _snackbarMessage.value = "Please enter a group name"
            return
        }
        viewModelScope.launch {
            repository.createOrUpdateGroup(
                AppGroupEntity(
                    id = id,
                    name = trimmed,
                    dailyLimitMinutes = dailyLimitMinutes.coerceIn(0, 600),
                    colorArgb = colorArgb
                )
            )
            _snackbarMessage.value = if (id == 0L) "Created group \"$trimmed\"" else "Updated \"$trimmed\""
        }
    }

    fun saveGroupWithMembers(
        id: Long = 0L,
        name: String,
        dailyLimitMinutes: Int,
        colorArgb: Long,
        selectedApps: List<InstalledAppInfo>,
        selectedWebsiteIds: Set<Long>,
        newDomains: List<String>,
        allAppsExcept: Boolean = false,
        excludedPackages: Set<String> = emptySet(),
        grayscaleEnabled: Boolean = false,
        lockAfterDailyGoal: Boolean = false,
        fixedSessionMinutes: Int = 0,
        reopenCooldownSeconds: Int = 0,
        onSaved: (savedGroupId: Long) -> Unit = {}
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _snackbarMessage.value = "Please enter a group name"
            return
        }
        viewModelScope.launch {
            val focusOnly = dailyLimitMinutes <= 0
            val savedId = repository.saveGroupWithMembers(
                id = id,
                name = trimmed,
                dailyLimitMinutes = dailyLimitMinutes,
                colorArgb = colorArgb,
                selectedApps = selectedApps,
                selectedWebsiteIds = selectedWebsiteIds,
                newDomains = newDomains,
                allAppsExcept = allAppsExcept,
                excludedPackages = excludedPackages,
                allInstalledApps = _installedApps.value,
                focusOnlyGroup = focusOnly,
                grayscaleEnabled = grayscaleEnabled,
                lockAfterDailyGoal = lockAfterDailyGoal,
                fixedSessionMinutes = fixedSessionMinutes,
                reopenCooldownSeconds = reopenCooldownSeconds
            )
            _snackbarMessage.value = when {
                focusOnly && id == 0L -> "Created \"$trimmed\" (no daily limit)"
                allAppsExcept -> "Saved \"$trimmed\" guarding all new apps except ${excludedPackages.size}"
                id == 0L -> "Created \"$trimmed\" with ${selectedApps.size} apps"
                else -> "Updated \"$trimmed\""
            }
            onSaved(savedId)
        }
    }

    fun deleteGroup(groupId: Long, deleteSubLimits: Boolean = false) {
        viewModelScope.launch {
            repository.deleteGroup(groupId, deleteSubLimits = deleteSubLimits)
            _snackbarMessage.value = if (deleteSubLimits) {
                "Deleted group and all sub-limits"
            } else {
                "Deleted group • Sub-limits kept individually"
            }
        }
    }

    fun addOrUpdateAppRule(
        packageName: String,
        appName: String,
        groupId: Long?,
        individualLimitMinutes: Int,
        mindfulPauseSeconds: Int,
        maxDailyOpens: Int,
        isManuallyBlocked: Boolean = false,
        mindfulPauseEnabled: Boolean = true,
        grayscaleEnabled: Boolean = false,
        grayscaleExemptFromGroup: Boolean = false,
        fixedSessionMinutes: Int = 0,
        reopenCooldownSeconds: Int = 0
    ) {
        viewModelScope.launch {
            val existing = uiState.value.allRules.firstOrNull { it.rule.packageName == packageName }?.rule
            val safeExempt = groupId != null && grayscaleExemptFromGroup && !grayscaleEnabled
            val safeCooldownSec = reopenCooldownSeconds.coerceIn(0, 14_400)
            val updated = (existing ?: AppRuleEntity(packageName = packageName, appName = appName)).copy(
                appName = appName,
                groupId = groupId,
                individualLimitMinutes = individualLimitMinutes.coerceIn(0, 600),
                mindfulPauseSeconds = mindfulPauseSeconds.coerceIn(0, 120),
                mindfulPauseEnabled = mindfulPauseEnabled,
                maxDailyOpens = maxDailyOpens.coerceIn(0, 100),
                isManuallyBlocked = isManuallyBlocked,
                grayscaleEnabled = grayscaleEnabled,
                grayscaleExemptFromGroup = safeExempt,
                fixedSessionMinutes = fixedSessionMinutes.coerceIn(0, 240),
                reopenCooldownMinutes = safeCooldownSec / 60,
                reopenCooldownSeconds = safeCooldownSec,
                isEnabled = true
            )
            repository.upsertAppRule(updated)
            _snackbarMessage.value = if (isManuallyBlocked) {
                "$appName set to Completely Blocked"
            } else {
                "Saved rules for $appName"
            }
        }
    }

    fun toggleManualBlock(rule: AppRuleEntity) {
        viewModelScope.launch {
            val newBlocked = !rule.isManuallyBlocked
            repository.upsertAppRule(rule.copy(isManuallyBlocked = newBlocked))
            _snackbarMessage.value = if (newBlocked) {
                "${rule.appName} is now completely blocked"
            } else {
                "${rule.appName} unblocked"
            }
        }
    }

    fun removeAppRule(packageName: String) {
        viewModelScope.launch {
            repository.deleteAppRule(packageName)
            _snackbarMessage.value = "Removed app from Still Point limits"
        }
    }

    fun addWebsite(
        rawDomain: String,
        groupId: Long? = null,
        isManuallyBlocked: Boolean = false
    ) {
        viewModelScope.launch {
            val ok = repository.addBlockedWebsite(
                rawDomain = rawDomain,
                groupId = groupId,
                isManuallyBlocked = isManuallyBlocked
            )
            _snackbarMessage.value = if (ok) {
                "Added ${repository.normalizeDomain(rawDomain)}"
            } else {
                "Enter a valid domain like youtube.com"
            }
        }
    }

    fun saveWebsiteRule(
        existingId: Long? = null,
        rawDomain: String,
        groupId: Long?,
        individualLimitMinutes: Int,
        mindfulPauseSeconds: Int,
        maxDailyOpens: Int,
        isManuallyBlocked: Boolean,
        mindfulPauseEnabled: Boolean = true,
        grayscaleEnabled: Boolean = false,
        reopenCooldownSeconds: Int = 0
    ) {
        viewModelScope.launch {
            val ok = repository.saveWebsiteRule(
                existingId = existingId,
                rawDomain = rawDomain,
                groupId = groupId,
                individualLimitMinutes = individualLimitMinutes,
                mindfulPauseSeconds = mindfulPauseSeconds,
                maxDailyOpens = maxDailyOpens,
                isManuallyBlocked = isManuallyBlocked,
                mindfulPauseEnabled = mindfulPauseEnabled,
                grayscaleEnabled = grayscaleEnabled,
                reopenCooldownSeconds = reopenCooldownSeconds
            )
            val clean = repository.normalizeDomain(rawDomain)
            _snackbarMessage.value = when {
                !ok -> "Enter a valid domain like youtube.com"
                isManuallyBlocked -> "$clean set to Completely Blocked"
                else -> "Saved rules for $clean"
            }
        }
    }

    fun toggleWebsite(site: BlockedWebsiteEntity) {
        viewModelScope.launch {
            repository.toggleBlockedWebsite(site)
        }
    }

    fun toggleWebsiteManualBlock(site: BlockedWebsiteEntity) {
        viewModelScope.launch {
            val updated = !site.isManuallyBlocked
            repository.toggleWebsiteManualBlock(site)
            _snackbarMessage.value = if (updated) {
                "${site.domain} set to always blocked"
            } else if (site.groupId != null) {
                "${site.domain} now shares group time limit"
            } else {
                "${site.domain} updated"
            }
        }
    }

    fun assignWebsiteToGroup(site: BlockedWebsiteEntity, groupId: Long?) {
        viewModelScope.launch {
            repository.assignWebsiteToGroup(site, groupId)
            _snackbarMessage.value = if (groupId != null) {
                "Assigned ${site.domain} to group"
            } else {
                "Moved ${site.domain} to standalone websites"
            }
        }
    }

    fun deleteWebsite(id: Long) {
        viewModelScope.launch {
            repository.deleteBlockedWebsite(id)
        }
    }

    fun addWebsitePack(pack: WebsitePack, groupId: Long? = null) {
        viewModelScope.launch {
            repository.enableWebsitePack(pack, groupId = groupId)
            _snackbarMessage.value = "Added ${pack.title} domains"
        }
    }

    fun testDomainAgainstShield(rawQuery: String) {
        viewModelScope.launch {
            val clean = repository.normalizeDomain(rawQuery)
            if (clean.isEmpty()) {
                _domainTestResult.value = "Enter a domain to test"
                return@launch
            }
            val matched = repository.findMatchingBlockedDomain(clean)
            _domainTestResult.value = if (matched != null) {
                "Blocked by rule: $matched (Accessibility Browser Guard)"
            } else {
                "Allowed — $clean is not in your active blocklist"
            }
        }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setDailyGoalMinutes(minutes)
            repository.ensureDailyResetAndSyncUsage()
        }
    }

    fun setShieldMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShieldMonitoringEnabled(enabled)
        }
    }

    fun pauseAllBlocksForMinutes(minutes: Int, onPaused: () -> Unit = {}) {
        viewModelScope.launch {
            if (uiState.value.settings.isPauseBlocksDisabled) {
                _snackbarMessage.value = "Pause All Blocks is turned off in protection settings"
                return@launch
            }
            val clamped = minutes.coerceIn(1, 720)
            val until = repository.pauseAllBlocksForMinutes(clamped)
            if (until > 0L) {
                _snackbarMessage.value = "All blocks paused for ${DateUtils.formatMinutes(clamped)}"
                onPaused()
            }
        }
    }

    fun resumeAllBlocksNow(onResumed: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resumeAllBlocksNow()
            _snackbarMessage.value = "All blocks resumed"
            onResumed()
        }
    }

    fun pauseAppBlocksForMinutes(
        packageName: String,
        appName: String,
        minutes: Int,
        onPaused: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (uiState.value.settings.isPauseBlocksDisabled) {
                _snackbarMessage.value = "Pausing blocks is turned off in protection settings"
                return@launch
            }
            val clamped = minutes.coerceIn(1, 480)
            val until = repository.pauseAppBlocksForMinutes(packageName, clamped)
            if (until > 0L) {
                _snackbarMessage.value = "Paused $appName blocks for ${DateUtils.formatMinutes(clamped)}"
                onPaused()
            }
        }
    }

    fun resumeAppBlocksNow(packageName: String, appName: String, onResumed: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resumeAppBlocksNow(packageName)
            _snackbarMessage.value = "Resumed blocks for $appName"
            onResumed()
        }
    }

    fun pauseSelectedLimitsForMinutes(
        packages: Set<String>,
        groupIds: Set<Long>,
        minutes: Int,
        onPaused: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (uiState.value.settings.isPauseBlocksDisabled) {
                _snackbarMessage.value = "Pausing blocks is turned off in protection settings"
                return@launch
            }
            if (packages.isEmpty() && groupIds.isEmpty()) return@launch
            val clamped = minutes.coerceIn(1, 480)
            val until = repository.pauseSelectedLimitsForMinutes(packages, groupIds, clamped)
            if (until > 0L) {
                val totalSelected = packages.size + groupIds.size
                val label = if (totalSelected == 1) {
                    if (groupIds.size == 1) {
                        uiState.value.groups.firstOrNull { it.group.id == groupIds.first() }?.group?.name ?: "1 group"
                    } else {
                        val pkg = packages.first()
                        uiState.value.allRules.firstOrNull { it.rule.packageName == pkg }?.rule?.appName
                            ?: uiState.value.installedApps.firstOrNull { it.packageName == pkg }?.appName
                            ?: "1 app"
                    }
                } else {
                    "$totalSelected selected limits"
                }
                _snackbarMessage.value = "Paused $label for ${DateUtils.formatMinutes(clamped)}"
                onPaused()
            }
        }
    }

    fun resumeGroupBlocksNow(groupId: Long, groupName: String, onResumed: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resumeGroupBlocksNow(groupId)
            _snackbarMessage.value = "Resumed blocks for $groupName"
            onResumed()
        }
    }

    fun resumeAllSelectivePausesNow(onResumed: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resumeAllSelectivePausesNow()
            _snackbarMessage.value = "Resumed all paused apps and groups"
            onResumed()
        }
    }

    fun pauseGrayscaleForMinutes(minutes: Int, onPaused: () -> Unit = {}) {
        viewModelScope.launch {
            val clamped = minutes.coerceIn(1, 480)
            val until = repository.pauseGrayscaleForMinutes(clamped)
            if (until > 0L) {
                _snackbarMessage.value = "Grayscale paused for ${DateUtils.formatMinutes(clamped)} • Other limits remain active"
                onPaused()
            }
        }
    }

    fun resumeGrayscaleNow(onResumed: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resumeGrayscaleNow()
            _snackbarMessage.value = "Grayscale resumed"
            onResumed()
        }
    }

    fun setFloatingTimerPreferred(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFloatingTimerPreferred(enabled)
        }
    }

    fun setCompactTimerOverlay(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCompactTimerOverlay(enabled)
        }
    }

    fun setFloatingTimerScale(scale: Float) {
        viewModelScope.launch {
            repository.setFloatingTimerScale(scale)
        }
    }

    fun setFloatingTimerOpacity(opacity: Float) {
        viewModelScope.launch {
            repository.setFloatingTimerOpacity(opacity)
        }
    }

    fun setMindfulPauseGloballyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMindfulPauseGloballyEnabled(enabled)
            _snackbarMessage.value = if (enabled) {
                "Mindful Pause popups enabled"
            } else {
                "Mindful Pause popups off • Daily limits & schedules stay active"
            }
        }
    }

    fun setMindfulPauseVisualStyle(style: String) {
        viewModelScope.launch {
            repository.setMindfulPauseVisualStyle(style)
        }
    }

    fun setMindfulPausePresenceCheckEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMindfulPausePresenceCheckEnabled(enabled)
            _snackbarMessage.value = if (enabled) {
                "Mindful Pause 10s presence check enabled"
            } else {
                "Mindful Pause presence check disabled"
            }
        }
    }

    fun setDefaultMindfulSessionMinutes(minutes: Int) {
        val safe = minutes.coerceIn(
            StillpointSettings.MIN_MINDFUL_SESSION_MINUTES,
            StillpointSettings.MAX_MINDFUL_SESSION_MINUTES
        )
        viewModelScope.launch {
            repository.setDefaultMindfulSessionMinutes(safe)
            _snackbarMessage.value = "Default app open time set to ${DateUtils.formatMinutes(safe)}"
        }
    }

    fun setGroupsLockedAfterDailyGoal(lockedGroupIds: Set<Long>) {
        viewModelScope.launch {
            repository.setGroupsLockedAfterDailyGoal(lockedGroupIds)
            _snackbarMessage.value = if (lockedGroupIds.isEmpty()) {
                "Cleared daily goal group locks"
            } else {
                val label = if (lockedGroupIds.size == 1) "1 group" else "${lockedGroupIds.size} groups"
                "$label will lock after your daily goal"
            }
        }
    }

    fun setThemePreset(preset: String) {
        viewModelScope.launch {
            repository.setThemePreset(preset)
        }
    }

    fun setThemeDarkMode(mode: String) {
        viewModelScope.launch {
            repository.setThemeDarkMode(mode)
        }
    }

    fun setCustomAccentColorArgb(argb: Long) {
        viewModelScope.launch {
            repository.setCustomAccentColorArgb(argb)
        }
    }

    fun setAnimationSpeed(speed: String) {
        viewModelScope.launch {
            repository.setAnimationSpeed(speed)
        }
    }

    fun setAnimationSpeedMultiplier(multiplier: Float) {
        viewModelScope.launch {
            repository.setAnimationSpeedMultiplier(multiplier)
        }
    }

    fun setAeroAnimatedBubbles(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAeroAnimatedBubbles(enabled)
        }
    }

    fun setSettingsPasscode(newPin: String) {
        viewModelScope.launch {
            val saved = repository.setSettingsPasscode(newPin)
            _snackbarMessage.value = if (saved) {
                "Limits passcode lock enabled"
            } else {
                "Enter a 4 to 8 digit numeric passcode"
            }
        }
    }

    fun clearSettingsPasscode() {
        viewModelScope.launch {
            repository.clearSettingsPasscode()
            _snackbarMessage.value = "Limits passcode lock removed"
        }
    }

    fun verifySettingsPasscode(pin: String): Boolean {
        return repository.verifySettingsPasscode(pin, uiState.value.settings)
    }

    fun setPauseBlocksDifficulty(difficulty: String) {
        viewModelScope.launch {
            repository.setPauseBlocksDifficulty(difficulty)
        }
    }

    fun setPauseBlocksDisabled(disabled: Boolean) {
        viewModelScope.launch {
            repository.setPauseBlocksDisabled(disabled)
        }
    }

    fun setPauseRequireWait(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPauseRequireWait(enabled)
        }
    }

    fun setPauseRequirePhrase(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPauseRequirePhrase(enabled)
        }
    }

    fun setPauseRequirePasscode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPauseRequirePasscode(enabled)
        }
    }

    fun setPauseWaitSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.setPauseWaitSeconds(seconds)
        }
    }

    fun setPauseCustomPhrase(phrase: String) {
        viewModelScope.launch {
            repository.setPauseCustomPhrase(phrase)
        }
    }

    fun setIgnoredOverviewPackages(packages: Set<String>) {
        viewModelScope.launch {
            repository.setIgnoredOverviewPackages(packages)
            _snackbarMessage.value = if (packages.isEmpty()) {
                "Showing all apps in Weekly Overview"
            } else {
                "Ignoring ${packages.size} ${if (packages.size == 1) "app" else "apps"} in Weekly Overview"
            }
        }
    }

    fun setMindfulPauseShowOpens(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMindfulPauseShowOpens(enabled)
        }
    }

    fun setMindfulPauseShowTimeRemaining(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMindfulPauseShowTimeRemaining(enabled)
        }
    }

    fun setMindfulPauseShowTotalScreenTime(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMindfulPauseShowTotalScreenTime(enabled)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setHasCompletedOnboarding(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            repository.setHasCompletedOnboarding(false)
        }
    }

    fun applyAppChecklistSelection(
        allAppsExcept: Boolean,
        selectedPackages: Set<String>,
        targetGroupId: Long?
    ) {
        viewModelScope.launch {
            repository.applyAppChecklistSelection(
                allAppsExcept = allAppsExcept,
                selectedPackages = selectedPackages,
                targetGroupId = targetGroupId,
                installedApps = _installedApps.value
            )
            _snackbarMessage.value = if (allAppsExcept) {
                "Auto-guarding all current & new apps except ${selectedPackages.size}"
            } else {
                "Guarding ${selectedPackages.size} selected apps"
            }
        }
    }

    suspend fun exportLimitsBackupJson(): Pair<String, com.example.data.system.LimitsBackupSummary> {
        return repository.exportLimitsBackupJson()
    }

    fun parseLimitsBackupSummary(rawJson: String): Result<com.example.data.system.LimitsBackupSummary> {
        return runCatching { repository.parseLimitsBackupSummary(rawJson) }
    }

    fun restoreLimitsBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching { repository.restoreLimitsBackupJson(rawJson) }
                .onSuccess { summary ->
                    _snackbarMessage.value = "Restored ${summary.formatCountsLine()}"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Could not restore backup file"
                }
        }
    }

    fun showStatusMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun setMindfulPausePresenceCheckIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.setMindfulPausePresenceCheckIntervalSeconds(seconds)
            val safe = seconds.coerceIn(
                StillpointSettings.MIN_PRESENCE_CHECK_INTERVAL_SECONDS,
                StillpointSettings.MAX_PRESENCE_CHECK_INTERVAL_SECONDS
            )
            _snackbarMessage.value = "Presence check interval set to every ${safe}s"
        }
    }

    fun resetAllSettings(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.resetAllSettingsToDefaults()
            _snackbarMessage.value = "All settings reset to defaults"
            onDone()
        }
    }

    fun deleteAllLimits(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteAllLimits()
            _snackbarMessage.value = "Deleted all limits, groups, websites, and schedules"
            onDone()
        }
    }

    private data class BaseTuple(
        val settings: StillpointSettings,
        val today: DailyStatEntity,
        val groups: List<GroupWithUsage>,
        val rules: List<RuleEvaluation>,
        val websites: List<BlockedWebsiteEntity>,
        val websiteEvals: List<WebsiteEvaluation>
    )

    private data class PauseTimings(
        val blocksPausedRemainingSeconds: Long,
        val grayscalePausedRemainingSeconds: Long,
        val pausedAppRemainingSeconds: Map<String, Long>,
        val pausedGroupRemainingSeconds: Map<Long, Long>
    )

    private data class AnalyticsTuple(
        val report: WeeklyReportSummary,
        val sessions: List<SessionLogEntity>,
        val live: LiveSessionState?,
        val installed: List<InstalledAppInfo>,
        val blocksPausedRemainingSeconds: Long,
        val grayscalePausedRemainingSeconds: Long,
        val pausedAppRemainingSeconds: Map<String, Long>,
        val pausedGroupRemainingSeconds: Map<Long, Long>
    )

    private data class SecondaryTuple(
        val schedules: List<BlockingScheduleEntity>,
        val focusPair: Pair<FocusModePrefs, LiveFocusModeState?>,
        val presets: List<FocusPresetEntity>,
        val perms: PermissionSnapshot,
        val domainTest: String?
    )

    class Factory(private val repository: StillpointRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StillpointViewModel(repository) as T
        }
    }
}
