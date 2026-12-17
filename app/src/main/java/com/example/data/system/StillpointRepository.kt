package com.example.data.system

import com.example.data.local.ActiveSessionPrefs
import com.example.data.local.AppDailyStatEntity
import com.example.data.local.AppGroupEntity
import com.example.data.local.AppRuleEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.DailyStatEntity
import com.example.data.local.DayScheduleRuleMode
import com.example.data.local.FocusModePrefs
import com.example.data.local.FocusPresetEntity
import com.example.data.local.PasscodeHasher
import com.example.data.local.PreferencesRepository
import com.example.data.local.ScheduleRuleMode
import com.example.data.local.SessionLogEntity
import com.example.data.local.StillpointDao
import com.example.data.local.StillpointSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

enum class BlockReason {
    FOCUS_MODE_ACTIVE,
    SCHEDULE_BLOCKED,
    MANUALLY_BLOCKED,
    DAILY_GOAL_REACHED,
    DAILY_OPENS_REACHED,
    INDIVIDUAL_TIME_REACHED,
    GROUP_TIME_REACHED,
    REOPEN_COOLDOWN
}

data class RuleEvaluation(
    val rule: AppRuleEntity,
    val group: AppGroupEntity?,
    val effectiveIndividualUsedMinutes: Int,
    val effectiveOpensToday: Int,
    val groupUsedMinutes: Int,
    val groupOpensToday: Int = 0,
    val remainingAllowedMinutes: Int,
    val blockReason: BlockReason?,
    val activeScheduleName: String? = null,
    val activeScheduleEndTime: String? = null,
    val limitsActiveNow: Boolean = true,
    val grayscaleActiveNow: Boolean = false,
    val grayscaleConfigured: Boolean = false,
    val effectiveFixedSessionMinutes: Int = 0,
    val effectiveReopenCooldownMinutes: Int = 0,
    val effectiveReopenCooldownSeconds: Int = 0,
    val reopenCooldownRemainingSeconds: Long = 0L
)

data class WebsiteEvaluation(
    val site: BlockedWebsiteEntity,
    val group: AppGroupEntity?,
    val groupUsedMinutes: Int,
    val groupOpensToday: Int = 0,
    val remainingAllowedMinutes: Int,
    val blockReason: BlockReason?,
    val activeScheduleName: String? = null,
    val activeScheduleEndTime: String? = null,
    val limitsActiveNow: Boolean = true,
    val grayscaleActiveNow: Boolean = false,
    val grayscaleConfigured: Boolean = false,
    val effectiveFixedSessionMinutes: Int = 0,
    val effectiveReopenCooldownSeconds: Int = 0,
    val reopenCooldownRemainingSeconds: Long = 0L
)

data class GroupWithUsage(
    val group: AppGroupEntity,
    val apps: List<RuleEvaluation>,
    val websites: List<BlockedWebsiteEntity> = emptyList(),
    val websiteEvaluations: List<WebsiteEvaluation> = emptyList(),
    val schedules: List<BlockingScheduleEntity> = emptyList(),
    val totalMinutesToday: Int,
    val limitsActiveNow: Boolean = true,
    val activeFullBlockSchedule: BlockingScheduleEntity? = null,
    val grayscaleActiveNow: Boolean = false
)

data class DayReportPoint(
    val dateKey: String,
    val dayLabel: String,
    val totalMinutes: Int,
    val goalMinutes: Int,
    val pausesResisted: Int,
    val pausesCompleted: Int,
    val websitesBlocked: Int
)

data class WeeklyReportSummary(
    val days: List<DayReportPoint>,
    val totalMinutesThisWeek: Int,
    val averageDailyMinutes: Int,
    val percentDeltaVsLastWeek: Int?,
    val totalPausesResisted: Int,
    val totalWebsitesBlocked: Int,
    val daysUnderGoal: Int,
    val topApps: List<AppDailyStatEntity>,
    val appsByDate: Map<String, List<AppDailyStatEntity>> = emptyMap()
)

data class WebsitePack(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val domains: List<String>
)

sealed class FocusTransitionEvent {
    data object None : FocusTransitionEvent()
    data class StartedBreak(
        val label: String,
        val currentCycle: Int,
        val totalCycles: Int,
        val breakMinutes: Int
    ) : FocusTransitionEvent()

    data class StartedWork(
        val label: String,
        val currentCycle: Int,
        val totalCycles: Int,
        val workMinutes: Int
    ) : FocusTransitionEvent()

    data class Completed(val label: String) : FocusTransitionEvent()
}

class StillpointRepository(
    private val dao: StillpointDao,
    private val prefs: PreferencesRepository,
    val installedAppsProvider: InstalledAppsProvider,
    val usageStatsReader: UsageStatsReader,
    val permissionChecker: SystemPermissionChecker? = null
) {
    val settingsFlow: Flow<StillpointSettings> = prefs.settingsFlow
    val activeSessionFlow: Flow<ActiveSessionPrefs> = prefs.activeSessionFlow
    val focusModeFlow: Flow<FocusModePrefs> = prefs.focusModeFlow
    val focusPresetsFlow: Flow<List<FocusPresetEntity>> = dao.observeFocusPresets()
    val groupsFlow: Flow<List<AppGroupEntity>> = dao.observeGroups()
    val rulesFlow: Flow<List<AppRuleEntity>> = dao.observeAppRules()
    val blockedWebsitesFlow: Flow<List<BlockedWebsiteEntity>> = dao.observeBlockedWebsites()
    val recentSessionsFlow: Flow<List<SessionLogEntity>> = dao.observeRecentSessions()
    val schedulesFlow: Flow<List<BlockingScheduleEntity>> = dao.observeSchedules()

    val websitePacks: List<WebsitePack> = listOf(
        WebsitePack(
            id = "social",
            title = "Social Feeds",
            subtitle = "Instagram, X, TikTok, Facebook, Threads",
            category = "Social",
            domains = listOf("instagram.com", "x.com", "twitter.com", "tiktok.com", "facebook.com", "threads.net")
        ),
        WebsitePack(
            id = "video",
            title = "Video & Streaming",
            subtitle = "YouTube, Twitch, Netflix",
            category = "Video",
            domains = listOf("youtube.com", "m.youtube.com", "twitch.tv", "netflix.com")
        ),
        WebsitePack(
            id = "forums",
            title = "Forums & News Loops",
            subtitle = "Reddit, Hacker News, BuzzFeed",
            category = "News",
            domains = listOf("reddit.com", "old.reddit.com", "news.ycombinator.com", "buzzfeed.com")
        ),
        WebsitePack(
            id = "shopping",
            title = "Impulse Shopping",
            subtitle = "Amazon, eBay, Temu, Shein",
            category = "Shopping",
            domains = listOf("amazon.com", "ebay.com", "temu.com", "shein.com")
        )
    )

    @Volatile
    private var lastLiveTodaySyncMs: Long = 0L

    private fun AppRuleEntity.sanitizedForDate(today: String): AppRuleEntity {
        return if (lastResetDate.isNotEmpty() && lastResetDate != today) {
            copy(
                opensToday = 0,
                minutesUsedToday = 0,
                pausesCompletedToday = 0,
                pausesResistedToday = 0,
                reopenCooldownUntilMillis = 0L,
                lastResetDate = today
            )
        } else {
            this
        }
    }

    private fun BlockedWebsiteEntity.sanitizedForDate(today: String): BlockedWebsiteEntity {
        return if (lastResetDate.isNotEmpty() && lastResetDate != today) {
            copy(
                blockedCountToday = 0,
                minutesUsedToday = 0,
                opensToday = 0,
                pausesCompletedToday = 0,
                pausesResistedToday = 0,
                lastResetDate = today
            )
        } else {
            this
        }
    }

    private suspend fun ensureDailyResetForTodayIfNeeded() {
        val today = DateUtils.todayKey()
        val lastReset = prefs.getLastResetDate()
        dao.resetDailyCountersForRules(today)
        dao.resetDailyWebsiteCounts(today)
        if (lastReset != today) {
            prefs.setLastResetDate(today)
            lastLiveTodaySyncMs = 0L
        }
    }

    suspend fun syncTodayUsageForRulesIfPermitted(force: Boolean = false): Boolean {
        ensureDailyResetForTodayIfNeeded()
        if (!usageStatsReader.hasUsageStatsPermission()) return false

        val now = System.currentTimeMillis()
        if (!force && now - lastLiveTodaySyncMs < 10_000L) return false

        val today = DateUtils.todayKey()
        val deviceUsage = usageStatsReader.getDailyUsageForDay(0)
        if (deviceUsage.isEmpty()) return false
        lastLiveTodaySyncMs = now

        val rules = dao.getAppRulesOnce()
        val activeSession = prefs.getActiveSessionOnce()
        val activePkg = if (!activeSession.isWebsiteSession && activeSession.endsAtMillis > now) {
            activeSession.packageName
        } else {
            ""
        }

        for (rawRule in rules) {
            if (InstalledAppsProvider.isVirtualPackage(rawRule.packageName)) continue
            val rule = rawRule.sanitizedForDate(today)
            val usage = deviceUsage[rule.packageName]
            val targetMins = usage?.minutes ?: 0
            val targetOpens = if (rule.packageName == activePkg) {
                maxOf(usage?.opensCount ?: 0, 1)
            } else {
                usage?.opensCount ?: 0
            }
            if (rawRule.lastResetDate != today ||
                rawRule.minutesUsedToday != targetMins ||
                rawRule.opensToday != targetOpens
            ) {
                dao.upsertAppRule(
                    rule.copy(
                        opensToday = targetOpens,
                        minutesUsedToday = targetMins,
                        lastResetDate = today
                    )
                )
            }
        }
        return true
    }

    suspend fun ensureDailyResetAndSyncUsage() {
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        val settings = prefs.getSettingsOnce()

        // Sync real UsageStatsManager telemetry for the past 7 days if permission is granted
        if (usageStatsReader.hasUsageStatsPermission()) {
            val rulesList = dao.getAppRulesOnce()
            val rules = rulesList.associateBy { it.packageName }
            val appsByPkg = installedAppsProvider.getLaunchableApps().associateBy { it.packageName }
            val activeSession = prefs.getActiveSessionOnce()
            val now = System.currentTimeMillis()
            val activePkg = if (!activeSession.isWebsiteSession && activeSession.endsAtMillis > now) {
                activeSession.packageName
            } else {
                ""
            }

            val ignoredSystemPackages = usageStatsReader.getIgnoredSystemAndLauncherPackages()
            for (daysAgo in 0..6) {
                val dateKey = DateUtils.dateKeyDaysAgo(daysAgo)
                val deviceUsage = usageStatsReader.getDailyUsageForDay(daysAgo)
                if (deviceUsage.isEmpty()) continue

                val filteredUsage = deviceUsage.filterKeys { pkg ->
                    pkg !in ignoredSystemPackages
                }

                dao.deleteAppDailyStatsForDate(dateKey)
                var totalDayMins = 0
                for ((pkg, usage) in filteredUsage) {
                    val appLabel = rules[pkg]?.appName
                        ?: installedAppsProvider.resolveAppLabel(pkg, appsByPkg)
                    totalDayMins += usage.minutes
                    if (usage.minutes > 0 || usage.opensCount > 0) {
                        dao.upsertAppDailyStat(
                            AppDailyStatEntity(
                                id = 0,
                                dateKey = dateKey,
                                packageName = pkg,
                                appName = appLabel,
                                minutesUsed = usage.minutes,
                                opensCount = usage.opensCount
                            )
                        )
                    }
                }

                if (daysAgo == 0) {
                    lastLiveTodaySyncMs = now
                    for (rawRule in rulesList) {
                        if (InstalledAppsProvider.isVirtualPackage(rawRule.packageName)) continue
                        val rule = rawRule.sanitizedForDate(today)
                        val usage = deviceUsage[rule.packageName]
                        val targetMins = usage?.minutes ?: 0
                        val targetOpens = if (rule.packageName == activePkg) {
                            maxOf(usage?.opensCount ?: 0, 1)
                        } else {
                            usage?.opensCount ?: 0
                        }
                        if (rawRule.lastResetDate != today ||
                            rawRule.minutesUsedToday != targetMins ||
                            rawRule.opensToday != targetOpens
                        ) {
                            dao.upsertAppRule(
                                rule.copy(
                                    opensToday = targetOpens,
                                    minutesUsedToday = targetMins,
                                    lastResetDate = today
                                )
                            )
                        }
                    }
                }

                val existingDay = dao.getDailyStat(dateKey)
                dao.upsertDailyStat(
                    DailyStatEntity(
                        dateKey = dateKey,
                        totalMinutes = totalDayMins,
                        pausesResisted = existingDay?.pausesResisted ?: 0,
                        pausesCompleted = existingDay?.pausesCompleted ?: 0,
                        websitesBlocked = existingDay?.websitesBlocked ?: 0,
                        goalMinutes = existingDay?.goalMinutes ?: settings.dailyGoalMinutes
                    )
                )
            }
        }

        // Ensure today's DailyStat record always exists
        val existingToday = dao.getDailyStat(today)
        if (existingToday == null) {
            dao.upsertDailyStat(
                DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes)
            )
        }

        syncAutoGuardedApps(installedAppsProvider.getLaunchableApps())
    }

    private fun observeTodayDailyGoalReached(): Flow<Boolean> {
        return combine(observeTodayStat(), settingsFlow) { stat, settings ->
            settings.dailyGoalMinutes > 0 && stat.totalMinutes >= settings.dailyGoalMinutes
        }
    }

    private fun resolveAppGrayscaleState(
        rule: AppRuleEntity,
        group: AppGroupEntity?,
        limitsActiveNow: Boolean,
        enabledSchedules: List<BlockingScheduleEntity>
    ): Pair<Boolean, Boolean> {
        val effectiveGroupIdForGrayscale = if (rule.grayscaleExemptFromGroup) null else group?.id
        val grayscaleSchedules = findAllMatchingSchedules(
            packageName = rule.packageName,
            groupId = effectiveGroupIdForGrayscale,
            enabledSchedules = enabledSchedules
        )
        val allTargetSchedules = findAllMatchingSchedules(
            packageName = rule.packageName,
            groupId = group?.id,
            enabledSchedules = enabledSchedules
        )
        val staticGray = rule.grayscaleEnabled ||
            (!rule.grayscaleExemptFromGroup && group != null && group.isEnabled && group.grayscaleEnabled)
        val grayConfigured = staticGray || grayscaleSchedules.any {
            DateUtils.hasAnyRuleWithMode(it, ScheduleRuleMode.GRAYSCALE)
        }
        if (allTargetSchedules.any { DateUtils.activeRuleForModeAt(it, ScheduleRuleMode.LIMITS_DISABLED) != null }) {
            return false to grayConfigured
        }
        val grayNow = resolveGrayscaleActiveNow(staticGray, limitsActiveNow, grayscaleSchedules)
        return grayNow to grayConfigured
    }

    private data class EnforcementContext(
        val focus: FocusModePrefs,
        val schedules: List<BlockingScheduleEntity>,
        val todayDailyGoalReached: Boolean,
        val grayscalePausedNow: Boolean
    )

    private fun observeEnforcementContext(): Flow<EnforcementContext> {
        return combine(
            focusModeFlow,
            schedulesFlow,
            observeTodayDailyGoalReached(),
            settingsFlow
        ) { focus, schedules, dailyGoalReached, settings ->
            EnforcementContext(
                focus = focus,
                schedules = schedules,
                todayDailyGoalReached = dailyGoalReached,
                grayscalePausedNow = settings.isGrayscalePausedAt() || settings.isBlocksPausedAt()
            )
        }
    }

    fun observeGroupsWithUsage(): Flow<List<GroupWithUsage>> {
        return combine(
            groupsFlow,
            rulesFlow,
            blockedWebsitesFlow,
            observeEnforcementContext()
        ) { groups, rawRules, rawWebsites, ctx ->
            val focus = ctx.focus
            val schedules = ctx.schedules
            val todayDailyGoalReached = ctx.todayDailyGoalReached
            val grayscalePaused = ctx.grayscalePausedNow
            val today = DateUtils.todayKey()
            val rules = rawRules.map { it.sanitizedForDate(today) }
            val websites = rawWebsites.map { it.sanitizedForDate(today) }
            val (activeFocusPackages, activeFocusDomains) = resolveEffectiveFocusTargets(focus, rules, websites)
            val enabledSchedules = schedules.filter { it.isEnabled }
            val activeFullBlockSchedules = enabledSchedules.filter {
                DateUtils.activeWindowForModeAt(it, DayScheduleRuleMode.FULL_BLOCK) != null
            }

            groups.map { group ->
                val memberRules = rules.filter { it.groupId == group.id }
                val memberWebsites = websites.filter { it.groupId == group.id }
                val totalGroupMins = memberRules.sumOf { it.minutesUsedToday } +
                    memberWebsites.sumOf { it.minutesUsedToday }
                val totalGroupOpens = memberRules.sumOf { it.opensToday } +
                    memberWebsites.sumOf { it.opensToday }

                val groupSchedules = schedules.filter { sched ->
                    group.id in DateUtils.parseLongCsv(sched.targetGroupIdsCsv)
                }
                val groupLimitsActiveNow = isLimitsWindowActive(groupId = group.id, enabledSchedules = enabledSchedules)
                val groupFullBlock = activeFullBlockSchedules.firstOrNull { sched ->
                    group.id in DateUtils.parseLongCsv(sched.targetGroupIdsCsv)
                }
                val groupEnabledMatching = findAllMatchingSchedules(groupId = group.id, enabledSchedules = enabledSchedules)
                val groupGrayscaleNow = !grayscalePaused && resolveGrayscaleActiveNow(
                    staticEnabled = group.isEnabled && group.grayscaleEnabled,
                    limitsActiveNow = groupLimitsActiveNow,
                    matchingSchedules = groupEnabledMatching
                )
                val groupLockedByDailyGoal = group.isEnabled && group.lockAfterDailyGoal && todayDailyGoalReached

                val evaluations = memberRules.map { rule ->
                    val matchingFullBlock = findMatchingSchedule(rule.packageName, rule.groupId, activeFullBlockSchedules)
                    val limitsActive = isLimitsWindowActive(rule.packageName, rule.groupId, enabledSchedules = enabledSchedules)
                    val (rawGrayNow, grayConfigured) = resolveAppGrayscaleState(
                        rule = rule,
                        group = group,
                        limitsActiveNow = limitsActive,
                        enabledSchedules = enabledSchedules
                    )
                    evaluateRule(
                        rule = rule,
                        group = group,
                        groupUsedMinutes = totalGroupMins,
                        activeFocusPackages = activeFocusPackages,
                        activeFullBlockSchedule = matchingFullBlock,
                        limitsActiveNow = limitsActive,
                        grayscaleActiveNow = !grayscalePaused && rawGrayNow,
                        grayscaleConfigured = grayConfigured,
                        groupOpensToday = totalGroupOpens,
                        dailyGoalReached = groupLockedByDailyGoal
                    )
                }

                val websiteEvals = memberWebsites.map { site ->
                    val matchingFullBlock = findMatchingWebsiteSchedule(site.domain, site.groupId, activeFullBlockSchedules)
                    val limitsActive = isLimitsWindowActive(groupId = site.groupId, domain = site.domain, enabledSchedules = enabledSchedules)
                    val matchingEnabled = findAllMatchingSchedules(
                        groupId = site.groupId,
                        domain = site.domain,
                        enabledSchedules = enabledSchedules
                    )
                    val staticGray = site.grayscaleEnabled || (group.isEnabled && group.grayscaleEnabled)
                    val grayConfigured = staticGray || matchingEnabled.any { DateUtils.hasAnyRuleWithMode(it, ScheduleRuleMode.GRAYSCALE) }
                    val grayNow = !grayscalePaused && resolveGrayscaleActiveNow(staticGray, limitsActive, matchingEnabled)
                    evaluateWebsiteEntity(
                        site = site,
                        group = group,
                        groupUsedMinutes = totalGroupMins,
                        activeFocusDomains = activeFocusDomains,
                        activeFullBlockSchedule = matchingFullBlock,
                        limitsActiveNow = limitsActive,
                        grayscaleActiveNow = grayNow,
                        grayscaleConfigured = grayConfigured,
                        groupOpensToday = totalGroupOpens,
                        dailyGoalReached = groupLockedByDailyGoal
                    )
                }

                GroupWithUsage(
                    group = group,
                    apps = evaluations,
                    websites = memberWebsites,
                    websiteEvaluations = websiteEvals,
                    schedules = groupSchedules,
                    totalMinutesToday = totalGroupMins,
                    limitsActiveNow = groupLimitsActiveNow,
                    activeFullBlockSchedule = groupFullBlock,
                    grayscaleActiveNow = groupGrayscaleNow
                )
            }
        }
    }

    fun observeAllEvaluatedWebsites(): Flow<List<WebsiteEvaluation>> {
        return combine(
            groupsFlow,
            rulesFlow,
            blockedWebsitesFlow,
            observeEnforcementContext()
        ) { groups, rawRules, rawWebsites, ctx ->
            val focus = ctx.focus
            val schedules = ctx.schedules
            val todayDailyGoalReached = ctx.todayDailyGoalReached
            val grayscalePaused = ctx.grayscalePausedNow
            val today = DateUtils.todayKey()
            val rules = rawRules.map { it.sanitizedForDate(today) }
            val websites = rawWebsites.map { it.sanitizedForDate(today) }
            val (_, activeFocusDomains) = resolveEffectiveFocusTargets(focus, rules, websites)
            val enabledSchedules = schedules.filter { it.isEnabled }
            val activeFullBlockSchedules = enabledSchedules.filter {
                DateUtils.activeWindowForModeAt(it, DayScheduleRuleMode.FULL_BLOCK) != null
            }
            val groupMap = groups.associateBy { it.id }

            val groupAppUsageMap = rules
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.minutesUsedToday } }
            val groupWebUsageMap = websites
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.minutesUsedToday } }
            val groupAppOpensMap = rules
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.opensToday } }
            val groupWebOpensMap = websites
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.opensToday } }

            websites.map { site ->
                val group = site.groupId?.let { groupMap[it] }
                val groupUsed = site.groupId?.let {
                    (groupAppUsageMap[it] ?: 0) + (groupWebUsageMap[it] ?: 0)
                } ?: 0
                val groupOpens = site.groupId?.let {
                    (groupAppOpensMap[it] ?: 0) + (groupWebOpensMap[it] ?: 0)
                } ?: 0
                val matchingFullBlock = findMatchingWebsiteSchedule(site.domain, site.groupId, activeFullBlockSchedules)
                val limitsActive = isLimitsWindowActive(groupId = site.groupId, domain = site.domain, enabledSchedules = enabledSchedules)
                val matchingEnabled = findAllMatchingSchedules(
                    groupId = site.groupId,
                    domain = site.domain,
                    enabledSchedules = enabledSchedules
                )
                val staticGray = site.grayscaleEnabled || (group != null && group.isEnabled && group.grayscaleEnabled)
                val grayConfigured = staticGray || matchingEnabled.any { DateUtils.hasAnyRuleWithMode(it, ScheduleRuleMode.GRAYSCALE) }
                val grayNow = !grayscalePaused && resolveGrayscaleActiveNow(staticGray, limitsActive, matchingEnabled)
                val groupLockedByDailyGoal = group != null && group.isEnabled && group.lockAfterDailyGoal && todayDailyGoalReached
                evaluateWebsiteEntity(
                    site = site,
                    group = group,
                    groupUsedMinutes = groupUsed,
                    activeFocusDomains = activeFocusDomains,
                    activeFullBlockSchedule = matchingFullBlock,
                    limitsActiveNow = limitsActive,
                    grayscaleActiveNow = grayNow,
                    grayscaleConfigured = grayConfigured,
                    groupOpensToday = groupOpens,
                    dailyGoalReached = groupLockedByDailyGoal
                )
            }
        }
    }

    fun observeAllEvaluatedRules(): Flow<List<RuleEvaluation>> {
        return combine(
            groupsFlow,
            rulesFlow,
            blockedWebsitesFlow,
            observeEnforcementContext()
        ) { groups, rawRules, rawWebsites, ctx ->
            val focus = ctx.focus
            val schedules = ctx.schedules
            val todayDailyGoalReached = ctx.todayDailyGoalReached
            val grayscalePaused = ctx.grayscalePausedNow
            val today = DateUtils.todayKey()
            val rules = rawRules.map { it.sanitizedForDate(today) }
            val websites = rawWebsites.map { it.sanitizedForDate(today) }
            val (activeFocusPackages, _) = resolveEffectiveFocusTargets(focus, rules, websites)
            val enabledSchedules = schedules.filter { it.isEnabled }
            val activeFullBlockSchedules = enabledSchedules.filter {
                DateUtils.activeWindowForModeAt(it, DayScheduleRuleMode.FULL_BLOCK) != null
            }
            val groupMap = groups.associateBy { it.id }

            val groupAppUsageMap = rules
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.minutesUsedToday } }
            val groupWebUsageMap = websites
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.minutesUsedToday } }
            val groupAppOpensMap = rules
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.opensToday } }
            val groupWebOpensMap = websites
                .filter { it.groupId != null }
                .groupBy { it.groupId!! }
                .mapValues { (_, list) -> list.sumOf { it.opensToday } }

            rules.map { rule ->
                val group = rule.groupId?.let { groupMap[it] }
                val groupUsed = rule.groupId?.let {
                    (groupAppUsageMap[it] ?: 0) + (groupWebUsageMap[it] ?: 0)
                } ?: 0
                val groupOpens = rule.groupId?.let {
                    (groupAppOpensMap[it] ?: 0) + (groupWebOpensMap[it] ?: 0)
                } ?: 0
                val matchingFullBlock = findMatchingSchedule(rule.packageName, rule.groupId, activeFullBlockSchedules)
                val limitsActive = isLimitsWindowActive(rule.packageName, rule.groupId, enabledSchedules = enabledSchedules)
                val (rawGrayNow, grayConfigured) = resolveAppGrayscaleState(
                    rule = rule,
                    group = group,
                    limitsActiveNow = limitsActive,
                    enabledSchedules = enabledSchedules
                )
                val groupLockedByDailyGoal = group != null && group.isEnabled && group.lockAfterDailyGoal && todayDailyGoalReached
                evaluateRule(
                    rule = rule,
                    group = group,
                    groupUsedMinutes = groupUsed,
                    activeFocusPackages = activeFocusPackages,
                    activeFullBlockSchedule = matchingFullBlock,
                    limitsActiveNow = limitsActive,
                    grayscaleActiveNow = !grayscalePaused && rawGrayNow,
                    grayscaleConfigured = grayConfigured,
                    groupOpensToday = groupOpens,
                    dailyGoalReached = groupLockedByDailyGoal
                )
            }
        }
    }

    suspend fun evaluatePackage(packageName: String): RuleEvaluation? {
        syncTodayUsageForRulesIfPermitted()
        val today = DateUtils.todayKey()
        val focus = prefs.getFocusModeOnce()
        val activeFocusPackages = if (focus.isBlockingEnforcedNow) {
            val groupPackages = if (focus.blockedGroupIds.isNotEmpty()) {
                dao.getAppRulesOnce()
                    .filter { it.groupId != null && it.groupId in focus.blockedGroupIds }
                    .map { it.packageName }
            } else {
                emptyList()
            }
            focus.blockedPackages + groupPackages
        } else {
            emptySet()
        }
        val enabledSchedules = dao.getEnabledSchedulesOnce()
        val activeFullBlockSchedules = enabledSchedules.filter {
            DateUtils.activeWindowForModeAt(it, DayScheduleRuleMode.FULL_BLOCK) != null
        }
        var rule = dao.getAppRule(packageName)

        if (rule == null) {
            val settings = prefs.getSettingsOnce()
            if (settings.allAppsExceptMode &&
                !InstalledAppsProvider.isVirtualPackage(packageName) &&
                packageName !in settings.excludedPackages
            ) {
                val launchableLabel = installedAppsProvider.getAppLabelIfLaunchable(packageName)
                if (launchableLabel != null) {
                    val autoRule = AppRuleEntity(
                        packageName = packageName,
                        appName = launchableLabel,
                        groupId = settings.autoGuardDefaultGroupId,
                        individualLimitMinutes = if (settings.autoGuardDefaultGroupId != null) 0 else 25,
                        mindfulPauseSeconds = 10,
                        maxDailyOpens = 0,
                        isEnabled = true,
                        lastResetDate = DateUtils.todayKey()
                    )
                    dao.upsertAppRule(autoRule)
                    rule = autoRule
                }
            }
        }

        if (rule == null) {
            val directSchedule = findMatchingSchedule(packageName, null, activeFullBlockSchedules)
            if (packageName in activeFocusPackages || directSchedule != null) {
                val label = installedAppsProvider.getLaunchableApps()
                    .firstOrNull { it.packageName == packageName }?.appName ?: packageName
                val reason = if (packageName in activeFocusPackages) {
                    BlockReason.FOCUS_MODE_ACTIVE
                } else {
                    BlockReason.SCHEDULE_BLOCKED
                }
                return RuleEvaluation(
                    rule = AppRuleEntity(packageName = packageName, appName = label),
                    group = null,
                    effectiveIndividualUsedMinutes = 0,
                    effectiveOpensToday = 0,
                    groupUsedMinutes = 0,
                    remainingAllowedMinutes = 0,
                    blockReason = reason,
                    activeScheduleName = directSchedule?.name,
                    activeScheduleEndTime = directSchedule?.let { DateUtils.activeScheduleEndTimeFormatted(it, DayScheduleRuleMode.FULL_BLOCK) },
                    limitsActiveNow = true
                )
            }
            return null
        }

        val safeRule = rule.sanitizedForDate(today)
        val matchingFullBlock = findMatchingSchedule(safeRule.packageName, safeRule.groupId, activeFullBlockSchedules)
        if (!safeRule.isEnabled && packageName !in activeFocusPackages && matchingFullBlock == null) return null

        val limitsActive = isLimitsWindowActive(safeRule.packageName, safeRule.groupId, enabledSchedules = enabledSchedules)
        val group = safeRule.groupId?.let { dao.getGroupById(it) }
        val groupApps = if (group != null) dao.getAppRulesInGroup(group.id).map { it.sanitizedForDate(today) } else emptyList()
        val groupSites = if (group != null) dao.getWebsitesInGroup(group.id).map { it.sanitizedForDate(today) } else emptyList()
        val groupUsed = groupApps.sumOf { it.minutesUsedToday } + groupSites.sumOf { it.minutesUsedToday }
        val groupOpens = groupApps.sumOf { it.opensToday } + groupSites.sumOf { it.opensToday }
        val currentSettings = prefs.getSettingsOnce()
        val grayscalePaused = currentSettings.isGrayscalePausedAt() || currentSettings.isBlocksPausedAt()
        val (rawGrayNow, grayConfigured) = resolveAppGrayscaleState(
            rule = safeRule,
            group = group,
            limitsActiveNow = limitsActive,
            enabledSchedules = enabledSchedules
        )
        val dailyGoalReached = if (group != null && group.isEnabled && group.lockAfterDailyGoal) {
            currentSettings.dailyGoalMinutes > 0 &&
                getTodayTotalScreenTimeMinutes() >= currentSettings.dailyGoalMinutes
        } else {
            false
        }
        return evaluateRule(
            rule = safeRule,
            group = group,
            groupUsedMinutes = groupUsed,
            activeFocusPackages = activeFocusPackages,
            activeFullBlockSchedule = matchingFullBlock,
            limitsActiveNow = limitsActive,
            grayscaleActiveNow = !grayscalePaused && rawGrayNow,
            grayscaleConfigured = grayConfigured,
            groupOpensToday = groupOpens,
            dailyGoalReached = dailyGoalReached
        )
    }

    suspend fun evaluateWebsite(queryDomain: String): WebsiteEvaluation? {
        val clean = normalizeDomain(queryDomain)
        if (clean.isEmpty()) return null

        syncTodayUsageForRulesIfPermitted()
        val today = DateUtils.todayKey()
        val focus = prefs.getFocusModeOnce()
        val enabledSchedules = dao.getEnabledSchedulesOnce()
        val activeFullBlockSchedules = enabledSchedules.filter {
            DateUtils.activeWindowForModeAt(it, DayScheduleRuleMode.FULL_BLOCK) != null
        }
        val enabledSites = dao.getEnabledBlockedWebsitesOnce()
        val activeFocusDomains = if (focus.isBlockingEnforcedNow) {
            val groupDomains = if (focus.blockedGroupIds.isNotEmpty()) {
                enabledSites
                    .filter { it.groupId != null && it.groupId in focus.blockedGroupIds }
                    .map { normalizeDomain(it.domain) }
            } else {
                emptyList()
            }
            (focus.blockedDomains.map { normalizeDomain(it) } + groupDomains)
                .filter { it.isNotEmpty() }
                .toSet()
        } else {
            emptySet()
        }
        val matchedSite = enabledSites.firstOrNull { site ->
            val dom = site.domain.lowercase()
            clean == dom || clean.endsWith(".$dom")
        }

        if (matchedSite == null) {
            val isFocusBlocked = activeFocusDomains.any { d -> clean == d || clean.endsWith(".$d") }
            val directSchedule = findMatchingWebsiteSchedule(clean, null, activeFullBlockSchedules)
            if (isFocusBlocked || directSchedule != null) {
                val reason = if (isFocusBlocked) BlockReason.FOCUS_MODE_ACTIVE else BlockReason.SCHEDULE_BLOCKED
                return WebsiteEvaluation(
                    site = BlockedWebsiteEntity(domain = clean),
                    group = null,
                    groupUsedMinutes = 0,
                    remainingAllowedMinutes = 0,
                    blockReason = reason,
                    activeScheduleName = directSchedule?.name,
                    activeScheduleEndTime = directSchedule?.let { DateUtils.activeScheduleEndTimeFormatted(it, DayScheduleRuleMode.FULL_BLOCK) },
                    limitsActiveNow = true
                )
            }
            return null
        }

        val safeSite = matchedSite.sanitizedForDate(today)
        val matchingFullBlock = findMatchingWebsiteSchedule(safeSite.domain, safeSite.groupId, activeFullBlockSchedules)
        val limitsActive = isLimitsWindowActive(groupId = safeSite.groupId, domain = safeSite.domain, enabledSchedules = enabledSchedules)
        val group = safeSite.groupId?.let { dao.getGroupById(it) }
        val groupApps = if (group != null) dao.getAppRulesInGroup(group.id).map { it.sanitizedForDate(today) } else emptyList()
        val groupSites = if (group != null) dao.getWebsitesInGroup(group.id).map { it.sanitizedForDate(today) } else emptyList()
        val groupUsed = groupApps.sumOf { it.minutesUsedToday } + groupSites.sumOf { it.minutesUsedToday }
        val groupOpens = groupApps.sumOf { it.opensToday } + groupSites.sumOf { it.opensToday }
        val matchingEnabled = findAllMatchingSchedules(
            groupId = safeSite.groupId,
            domain = safeSite.domain,
            enabledSchedules = enabledSchedules
        )
        val currentSettings = prefs.getSettingsOnce()
        val grayscalePaused = currentSettings.isGrayscalePausedAt() || currentSettings.isBlocksPausedAt()
        val staticGray = safeSite.grayscaleEnabled || (group != null && group.isEnabled && group.grayscaleEnabled)
        val grayConfigured = staticGray || matchingEnabled.any { DateUtils.hasAnyRuleWithMode(it, ScheduleRuleMode.GRAYSCALE) }
        val grayNow = !grayscalePaused && resolveGrayscaleActiveNow(staticGray, limitsActive, matchingEnabled)
        val dailyGoalReached = if (group != null && group.isEnabled && group.lockAfterDailyGoal) {
            currentSettings.dailyGoalMinutes > 0 &&
                getTodayTotalScreenTimeMinutes() >= currentSettings.dailyGoalMinutes
        } else {
            false
        }
        return evaluateWebsiteEntity(
            site = safeSite,
            group = group,
            groupUsedMinutes = groupUsed,
            activeFocusDomains = activeFocusDomains,
            activeFullBlockSchedule = matchingFullBlock,
            limitsActiveNow = limitsActive,
            grayscaleActiveNow = grayNow,
            grayscaleConfigured = grayConfigured,
            groupOpensToday = groupOpens,
            dailyGoalReached = dailyGoalReached
        )
    }

    private fun evaluateWebsiteEntity(
        site: BlockedWebsiteEntity,
        group: AppGroupEntity?,
        groupUsedMinutes: Int,
        activeFocusDomains: Set<String> = emptySet(),
        activeFullBlockSchedule: BlockingScheduleEntity? = null,
        limitsActiveNow: Boolean = true,
        grayscaleActiveNow: Boolean = false,
        grayscaleConfigured: Boolean = false,
        groupOpensToday: Int = 0,
        dailyGoalReached: Boolean = false
    ): WebsiteEvaluation {
        val siteDomain = site.domain.lowercase()
        val isFocusBlocked = activeFocusDomains.any { d -> siteDomain == d || siteDomain.endsWith(".$d") }
        val indRemaining = if (site.individualLimitMinutes > 0) {
            (site.individualLimitMinutes - site.minutesUsedToday).coerceAtLeast(0)
        } else {
            Int.MAX_VALUE
        }
        val groupRemaining = if (group != null && group.isEnabled && group.dailyLimitMinutes > 0) {
            (group.dailyLimitMinutes - groupUsedMinutes).coerceAtLeast(0)
        } else {
            Int.MAX_VALUE
        }

        val nowMillis = System.currentTimeMillis()
        val effectiveCooldownSeconds = when {
            site.reopenCooldownSeconds > 0 -> site.reopenCooldownSeconds
            group != null && group.isEnabled && group.effectiveReopenCooldownSeconds > 0 -> group.effectiveReopenCooldownSeconds
            else -> 0
        }
        val cooldownRemainingSec = if (effectiveCooldownSeconds > 0 && site.reopenCooldownUntilMillis > nowMillis) {
            ((site.reopenCooldownUntilMillis - nowMillis) + 999L) / 1000L
        } else {
            0L
        }

        val reason = when {
            isFocusBlocked -> BlockReason.FOCUS_MODE_ACTIVE
            activeFullBlockSchedule != null -> BlockReason.SCHEDULE_BLOCKED
            site.isManuallyBlocked -> BlockReason.MANUALLY_BLOCKED
            !limitsActiveNow -> null
            dailyGoalReached -> BlockReason.DAILY_GOAL_REACHED
            site.maxDailyOpens > 0 && site.opensToday >= site.maxDailyOpens -> BlockReason.DAILY_OPENS_REACHED
            site.individualLimitMinutes > 0 && site.minutesUsedToday >= site.individualLimitMinutes ->
                BlockReason.INDIVIDUAL_TIME_REACHED
            group != null && group.isEnabled && group.dailyLimitMinutes > 0 &&
                groupUsedMinutes >= group.dailyLimitMinutes -> BlockReason.GROUP_TIME_REACHED
            cooldownRemainingSec > 0L -> BlockReason.REOPEN_COOLDOWN
            else -> null
        }

        val minRemaining = if (dailyGoalReached) {
            0
        } else {
            minOf(indRemaining, groupRemaining).let {
                if (it == Int.MAX_VALUE) 60 else it
            }
        }
        val effectiveFixedSession = if (group != null && group.isEnabled && group.fixedSessionMinutes > 0) {
            group.fixedSessionMinutes
        } else {
            0
        }

        return WebsiteEvaluation(
            site = site,
            group = group,
            groupUsedMinutes = groupUsedMinutes,
            groupOpensToday = groupOpensToday,
            remainingAllowedMinutes = minRemaining,
            blockReason = reason,
            activeScheduleName = activeFullBlockSchedule?.name,
            activeScheduleEndTime = activeFullBlockSchedule?.let { DateUtils.activeScheduleEndTimeFormatted(it, DayScheduleRuleMode.FULL_BLOCK) },
            limitsActiveNow = limitsActiveNow,
            grayscaleActiveNow = grayscaleActiveNow,
            grayscaleConfigured = grayscaleConfigured,
            effectiveFixedSessionMinutes = effectiveFixedSession,
            effectiveReopenCooldownSeconds = effectiveCooldownSeconds,
            reopenCooldownRemainingSeconds = cooldownRemainingSec
        )
    }

    private fun findAllMatchingSchedules(
        packageName: String? = null,
        groupId: Long? = null,
        domain: String? = null,
        enabledSchedules: List<BlockingScheduleEntity>
    ): List<BlockingScheduleEntity> {
        val cleanDomain = domain?.let { normalizeDomain(it) }
        return enabledSchedules.filter { sched ->
            val pkgs = DateUtils.parseStringCsv(sched.targetPackagesCsv)
            val grpIds = DateUtils.parseLongCsv(sched.targetGroupIdsCsv)
            val domains = DateUtils.parseStringCsv(sched.targetDomainsCsv).map { normalizeDomain(it) }
            (packageName != null && packageName in pkgs) ||
                (groupId != null && groupId in grpIds) ||
                (cleanDomain != null && domains.any { d -> cleanDomain == d || cleanDomain.endsWith(".$d") })
        }
    }

    private fun isLimitsWindowActive(
        packageName: String? = null,
        groupId: Long? = null,
        domain: String? = null,
        enabledSchedules: List<BlockingScheduleEntity>
    ): Boolean {
        val matchingSchedules = findAllMatchingSchedules(packageName, groupId, domain, enabledSchedules)
        if (matchingSchedules.isEmpty()) return true

        // Any active LIMITS_DISABLED rule immediately disables limits for this target right now
        if (matchingSchedules.any { DateUtils.activeRuleForModeAt(it, ScheduleRuleMode.LIMITS_DISABLED) != null }) {
            return false
        }

        // If any matching schedule specifies LIMITS_ACTIVE hours, enforce limits only during those windows
        val activeWindowSchedules = matchingSchedules.filter {
            DateUtils.hasAnyRuleWithMode(it, ScheduleRuleMode.LIMITS_ACTIVE)
        }
        if (activeWindowSchedules.isEmpty()) return true
        return activeWindowSchedules.any {
            DateUtils.activeRuleForModeAt(it, ScheduleRuleMode.LIMITS_ACTIVE) != null
        }
    }

    /**
     * Evaluates whether true system grayscale should be active right now for [packageName]
     * (including its assigned group and any enabled app/group schedules).
     */
    suspend fun shouldApplyGrayscaleForPackage(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val settings = prefs.getSettingsOnce()
        if (settings.isBlocksPausedAt() || settings.isGrayscalePausedAt()) return false
        if (settings.isAppPausedAt(packageName)) return false

        val rule = dao.getAppRule(packageName)
        if (rule != null && !rule.isEnabled) return false

        val group = rule?.groupId?.let { dao.getGroupById(it) }
        if (group != null && settings.isGroupPausedAt(group.id)) return false

        val enabledSchedules = dao.getEnabledSchedulesOnce()
        val limitsActive = isLimitsWindowActive(
            packageName = packageName,
            groupId = group?.id,
            enabledSchedules = enabledSchedules
        )
        if (rule != null) {
            return resolveAppGrayscaleState(
                rule = rule,
                group = group,
                limitsActiveNow = limitsActive,
                enabledSchedules = enabledSchedules
            ).first
        }
        val matchingSchedules = findAllMatchingSchedules(
            packageName = packageName,
            groupId = group?.id,
            enabledSchedules = enabledSchedules
        )
        val staticEnabled = group != null && group.isEnabled && group.grayscaleEnabled
        return resolveGrayscaleActiveNow(staticEnabled, limitsActive, matchingSchedules)
    }

    /**
     * Evaluates whether true system grayscale should be active right now for [queryDomain]
     * inside [browserPackage]. Falls back to browser-level grayscale if the site itself is not grayscaled.
     */
    suspend fun shouldApplyGrayscaleForWebsite(
        queryDomain: String,
        browserPackage: String? = null
    ): Boolean {
        val settings = prefs.getSettingsOnce()
        if (settings.isBlocksPausedAt() || settings.isGrayscalePausedAt()) return false

        val clean = normalizeDomain(queryDomain)
        if (clean.isNotEmpty()) {
            val enabledSites = dao.getEnabledBlockedWebsitesOnce()
            val matchedSite = enabledSites.firstOrNull { site ->
                val dom = site.domain.lowercase()
                clean == dom || clean.endsWith(".$dom")
            }
            val group = matchedSite?.groupId?.let { dao.getGroupById(it) }
            val groupPaused = group != null && settings.isGroupPausedAt(group.id)
            if (!groupPaused) {
                val enabledSchedules = dao.getEnabledSchedulesOnce()
                val targetDomain = matchedSite?.domain ?: clean
                val matchingSchedules = findAllMatchingSchedules(
                    groupId = group?.id,
                    domain = targetDomain,
                    enabledSchedules = enabledSchedules
                )
                val limitsActive = isLimitsWindowActive(
                    groupId = group?.id,
                    domain = targetDomain,
                    enabledSchedules = enabledSchedules
                )
                val staticEnabled = (matchedSite?.grayscaleEnabled == true) ||
                    (group != null && group.isEnabled && group.grayscaleEnabled)
                if (resolveGrayscaleActiveNow(staticEnabled, limitsActive, matchingSchedules)) {
                    return true
                }
            }
        }
        return if (!browserPackage.isNullOrBlank()) {
            shouldApplyGrayscaleForPackage(browserPackage)
        } else {
            false
        }
    }

    private fun findMatchingSchedule(
        packageName: String,
        groupId: Long?,
        activeSchedules: List<BlockingScheduleEntity>
    ): BlockingScheduleEntity? {
        return activeSchedules.firstOrNull { sched ->
            val pkgs = DateUtils.parseStringCsv(sched.targetPackagesCsv)
            val grpIds = DateUtils.parseLongCsv(sched.targetGroupIdsCsv)
            packageName in pkgs || (groupId != null && groupId in grpIds)
        }
    }

    private fun findMatchingWebsiteSchedule(
        queryDomain: String,
        groupId: Long?,
        activeSchedules: List<BlockingScheduleEntity>
    ): BlockingScheduleEntity? {
        val clean = normalizeDomain(queryDomain)
        return activeSchedules.firstOrNull { sched ->
            val grpIds = DateUtils.parseLongCsv(sched.targetGroupIdsCsv)
            val domains = DateUtils.parseStringCsv(sched.targetDomainsCsv).map { normalizeDomain(it) }
            (groupId != null && groupId in grpIds) ||
                domains.any { d -> clean == d || clean.endsWith(".$d") }
        }
    }

    private fun evaluateRule(
        rule: AppRuleEntity,
        group: AppGroupEntity?,
        groupUsedMinutes: Int,
        activeFocusPackages: Set<String> = emptySet(),
        activeFullBlockSchedule: BlockingScheduleEntity? = null,
        limitsActiveNow: Boolean = true,
        grayscaleActiveNow: Boolean = false,
        grayscaleConfigured: Boolean = false,
        groupOpensToday: Int = 0,
        dailyGoalReached: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): RuleEvaluation {
        val indRemaining = if (rule.individualLimitMinutes > 0) {
            (rule.individualLimitMinutes - rule.minutesUsedToday).coerceAtLeast(0)
        } else {
            Int.MAX_VALUE
        }
        val groupRemaining = if (group != null && group.isEnabled && group.dailyLimitMinutes > 0) {
            (group.dailyLimitMinutes - groupUsedMinutes).coerceAtLeast(0)
        } else {
            Int.MAX_VALUE
        }
        val effectiveFixedSession = when {
            rule.fixedSessionMinutes > 0 -> rule.fixedSessionMinutes
            group != null && group.isEnabled && group.fixedSessionMinutes > 0 -> group.fixedSessionMinutes
            else -> 0
        }
        val effectiveCooldownSeconds = when {
            rule.effectiveReopenCooldownSeconds > 0 -> rule.effectiveReopenCooldownSeconds
            group != null && group.isEnabled && group.effectiveReopenCooldownSeconds > 0 -> group.effectiveReopenCooldownSeconds
            else -> 0
        }
        val cooldownRemainingSec = if (effectiveCooldownSeconds > 0 && rule.reopenCooldownUntilMillis > nowMillis) {
            ((rule.reopenCooldownUntilMillis - nowMillis) + 999L) / 1000L
        } else {
            0L
        }

        val reason = when {
            rule.packageName in activeFocusPackages -> BlockReason.FOCUS_MODE_ACTIVE
            activeFullBlockSchedule != null -> BlockReason.SCHEDULE_BLOCKED
            rule.isManuallyBlocked -> BlockReason.MANUALLY_BLOCKED
            !limitsActiveNow -> null
            dailyGoalReached -> BlockReason.DAILY_GOAL_REACHED
            rule.maxDailyOpens > 0 && rule.opensToday >= rule.maxDailyOpens -> BlockReason.DAILY_OPENS_REACHED
            rule.individualLimitMinutes > 0 && rule.minutesUsedToday >= rule.individualLimitMinutes ->
                BlockReason.INDIVIDUAL_TIME_REACHED
            group != null && group.isEnabled && group.dailyLimitMinutes > 0 &&
                groupUsedMinutes >= group.dailyLimitMinutes -> BlockReason.GROUP_TIME_REACHED
            cooldownRemainingSec > 0L -> BlockReason.REOPEN_COOLDOWN
            else -> null
        }

        val minRemaining = if (dailyGoalReached) {
            0
        } else {
            minOf(indRemaining, groupRemaining).let {
                if (it == Int.MAX_VALUE) 60 else it
            }
        }

        return RuleEvaluation(
            rule = rule,
            group = group,
            effectiveIndividualUsedMinutes = rule.minutesUsedToday,
            effectiveOpensToday = rule.opensToday,
            groupUsedMinutes = groupUsedMinutes,
            groupOpensToday = groupOpensToday,
            remainingAllowedMinutes = minRemaining,
            blockReason = reason,
            activeScheduleName = activeFullBlockSchedule?.name,
            activeScheduleEndTime = activeFullBlockSchedule?.let { DateUtils.activeScheduleEndTimeFormatted(it, DayScheduleRuleMode.FULL_BLOCK) },
            limitsActiveNow = limitsActiveNow,
            grayscaleActiveNow = grayscaleActiveNow,
            grayscaleConfigured = grayscaleConfigured,
            effectiveFixedSessionMinutes = effectiveFixedSession,
            effectiveReopenCooldownMinutes = effectiveCooldownSeconds / 60,
            effectiveReopenCooldownSeconds = effectiveCooldownSeconds,
            reopenCooldownRemainingSeconds = cooldownRemainingSec
        )
    }

    fun observeTodayStat(): Flow<DailyStatEntity> {
        val today = DateUtils.todayKey()
        return combine(
            dao.observeDailyStatsSince(today),
            dao.observeAppDailyStatsSince(today),
            settingsFlow
        ) { stats, appStats, settings ->
            val raw = stats.firstOrNull { it.dateKey == today } ?: DailyStatEntity(
                dateKey = today,
                goalMinutes = settings.dailyGoalMinutes
            )
            val ignored = settings.ignoredOverviewPackages
            if (ignored.isEmpty()) {
                raw
            } else {
                val ignoredMins = appStats
                    .asSequence()
                    .filter { it.dateKey == today && it.packageName in ignored }
                    .sumOf { it.minutesUsed }
                raw.copy(totalMinutes = (raw.totalMinutes - ignoredMins).coerceAtLeast(0))
            }
        }
    }

    suspend fun getTodayTotalScreenTimeMinutes(): Int {
        val today = DateUtils.todayKey()
        val settings = prefs.getSettingsOnce()
        val ignored = settings.ignoredOverviewPackages
        if (usageStatsReader.hasUsageStatsPermission()) {
            val liveUsage = usageStatsReader.getDailyUsageForDay(0)
            if (liveUsage.isNotEmpty()) {
                val ignoredSystem = usageStatsReader.getIgnoredSystemAndLauncherPackages()
                return liveUsage
                    .asSequence()
                    .filter { (pkg, _) -> pkg !in ignoredSystem && pkg !in ignored }
                    .sumOf { (_, usage) -> usage.minutes }
            }
        }
        val rawTotal = dao.getDailyStat(today)?.totalMinutes ?: 0
        if (ignored.isEmpty()) return rawTotal
        val ignoredMins = dao.getAppDailyStatsForDateOnce(today)
            .asSequence()
            .filter { it.packageName in ignored }
            .sumOf { it.minutesUsed }
        return (rawTotal - ignoredMins).coerceAtLeast(0)
    }

    fun observeWeeklyReport(): Flow<WeeklyReportSummary> {
        val fourteenDaysAgo = DateUtils.dateKeyDaysAgo(13)
        val sevenDaysAgo = DateUtils.dateKeyDaysAgo(6)
        return combine(
            dao.observeDailyStatsSince(fourteenDaysAgo),
            dao.observeAppDailyStatsSince(fourteenDaysAgo),
            settingsFlow
        ) { stats, allAppStats, settings ->
            val ignored = settings.ignoredOverviewPackages
            val statMap = stats.associateBy { it.dateKey }
            val ignoredMinutesByDate = if (ignored.isEmpty()) {
                emptyMap()
            } else {
                allAppStats
                    .asSequence()
                    .filter { it.packageName in ignored }
                    .groupBy { it.dateKey }
                    .mapValues { (_, list) -> list.sumOf { it.minutesUsed } }
            }
            val currentWeekKeys = (6 downTo 0).map { DateUtils.dateKeyDaysAgo(it) }.toSet()
            val currentWeekDays = (6 downTo 0).map { daysAgo ->
                val key = DateUtils.dateKeyDaysAgo(daysAgo)
                val entity = statMap[key]
                val adjustedMinutes = ((entity?.totalMinutes ?: 0) - (ignoredMinutesByDate[key] ?: 0))
                    .coerceAtLeast(0)
                DayReportPoint(
                    dateKey = key,
                    dayLabel = DateUtils.dayLabel(key),
                    totalMinutes = adjustedMinutes,
                    goalMinutes = entity?.goalMinutes ?: settings.dailyGoalMinutes,
                    pausesResisted = entity?.pausesResisted ?: 0,
                    pausesCompleted = entity?.pausesCompleted ?: 0,
                    websitesBlocked = entity?.websitesBlocked ?: 0
                )
            }
            val prevWeekMinutes = (13 downTo 7).sumOf { daysAgo ->
                val key = DateUtils.dateKeyDaysAgo(daysAgo)
                ((statMap[key]?.totalMinutes ?: 0) - (ignoredMinutesByDate[key] ?: 0)).coerceAtLeast(0)
            }
            val currentTotal = currentWeekDays.sumOf { it.totalMinutes }
            val avg = currentTotal / 7
            val deltaPercent = if (prevWeekMinutes > 0) {
                (((currentTotal - prevWeekMinutes).toDouble() / prevWeekMinutes.toDouble()) * 100.0).toInt()
            } else {
                null
            }
            val visibleCurrentWeekApps = allAppStats.filter {
                it.dateKey in currentWeekKeys && it.packageName !in ignored
            }
            val appsByDate = currentWeekDays.associate { day ->
                day.dateKey to visibleCurrentWeekApps
                    .filter { it.dateKey == day.dateKey && (it.minutesUsed > 0 || it.opensCount > 0) }
                    .sortedWith(
                        compareByDescending<AppDailyStatEntity> { it.minutesUsed }
                            .thenByDescending { it.opensCount }
                    )
            }
            val topApps = visibleCurrentWeekApps
                .groupBy { it.packageName }
                .map { (pkg, entries) ->
                    AppDailyStatEntity(
                        dateKey = sevenDaysAgo,
                        packageName = pkg,
                        appName = entries.first().appName,
                        minutesUsed = entries.sumOf { it.minutesUsed },
                        opensCount = entries.sumOf { it.opensCount }
                    )
                }
                .filter { it.minutesUsed > 0 || it.opensCount > 0 }
                .sortedWith(
                    compareByDescending<AppDailyStatEntity> { it.minutesUsed }
                        .thenByDescending { it.opensCount }
                )
                .take(10)

            WeeklyReportSummary(
                days = currentWeekDays,
                totalMinutesThisWeek = currentTotal,
                averageDailyMinutes = avg,
                percentDeltaVsLastWeek = deltaPercent,
                totalPausesResisted = currentWeekDays.sumOf { it.pausesResisted },
                totalWebsitesBlocked = currentWeekDays.sumOf { it.websitesBlocked },
                daysUnderGoal = currentWeekDays.count { it.totalMinutes in 0..it.goalMinutes },
                topApps = topApps,
                appsByDate = appsByDate
            )
        }
    }

    // --- Group & App Rule Mutations ---
    suspend fun createOrUpdateGroup(group: AppGroupEntity): Long {
        return if (group.id != 0L) {
            dao.updateGroup(group)
            group.id
        } else {
            dao.insertGroup(group)
        }
    }

    suspend fun saveGroupWithMembers(
        id: Long = 0L,
        name: String,
        dailyLimitMinutes: Int,
        colorArgb: Long,
        selectedApps: List<InstalledAppInfo>,
        selectedWebsiteIds: Set<Long>,
        newDomains: List<String> = emptyList(),
        allAppsExcept: Boolean = false,
        excludedPackages: Set<String> = emptySet(),
        allInstalledApps: List<InstalledAppInfo> = emptyList(),
        focusOnlyGroup: Boolean = (dailyLimitMinutes <= 0),
        grayscaleEnabled: Boolean = false,
        lockAfterDailyGoal: Boolean = false,
        fixedSessionMinutes: Int = 0,
        reopenCooldownMinutes: Int = 0,
        reopenCooldownSeconds: Int = reopenCooldownMinutes * 60
    ): Long {
        val today = DateUtils.todayKey()
        val existingCreatedAt = if (id > 0L) dao.getGroupById(id)?.createdAt else null
        val effectiveLimit = if (focusOnlyGroup || dailyLimitMinutes <= 0) 0 else dailyLimitMinutes.coerceIn(1, 600)
        val defaultPauseSeconds = if (focusOnlyGroup || effectiveLimit == 0) 0 else 10
        val safeCooldownSec = reopenCooldownSeconds.coerceIn(0, 14_400)
        val savedGroupId = dao.insertGroup(
            AppGroupEntity(
                id = id,
                name = name,
                dailyLimitMinutes = effectiveLimit,
                colorArgb = colorArgb,
                grayscaleEnabled = grayscaleEnabled,
                lockAfterDailyGoal = lockAfterDailyGoal,
                fixedSessionMinutes = fixedSessionMinutes.coerceIn(0, 240),
                reopenCooldownMinutes = safeCooldownSec / 60,
                reopenCooldownSeconds = safeCooldownSec,
                createdAt = existingCreatedAt ?: System.currentTimeMillis()
            )
        )
        val effectiveGroupId = if (id > 0L) id else savedGroupId

        if (allAppsExcept) {
            prefs.setAppGuardSelectionMode(
                allAppsExceptMode = true,
                excludedPackages = excludedPackages,
                autoGuardGroupId = effectiveGroupId
            )
            // Unassign excluded apps if they previously belonged to this group
            dao.getAppRulesInGroup(effectiveGroupId).forEach { existingRule ->
                if (existingRule.packageName in excludedPackages) {
                    dao.upsertAppRule(existingRule.copy(groupId = null))
                }
            }
            val appsPool = if (allInstalledApps.isNotEmpty()) allInstalledApps else selectedApps
            appsPool.forEach { app ->
                if (app.packageName !in excludedPackages) {
                    val existingRule = dao.getAppRule(app.packageName)
                    if (existingRule != null) {
                        if (existingRule.groupId != effectiveGroupId || !existingRule.isEnabled) {
                            dao.upsertAppRule(existingRule.copy(groupId = effectiveGroupId, isEnabled = true))
                        }
                    } else {
                        dao.upsertAppRule(
                            AppRuleEntity(
                                packageName = app.packageName,
                                appName = app.appName,
                                groupId = effectiveGroupId,
                                individualLimitMinutes = 0,
                                mindfulPauseSeconds = defaultPauseSeconds,
                                maxDailyOpens = 0,
                                isEnabled = true,
                                lastResetDate = today
                            )
                        )
                    }
                }
            }
            syncAutoGuardedApps(appsPool)
        } else {
            val currentSettings = prefs.getSettingsOnce()
            if (currentSettings.allAppsExceptMode && currentSettings.autoGuardDefaultGroupId == effectiveGroupId) {
                prefs.setAppGuardSelectionMode(
                    allAppsExceptMode = false,
                    excludedPackages = emptySet(),
                    autoGuardGroupId = null
                )
            }
            val selectedPkgSet = selectedApps.map { it.packageName }.toSet()
            // Unassign apps previously in this group that were unchecked
            dao.getAppRulesInGroup(effectiveGroupId).forEach { existingRule ->
                if (existingRule.packageName !in selectedPkgSet) {
                    dao.upsertAppRule(existingRule.copy(groupId = null))
                }
            }
            // Assign or create rules for all selected apps
            selectedApps.forEach { app ->
                val existingRule = dao.getAppRule(app.packageName)
                if (existingRule != null) {
                    if (existingRule.groupId != effectiveGroupId) {
                        dao.upsertAppRule(existingRule.copy(groupId = effectiveGroupId, isEnabled = true))
                    }
                } else {
                    dao.upsertAppRule(
                        AppRuleEntity(
                            packageName = app.packageName,
                            appName = app.appName,
                            groupId = effectiveGroupId,
                            individualLimitMinutes = 0, // Shares group daily limit by default; 0 pause for Focus-only groups
                            mindfulPauseSeconds = defaultPauseSeconds,
                            maxDailyOpens = 0,
                            isEnabled = true,
                            lastResetDate = today
                        )
                    )
                }
            }
        }

        // Unassign websites previously in this group that were unchecked
        dao.getWebsitesInGroup(effectiveGroupId).forEach { existingSite ->
            if (existingSite.id !in selectedWebsiteIds) {
                dao.updateBlockedWebsite(existingSite.copy(groupId = null))
            }
        }
        // Assign selected existing websites
        val allEnabled = dao.getEnabledBlockedWebsitesOnce().associateBy { it.id }
        selectedWebsiteIds.forEach { siteId ->
            allEnabled[siteId]?.let { site ->
                if (site.groupId != effectiveGroupId || site.isManuallyBlocked) {
                    dao.updateBlockedWebsite(
                        site.copy(
                            groupId = effectiveGroupId,
                            isEnabled = true,
                            isManuallyBlocked = false
                        )
                    )
                }
            }
        }
        // Add any brand-new domains entered directly during group creation
        newDomains.forEach { rawDomain ->
            addBlockedWebsite(
                rawDomain = rawDomain,
                groupId = effectiveGroupId,
                isManuallyBlocked = false,
                mindfulPauseSeconds = defaultPauseSeconds
            )
        }

        return effectiveGroupId
    }

    suspend fun deleteGroup(groupId: Long, deleteSubLimits: Boolean = false) {
        val groupRules = dao.getAppRulesInGroup(groupId)
        val groupWebsites = dao.getWebsitesInGroup(groupId)

        val settings = prefs.getSettingsOnce()
        if (settings.autoGuardDefaultGroupId == groupId) {
            prefs.setAppGuardSelectionMode(
                allAppsExceptMode = false,
                excludedPackages = emptySet(),
                autoGuardGroupId = null
            )
        }

        // Update or remove schedules referencing this group
        val allSchedules = dao.getSchedulesOnce()
        allSchedules.forEach { sched ->
            val groupIds = DateUtils.parseLongCsv(sched.targetGroupIdsCsv)
            if (groupId in groupIds) {
                val remainingGroupIds = groupIds - groupId
                val existingPkgs = DateUtils.parseStringCsv(sched.targetPackagesCsv)
                val existingDomains = DateUtils.parseStringCsv(sched.targetDomainsCsv)
                if (deleteSubLimits) {
                    val memberPkgs = groupRules.map { it.packageName }.toSet()
                    val memberDomains = groupWebsites.map { it.domain.lowercase() }.toSet()
                    val updatedPkgs = existingPkgs - memberPkgs
                    val updatedDomains = existingDomains.filterNot { it.lowercase() in memberDomains }.toSet()
                    if (remainingGroupIds.isEmpty() && updatedPkgs.isEmpty() && updatedDomains.isEmpty()) {
                        dao.deleteScheduleById(sched.id)
                    } else {
                        dao.upsertSchedule(
                            sched.copy(
                                targetGroupIdsCsv = remainingGroupIds.joinToString(","),
                                targetPackagesCsv = updatedPkgs.joinToString(","),
                                targetDomainsCsv = updatedDomains.joinToString(",")
                            )
                        )
                    }
                } else {
                    // Transfer group schedule to the preserved individual apps & websites
                    val updatedPkgs = existingPkgs + groupRules.map { it.packageName }
                    val updatedDomains = existingDomains + groupWebsites.map { it.domain }
                    if (remainingGroupIds.isEmpty() && updatedPkgs.isEmpty() && updatedDomains.isEmpty()) {
                        dao.deleteScheduleById(sched.id)
                    } else {
                        dao.upsertSchedule(
                            sched.copy(
                                targetGroupIdsCsv = remainingGroupIds.joinToString(","),
                                targetPackagesCsv = updatedPkgs.joinToString(","),
                                targetDomainsCsv = updatedDomains.joinToString(",")
                            )
                        )
                    }
                }
            }
        }

        if (deleteSubLimits) {
            dao.deleteAppRulesInGroup(groupId)
            dao.deleteWebsitesInGroup(groupId)
        } else {
            dao.clearGroupFromRules(groupId)
            dao.clearGroupFromWebsites(groupId)
        }
        dao.deleteGroupById(groupId)
    }

    suspend fun upsertAppRule(rule: AppRuleEntity) {
        val today = DateUtils.todayKey()
        dao.upsertAppRule(
            if (rule.lastResetDate.isEmpty()) rule.copy(lastResetDate = today) else rule
        )
    }

    suspend fun deleteAppRule(packageName: String) {
        dao.deleteAppRule(packageName)
    }

    // --- Mindful Gate & Session Accounting ---
    suspend fun recordPauseResisted(packageName: String) {
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        dao.recordPauseResistedForApp(packageName, today)
        val settings = prefs.getSettingsOnce()
        val existingDay = dao.getDailyStat(today)
        dao.upsertDailyStat(
            (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                .let { it.copy(pausesResisted = it.pausesResisted + 1) }
        )
    }

    suspend fun recordWebsitePauseResisted(domain: String) {
        val clean = normalizeDomain(domain)
        if (clean.isEmpty()) return
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        dao.recordPauseResistedForWebsite(clean, today)
        val settings = prefs.getSettingsOnce()
        val existingDay = dao.getDailyStat(today)
        dao.upsertDailyStat(
            (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                .let { it.copy(pausesResisted = it.pausesResisted + 1) }
        )
    }

    suspend fun recordPassiveAppOpen(packageName: String, appName: String) {
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        dao.recordPassiveAppOpen(packageName, today)
        if (!usageStatsReader.hasUsageStatsPermission() && !InstalledAppsProvider.isVirtualPackage(packageName)) {
            val existingAppDay = dao.getAppDailyStat(today, packageName)
            dao.upsertAppDailyStat(
                AppDailyStatEntity(
                    id = existingAppDay?.id ?: 0,
                    dateKey = today,
                    packageName = packageName,
                    appName = appName,
                    minutesUsed = existingAppDay?.minutesUsed ?: 0,
                    opensCount = (existingAppDay?.opensCount ?: 0) + 1
                )
            )
        }
    }

    suspend fun recordPassiveAppMinute(packageName: String) {
        ensureDailyResetForTodayIfNeeded()
        dao.addMinutesToAppRule(packageName, 1, DateUtils.todayKey())
    }

    suspend fun recordPassiveWebsiteOpen(queryDomain: String) {
        val clean = normalizeDomain(queryDomain)
        if (clean.isEmpty()) return
        ensureDailyResetForTodayIfNeeded()
        val enabled = dao.getEnabledBlockedWebsitesOnce()
        val site = enabled.firstOrNull {
            clean == it.domain || clean.endsWith(".${it.domain}")
        } ?: return
        dao.recordPassiveWebsiteOpen(site.domain, DateUtils.todayKey())
    }

    suspend fun startTimedSession(packageName: String, appName: String, plannedMinutes: Int): ActiveSessionPrefs {
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        val now = System.currentTimeMillis()
        val endsAt = now + plannedMinutes * 60_000L

        dao.recordAppOpenAndPauseCompleted(packageName, today)
        val settings = prefs.getSettingsOnce()
        val existingDay = dao.getDailyStat(today)
        dao.upsertDailyStat(
            (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                .let { it.copy(pausesCompleted = it.pausesCompleted + 1) }
        )

        if (!usageStatsReader.hasUsageStatsPermission()) {
            val existingAppDay = dao.getAppDailyStat(today, packageName)
            dao.upsertAppDailyStat(
                AppDailyStatEntity(
                    id = existingAppDay?.id ?: 0,
                    dateKey = today,
                    packageName = packageName,
                    appName = appName,
                    minutesUsed = existingAppDay?.minutesUsed ?: 0,
                    opensCount = (existingAppDay?.opensCount ?: 0) + 1
                )
            )
        }

        val logId = dao.insertSessionLog(
            SessionLogEntity(
                packageName = packageName,
                appName = appName,
                dateKey = today,
                startedAt = now,
                plannedMinutes = plannedMinutes,
                actualSeconds = 0,
                completed = false
            )
        )

        val session = ActiveSessionPrefs(
            packageName = packageName,
            appName = appName,
            startedAtMillis = now,
            endsAtMillis = endsAt,
            plannedMinutes = plannedMinutes,
            sessionLogId = logId,
            targetDomain = ""
        )
        prefs.setActiveSession(session)
        return session
    }

    suspend fun startWebsiteTimedSession(
        domain: String,
        browserPackage: String,
        plannedMinutes: Int
    ): ActiveSessionPrefs {
        val clean = normalizeDomain(domain)
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        val now = System.currentTimeMillis()
        val endsAt = now + plannedMinutes * 60_000L

        dao.recordWebsiteOpenAndPauseCompleted(clean, today)
        val settings = prefs.getSettingsOnce()
        val existingDay = dao.getDailyStat(today)
        dao.upsertDailyStat(
            (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                .let { it.copy(pausesCompleted = it.pausesCompleted + 1) }
        )

        val logId = dao.insertSessionLog(
            SessionLogEntity(
                packageName = browserPackage,
                appName = clean,
                dateKey = today,
                startedAt = now,
                plannedMinutes = plannedMinutes,
                actualSeconds = 0,
                completed = false
            )
        )

        val session = ActiveSessionPrefs(
            packageName = browserPackage,
            appName = clean,
            startedAtMillis = now,
            endsAtMillis = endsAt,
            plannedMinutes = plannedMinutes,
            sessionLogId = logId,
            targetDomain = clean
        )
        prefs.setActiveSession(session)
        return session
    }

    suspend fun finishActiveSession(completedNaturally: Boolean) {
        val active = prefs.getActiveSessionOnce()
        if (active.packageName.isEmpty()) return

        ensureDailyResetForTodayIfNeeded()
        val now = System.currentTimeMillis()
        val elapsedSeconds = ((now - active.startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
        val elapsedMinutes = ((elapsedSeconds + 30) / 60).coerceAtLeast(1)
        val today = DateUtils.todayKey()

        if (active.sessionLogId > 0) {
            dao.updateSessionLog(active.sessionLogId, elapsedSeconds, completedNaturally)
        }

        prefs.clearActiveSession()

        if (active.isWebsiteSession) {
            dao.addMinutesToWebsiteByDomain(active.targetDomain, elapsedMinutes, today)
            if (!usageStatsReader.hasUsageStatsPermission()) {
                val settings = prefs.getSettingsOnce()
                val existingDay = dao.getDailyStat(today)
                dao.upsertDailyStat(
                    (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                        .let { it.copy(totalMinutes = it.totalMinutes + elapsedMinutes) }
                )
            }
        } else if (InstalledAppsProvider.isVirtualPackage(active.packageName)) {
            dao.addMinutesToAppRule(active.packageName, elapsedMinutes, today)
        } else {
            val syncedFromSystem = syncTodayUsageForRulesIfPermitted(force = true)
            if (!syncedFromSystem) {
                dao.addMinutesToAppRule(active.packageName, elapsedMinutes, today)
                val existingAppDay = dao.getAppDailyStat(today, active.packageName)
                dao.upsertAppDailyStat(
                    AppDailyStatEntity(
                        id = existingAppDay?.id ?: 0,
                        dateKey = today,
                        packageName = active.packageName,
                        appName = active.appName,
                        minutesUsed = (existingAppDay?.minutesUsed ?: 0) + elapsedMinutes,
                        opensCount = maxOf(existingAppDay?.opensCount ?: 1, 1)
                    )
                )
                val settings = prefs.getSettingsOnce()
                val existingDay = dao.getDailyStat(today)
                dao.upsertDailyStat(
                    (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                        .let { it.copy(totalMinutes = it.totalMinutes + elapsedMinutes) }
                )
            }
        }

        if (active.isWebsiteSession) {
            armReopenCooldownForWebsite(active.packageName, now)
        } else {
            armReopenCooldownForPackage(active.packageName, now)
        }
    }

    /**
     * Arms the post-use reopen cooldown for [packageName] when the app or its group defines
     * [AppRuleEntity.effectiveReopenCooldownSeconds] / [AppGroupEntity.effectiveReopenCooldownSeconds].
     */
    suspend fun armReopenCooldownForPackage(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (packageName.isBlank()) return 0L
        val rule = dao.getAppRule(packageName) ?: return 0L
        if (!rule.isEnabled) return 0L
        val settings = prefs.getSettingsOnce()
        if (settings.isAppOrGroupPausedAt(packageName, rule.groupId, nowMillis)) return 0L
        val group = rule.groupId?.let { dao.getGroupById(it) }
        val effectiveCooldownSeconds = when {
            rule.effectiveReopenCooldownSeconds > 0 -> rule.effectiveReopenCooldownSeconds
            group != null && group.isEnabled && group.effectiveReopenCooldownSeconds > 0 -> group.effectiveReopenCooldownSeconds
            else -> 0
        }
        if (effectiveCooldownSeconds <= 0) return 0L
        val until = nowMillis + effectiveCooldownSeconds * 1000L
        dao.setReopenCooldownUntil(packageName, until)
        return until
    }

    /**
     * Arms the post-use reopen cooldown for a website domain when the website or its parent group
     * configures a reopen cooldown (in seconds).
     */
    suspend fun armReopenCooldownForWebsite(
        rawDomain: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val clean = normalizeDomain(rawDomain)
        if (clean.isBlank()) return 0L
        val allSites = dao.getEnabledBlockedWebsitesOnce()
        val site = allSites.firstOrNull { s ->
            val d = s.domain.lowercase()
            clean == d || clean.endsWith(".$d")
        } ?: return 0L
        if (!site.isEnabled) return 0L
        val settings = prefs.getSettingsOnce()
        if (settings.isBlocksPausedAt(nowMillis) || settings.isGroupPausedAt(site.groupId, nowMillis)) return 0L
        val group = site.groupId?.let { dao.getGroupById(it) }
        val effectiveCooldownSeconds = when {
            site.reopenCooldownSeconds > 0 -> site.reopenCooldownSeconds
            group != null && group.isEnabled && group.effectiveReopenCooldownSeconds > 0 -> group.effectiveReopenCooldownSeconds
            else -> 0
        }
        if (effectiveCooldownSeconds <= 0) return 0L
        val until = nowMillis + effectiveCooldownSeconds * 1000L
        dao.setWebsiteReopenCooldownUntil(site.domain, until)
        return until
    }

    // --- Website Blocking ---
    fun normalizeDomain(raw: String): String {
        return raw.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .removePrefix("www.")
            .trim('.')
    }

    suspend fun addBlockedWebsite(
        rawDomain: String,
        category: String = "Custom",
        groupId: Long? = null,
        isManuallyBlocked: Boolean? = null,
        individualLimitMinutes: Int = 0,
        mindfulPauseSeconds: Int = 10,
        mindfulPauseEnabled: Boolean = true,
        maxDailyOpens: Int = 0
    ): Boolean {
        val clean = normalizeDomain(rawDomain)
        if (clean.isEmpty() || !clean.contains(".")) return false
        val effectiveAlwaysBlocked = isManuallyBlocked
            ?: (groupId == null && individualLimitMinutes == 0 && maxDailyOpens == 0)
        val existing = dao.getBlockedWebsiteByDomain(clean)
        if (existing != null) {
            dao.updateBlockedWebsite(
                existing.copy(
                    groupId = groupId ?: existing.groupId,
                    individualLimitMinutes = if (individualLimitMinutes > 0) individualLimitMinutes else existing.individualLimitMinutes,
                    mindfulPauseSeconds = mindfulPauseSeconds,
                    mindfulPauseEnabled = mindfulPauseEnabled,
                    maxDailyOpens = if (maxDailyOpens > 0) maxDailyOpens else existing.maxDailyOpens,
                    isEnabled = true,
                    isManuallyBlocked = isManuallyBlocked ?: existing.isManuallyBlocked
                )
            )
        } else {
            dao.insertBlockedWebsite(
                BlockedWebsiteEntity(
                    domain = clean,
                    category = category,
                    groupId = groupId,
                    individualLimitMinutes = individualLimitMinutes.coerceIn(0, 600),
                    mindfulPauseSeconds = mindfulPauseSeconds.coerceIn(0, 120),
                    mindfulPauseEnabled = mindfulPauseEnabled,
                    maxDailyOpens = maxDailyOpens.coerceIn(0, 100),
                    isEnabled = true,
                    isManuallyBlocked = effectiveAlwaysBlocked,
                    lastResetDate = DateUtils.todayKey()
                )
            )
        }
        return true
    }

    suspend fun saveWebsiteRule(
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
    ): Boolean {
        val clean = normalizeDomain(rawDomain)
        if (clean.isEmpty() || !clean.contains(".")) return false
        val existing = (existingId?.let { id -> dao.getEnabledBlockedWebsitesOnce().firstOrNull { it.id == id } })
            ?: dao.getBlockedWebsiteByDomain(clean)
        val safeInd = individualLimitMinutes.coerceIn(0, 600)
        val safePause = mindfulPauseSeconds.coerceIn(0, 120)
        val safeOpens = maxDailyOpens.coerceIn(0, 100)
        val safeCooldownSec = reopenCooldownSeconds.coerceIn(0, 14_400)
        if (existing != null) {
            dao.updateBlockedWebsite(
                existing.copy(
                    domain = clean,
                    groupId = groupId,
                    individualLimitMinutes = safeInd,
                    mindfulPauseSeconds = safePause,
                    mindfulPauseEnabled = mindfulPauseEnabled,
                    maxDailyOpens = safeOpens,
                    isManuallyBlocked = isManuallyBlocked,
                    grayscaleEnabled = grayscaleEnabled,
                    reopenCooldownSeconds = safeCooldownSec,
                    isEnabled = true
                )
            )
        } else {
            dao.insertBlockedWebsite(
                BlockedWebsiteEntity(
                    domain = clean,
                    category = "Custom",
                    groupId = groupId,
                    individualLimitMinutes = safeInd,
                    mindfulPauseSeconds = safePause,
                    mindfulPauseEnabled = mindfulPauseEnabled,
                    maxDailyOpens = safeOpens,
                    isManuallyBlocked = isManuallyBlocked,
                    grayscaleEnabled = grayscaleEnabled,
                    reopenCooldownSeconds = safeCooldownSec,
                    isEnabled = true,
                    lastResetDate = DateUtils.todayKey()
                )
            )
        }
        return true
    }

    suspend fun assignWebsiteToGroup(site: BlockedWebsiteEntity, groupId: Long?) {
        dao.updateBlockedWebsite(site.copy(groupId = groupId))
    }

    suspend fun toggleWebsiteManualBlock(site: BlockedWebsiteEntity) {
        dao.updateBlockedWebsite(site.copy(isManuallyBlocked = !site.isManuallyBlocked, isEnabled = true))
    }

    suspend fun toggleBlockedWebsite(site: BlockedWebsiteEntity) {
        dao.updateBlockedWebsite(site.copy(isEnabled = !site.isEnabled))
    }

    suspend fun deleteBlockedWebsite(id: Long) {
        dao.deleteBlockedWebsite(id)
    }

    suspend fun enableWebsitePack(pack: WebsitePack, groupId: Long? = null) {
        val today = DateUtils.todayKey()
        pack.domains.forEach { domain ->
            val existing = dao.getBlockedWebsiteByDomain(domain)
            if (existing != null) {
                if (groupId != null && existing.groupId != groupId) {
                    dao.updateBlockedWebsite(existing.copy(groupId = groupId, isEnabled = true))
                }
            } else {
                dao.insertBlockedWebsite(
                    BlockedWebsiteEntity(
                        domain = domain,
                        category = pack.category,
                        groupId = groupId,
                        isEnabled = true,
                        lastResetDate = today
                    )
                )
            }
        }
    }

    suspend fun recordBlockedWebsiteHit(matchedDomain: String) {
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        dao.incrementWebsiteBlockedCount(matchedDomain, today)
        val settings = prefs.getSettingsOnce()
        val existingDay = dao.getDailyStat(today)
        dao.upsertDailyStat(
            (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                .let { it.copy(websitesBlocked = it.websitesBlocked + 1) }
        )
    }

    suspend fun recordGroupedWebsiteBrowseMinute(queryDomain: String) {
        recordWebsiteBrowseMinute(queryDomain)
    }

    suspend fun recordWebsiteBrowseMinute(queryDomain: String) {
        val clean = normalizeDomain(queryDomain)
        if (clean.isEmpty()) return
        ensureDailyResetForTodayIfNeeded()
        val enabled = dao.getEnabledBlockedWebsitesOnce()
        val site = enabled.firstOrNull {
            (it.groupId != null || it.individualLimitMinutes > 0) &&
                (clean == it.domain || clean.endsWith(".${it.domain}"))
        } ?: return

        val today = DateUtils.todayKey()
        dao.addMinutesToWebsite(site.id, 1, today)
        if (!usageStatsReader.hasUsageStatsPermission()) {
            val settings = prefs.getSettingsOnce()
            val existingDay = dao.getDailyStat(today)
            dao.upsertDailyStat(
                (existingDay ?: DailyStatEntity(dateKey = today, goalMinutes = settings.dailyGoalMinutes))
                    .let { it.copy(totalMinutes = it.totalMinutes + 1) }
            )
        }
    }

    suspend fun getAllCurrentlyBlockedDomains(): Set<String> {
        ensureDailyResetForTodayIfNeeded()
        val today = DateUtils.todayKey()
        val enabledSites = dao.getEnabledBlockedWebsitesOnce().map { it.sanitizedForDate(today) }
        val groups = dao.getGroupsOnce().associateBy { it.id }
        val rules = dao.getAppRulesOnce().map { it.sanitizedForDate(today) }
        val enabledSchedules = dao.getEnabledSchedulesOnce()
        val activeFullBlockSchedules = enabledSchedules.filter {
            DateUtils.activeWindowForModeAt(it, DayScheduleRuleMode.FULL_BLOCK) != null
        }
        val focus = prefs.getFocusModeOnce()

        val (_, focusDomainsSet) = resolveEffectiveFocusTargets(focus, rules, enabledSites)
        val focusDomains = focusDomainsSet.toList()
        val directScheduleDomains = activeFullBlockSchedules
            .flatMap { DateUtils.parseStringCsv(it.targetDomainsCsv) }
            .map { normalizeDomain(it) }

        val fullBlockedGroupIds = activeFullBlockSchedules
            .flatMap { DateUtils.parseLongCsv(it.targetGroupIdsCsv) }
            .toSet()

        val siteDomains = enabledSites.filter { site ->
            val gid = site.groupId
            val group = gid?.let { groups[it] }
            val groupFullBlocked = gid != null && gid in fullBlockedGroupIds
            val limitsActive = isLimitsWindowActive(groupId = gid, domain = site.domain, enabledSchedules = enabledSchedules)
            val indOpensReached = site.maxDailyOpens > 0 && site.opensToday >= site.maxDailyOpens
            val indTimeReached = site.individualLimitMinutes > 0 && site.minutesUsedToday >= site.individualLimitMinutes
            val groupUsed = if (gid != null) {
                rules.filter { it.groupId == gid }.sumOf { it.minutesUsedToday } +
                    enabledSites.filter { it.groupId == gid }.sumOf { it.minutesUsedToday }
            } else 0
            val groupLimitExhausted = group != null && group.isEnabled &&
                group.dailyLimitMinutes > 0 && groupUsed >= group.dailyLimitMinutes

            groupFullBlocked || site.isManuallyBlocked ||
                (limitsActive && (indOpensReached || indTimeReached || groupLimitExhausted))
        }.map { it.domain.lowercase() }

        return (siteDomains + focusDomains + directScheduleDomains)
            .filter { it.isNotEmpty() }
            .toSet()
    }

    suspend fun findMatchingBlockedDomain(queryDomain: String): String? {
        val clean = normalizeDomain(queryDomain)
        if (clean.isEmpty()) return null
        val allBlocked = getAllCurrentlyBlockedDomains()
        return allBlocked.firstOrNull { domain ->
            clean == domain || clean.endsWith(".$domain")
        }
    }

    // --- Blocking Schedules ---
    suspend fun saveSchedule(schedule: BlockingScheduleEntity): Long {
        return dao.upsertSchedule(schedule)
    }

    suspend fun toggleSchedule(schedule: BlockingScheduleEntity) {
        dao.upsertSchedule(schedule.copy(isEnabled = !schedule.isEnabled))
    }

    suspend fun deleteSchedule(scheduleId: Long) {
        dao.deleteScheduleById(scheduleId)
    }

    suspend fun seedDefaultFocusPresetsIfNeeded() {
        // Focus profiles are strictly user-created; no default presets are auto-seeded.
        if (!prefs.hasSeededFocusPresets()) {
            prefs.markFocusPresetsSeeded()
        }
    }

    suspend fun saveFocusPreset(preset: FocusPresetEntity): Long {
        val cleanDomains = preset.targetDomainsCsv
            .split(",")
            .mapNotNull { normalizeDomain(it).takeIf { d -> d.isNotEmpty() && d.contains(".") } }
            .distinct()
            .joinToString(",")
        return dao.upsertFocusPreset(
            preset.copy(
                name = preset.name.trim().ifEmpty { "Focus Profile" },
                durationMinutes = preset.durationMinutes.coerceIn(0, 480),
                pomodoroWorkMinutes = preset.pomodoroWorkMinutes.coerceIn(1, 180),
                pomodoroBreakMinutes = preset.pomodoroBreakMinutes.coerceIn(0, 60),
                pomodoroCycles = preset.pomodoroCycles.coerceIn(0, 12),
                targetDomainsCsv = cleanDomains
            )
        )
    }

    suspend fun deleteFocusPreset(presetId: Long) {
        dao.deleteFocusPresetById(presetId)
    }

    suspend fun startFocusMode(
        label: String,
        durationMinutes: Int,
        blockedPackages: Set<String>,
        blockedDomains: Set<String>,
        blockedGroupIds: Set<Long> = emptySet(),
        timerMode: String = FocusPresetEntity.TIMER_MODE_FIXED,
        pomodoroWorkMinutes: Int = 25,
        pomodoroBreakMinutes: Int = 5,
        pomodoroCycles: Int = 4,
        isIndefinite: Boolean = false
    ): FocusModePrefs {
        val now = System.currentTimeMillis()
        val normalizedDomains = blockedDomains.mapNotNull {
            normalizeDomain(it).takeIf { d -> d.isNotEmpty() && d.contains(".") }
        }.toSet()
        val isPomo = timerMode == FocusPresetEntity.TIMER_MODE_POMODORO
        val effectiveIndefinite = if (isPomo) {
            isIndefinite || pomodoroCycles <= 0
        } else {
            isIndefinite || durationMinutes <= 0
        }
        val safeWork = when {
            isPomo -> pomodoroWorkMinutes.coerceIn(1, 180)
            effectiveIndefinite -> 0
            else -> durationMinutes.coerceIn(1, 480)
        }
        val safeBreak = if (isPomo) pomodoroBreakMinutes.coerceIn(0, 60) else 0
        val safeCycles = when {
            !isPomo -> 1
            effectiveIndefinite -> 0
            else -> pomodoroCycles.coerceIn(1, 12)
        }
        val endsAt = if (!isPomo && effectiveIndefinite) {
            0L
        } else {
            now + safeWork * 60_000L
        }

        val focus = FocusModePrefs(
            label = label.trim().ifEmpty {
                when {
                    isPomo -> "Pomodoro Focus"
                    effectiveIndefinite -> "Indefinite Focus"
                    else -> "Focus Mode"
                }
            },
            startedAtMillis = now,
            endsAtMillis = endsAt,
            durationMinutes = safeWork,
            blockedPackages = blockedPackages,
            blockedDomains = normalizedDomains,
            blockedGroupIds = blockedGroupIds,
            timerMode = if (isPomo) FocusPresetEntity.TIMER_MODE_POMODORO else FocusPresetEntity.TIMER_MODE_FIXED,
            isBreakPhase = false,
            currentCycle = 1,
            totalCycles = safeCycles,
            pomodoroWorkMinutes = if (isPomo) safeWork else 25,
            pomodoroBreakMinutes = safeBreak,
            isIndefinite = effectiveIndefinite
        )
        prefs.setFocusMode(focus)
        return focus
    }

    suspend fun advanceOrCompleteFocusPhase(): FocusTransitionEvent {
        val focus = prefs.getFocusModeOnce()
        if (!focus.isPomodoro && focus.isIndefinite) {
            return FocusTransitionEvent.None
        }
        if (focus.endsAtMillis <= 0L) return FocusTransitionEvent.None
        if (!focus.isPomodoro) {
            prefs.clearFocusMode()
            return FocusTransitionEvent.Completed(focus.label)
        }
        return transitionPomodoroPhase(focus)
    }

    suspend fun skipBreakPhase(): FocusTransitionEvent {
        val focus = prefs.getFocusModeOnce()
        if (focus.endsAtMillis <= 0L || !focus.isPomodoro || !focus.isBreakPhase) {
            return FocusTransitionEvent.None
        }
        return transitionPomodoroPhase(focus)
    }

    suspend fun skipPomodoroPhase(): FocusTransitionEvent {
        val focus = prefs.getFocusModeOnce()
        if (!focus.isActive || !focus.isPomodoro) {
            return FocusTransitionEvent.None
        }
        return transitionPomodoroPhase(focus)
    }

    private suspend fun transitionPomodoroPhase(focus: FocusModePrefs): FocusTransitionEvent {
        val now = System.currentTimeMillis()
        val ongoing = focus.isIndefinite || focus.totalCycles <= 0
        return if (!focus.isBreakPhase) {
            if (!ongoing && focus.currentCycle >= focus.totalCycles) {
                prefs.clearFocusMode()
                FocusTransitionEvent.Completed(focus.label)
            } else if (focus.pomodoroBreakMinutes > 0) {
                val breakMins = focus.pomodoroBreakMinutes.coerceIn(1, 60)
                prefs.setFocusMode(
                    focus.copy(
                        startedAtMillis = now,
                        endsAtMillis = now + breakMins * 60_000L,
                        durationMinutes = breakMins,
                        isBreakPhase = true
                    )
                )
                FocusTransitionEvent.StartedBreak(
                    label = focus.label,
                    currentCycle = focus.currentCycle,
                    totalCycles = focus.totalCycles,
                    breakMinutes = breakMins
                )
            } else {
                val nextCycle = focus.currentCycle + 1
                val workMins = focus.pomodoroWorkMinutes.coerceIn(1, 180)
                prefs.setFocusMode(
                    focus.copy(
                        startedAtMillis = now,
                        endsAtMillis = now + workMins * 60_000L,
                        durationMinutes = workMins,
                        isBreakPhase = false,
                        currentCycle = nextCycle
                    )
                )
                FocusTransitionEvent.StartedWork(
                    label = focus.label,
                    currentCycle = nextCycle,
                    totalCycles = focus.totalCycles,
                    workMinutes = workMins
                )
            }
        } else {
            val nextCycle = focus.currentCycle + 1
            if (!ongoing && nextCycle > focus.totalCycles) {
                prefs.clearFocusMode()
                FocusTransitionEvent.Completed(focus.label)
            } else {
                val workMins = focus.pomodoroWorkMinutes.coerceIn(1, 180)
                prefs.setFocusMode(
                    focus.copy(
                        startedAtMillis = now,
                        endsAtMillis = now + workMins * 60_000L,
                        durationMinutes = workMins,
                        isBreakPhase = false,
                        currentCycle = nextCycle
                    )
                )
                FocusTransitionEvent.StartedWork(
                    label = focus.label,
                    currentCycle = nextCycle,
                    totalCycles = focus.totalCycles,
                    workMinutes = workMins
                )
            }
        }
    }

    suspend fun resolveEffectiveFocusCount(focus: FocusModePrefs): Pair<Int, Int> {
        val rules = dao.getAppRulesOnce()
        val sites = dao.getEnabledBlockedWebsitesOnce()
        val (pkgs, domains) = resolveEffectiveFocusTargets(focus, rules, sites)
        return pkgs.size to domains.size
    }

    private fun resolveEffectiveFocusTargets(
        focus: FocusModePrefs,
        rules: List<AppRuleEntity>,
        websites: List<BlockedWebsiteEntity>
    ): Pair<Set<String>, Set<String>> {
        if (!focus.isBlockingEnforcedNow) {
            return emptySet<String>() to emptySet()
        }
        val groupPackages = if (focus.blockedGroupIds.isNotEmpty()) {
            rules.filter { it.groupId != null && it.groupId in focus.blockedGroupIds }
                .map { it.packageName }
        } else {
            emptyList()
        }
        val groupDomains = if (focus.blockedGroupIds.isNotEmpty()) {
            websites.filter { it.groupId != null && it.groupId in focus.blockedGroupIds }
                .map { normalizeDomain(it.domain) }
        } else {
            emptyList()
        }
        val directDomains = focus.blockedDomains.map { normalizeDomain(it) }
        return (focus.blockedPackages + groupPackages).toSet() to
            (directDomains + groupDomains).filter { it.isNotEmpty() }.toSet()
    }

    suspend fun endFocusMode() {
        prefs.clearFocusMode()
    }

    suspend fun getFocusModeOnce(): FocusModePrefs = prefs.getFocusModeOnce()

    suspend fun syncAutoGuardedApps(launchableApps: List<InstalledAppInfo>) {
        val settings = prefs.getSettingsOnce()
        if (!settings.allAppsExceptMode) return

        val today = DateUtils.todayKey()
        val existingRules = dao.getAppRulesOnce().associateBy { it.packageName }
        val autoGroup = settings.autoGuardDefaultGroupId?.let { dao.getGroupById(it) }
        val defaultPause = if (autoGroup != null && autoGroup.dailyLimitMinutes <= 0) 0 else 10

        // Remove excluded apps from active rules
        settings.excludedPackages.forEach { excludedPkg ->
            if (excludedPkg in existingRules) {
                dao.deleteAppRule(excludedPkg)
            }
        }

        // Auto-add any installed launchable apps not excluded (including newly installed apps)
        launchableApps.forEach { app ->
            if (app.packageName !in settings.excludedPackages && app.packageName !in existingRules) {
                dao.upsertAppRule(
                    AppRuleEntity(
                        packageName = app.packageName,
                        appName = app.appName,
                        groupId = settings.autoGuardDefaultGroupId,
                        individualLimitMinutes = if (settings.autoGuardDefaultGroupId != null) 0 else 25,
                        mindfulPauseSeconds = defaultPause,
                        maxDailyOpens = 0,
                        isEnabled = true,
                        lastResetDate = today
                    )
                )
            }
        }
    }

    suspend fun applyAppChecklistSelection(
        allAppsExcept: Boolean,
        selectedPackages: Set<String>,
        targetGroupId: Long?,
        installedApps: List<InstalledAppInfo>
    ) {
        val today = DateUtils.todayKey()
        val appsByPkg = installedApps.associateBy { it.packageName }
        val existingRules = dao.getAppRulesOnce()

        if (allAppsExcept) {
            prefs.setAppGuardSelectionMode(
                allAppsExceptMode = true,
                excludedPackages = selectedPackages,
                autoGuardGroupId = targetGroupId
            )
            // If targeting a specific group, ensure existing non-excluded ungrouped apps join that group
            if (targetGroupId != null) {
                existingRules.forEach { rule ->
                    if (rule.packageName !in selectedPackages && rule.groupId == null) {
                        dao.upsertAppRule(rule.copy(groupId = targetGroupId, isEnabled = true))
                    }
                }
            }
            syncAutoGuardedApps(installedApps)
        } else {
            prefs.setAppGuardSelectionMode(
                allAppsExceptMode = false,
                excludedPackages = emptySet(),
                autoGuardGroupId = null
            )
            if (targetGroupId != null) {
                val targetGroup = dao.getGroupById(targetGroupId)
                val isFocusOnlyGroup = targetGroup != null && targetGroup.dailyLimitMinutes <= 0
                val memberDefaultPause = if (isFocusOnlyGroup) 0 else 10
                // Unassign unchecked apps that were previously in this group
                existingRules.filter { it.groupId == targetGroupId }.forEach { rule ->
                    if (rule.packageName !in selectedPackages) {
                        dao.upsertAppRule(rule.copy(groupId = null))
                    }
                }
                // Assign or create rules for all selected apps into targetGroupId
                val ruleMap = existingRules.associateBy { it.packageName }
                selectedPackages.forEach { pkg ->
                    val existing = ruleMap[pkg]
                    if (existing != null) {
                        if (existing.groupId != targetGroupId || !existing.isEnabled) {
                            dao.upsertAppRule(existing.copy(groupId = targetGroupId, isEnabled = true))
                        }
                    } else {
                        val label = appsByPkg[pkg]?.appName ?: installedAppsProvider.getAppLabelIfLaunchable(pkg) ?: pkg
                        dao.upsertAppRule(
                            AppRuleEntity(
                                packageName = pkg,
                                appName = label,
                                groupId = targetGroupId,
                                individualLimitMinutes = 0,
                                mindfulPauseSeconds = memberDefaultPause,
                                maxDailyOpens = 0,
                                isEnabled = true,
                                lastResetDate = today
                            )
                        )
                    }
                }
            } else {
                // Individual/standalone selection: keep grouped apps untouched unless unchecked?
                // Only manage standalone rules (add missing checked apps, remove unchecked ungrouped apps)
                val ruleMap = existingRules.associateBy { it.packageName }
                existingRules.filter { it.groupId == null }.forEach { rule ->
                    if (rule.packageName !in selectedPackages) {
                        dao.deleteAppRule(rule.packageName)
                    }
                }
                selectedPackages.forEach { pkg ->
                    if (pkg !in ruleMap) {
                        val label = appsByPkg[pkg]?.appName ?: installedAppsProvider.getAppLabelIfLaunchable(pkg) ?: pkg
                        dao.upsertAppRule(
                            AppRuleEntity(
                                packageName = pkg,
                                appName = label,
                                groupId = null,
                                individualLimitMinutes = 25,
                                mindfulPauseSeconds = 10,
                                maxDailyOpens = 6,
                                isEnabled = true,
                                lastResetDate = today
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun setHasCompletedOnboarding(completed: Boolean) = prefs.setHasCompletedOnboarding(completed)
    suspend fun setDailyGoalMinutes(minutes: Int) = prefs.setDailyGoalMinutes(minutes)
    suspend fun setShieldMonitoringEnabled(enabled: Boolean) = prefs.setShieldMonitoringEnabled(enabled)
    suspend fun pauseAllBlocksForMinutes(minutes: Int): Long {
        if (prefs.getSettingsOnce().isPauseBlocksDisabled) return 0L
        val safeMins = minutes.coerceIn(1, 480)
        val now = System.currentTimeMillis()
        val until = now + safeMins * 60_000L
        prefs.setBlocksPausedUntil(untilMillis = until, startedAtMillis = now)
        return until
    }
    suspend fun resumeAllBlocksNow() {
        prefs.setBlocksPausedUntil(0L)
    }
    suspend fun clearExpiredBlocksPauseIfNeeded() {
        val settings = prefs.getSettingsOnce()
        if (settings.blocksPausedUntilMillis > 0L && !settings.isBlocksPausedAt()) {
            prefs.setBlocksPausedUntil(0L)
        }
    }
    suspend fun pauseGrayscaleForMinutes(minutes: Int): Long {
        val safeMins = minutes.coerceIn(1, 480)
        val now = System.currentTimeMillis()
        val until = now + safeMins * 60_000L
        prefs.setGrayscalePausedUntil(untilMillis = until, startedAtMillis = now)
        return until
    }
    suspend fun resumeGrayscaleNow() {
        prefs.setGrayscalePausedUntil(0L)
    }
    suspend fun clearExpiredGrayscalePauseIfNeeded() {
        val settings = prefs.getSettingsOnce()
        if (settings.grayscalePausedUntilMillis > 0L && !settings.isGrayscalePausedAt()) {
            prefs.setGrayscalePausedUntil(0L)
        }
    }
    suspend fun pauseAppBlocksForMinutes(packageName: String, minutes: Int): Long {
        if (packageName.isBlank()) return 0L
        if (prefs.getSettingsOnce().isPauseBlocksDisabled) return 0L
        val safeMins = minutes.coerceIn(1, 480)
        val now = System.currentTimeMillis()
        val until = now + safeMins * 60_000L
        prefs.setAppPausedUntil(packageName, until)
        return until
    }
    suspend fun resumeAppBlocksNow(packageName: String) {
        if (packageName.isBlank()) return
        prefs.clearAppPause(packageName)
    }
    suspend fun pauseSelectedLimitsForMinutes(
        packages: Set<String>,
        groupIds: Set<Long>,
        minutes: Int
    ): Long {
        if (packages.isEmpty() && groupIds.isEmpty()) return 0L
        if (prefs.getSettingsOnce().isPauseBlocksDisabled) return 0L
        val safeMins = minutes.coerceIn(1, 480)
        val now = System.currentTimeMillis()
        val until = now + safeMins * 60_000L
        prefs.setAppsAndGroupsPausedUntil(packages, groupIds, until)
        return until
    }
    suspend fun resumeGroupBlocksNow(groupId: Long) {
        if (groupId <= 0L) return
        prefs.clearGroupPause(groupId)
    }
    suspend fun resumeAllSelectivePausesNow() {
        prefs.clearAllSelectivePauses()
    }
    suspend fun setFloatingTimerPreferred(enabled: Boolean) = prefs.setFloatingTimerPreferred(enabled)
    suspend fun setCompactTimerOverlay(enabled: Boolean) = prefs.setCompactTimerOverlay(enabled)
    suspend fun setFloatingTimerScale(scale: Float) = prefs.setFloatingTimerScale(scale)
    suspend fun setFloatingTimerOpacity(opacity: Float) = prefs.setFloatingTimerOpacity(opacity)
    suspend fun setMindfulPauseGloballyEnabled(enabled: Boolean) = prefs.setMindfulPauseGloballyEnabled(enabled)
    suspend fun setMindfulPauseVisualStyle(style: String) = prefs.setMindfulPauseVisualStyle(style)
    suspend fun setMindfulPausePresenceCheckEnabled(enabled: Boolean) = prefs.setMindfulPausePresenceCheckEnabled(enabled)
    suspend fun setDefaultMindfulSessionMinutes(minutes: Int) = prefs.setDefaultMindfulSessionMinutes(minutes)
    suspend fun setGroupsLockedAfterDailyGoal(lockedGroupIds: Set<Long>) {
        val groups = dao.getGroupsOnce()
        for (group in groups) {
            val shouldLock = group.id in lockedGroupIds
            if (group.lockAfterDailyGoal != shouldLock) {
                dao.setGroupLockAfterDailyGoal(group.id, shouldLock)
            }
        }
    }
    suspend fun setThemePreset(preset: String) = prefs.setThemePreset(preset)
    suspend fun setThemeDarkMode(mode: String) = prefs.setThemeDarkMode(mode)
    suspend fun setCustomAccentColorArgb(argb: Long) = prefs.setCustomAccentColorArgb(argb)
    suspend fun setAnimationSpeed(speed: String) = prefs.setAnimationSpeed(speed)
    suspend fun setAnimationSpeedMultiplier(multiplier: Float) = prefs.setAnimationSpeedMultiplier(multiplier)
    suspend fun setAeroAnimatedBubbles(enabled: Boolean) = prefs.setAeroAnimatedBubbles(enabled)

    suspend fun setSettingsPasscode(rawPasscode: String): Boolean {
        if (!PasscodeHasher.isValidFormat(rawPasscode)) return false
        val salt = PasscodeHasher.generateSalt()
        val hash = PasscodeHasher.hashPasscode(rawPasscode, salt)
        prefs.setSettingsPasscodeCredentials(
            hashBase64 = hash,
            saltBase64 = salt,
            passcodeLength = rawPasscode.length
        )
        return true
    }

    suspend fun clearSettingsPasscode() = prefs.clearSettingsPasscode()

    fun verifySettingsPasscode(rawPasscode: String, settings: StillpointSettings): Boolean {
        if (!settings.isSettingsPasscodeEnabled) return true
        return PasscodeHasher.verifyPasscode(
            passcode = rawPasscode,
            saltBase64 = settings.settingsPasscodeSalt,
            expectedHashBase64 = settings.settingsPasscodeHash
        )
    }

    suspend fun setPauseBlocksDifficulty(difficulty: String) = prefs.setPauseBlocksDifficulty(difficulty)
    suspend fun setPauseBlocksDisabled(disabled: Boolean) = prefs.setPauseBlocksDisabled(disabled)
    suspend fun setPauseRequireWait(enabled: Boolean) = prefs.setPauseRequireWait(enabled)
    suspend fun setPauseRequirePhrase(enabled: Boolean) = prefs.setPauseRequirePhrase(enabled)
    suspend fun setPauseRequirePasscode(enabled: Boolean) = prefs.setPauseRequirePasscode(enabled)
    suspend fun setPauseWaitSeconds(seconds: Int) = prefs.setPauseWaitSeconds(seconds)
    suspend fun setPauseCustomPhrase(phrase: String) = prefs.setPauseCustomPhrase(phrase)
    suspend fun setIgnoredOverviewPackages(packages: Set<String>) = prefs.setIgnoredOverviewPackages(packages)
    suspend fun setMindfulPauseShowOpens(enabled: Boolean) = prefs.setMindfulPauseShowOpens(enabled)
    suspend fun setMindfulPauseShowTimeRemaining(enabled: Boolean) = prefs.setMindfulPauseShowTimeRemaining(enabled)
    suspend fun setMindfulPauseShowTotalScreenTime(enabled: Boolean) = prefs.setMindfulPauseShowTotalScreenTime(enabled)

    fun observeAppDailyStatsToday(): Flow<List<AppDailyStatEntity>> {
        val today = DateUtils.todayKey()
        return dao.observeAppDailyStatsSince(today).map { list ->
            list.filter { it.dateKey == today }
        }
    }

    suspend fun exportLimitsBackupJson(): Pair<String, LimitsBackupSummary> = withContext(Dispatchers.IO) {
        val settings = prefs.getSettingsOnce()
        val groups = dao.getGroupsOnce()
        val appRules = dao.getAppRulesOnce()
        val blockedWebsites = dao.getAllBlockedWebsitesOnce()
        val schedules = dao.getSchedulesOnce()
        val focusPresets = dao.getFocusPresetsOnce()
        val payload = LimitsBackupPayload(
            exportedAtMillis = System.currentTimeMillis(),
            groups = groups,
            appRules = appRules,
            blockedWebsites = blockedWebsites,
            schedules = schedules,
            focusPresets = focusPresets,
            limitSettings = LimitsBackupSettings(
                dailyGoalMinutes = settings.dailyGoalMinutes,
                defaultMindfulSessionMinutes = settings.defaultMindfulSessionMinutes,
                mindfulPauseGloballyEnabled = settings.mindfulPauseGloballyEnabled,
                mindfulPausePresenceCheckEnabled = settings.mindfulPausePresenceCheckEnabled,
                ignoredOverviewPackages = settings.ignoredOverviewPackages,
                appGuardAllExceptMode = settings.allAppsExceptMode,
                appGuardExcludedPackages = settings.excludedPackages,
                appGuardAllExceptGroupId = settings.autoGuardDefaultGroupId,
                floatingTimerScale = settings.floatingTimerScale,
                floatingTimerOpacity = settings.floatingTimerOpacity
            )
        )
        LimitsBackupManager.encodeToJson(payload) to payload.toSummary()
    }

    fun parseLimitsBackupSummary(rawJson: String): LimitsBackupSummary {
        return LimitsBackupManager.decodeFromJson(rawJson).toSummary()
    }

    suspend fun restoreLimitsBackupJson(rawJson: String): LimitsBackupSummary = withContext(Dispatchers.IO) {
        val payload = LimitsBackupManager.decodeFromJson(rawJson)
        val today = DateUtils.todayKey()

        // Replace all limit-related tables cleanly while remapping group IDs
        dao.clearAllSchedules()
        dao.clearAllFocusPresets()
        dao.clearAllBlockedWebsites()
        dao.clearAllAppRules()
        dao.clearAllGroups()

        val groupIdMap = LinkedHashMap<Long, Long>()
        for (group in payload.groups) {
            val newId = dao.insertGroup(group.copy(id = 0L))
            if (group.id > 0L) {
                groupIdMap[group.id] = newId
            }
        }

        val validRestoredGroupIds = groupIdMap.values.toSet()
        for (rule in payload.appRules) {
            val remappedGroupId = rule.groupId
                ?.let { groupIdMap[it] }
                ?.takeIf { it in validRestoredGroupIds }
            val safeExempt = remappedGroupId != null && rule.grayscaleExemptFromGroup && !rule.grayscaleEnabled
            dao.upsertAppRule(
                rule.copy(
                    groupId = remappedGroupId,
                    grayscaleExemptFromGroup = safeExempt,
                    opensToday = 0,
                    minutesUsedToday = 0,
                    pausesCompletedToday = 0,
                    pausesResistedToday = 0,
                    reopenCooldownUntilMillis = 0L,
                    lastResetDate = today
                )
            )
        }

        for (site in payload.blockedWebsites) {
            val cleanDomain = normalizeDomain(site.domain)
            if (cleanDomain.isEmpty() || !cleanDomain.contains(".")) continue
            val remappedGroupId = site.groupId
                ?.let { groupIdMap[it] }
                ?.takeIf { it in validRestoredGroupIds }
            dao.insertBlockedWebsite(
                site.copy(
                    id = 0L,
                    domain = cleanDomain,
                    groupId = remappedGroupId,
                    opensToday = 0,
                    minutesUsedToday = 0,
                    pausesCompletedToday = 0,
                    pausesResistedToday = 0,
                    blockedCountToday = 0,
                    blockedCountTotal = 0,
                    reopenCooldownUntilMillis = 0L,
                    lastResetDate = today
                )
            )
        }

        for (schedule in payload.schedules) {
            val remappedGroupsCsv = LimitsBackupManager.remapGroupIdsCsv(schedule.targetGroupIdsCsv, groupIdMap)
            val cleanDomainsCsv = DateUtils.parseStringCsv(schedule.targetDomainsCsv)
                .mapNotNull { normalizeDomain(it).takeIf { d -> d.isNotEmpty() && d.contains(".") } }
                .distinct()
                .joinToString(",")
            dao.upsertSchedule(
                schedule.copy(
                    id = 0L,
                    targetGroupIdsCsv = remappedGroupsCsv,
                    targetDomainsCsv = cleanDomainsCsv
                )
            )
        }

        for (preset in payload.focusPresets) {
            val remappedGroupsCsv = LimitsBackupManager.remapGroupIdsCsv(preset.targetGroupIdsCsv, groupIdMap)
            val cleanDomainsCsv = DateUtils.parseStringCsv(preset.targetDomainsCsv)
                .mapNotNull { normalizeDomain(it).takeIf { d -> d.isNotEmpty() && d.contains(".") } }
                .distinct()
                .joinToString(",")
            dao.upsertFocusPreset(
                preset.copy(
                    id = 0L,
                    targetGroupIdsCsv = remappedGroupsCsv,
                    targetDomainsCsv = cleanDomainsCsv
                )
            )
        }

        payload.limitSettings?.let { ls ->
            prefs.setDailyGoalMinutes(ls.dailyGoalMinutes)
            prefs.setDefaultMindfulSessionMinutes(ls.defaultMindfulSessionMinutes)
            prefs.setMindfulPauseGloballyEnabled(ls.mindfulPauseGloballyEnabled)
            prefs.setMindfulPausePresenceCheckEnabled(ls.mindfulPausePresenceCheckEnabled)
            prefs.setIgnoredOverviewPackages(ls.ignoredOverviewPackages)
            prefs.setFloatingTimerScale(ls.floatingTimerScale)
            prefs.setFloatingTimerOpacity(ls.floatingTimerOpacity)
            prefs.setAppGuardSelectionMode(
                allAppsExceptMode = ls.appGuardAllExceptMode,
                excludedPackages = ls.appGuardExcludedPackages,
                autoGuardGroupId = ls.appGuardAllExceptGroupId?.let { groupIdMap[it] }
            )
        }

        runCatching { ensureDailyResetAndSyncUsage() }
        payload.toSummary()
    }

    suspend fun setMindfulPausePresenceCheckIntervalSeconds(seconds: Int) =
        prefs.setMindfulPausePresenceCheckIntervalSeconds(seconds)

    suspend fun resetAllSettingsToDefaults() = withContext(Dispatchers.IO) {
        prefs.resetAllSettingsToDefaults()
    }

    suspend fun deleteAllLimits() = withContext(Dispatchers.IO) {
        dao.clearAllAppRules()
        dao.clearAllBlockedWebsites()
        dao.clearAllSchedules()
        dao.clearAllFocusPresets()
        dao.clearAllGroups()
        prefs.clearActiveSession()
        prefs.clearFocusMode()
        prefs.setBlocksPausedUntil(0L, 0L)
        prefs.setGrayscalePausedUntil(0L, 0L)
        prefs.clearAllSelectivePauses()
        prefs.setAppGuardSelectionMode(
            allAppsExceptMode = false,
            excludedPackages = emptySet(),
            autoGuardGroupId = null
        )
    }

    companion object {
        /**
         * Determines whether grayscale should be active right now for a target:
         * - Any active LIMITS_DISABLED rule suspends grayscale.
         * - If any matching schedule defines GRAYSCALE rules, grayscale is active strictly during
         *   those scheduled GRAYSCALE windows.
         * - Otherwise, grayscale follows [staticEnabled] whenever [limitsActiveNow] is true.
         */
        fun resolveGrayscaleActiveNow(
            staticEnabled: Boolean,
            limitsActiveNow: Boolean,
            matchingSchedules: List<BlockingScheduleEntity>,
            cal: java.util.Calendar = java.util.Calendar.getInstance()
        ): Boolean {
            if (matchingSchedules.any { DateUtils.activeRuleForModeAt(it, ScheduleRuleMode.LIMITS_DISABLED, cal) != null }) {
                return false
            }
            val hasGrayscaleScheduleRules = matchingSchedules.any {
                DateUtils.hasAnyRuleWithMode(it, ScheduleRuleMode.GRAYSCALE)
            }
            if (hasGrayscaleScheduleRules) {
                return matchingSchedules.any {
                    DateUtils.activeRuleForModeAt(it, ScheduleRuleMode.GRAYSCALE, cal) != null
                }
            }
            return staticEnabled && limitsActiveNow
        }
    }
}
