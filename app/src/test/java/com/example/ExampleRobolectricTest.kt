package com.example

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppGroupEntity
import com.example.data.local.AppRuleEntity
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.FocusPresetEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.StillpointDatabase
import com.example.data.system.BlockReason
import com.example.data.system.DateUtils
import com.example.data.system.FocusTransitionEvent
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.StillpointRepository
import com.example.data.system.SystemPermissionChecker
import com.example.data.system.UsageStatsReader
import com.example.service.MindfulGateActivity
import com.example.service.SessionTimerService
import com.example.service.StillpointAccessibilityService
import com.example.ui.StillpointUiState
import com.example.ui.StillpointViewModel
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialPickerConfig
import com.example.ui.screens.FocusScreen
import com.example.ui.theme.StillpointTheme
import org.robolectric.Shadows.shadowOf
import java.util.Calendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: StillpointDatabase
    private lateinit var prefs: PreferencesRepository
    private lateinit var repo: StillpointRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        prefs = PreferencesRepository(context)
        runBlocking {
            prefs.clearFocusMode()
            prefs.clearActiveSession()
            prefs.setBlocksPausedUntil(0L)
            prefs.setAppGuardSelectionMode(false, emptySet(), null)
            prefs.setIgnoredOverviewPackages(emptySet())
            prefs.setMindfulPauseShowOpens(true)
            prefs.setMindfulPauseShowTimeRemaining(true)
            prefs.setMindfulPauseShowTotalScreenTime(true)
        }
        db = Room.inMemoryDatabaseBuilder(context, StillpointDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = StillpointRepository(
            dao = db.stillpointDao(),
            prefs = prefs,
            installedAppsProvider = InstalledAppsProvider(context),
            usageStatsReader = UsageStatsReader(context)
        )
    }

    @After
    fun tearDown() {
        runBlocking {
            prefs.clearFocusMode()
            prefs.clearActiveSession()
            prefs.setBlocksPausedUntil(0L)
            prefs.setAppGuardSelectionMode(false, emptySet(), null)
            prefs.setIgnoredOverviewPackages(emptySet())
            prefs.setMindfulPauseShowOpens(true)
            prefs.setMindfulPauseShowTimeRemaining(true)
            prefs.setMindfulPauseShowTotalScreenTime(true)
        }
        db.close()
    }

    @Test
    fun `app name matches Still Point`() {
        assertEquals("Still Point", context.getString(R.string.app_name))
    }

    @Test
    fun `group limit blocks member app even when individual limit has remaining minutes`() = runTest {
        val groupId = repo.createOrUpdateGroup(
            AppGroupEntity(name = "Social", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        )
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.social.one",
                appName = "Social One",
                groupId = groupId,
                individualLimitMinutes = 45,
                minutesUsedToday = 20,
                maxDailyOpens = 10,
                lastResetDate = DateUtils.todayKey()
            )
        )
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.social.two",
                appName = "Social Two",
                groupId = groupId,
                individualLimitMinutes = 25,
                minutesUsedToday = 10,
                maxDailyOpens = 10,
                lastResetDate = DateUtils.todayKey()
            )
        )

        val eval = repo.evaluatePackage("com.social.one")
        assertNotNull(eval)
        assertEquals(BlockReason.GROUP_TIME_REACHED, eval!!.blockReason)
    }

    @Test
    fun `daily open cap blocks app once maxDailyOpens reached`() = runTest {
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.video.app",
                appName = "Video",
                individualLimitMinutes = 60,
                mindfulPauseSeconds = 10,
                maxDailyOpens = 3,
                opensToday = 3,
                minutesUsedToday = 12,
                lastResetDate = DateUtils.todayKey()
            )
        )

        val eval = repo.evaluatePackage("com.video.app")
        assertEquals(BlockReason.DAILY_OPENS_REACHED, eval?.blockReason)
    }

    @Test
    fun `timed session increments opens and records mindful resist`() = runTest {
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.news.app",
                appName = "News",
                individualLimitMinutes = 30,
                mindfulPauseSeconds = 10,
                maxDailyOpens = 5,
                lastResetDate = DateUtils.todayKey()
            )
        )

        repo.recordPauseResisted("com.news.app")
        val afterResist = repo.evaluatePackage("com.news.app")!!
        assertEquals(1, afterResist.rule.pausesResistedToday)
        assertNull(afterResist.blockReason)

        val session = repo.startTimedSession("com.news.app", "News", plannedMinutes = 5)
        assertEquals(5, session.plannedMinutes)

        val afterOpen = repo.evaluatePackage("com.news.app")!!
        assertEquals(1, afterOpen.effectiveOpensToday)

        repo.finishActiveSession(completedNaturally = true)
        val report = repo.observeWeeklyReport().first()
        assertEquals(1, report.totalPausesResisted)
    }

    @Test
    fun `website blocker matches exact and subdomains`() = runTest {
        repo.addBlockedWebsite("https://www.youtube.com/watch?v=123")
        assertEquals("youtube.com", repo.findMatchingBlockedDomain("m.youtube.com"))
        assertEquals("youtube.com", repo.findMatchingBlockedDomain("youtube.com"))
        assertNull(repo.findMatchingBlockedDomain("wikipedia.org"))
    }

    @Test
    fun `focus mode blocks selected apps and websites until ended`() = runTest {
        repo.startFocusMode(
            label = "Deep Work",
            durationMinutes = 30,
            blockedPackages = setOf("com.focus.blocked"),
            blockedDomains = setOf("https://www.reddit.com/r/all")
        )

        val eval = repo.evaluatePackage("com.focus.blocked")
        assertNotNull(eval)
        assertEquals(BlockReason.FOCUS_MODE_ACTIVE, eval!!.blockReason)
        assertEquals("reddit.com", repo.findMatchingBlockedDomain("old.reddit.com"))

        repo.endFocusMode()
        assertNull(repo.evaluatePackage("com.focus.blocked"))
        assertNull(repo.findMatchingBlockedDomain("old.reddit.com"))
    }

    @Test
    fun `overnight schedule evaluates correctly before and after midnight with day mask`() {
        val fridayOnlyMask = 1 shl 4 // Friday bit
        val bedtime = BlockingScheduleEntity(
            name = "Friday Night Bedtime",
            startMinutesOfDay = 22 * 60 + 30,
            endMinutesOfDay = 7 * 60,
            daysOfWeekMask = fridayOnlyMask,
            isEnabled = true
        )

        val fridayNight = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 20, 23, 15, 0) // Friday 11:15 PM
        }
        assertTrue(DateUtils.isScheduleActiveAt(bedtime, fridayNight))

        val saturdayEarlyMorning = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 21, 6, 15, 0) // Saturday 6:15 AM (started Friday night)
        }
        assertTrue(DateUtils.isScheduleActiveAt(bedtime, saturdayEarlyMorning))

        val saturdayAfternoon = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 21, 14, 0, 0) // Saturday 2:00 PM
        }
        assertFalse(DateUtils.isScheduleActiveAt(bedtime, saturdayAfternoon))
    }

    @Test
    fun `active schedule blocks targeted apps, groups, and websites`() = runTest {
        val groupId = repo.createOrUpdateGroup(
            AppGroupEntity(name = "Night Guarded", dailyLimitMinutes = 60, colorArgb = 0xFF1E6F5C)
        )
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.group.member",
                appName = "Group Member",
                groupId = groupId,
                individualLimitMinutes = 60,
                lastResetDate = DateUtils.todayKey()
            )
        )
        repo.saveSchedule(
            BlockingScheduleEntity(
                name = "All Day Lock",
                startMinutesOfDay = 0,
                endMinutesOfDay = 23 * 60 + 59,
                daysOfWeekMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                targetPackagesCsv = "com.direct.scheduled",
                targetGroupIdsCsv = groupId.toString(),
                targetDomainsCsv = "tiktok.com",
                isEnabled = true
            )
        )

        val directEval = repo.evaluatePackage("com.direct.scheduled")
        assertNotNull(directEval)
        assertEquals(BlockReason.SCHEDULE_BLOCKED, directEval!!.blockReason)
        assertEquals("All Day Lock", directEval.activeScheduleName)

        val groupEval = repo.evaluatePackage("com.group.member")
        assertNotNull(groupEval)
        assertEquals(BlockReason.SCHEDULE_BLOCKED, groupEval!!.blockReason)

        assertEquals("tiktok.com", repo.findMatchingBlockedDomain("m.tiktok.com"))
    }

    @Test
    fun `completely blocked app returns MANUALLY_BLOCKED regardless of usage`() = runTest {
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.always.blocked",
                appName = "Always Blocked",
                individualLimitMinutes = 120,
                minutesUsedToday = 0,
                maxDailyOpens = 20,
                isManuallyBlocked = true,
                lastResetDate = DateUtils.todayKey()
            )
        )

        val eval = repo.evaluatePackage("com.always.blocked")
        assertNotNull(eval)
        assertEquals(BlockReason.MANUALLY_BLOCKED, eval!!.blockReason)
    }

    @Test
    fun `grouped website usage counts toward combined group limit for both apps and sites`() = runTest {
        val groupId = repo.createOrUpdateGroup(
            AppGroupEntity(name = "Video & Web", dailyLimitMinutes = 20, colorArgb = 0xFF1E6F5C)
        )
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.video.tube",
                appName = "Tube",
                groupId = groupId,
                individualLimitMinutes = 60,
                minutesUsedToday = 19,
                maxDailyOpens = 10,
                lastResetDate = DateUtils.todayKey()
            )
        )
        repo.addBlockedWebsite("youtube.com", groupId = groupId, isManuallyBlocked = false)

        // Initially 19/20 used -> still allowed
        assertNull(repo.evaluatePackage("com.video.tube")?.blockReason)
        assertNull(repo.findMatchingBlockedDomain("m.youtube.com"))

        // Browse 1 minute on grouped website -> combined hits 20/20 -> both blocked
        repo.recordGroupedWebsiteBrowseMinute("youtube.com")
        assertEquals(BlockReason.GROUP_TIME_REACHED, repo.evaluatePackage("com.video.tube")?.blockReason)
        assertEquals("youtube.com", repo.findMatchingBlockedDomain("m.youtube.com"))
    }

    @Test
    fun `limits active schedule enforces limits inside window and pauses outside window`() = runTest {
        val groupId = repo.createOrUpdateGroup(
            AppGroupEntity(name = "Workday Social", dailyLimitMinutes = 10, colorArgb = 0xFF1E6F5C)
        )
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.social.feed",
                appName = "Feed",
                groupId = groupId,
                individualLimitMinutes = 10,
                minutesUsedToday = 10,
                maxDailyOpens = 1,
                opensToday = 1,
                lastResetDate = DateUtils.todayKey()
            )
        )

        val now = Calendar.getInstance()
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        // Window strictly outside current time (120..60 minutes ago)
        val outsideStart = ((nowMinutes - 120) + 1440) % 1440
        val outsideEnd = ((nowMinutes - 60) + 1440) % 1440

        val scheduleId = repo.saveSchedule(
            BlockingScheduleEntity(
                name = "Off-Now Window",
                mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                startMinutesOfDay = outsideStart,
                endMinutesOfDay = outsideEnd,
                daysOfWeekMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                targetGroupIdsCsv = groupId.toString(),
                isEnabled = true
            )
        )

        val outsideEval = repo.evaluatePackage("com.social.feed")!!
        assertFalse(outsideEval.limitsActiveNow)
        assertNull(outsideEval.blockReason)

        // Update schedule to full-day active window covering now
        repo.saveSchedule(
            BlockingScheduleEntity(
                id = scheduleId,
                name = "Active-Now Window",
                mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                startMinutesOfDay = 0,
                endMinutesOfDay = 23 * 60 + 59,
                daysOfWeekMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                targetGroupIdsCsv = groupId.toString(),
                isEnabled = true
            )
        )

        val insideEval = repo.evaluatePackage("com.social.feed")!!
        assertTrue(insideEval.limitsActiveNow)
        assertNotNull(insideEval.blockReason)
    }

    @Test
    fun `circular dial picker supports 1-unit step and typed numeric input without preset chips`() {
        var confirmedValue: Int? = null
        composeRule.setContent {
            StillpointTheme {
                CircularDialPickerDialog(
                    config = DialPickerConfig(
                        title = "Focus Duration",
                        subtitle = "Test granular dial",
                        initialValue = 15,
                        minValue = 0,
                        maxValue = 240,
                        step = 1,
                        dialCycleUnits = 60,
                        unitSuffix = "min",
                        zeroLabel = "No Time Limit",
                        quickPresets = listOf(15, 30, 60),
                        valueFormatter = { if (it == 0) "No Time Limit" else "${it}m" }
                    ),
                    onDismiss = {},
                    onConfirm = { confirmedValue = it }
                )
            }
        }

        // Cluttered preset chips must not be rendered; zeroLabel chip remains available when minValue == 0
        composeRule.onNodeWithTag("dial_unlimited_chip").assertExists()
        composeRule.onNodeWithText("30m").assertDoesNotExist()
        composeRule.onNodeWithText("60m").assertDoesNotExist()

        // Increment by 1 unit (15 -> 16)
        composeRule.onNodeWithTag("dial_increment_button").performClick()

        // Toggle keyboard input and type exact granular value (37)
        composeRule.onNodeWithTag("dial_toggle_input_button").performClick()
        composeRule.onNodeWithTag("dial_numeric_input").performTextReplacement("37")
        composeRule.onNodeWithTag("dial_confirm_button").performClick()

        assertEquals(37, confirmedValue)
    }

    @Test
    fun `saveGroupWithMembers creates multi-app and website group with per-member defaults`() = runTest {
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Evening Social",
            dailyLimitMinutes = 40,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(
                InstalledAppInfo("com.app.one", "App One"),
                InstalledAppInfo("com.app.two", "App Two")
            ),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("instagram.com", "reddit.com")
        )
        assertTrue(groupId > 0L)

        val evalOne = repo.evaluatePackage("com.app.one")!!
        val evalTwo = repo.evaluatePackage("com.app.two")!!
        assertEquals(groupId, evalOne.rule.groupId)
        assertEquals(groupId, evalTwo.rule.groupId)

        val igEval = repo.evaluateWebsite("www.instagram.com")!!
        val redditEval = repo.evaluateWebsite("old.reddit.com")!!
        assertEquals(groupId, igEval.site.groupId)
        assertEquals(groupId, redditEval.site.groupId)
        assertNull(igEval.blockReason)
    }

    @Test
    fun `website supports mindful pause, daily opens cap, and timed session usage`() = runTest {
        assertTrue(
            repo.saveWebsiteRule(
                rawDomain = "https://news.ycombinator.com/",
                groupId = null,
                individualLimitMinutes = 20,
                mindfulPauseSeconds = 12,
                maxDailyOpens = 2,
                isManuallyBlocked = false
            )
        )

        val initialEval = repo.evaluateWebsite("news.ycombinator.com")!!
        assertNull(initialEval.blockReason)
        assertEquals(12, initialEval.site.mindfulPauseSeconds)
        assertEquals(20, initialEval.remainingAllowedMinutes)

        // Complete open #1
        repo.startWebsiteTimedSession("news.ycombinator.com", "com.android.chrome", plannedMinutes = 5)
        repo.finishActiveSession(completedNaturally = true)

        val afterFirst = repo.evaluateWebsite("news.ycombinator.com")!!
        assertEquals(1, afterFirst.site.opensToday)
        assertTrue(afterFirst.site.minutesUsedToday >= 1)
        assertNull(afterFirst.blockReason)

        // Complete open #2 -> hits maxDailyOpens = 2 -> blocks further opens
        repo.startWebsiteTimedSession("news.ycombinator.com", "com.android.chrome", plannedMinutes = 5)
        repo.finishActiveSession(completedNaturally = true)

        val afterSecond = repo.evaluateWebsite("news.ycombinator.com")!!
        assertEquals(2, afterSecond.site.opensToday)
        assertEquals(BlockReason.DAILY_OPENS_REACHED, afterSecond.blockReason)
    }

    @Test
    fun `app checklist adds multiple selected apps and removes deselected standalone apps`() = runTest {
        val installed = listOf(
            InstalledAppInfo("com.alpha.app", "Alpha"),
            InstalledAppInfo("com.beta.app", "Beta"),
            InstalledAppInfo("com.gamma.app", "Gamma")
        )
        repo.applyAppChecklistSelection(
            allAppsExcept = false,
            selectedPackages = setOf("com.alpha.app", "com.beta.app"),
            targetGroupId = null,
            installedApps = installed
        )

        assertNotNull(repo.evaluatePackage("com.alpha.app"))
        assertNotNull(repo.evaluatePackage("com.beta.app"))
        assertNull(repo.evaluatePackage("com.gamma.app"))

        // Update checklist: uncheck alpha, check gamma
        repo.applyAppChecklistSelection(
            allAppsExcept = false,
            selectedPackages = setOf("com.beta.app", "com.gamma.app"),
            targetGroupId = null,
            installedApps = installed
        )

        assertNull(repo.evaluatePackage("com.alpha.app"))
        assertNotNull(repo.evaluatePackage("com.beta.app"))
        assertNotNull(repo.evaluatePackage("com.gamma.app"))
    }

    @Test
    fun `all apps except mode guards all apps including newly installed while exempting allowed apps`() = runTest {
        val initialApps = listOf(
            InstalledAppInfo("com.phone.dialer", "Phone"),
            InstalledAppInfo("com.social.feed", "Social Feed"),
            InstalledAppInfo("com.video.stream", "Video Stream")
        )
        repo.applyAppChecklistSelection(
            allAppsExcept = true,
            selectedPackages = setOf("com.phone.dialer"),
            targetGroupId = null,
            installedApps = initialApps
        )

        assertNull(repo.evaluatePackage("com.phone.dialer"))
        assertNotNull(repo.evaluatePackage("com.social.feed"))
        assertNotNull(repo.evaluatePackage("com.video.stream"))

        // Simulate a newly installed app discovered on refresh
        val withNewInstall = initialApps + InstalledAppInfo("com.new.game", "New Game")
        repo.syncAutoGuardedApps(withNewInstall)
        assertNotNull(repo.evaluatePackage("com.new.game"))
        assertNull(repo.evaluatePackage("com.phone.dialer"))
    }

    @Test
    fun `onboarding completion flag persists across settings flow`() = runTest {
        assertFalse(repo.settingsFlow.first().hasCompletedOnboarding)
        repo.setHasCompletedOnboarding(true)
        assertTrue(repo.settingsFlow.first().hasCompletedOnboarding)
        repo.setHasCompletedOnboarding(false)
        assertFalse(repo.settingsFlow.first().hasCompletedOnboarding)
    }

    @Test
    fun `group setup all apps except mode guards current and new apps while exempting checked apps`() = runTest {
        val initialApps = listOf(
            InstalledAppInfo("com.phone.dialer", "Phone"),
            InstalledAppInfo("com.social.feed", "Social Feed"),
            InstalledAppInfo("com.video.stream", "Video Stream")
        )
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Distractions",
            dailyLimitMinutes = 45,
            colorArgb = 0xFF1E6F5C,
            selectedApps = emptyList(),
            selectedWebsiteIds = emptySet(),
            newDomains = emptyList(),
            allAppsExcept = true,
            excludedPackages = setOf("com.phone.dialer"),
            allInstalledApps = initialApps
        )

        assertNull(repo.evaluatePackage("com.phone.dialer"))
        assertEquals(groupId, repo.evaluatePackage("com.social.feed")?.rule?.groupId)
        assertEquals(groupId, repo.evaluatePackage("com.video.stream")?.rule?.groupId)

        val withNewInstall = initialApps + InstalledAppInfo("com.new.arcade", "Arcade")
        repo.syncAutoGuardedApps(withNewInstall)
        assertEquals(groupId, repo.evaluatePackage("com.new.arcade")?.rule?.groupId)
        assertNull(repo.evaluatePackage("com.phone.dialer"))
    }

    @Test
    fun `website domain comparison keeps subdomains active while ending session on different websites`() {
        assertTrue(StillpointAccessibilityService.isSameDomain("youtube.com", "youtube.com"))
        assertTrue(StillpointAccessibilityService.isSameDomain("m.youtube.com", "youtube.com"))
        assertTrue(StillpointAccessibilityService.isSameDomain("music.youtube.com", "youtube.com"))
        assertFalse(StillpointAccessibilityService.isSameDomain("google.com", "youtube.com"))
        assertFalse(StillpointAccessibilityService.isSameDomain("notyoutube.com", "youtube.com"))
        assertFalse(StillpointAccessibilityService.isSameDomain("", "youtube.com"))
    }

    @Test
    fun `MindfulGateActivity uses isolated taskAffinity so closing returns to target website or browser`() {
        val info = context.packageManager.getActivityInfo(
            android.content.ComponentName(context, com.example.service.MindfulGateActivity::class.java),
            0
        )
        assertTrue(info.taskAffinity.isNullOrEmpty())
    }

    @Test
    fun `LimitsScreen places quick add website packs at bottom and WebsiteRuleEditorDialog omits them`() {
        val sampleApps = (1..30).map { idx ->
            InstalledAppInfo("com.example.app$idx", "Sample App $idx")
        }
        val state = com.example.ui.StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = sampleApps,
            websitePacks = repo.websitePacks
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.LimitsScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteGroup = { _, _ -> },
                    onApplyAppChecklist = { _, _, _ -> },
                    onSaveAppRule = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleManualBlock = {},
                    onRemoveAppRule = {},
                    onTestAppGate = {},
                    onSaveWebsiteRule = { _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleWebsiteManualBlock = {},
                    onDeleteWebsite = {},
                    onAddWebsitePack = { _, _ -> },
                    onTestWebsiteGate = {},
                    onSaveSchedule = {},
                    onToggleSchedule = {},
                    onDeleteSchedule = {},
                    onOpenSetup = {}
                )
            }
        }
        composeRule.waitForIdle()
        // Top-level Full Block and Schedule options and Schedules filter are omitted from LimitsScreen
        composeRule.onNodeWithTag("create_group_button").assertExists()
        composeRule.onNodeWithTag("quick_add_app_button").assertExists()
        composeRule.onNodeWithTag("quick_add_website_button").assertExists()
        composeRule.onNodeWithTag("new_full_block_button").assertDoesNotExist()
        composeRule.onNodeWithTag("new_schedule_button").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_schedules").assertDoesNotExist()

        // Quick-add pack exists at bottom of LimitsScreen
        composeRule.onNodeWithTag("limits_lazy_column")
            .performScrollToNode(hasTestTag("quick_add_pack_social"))
        composeRule.onNodeWithTag("quick_add_pack_social").assertExists()

        // Scroll back to top, open Add Website dialog, and verify Quick-Add Pack is not inside it
        composeRule.onNodeWithTag("limits_lazy_column")
            .performScrollToNode(hasTestTag("quick_add_website_button"))
        composeRule.onNodeWithTag("quick_add_website_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("website_dialog_domain_input").assertExists()
        composeRule.onNodeWithText("Or Quick-Add Pack").assertDoesNotExist()
    }

    @Test
    fun `GroupSetupScreen includes all available installed apps when apps shade is expanded`() {
        val sampleApps = (1..30).map { idx ->
            InstalledAppInfo("com.example.app$idx", "Sample App $idx")
        }
        val state = com.example.ui.StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = sampleApps,
            websitePacks = repo.websitePacks
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.GroupSetupScreen(
                    initialGroupWithUsage = null,
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onDismiss = {},
                    onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("group_focus_only_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("group_limit_dial_button").assertExists()
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_apps_shade_toggle"))
        composeRule.onNodeWithTag("group_apps_shade_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_app_row_com.example.app30"))
        composeRule.onNodeWithTag("group_app_row_com.example.app30").assertExists()
    }

    @Test
    fun `focusOnlyGroup allows zero daily limit and zero pause while blocking during Focus Mode`() = runTest {
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Work Shield",
            dailyLimitMinutes = 0,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(InstalledAppInfo("com.work.distraction", "Distraction")),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("news.ycombinator.com"),
            focusOnlyGroup = true
        )

        val outsideFocusApp = repo.evaluatePackage("com.work.distraction")!!
        assertEquals(0, outsideFocusApp.rule.mindfulPauseSeconds)
        assertEquals(0, outsideFocusApp.rule.individualLimitMinutes)
        assertEquals(0, outsideFocusApp.group?.dailyLimitMinutes)
        assertNull(outsideFocusApp.blockReason)

        val outsideFocusSite = repo.evaluateWebsite("news.ycombinator.com")!!
        assertEquals(0, outsideFocusSite.site.mindfulPauseSeconds)
        assertNull(outsideFocusSite.blockReason)

        repo.startFocusMode(
            label = "Work Sprint",
            durationMinutes = 30,
            blockedPackages = emptySet(),
            blockedDomains = emptySet(),
            blockedGroupIds = setOf(groupId)
        )

        val duringFocusApp = repo.evaluatePackage("com.work.distraction")!!
        assertEquals(BlockReason.FOCUS_MODE_ACTIVE, duringFocusApp.blockReason)
        assertEquals("news.ycombinator.com", repo.findMatchingBlockedDomain("news.ycombinator.com"))
    }

    @Test
    fun `pomodoro focus mode alternates work and break phases and supports skipBreakPhase`() = runTest {
        repo.startFocusMode(
            label = "Pomodoro Sprint",
            durationMinutes = 25,
            blockedPackages = setOf("com.social.pomo"),
            blockedDomains = setOf("reddit.com"),
            timerMode = FocusPresetEntity.TIMER_MODE_POMODORO,
            pomodoroWorkMinutes = 25,
            pomodoroBreakMinutes = 5,
            pomodoroCycles = 2
        )

        // Work cycle 1 -> blocked
        assertEquals(BlockReason.FOCUS_MODE_ACTIVE, repo.evaluatePackage("com.social.pomo")?.blockReason)
        assertEquals("reddit.com", repo.findMatchingBlockedDomain("old.reddit.com"))

        // Advance to break -> unlocked
        val breakEvent = repo.advanceOrCompleteFocusPhase()
        assertTrue(breakEvent is FocusTransitionEvent.StartedBreak)
        assertTrue(repo.getFocusModeOnce().isBreakPhase)
        assertNull(repo.evaluatePackage("com.social.pomo"))
        assertNull(repo.findMatchingBlockedDomain("old.reddit.com"))

        // Skip break -> Work cycle 2 -> blocked again
        val work2Event = repo.skipBreakPhase()
        assertTrue(work2Event is FocusTransitionEvent.StartedWork)
        assertEquals(2, repo.getFocusModeOnce().currentCycle)
        assertFalse(repo.getFocusModeOnce().isBreakPhase)
        assertEquals(BlockReason.FOCUS_MODE_ACTIVE, repo.evaluatePackage("com.social.pomo")?.blockReason)

        // Final advance completes Pomodoro
        val doneEvent = repo.advanceOrCompleteFocusPhase()
        assertTrue(doneEvent is FocusTransitionEvent.Completed)
        assertFalse(repo.getFocusModeOnce().isActive)
    }

    @Test
    fun `focus profiles start empty without default presets and support saving and deleting`() = runTest {
        repo.seedDefaultFocusPresetsIfNeeded()
        val seeded = repo.focusPresetsFlow.first()
        assertTrue(seeded.isEmpty())

        val savedId = repo.saveFocusPreset(
            FocusPresetEntity(
                name = "Custom Deep Coding",
                timerMode = FocusPresetEntity.TIMER_MODE_POMODORO,
                durationMinutes = 50,
                pomodoroWorkMinutes = 50,
                pomodoroBreakMinutes = 10,
                pomodoroCycles = 3,
                targetDomainsCsv = "https://www.youtube.com/watch?v=1"
            )
        )
        assertTrue(savedId > 0L)
        val afterSave = repo.focusPresetsFlow.first()
        assertTrue(afterSave.any { it.name == "Custom Deep Coding" && it.targetDomainsCsv == "youtube.com" })

        repo.deleteFocusPreset(savedId)
        val afterDelete = repo.focusPresetsFlow.first()
        assertFalse(afterDelete.any { it.id == savedId })
    }

    @Test
    fun `clearDebounce helpers and permissionChecker preserve usage access on ViewModel startup`() {
        StillpointAccessibilityService.clearAppInterceptDebounce("com.relaunch.app")
        SessionTimerService.clearPromptDebounce("com.relaunch.app")

        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_ALLOWED
        )
        val usageReader = UsageStatsReader(context)
        val checker = SystemPermissionChecker(context, usageReader)
        val checkedRepo = StillpointRepository(
            dao = db.stillpointDao(),
            prefs = PreferencesRepository(context),
            installedAppsProvider = InstalledAppsProvider(context),
            usageStatsReader = usageReader,
            permissionChecker = checker
        )
        val vm = StillpointViewModel(checkedRepo)
        vm.refreshPermissionsNow()
        assertTrue(checker.readSnapshot().hasUsageAccess)
    }

    @Test
    fun `FocusScreen starts with user profiles only and expands apps shade inside full screen setup`() {
        val sampleApps = (1..45).map { idx ->
            InstalledAppInfo("com.example.app$idx", "Sample App $idx")
        }
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = sampleApps,
            websitePacks = repo.websitePacks
        )
        composeRule.setContent {
            StillpointTheme {
                FocusScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onStartFocusSession = { _, _, _, _, _, _, _, _, _ -> },
                    onStartPreset = {},
                    onSkipBreak = {},
                    onRequestEndFocusEarly = {},
                    onSaveFocusPreset = {},
                    onDeleteFocusPreset = {},
                    onSaveFocusGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // No default presets, only user profile creation CTA
        composeRule.onNodeWithTag("empty_create_focus_profile_button").assertExists()
        composeRule.onNodeWithTag("focus_mode_tab_pomodoro").assertDoesNotExist()

        // Open dedicated full-screen setup
        composeRule.onNodeWithTag("create_focus_profile_button").performClick()
        composeRule.waitForIdle()

        // Cluttered focus preset duration buttons are omitted under Focus Length
        composeRule.onNodeWithTag("focus_builder_mins_15").assertDoesNotExist()
        composeRule.onNodeWithTag("focus_builder_mins_25").assertDoesNotExist()
        composeRule.onNodeWithTag("focus_save_profile_button").assertExists()
        composeRule.onNodeWithTag("focus_start_button").assertExists()

        // Switch to Pomodoro and verify Work/Break dials appear
        composeRule.onNodeWithTag("focus_mode_tab_pomodoro").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pomo_work_dial_button").assertExists()
        composeRule.onNodeWithTag("pomo_break_dial_button").assertExists()

        // Expand the collapsible Apps Shade and verify all 45 apps are reachable
        composeRule.onNodeWithTag("focus_profile_setup_lazy")
            .performScrollToNode(hasTestTag("focus_apps_shade_toggle"))
        composeRule.onNodeWithTag("focus_apps_shade_toggle").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("focus_profile_setup_lazy")
            .performScrollToNode(hasTestTag("focus_app_row_com.example.app45"))
        composeRule.onNodeWithTag("focus_app_row_com.example.app45").assertExists()
    }

    @Test
    fun `HomeScreen integrates weekly report goal editor share action and top apps`() = runBlocking<Unit> {
        repo.ensureDailyResetAndSyncUsage()
        val report = repo.observeWeeklyReport().first()
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            weeklyReport = report
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.HomeScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onEndActiveSession = {},
                    onOpenSetup = {},
                    onOpenSettings = {},
                    onNavigateToLimits = {},
                    onUpdateDailyGoal = {},
                    onShareWeeklyReport = {},
                    onRequestUsageAccess = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_edit_goal_button").assertExists()
        composeRule.onNodeWithTag("home_share_report_button").assertExists()
        composeRule.onNodeWithTag("home_screentime_overview_card").assertExists()
        composeRule.onNodeWithTag("start_focus_mode_card").assertDoesNotExist()
        composeRule.onNodeWithText("Mindful Launchpad").assertDoesNotExist()
        composeRule.onNodeWithText("Focus Profiles").assertDoesNotExist()
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(hasTestTag("home_top_apps_empty"))
        composeRule.onNodeWithTag("home_top_apps_empty").assertExists()
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(androidx.compose.ui.test.hasText("App Groups & Stats"))
        val topAppsTop = composeRule.onNodeWithTag("home_top_apps_empty").getBoundsInRoot().top
        val groupsHeaderTop = composeRule.onNodeWithText("App Groups & Stats").getBoundsInRoot().top
        assertTrue(topAppsTop < groupsHeaderTop)
    }

    @Test
    fun `per-day schedule rules evaluate independent times and modes per weekday including overnight spillover`() {
        val windows = listOf(
            com.example.data.local.DayScheduleWindow(0, com.example.data.local.DayScheduleRuleMode.LIMITS_ACTIVE, 9 * 60, 17 * 60),
            com.example.data.local.DayScheduleWindow(1, com.example.data.local.DayScheduleRuleMode.OFF, 9 * 60, 17 * 60),
            com.example.data.local.DayScheduleWindow(2, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, 22 * 60, 6 * 60),
            com.example.data.local.DayScheduleWindow(3, com.example.data.local.DayScheduleRuleMode.OFF, 9 * 60, 17 * 60),
            com.example.data.local.DayScheduleWindow(4, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, 10 * 60, 10 * 60), // All day (24h)
            com.example.data.local.DayScheduleWindow(5, com.example.data.local.DayScheduleRuleMode.OFF, 9 * 60, 17 * 60),
            com.example.data.local.DayScheduleWindow(6, com.example.data.local.DayScheduleRuleMode.OFF, 9 * 60, 17 * 60)
        )
        val encoded = DateUtils.encodeDayScheduleWindows(windows)
        val schedule = BlockingScheduleEntity(
            name = "Custom Week",
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 17 * 60,
            dayRulesJson = encoded,
            isEnabled = true
        )

        val parsed = DateUtils.parseDayScheduleWindows(schedule)
        assertEquals(7, parsed.size)
        assertEquals(com.example.data.local.DayScheduleRuleMode.LIMITS_ACTIVE, parsed[0].mode)
        assertEquals(com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, parsed[2].mode)
        assertTrue(DateUtils.hasAnyDayWithMode(schedule, com.example.data.local.DayScheduleRuleMode.LIMITS_ACTIVE))
        assertTrue(DateUtils.hasAnyDayWithMode(schedule, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK))
        assertEquals("MIXED", DateUtils.formatScheduleModeBadge(schedule))

        // Monday 10:00 -> LIMITS_ACTIVE active, FULL_BLOCK not active
        val mon10am = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.JANUARY, 6, 10, 0, 0) // Monday
        }
        assertNotNull(DateUtils.activeWindowForModeAt(schedule, com.example.data.local.DayScheduleRuleMode.LIMITS_ACTIVE, mon10am))
        assertNull(DateUtils.activeWindowForModeAt(schedule, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, mon10am))

        // Tuesday 10:00 -> OFF
        val tue10am = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.JANUARY, 7, 10, 0, 0) // Tuesday
        }
        assertNull(DateUtils.activeWindowForModeAt(schedule, com.example.data.local.DayScheduleRuleMode.LIMITS_ACTIVE, tue10am))
        assertNull(DateUtils.activeWindowForModeAt(schedule, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, tue10am))

        // Thursday 03:00 -> overnight spillover from Wednesday's 22:00-06:00 FULL_BLOCK!
        val thu3am = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.JANUARY, 9, 3, 0, 0) // Thursday
        }
        assertNotNull(DateUtils.activeWindowForModeAt(schedule, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, thu3am))

        // Friday 15:00 -> All day (start == end) FULL_BLOCK
        val fri3pm = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.JANUARY, 10, 15, 0, 0) // Friday
        }
        assertNotNull(DateUtils.activeWindowForModeAt(schedule, com.example.data.local.DayScheduleRuleMode.FULL_BLOCK, fri3pm))
    }

    @Test
    fun `single tab close candidate filter strictly rejects Close all tabs and supports Chrome and Firefox`() {
        // Must NEVER click "Close all tabs" or menu/search buttons
        assertFalse(StillpointAccessibilityService.isSingleTabCloseCandidate("com.android.chrome:id/close_all_tabs", "Close all tabs"))
        assertFalse(StillpointAccessibilityService.isSingleTabCloseCandidate("org.mozilla.firefox:id/close_all_tabs", "Close all tabs"))
        assertFalse(StillpointAccessibilityService.isSingleTabCloseCandidate("", "Close all tabs"))
        assertFalse(StillpointAccessibilityService.isSingleTabCloseCandidate("com.android.chrome:id/menu_button", "More options"))
        assertFalse(StillpointAccessibilityService.isSingleTabCloseCandidate("com.android.chrome:id/find_close", "Close find in page"))

        // Must accept single-tab close controls across Chrome, Firefox, and others
        assertTrue(StillpointAccessibilityService.isSingleTabCloseCandidate("com.android.chrome:id/close_button", "Close YouTube tab", domainHint = "youtube"))
        assertTrue(StillpointAccessibilityService.isSingleTabCloseCandidate("org.mozilla.firefox:id/mozac_browser_tabstray_close", "Close tab YouTube", domainHint = "youtube"))
        assertTrue(StillpointAccessibilityService.isSingleTabCloseCandidate("", "Close tab reddit.com", domainHint = "reddit"))
    }

    @Test
    fun `browser package recognition supports Firefox family and major Android browsers`() {
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.android.chrome"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("org.mozilla.firefox"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("org.mozilla.firefox_beta"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("org.mozilla.fenix"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("org.mozilla.focus"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.brave.browser"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.microsoft.emmx"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.sec.android.app.sbrowser"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.duckduckgo.mobile.android"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.opera.browser"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("com.vivaldi.browser"))
        assertFalse(StillpointAccessibilityService.isBrowserPackage("com.example.notabrowser"))
    }

    @Test
    fun `GroupSetupScreen supports creating per-day schedules and keeps bottom buttons visible on screen`() {
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = listOf(InstalledAppInfo("com.example.social", "Social")),
            websitePacks = repo.websitePacks
        )
        var committedSchedules: List<BlockingScheduleEntity> = emptyList()
        var savedGroupName = ""

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.GroupSetupScreen(
                    initialGroupWithUsage = null,
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onCommitStagedSchedules = { committedSchedules = it },
                    onDismiss = {},
                    onSaveGroupWithMembers = { _, name, _, _, _, _, _, _, _, _, _, _, _ -> savedGroupName = name }
                )
            }
        }
        composeRule.waitForIdle()

        // Verify Save button is rendered and visible on-screen (not pushed off the bottom)
        composeRule.onNodeWithTag("save_group_button").assertIsDisplayed()

        // Enter group name
        composeRule.onNodeWithTag("group_name_input").performTextInput("Study Shield")
        composeRule.waitForIdle()

        // Scroll to Group Schedules section and add a per-day schedule during group creation
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_setup_add_schedule_button"))
        composeRule.onNodeWithTag("group_setup_add_schedule_button").performClick()
        composeRule.waitForIdle()

        // Ruleset schedule editor should stack cleanly on top with WeeklyScheduleVisualizer & rule builder
        composeRule.onNodeWithTag("save_schedule_button").assertIsDisplayed()
        composeRule.onNodeWithTag("schedule_setup_lazy")
            .performScrollToNode(hasTestTag("weekly_schedule_visualizer"))
        composeRule.onNodeWithTag("weekly_schedule_visualizer").assertIsDisplayed()
        composeRule.onNodeWithTag("schedule_setup_lazy")
            .performScrollToNode(hasTestTag("schedule_add_rule_button"))
        composeRule.onNodeWithTag("schedule_add_rule_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rule_mode_FULL_BLOCK").performClick()
        composeRule.onNodeWithTag("schedule_rule_save_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_schedule_button").performClick()
        composeRule.waitForIdle()

        // Save the group and verify staged schedule was committed with ruleset rules
        composeRule.onNodeWithTag("save_group_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Study Shield", savedGroupName)
        assertEquals(1, committedSchedules.size)
        val parsedRules = DateUtils.parseScheduleRules(committedSchedules.first())
        assertTrue(parsedRules.any { it.mode == com.example.data.local.ScheduleRuleMode.FULL_BLOCK })
    }

    @Test
    fun `AppRuleSetupScreen allows adding ruleset schedules when creating a new individual app limit`() {
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = listOf(InstalledAppInfo("com.example.video", "VideoApp"))
        )
        var committedSchedules: List<BlockingScheduleEntity> = emptyList()
        var savedRule = false

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.AppRuleSetupScreen(
                    appName = "VideoApp",
                    packageName = "com.example.video",
                    groups = emptyList(),
                    initialGroupId = null,
                    initialLimitMinutes = 30,
                    initialPauseSeconds = 10,
                    initialMaxOpens = 5,
                    initialManuallyBlocked = false,
                    isExisting = false,
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onCommitStagedSchedules = { committedSchedules = it },
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _, _ -> savedRule = true },
                    onRemove = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_app_rule_button").assertIsDisplayed()
        composeRule.onNodeWithTag("rule_add_schedule_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_schedule_button").assertIsDisplayed()
        composeRule.onNodeWithTag("schedule_preset_weekend_break").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_schedule_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_app_rule_button").performClick()
        composeRule.waitForIdle()
        assertTrue(savedRule)
        assertEquals(1, committedSchedules.size)
        assertEquals("com.example.video", committedSchedules.first().targetPackagesCsv)
        val parsedRules = DateUtils.parseScheduleRules(committedSchedules.first())
        assertTrue(parsedRules.any { it.mode == com.example.data.local.ScheduleRuleMode.LIMITS_DISABLED })
    }

    @Test
    fun `firefox and chrome url classification ignores focused edit mode and intercepts committed urls only`() {
        // Firefox edit-mode toolbar view must NEVER trigger interception while user types
        assertTrue(StillpointAccessibilityService.isEditModeUrlBarId("org.mozilla.firefox:id/mozac_browser_toolbar_edit_url_view"))
        assertTrue(StillpointAccessibilityService.isEditModeUrlBarId("org.mozilla.firefox:id/awesomeBar"))
        assertNull(
            StillpointAccessibilityService.classifyUrlBarText(
                viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_edit_url_view",
                text = "https://youtube.com",
                isFocused = false,
                isEditable = true
            )
        )
        // Focused URL bar in any browser (including inline autocomplete https://youtube.com) must NOT intercept
        assertNull(
            StillpointAccessibilityService.classifyUrlBarText(
                viewId = "com.android.chrome:id/url_bar",
                text = "https://youtube.com",
                isFocused = true,
                isEditable = true
            )
        )
        assertNull(
            StillpointAccessibilityService.classifyUrlBarText(
                viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
                text = "youtube.com",
                isFocused = true,
                isEditable = false
            )
        )
        // Unfocused display URL bar after navigating DOES classify as Domain
        val committed = StillpointAccessibilityService.classifyUrlBarText(
            viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            text = "youtube.com",
            isFocused = false,
            isEditable = false
        )
        assertEquals(StillpointAccessibilityService.BrowserLocation.Domain("youtube.com"), committed)

        // Blank / new tab placeholder classifies as NewOrBlankTab
        val newTab = StillpointAccessibilityService.classifyUrlBarText(
            viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            text = "Search or enter address",
            isFocused = false,
            isEditable = false
        )
        assertEquals(StillpointAccessibilityService.BrowserLocation.NewOrBlankTab, newTab)
    }

    @Test
    fun `indefinite fixed focus and indefinite pomodoro stay active until manually disabled`() = runTest {
        // 1. Indefinite Fixed Focus
        val startedFixed = repo.startFocusMode(
            label = "Always-On Deep Work",
            durationMinutes = 0,
            blockedPackages = setOf("com.indefinite.app"),
            blockedDomains = setOf("x.com"),
            timerMode = FocusPresetEntity.TIMER_MODE_FIXED,
            isIndefinite = true
        )
        assertTrue(startedFixed.isActive)
        assertTrue(startedFixed.isIndefinite)
        assertEquals(BlockReason.FOCUS_MODE_ACTIVE, repo.evaluatePackage("com.indefinite.app")?.blockReason)
        assertEquals("x.com", repo.findMatchingBlockedDomain("x.com"))
        // Advancing does NOT auto-complete indefinite fixed focus
        assertEquals(FocusTransitionEvent.None, repo.advanceOrCompleteFocusPhase())
        assertTrue(repo.getFocusModeOnce().isActive)

        repo.endFocusMode()
        assertFalse(repo.getFocusModeOnce().isActive)
        assertNull(repo.evaluatePackage("com.indefinite.app"))

        // 2. Indefinite Pomodoro (loops indefinitely across Work -> Break -> Work)
        val startedPomo = repo.startFocusMode(
            label = "Endless Pomo",
            durationMinutes = 25,
            blockedPackages = setOf("com.indefinite.app"),
            blockedDomains = emptySet(),
            timerMode = FocusPresetEntity.TIMER_MODE_POMODORO,
            pomodoroWorkMinutes = 25,
            pomodoroBreakMinutes = 5,
            pomodoroCycles = 0,
            isIndefinite = true
        )
        assertTrue(startedPomo.isActive)
        assertTrue(startedPomo.isIndefinite)
        assertEquals(0, startedPomo.totalCycles)

        val ev1 = repo.advanceOrCompleteFocusPhase()
        assertTrue(ev1 is FocusTransitionEvent.StartedBreak)
        val ev2 = repo.advanceOrCompleteFocusPhase()
        assertTrue(ev2 is FocusTransitionEvent.StartedWork)
        assertEquals(2, repo.getFocusModeOnce().currentCycle)
        val ev3 = repo.advanceOrCompleteFocusPhase()
        assertTrue(ev3 is FocusTransitionEvent.StartedBreak)
        val ev4 = repo.advanceOrCompleteFocusPhase()
        assertTrue(ev4 is FocusTransitionEvent.StartedWork)
        assertEquals(3, repo.getFocusModeOnce().currentCycle)
        assertTrue(repo.getFocusModeOnce().isActive)

        repo.endFocusMode()
        assertFalse(repo.getFocusModeOnce().isActive)
    }

    @Test
    fun `timed pause all blocks activates pause window and resumes cleanly`() = runTest {
        assertFalse(prefs.getSettingsOnce().isBlocksPausedAt())
        val until = repo.pauseAllBlocksForMinutes(30)
        assertTrue(until > System.currentTimeMillis())
        assertTrue(prefs.getSettingsOnce().isBlocksPausedAt())

        repo.resumeAllBlocksNow()
        assertFalse(prefs.getSettingsOnce().isBlocksPausedAt())
    }

    @Test
    fun `GroupDetailCard hides apps and schedules inside collapsed shades by default and expands on tap`() {
        val group = AppGroupEntity(id = 7L, name = "Social", dailyLimitMinutes = 45, colorArgb = 0xFF1E6F5C)
        val rule = AppRuleEntity(packageName = "com.social.gram", appName = "Gram", groupId = 7L)
        val eval = com.example.data.system.RuleEvaluation(
            rule = rule,
            group = group,
            effectiveIndividualUsedMinutes = 5,
            effectiveOpensToday = 1,
            groupUsedMinutes = 5,
            remainingAllowedMinutes = 40,
            blockReason = null
        )
        val schedule = BlockingScheduleEntity(
            id = 11L,
            name = "Workday Lock",
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 17 * 60,
            targetGroupIdsCsv = "7"
        )
        val groupWithUsage = com.example.data.system.GroupWithUsage(
            group = group,
            apps = listOf(eval),
            websites = emptyList(),
            websiteEvaluations = emptyList(),
            schedules = listOf(schedule),
            totalMinutesToday = 5
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            groups = listOf(groupWithUsage),
            allRules = listOf(eval),
            schedules = listOf(schedule)
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.LimitsScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteGroup = { _, _ -> },
                    onApplyAppChecklist = { _, _, _ -> },
                    onSaveAppRule = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleManualBlock = {},
                    onRemoveAppRule = {},
                    onTestAppGate = {},
                    onSaveWebsiteRule = { _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleWebsiteManualBlock = {},
                    onDeleteWebsite = {},
                    onAddWebsitePack = { _, _ -> },
                    onTestWebsiteGate = {},
                    onSaveSchedule = {},
                    onToggleSchedule = {},
                    onDeleteSchedule = {},
                    onOpenSetup = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Both shades start collapsed so inner app row & schedule row are hidden
        composeRule.onNodeWithTag("group_card_apps_shade_7").assertExists()
        composeRule.onNodeWithTag("group_card_schedules_shade_7").assertExists()
        composeRule.onNodeWithTag("app_rule_row_com.social.gram").assertDoesNotExist()
        composeRule.onNodeWithTag("group_schedule_row_11").assertDoesNotExist()

        // Expand Apps shade -> app row appears
        composeRule.onNodeWithTag("group_card_apps_shade_7").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_rule_row_com.social.gram").assertExists()

        // Expand Schedules shade -> schedule row appears
        composeRule.onNodeWithTag("group_card_schedules_shade_7").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("group_schedule_row_11").assertExists()
    }

    @Test
    fun `GroupSetupScreen custom accent color picker saves custom hex color`() {
        val state = StillpointUiState(hasLoadedPrefs = true)
        var savedColor = 0L
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.GroupSetupScreen(
                    initialGroupWithUsage = null,
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onDismiss = {},
                    onSaveGroupWithMembers = { _, _, _, colorArgb, _, _, _, _, _, _, _, _, _ -> savedColor = colorArgb }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("group_name_input").performTextInput("Custom Color Group")
        composeRule.onNodeWithTag("group_custom_color_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("custom_color_hex_input").performScrollTo().performTextReplacement("#FF33AA")
        composeRule.onNodeWithTag("custom_color_apply_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_group_button").performClick()
        composeRule.waitForIdle()

        // Check saved color closely matches #FF33AA (allowing minimal HSV roundtrip tolerance)
        val r = ((savedColor shr 16) and 0xFF).toInt()
        val g = ((savedColor shr 8) and 0xFF).toInt()
        val b = (savedColor and 0xFF).toInt()
        assertTrue("Expected red ~255, got $r", kotlin.math.abs(r - 255) <= 2)
        assertTrue("Expected green ~51, got $g", kotlin.math.abs(g - 51) <= 2)
        assertTrue("Expected blue ~170, got $b", kotlin.math.abs(b - 170) <= 2)
    }

    @Test
    fun `FocusScreen renders clear Pomodoro step indicator and indefinite setup options`() {
        val livePomo = com.example.service.LiveFocusModeState(
            label = "Thesis Sprint",
            remainingSeconds = 1200L,
            totalSeconds = 1500L,
            blockedPackagesCount = 3,
            blockedDomainsCount = 2,
            timerMode = FocusPresetEntity.TIMER_MODE_POMODORO,
            isBreakPhase = false,
            currentCycle = 2,
            totalCycles = 4,
            pomodoroWorkMinutes = 25,
            pomodoroBreakMinutes = 5,
            isIndefinite = false
        )
        var savedPreset: FocusPresetEntity? = null
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            liveFocusMode = livePomo
        )
        composeRule.setContent {
            StillpointTheme {
                FocusScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onStartFocusSession = { _, _, _, _, _, _, _, _, _ -> },
                    onStartPreset = {},
                    onSkipBreak = {},
                    onRequestEndFocusEarly = {},
                    onSaveFocusPreset = { savedPreset = it },
                    onDeleteFocusPreset = {},
                    onSaveFocusGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Clear Pomodoro step indicator is visible on active Focus hero
        composeRule.onNodeWithTag("pomodoro_step_indicator").assertExists()
        composeRule.onNodeWithText("Step 3 of 7 • Focus Work (Round 2 of 4)").assertExists()

        // Create new indefinite fixed focus profile
        composeRule.onNodeWithTag("create_focus_profile_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("focus_builder_label_input").performTextInput("Weekend Lock")
        composeRule.onNodeWithTag("focus_fixed_indefinite_option").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("focus_save_profile_button").performClick()
        composeRule.waitForIdle()

        val preset = requireNotNull(savedPreset)
        assertEquals("Weekend Lock", preset.name)
        assertEquals(0, preset.durationMinutes)
        assertTrue(preset.isIndefinite)
    }

    @Test
    fun `SettingsScreen replaces Auto-Intercept switch with timed Pause All Blocks control`() {
        var pausedMinutes = 0
        var resumed = false
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            blocksPausedRemainingSeconds = 0L
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = { pausedMinutes = it },
                    onResumeAllBlocks = { resumed = true },
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_shield_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_pause_blocks_button").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings_pause_blocks_button").performClick()
        composeRule.waitForIdle()

        // Confirm default 15 min in dial picker
        composeRule.onNodeWithTag("dial_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(15, pausedMinutes)
        assertFalse(resumed)
    }

    @Test
    fun `InstalledAppChecklistSetupScreen scrolls smoothly via slow touch drag inside overlay host`() {
        val apps = (1..20).map { idx ->
            InstalledAppInfo(
                packageName = "com.example.app${idx.toString().padStart(2, '0')}",
                appName = "Sample App ${idx.toString().padStart(2, '0')}"
            )
        }
        var appliedSelection: Set<String> = emptySet()
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.InstalledAppChecklistSetupScreen(
                    installedApps = apps,
                    appsProvider = InstalledAppsProvider(context),
                    allRules = emptyList(),
                    targetGroupId = null,
                    targetGroupName = null,
                    initialAllAppsExceptMode = false,
                    initialExcludedPackages = emptySet(),
                    onDismiss = {},
                    onApplyChecklist = { _, chosen -> appliedSelection = chosen },
                    onEditSingleApp = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Initially app20 is offscreen below the fold
        composeRule.onNodeWithTag("picker_app_row_com.example.app20").assertDoesNotExist()

        // Slowly drag up multiple times (slow multi-frame moves used to fail when overlay consumed Final pass)
        repeat(8) {
            composeRule.onNodeWithTag("checklist_picker_lazy").performTouchInput {
                swipeUp(
                    startY = bottom * 0.85f,
                    endY = top + 20f,
                    durationMillis = 500L
                )
            }
            composeRule.waitForIdle()
        }

        // Top header should have scrolled off and bottom-most app20 should now be visible
        composeRule.onNodeWithTag("picker_app_row_com.example.app01").assertDoesNotExist()
        composeRule.onNodeWithTag("picker_app_row_com.example.app20").assertExists().performClick()
        composeRule.waitForIdle()
        // Row stays visible right where tapped instead of jumping to top
        composeRule.onNodeWithTag("picker_app_row_com.example.app20").assertIsDisplayed()

        composeRule.onNodeWithTag("apply_app_checklist_button").performClick()
        composeRule.waitForIdle()
        assertTrue("com.example.app20" in appliedSelection)
    }

    @Test
    fun `SingleAppPickerScreen scrolls smoothly via slow touch drag inside overlay host`() {
        val apps = (1..20).map { idx ->
            InstalledAppInfo(
                packageName = "com.example.single${idx.toString().padStart(2, '0')}",
                appName = "Single App ${idx.toString().padStart(2, '0')}"
            )
        }
        var pickedPkg: String? = null
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SingleAppPickerScreen(
                    installedApps = apps,
                    appsProvider = InstalledAppsProvider(context),
                    existingRulePackages = emptySet(),
                    onDismiss = {},
                    onSelectApp = { pickedPkg = it.packageName }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_picker_app_com.example.single20").assertDoesNotExist()

        repeat(8) {
            composeRule.onNodeWithTag("single_picker_lazy").performTouchInput {
                swipeUp(
                    startY = bottom * 0.85f,
                    endY = top + 20f,
                    durationMillis = 500L
                )
            }
            composeRule.waitForIdle()
        }

        composeRule.onNodeWithTag("single_picker_app_com.example.single01").assertDoesNotExist()
        composeRule.onNodeWithTag("single_picker_app_com.example.single20").assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals("com.example.single20", pickedPkg)
    }

    @Test
    fun `clock dial tap above 60 selects 75 instead of 15 in both helper and CircularDialPickerDialog`() {
        // Direct math check: value = 70 (lap 1: 60..119), tapping 3 o'clock (90 deg = 75) -> 75, NOT 15!
        assertEquals(
            75,
            com.example.ui.components.resolveClockTapValue(
                angleDeg = 90f,
                currentValue = 70,
                minValue = 0,
                maxValue = 240,
                step = 1,
                dialCycleUnits = 60
            )
        )
        // Value = 75, tapping 12 o'clock (359 deg / 1 deg) -> 60 (top of lap 1), NOT 120 or 0!
        assertEquals(
            60,
            com.example.ui.components.resolveClockTapValue(
                angleDeg = 359f,
                currentValue = 75,
                minValue = 0,
                maxValue = 240,
                step = 1,
                dialCycleUnits = 60
            )
        )
        // Compose UI test: start at 15 (lap 0), switch to typing mode to enter 70 (lap 1), then tap 3 o'clock (75)
        var confirmedValue = -1
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.components.CircularDialPickerDialog(
                    config = com.example.ui.components.DialPickerConfig(
                        title = "Daily Limit",
                        subtitle = "Test multi-lap dial",
                        initialValue = 15,
                        minValue = 0,
                        maxValue = 240,
                        step = 1,
                        dialCycleUnits = 60,
                        unitSuffix = "min",
                        valueFormatter = { "$it min" }
                    ),
                    onDismiss = {},
                    onConfirm = { confirmedValue = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Raise value above 60 via exact input so the clock advances from lap 0 (0..55) to lap 1 (60..115)
        composeRule.onNodeWithTag("dial_toggle_input_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dial_numeric_input").performTextReplacement("70")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dial_toggle_input_button").performClick()
        composeRule.waitForIdle()

        // Tap right edge (3 o'clock = 75 on lap 1) on the square circular dial canvas
        composeRule.onNodeWithTag("circular_dial_canvas")
            .performScrollTo()
            .performTouchInput {
                click(androidx.compose.ui.geometry.Offset(width * 0.85f, width * 0.5f))
            }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dial_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(75, confirmedValue)
    }

    @Test
    fun `deleteGroup supports keeping sub-limits individually or deleting all sub-limits`() = runTest {
        // Case 1: deleteSubLimits = false -> keeps apps & websites as standalone and transfers schedule
        val groupKeepId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Keep Me",
            dailyLimitMinutes = 45,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(InstalledAppInfo("com.keep.app", "Keep App")),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("keep.example.com")
        )
        val keepScheduleId = repo.saveSchedule(
            BlockingScheduleEntity(
                name = "Keep Group Sched",
                startMinutesOfDay = 9 * 60,
                endMinutesOfDay = 17 * 60,
                targetGroupIdsCsv = groupKeepId.toString()
            )
        )

        repo.deleteGroup(groupKeepId, deleteSubLimits = false)

        assertNull(db.stillpointDao().getGroupById(groupKeepId))
        val preservedRule = db.stillpointDao().getAppRule("com.keep.app")
        assertNotNull(preservedRule)
        assertNull(preservedRule?.groupId)
        val preservedSite = db.stillpointDao().getBlockedWebsiteByDomain("keep.example.com")
        assertNotNull(preservedSite)
        assertNull(preservedSite?.groupId)
        val migratedSchedule = db.stillpointDao().getSchedulesOnce().firstOrNull { it.id == keepScheduleId }
        assertNotNull(migratedSchedule)
        assertTrue("com.keep.app" in DateUtils.parseStringCsv(migratedSchedule!!.targetPackagesCsv))
        assertTrue("keep.example.com" in DateUtils.parseStringCsv(migratedSchedule.targetDomainsCsv))

        // Case 2: deleteSubLimits = true -> deletes member apps, websites, and group-only schedule
        val groupDropId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Drop All",
            dailyLimitMinutes = 30,
            colorArgb = 0xFFD97742,
            selectedApps = listOf(InstalledAppInfo("com.drop.app", "Drop App")),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("drop.example.com")
        )
        val dropScheduleId = repo.saveSchedule(
            BlockingScheduleEntity(
                name = "Drop Group Sched",
                startMinutesOfDay = 9 * 60,
                endMinutesOfDay = 17 * 60,
                targetGroupIdsCsv = groupDropId.toString()
            )
        )

        repo.deleteGroup(groupDropId, deleteSubLimits = true)

        assertNull(db.stillpointDao().getGroupById(groupDropId))
        assertNull(db.stillpointDao().getAppRule("com.drop.app"))
        assertNull(db.stillpointDao().getBlockedWebsiteByDomain("drop.example.com"))
        assertNull(db.stillpointDao().getSchedulesOnce().firstOrNull { it.id == dropScheduleId })
    }

    @Test
    fun `LimitsScreen delete group dialog offers keeping individual limits or deleting all sub-limits`() {
        val group = AppGroupEntity(id = 42L, name = "Social Media", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        val rule = AppRuleEntity(packageName = "com.social.demo", appName = "Demo Social", groupId = 42L)
        val eval = com.example.data.system.RuleEvaluation(
            rule = rule,
            group = group,
            groupUsedMinutes = 5,
            effectiveIndividualUsedMinutes = 5,
            effectiveOpensToday = 1,
            remainingAllowedMinutes = 25,
            blockReason = null
        )
        val groupWithUsage = com.example.data.system.GroupWithUsage(
            group = group,
            apps = listOf(eval),
            websites = emptyList(),
            websiteEvaluations = emptyList(),
            schedules = emptyList(),
            totalMinutesToday = 5
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            groups = listOf(groupWithUsage),
            allRules = listOf(eval)
        )
        var deletedPair: Pair<Long, Boolean>? = null

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.LimitsScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteGroup = { id, deleteSub -> deletedPair = id to deleteSub },
                    onApplyAppChecklist = { _, _, _ -> },
                    onSaveAppRule = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleManualBlock = {},
                    onRemoveAppRule = {},
                    onTestAppGate = {},
                    onSaveWebsiteRule = { _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleWebsiteManualBlock = {},
                    onDeleteWebsite = {},
                    onAddWebsitePack = { _, _ -> },
                    onTestWebsiteGate = {},
                    onSaveSchedule = {},
                    onToggleSchedule = {},
                    onDeleteSchedule = {},
                    onOpenSetup = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Open group options menu and click Delete group
        composeRule.onNodeWithTag("limits_lazy_column")
            .performScrollToNode(hasTestTag("group_card_42"))
        composeRule.onNodeWithTag("group_options_button_42").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("context_delete_group_42").performClick()
        composeRule.waitForIdle()

        // Confirmation dialog should present both choices
        composeRule.onNodeWithTag("delete_group_dialog").assertExists()
        composeRule.onNodeWithTag("delete_group_keep_limits_button").assertExists()
        composeRule.onNodeWithTag("delete_group_all_limits_button").assertExists()

        // Choose "Delete group & all sub-limits"
        composeRule.onNodeWithTag("delete_group_all_limits_button").performClick()
        composeRule.waitForIdle()
        assertEquals(42L to true, deletedPair)
    }

    @Test
    fun `zero second mindful pause still launches gate for apps and websites to pick session length`() = runTest {
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.zero.pause",
                appName = "Zero Pause App",
                individualLimitMinutes = 0,
                mindfulPauseSeconds = 0,
                maxDailyOpens = 0,
                isEnabled = true
            )
        )
        repo.saveWebsiteRule(
            rawDomain = "zeropause.com",
            groupId = null,
            individualLimitMinutes = 0,
            mindfulPauseSeconds = 0,
            maxDailyOpens = 0,
            isManuallyBlocked = false
        )

        val appEval = requireNotNull(repo.evaluatePackage("com.zero.pause"))
        val siteEval = requireNotNull(repo.evaluateWebsite("zeropause.com"))
        assertTrue(StillpointAccessibilityService.shouldLaunchMindfulGateForApp(appEval, shieldEnabled = true))
        assertTrue(StillpointAccessibilityService.shouldLaunchMindfulGateForWebsite(siteEval, shieldEnabled = true))
        assertFalse(StillpointAccessibilityService.shouldLaunchMindfulGateForApp(appEval, shieldEnabled = false))
    }

    @Test
    fun `pomodoro skipPomodoroPhase skips work to break and break to next work`() = runTest {
        repo.startFocusMode(
            label = "Deep Study",
            durationMinutes = 25,
            blockedPackages = setOf("com.distract.one"),
            blockedDomains = emptySet(),
            timerMode = FocusPresetEntity.TIMER_MODE_POMODORO,
            pomodoroWorkMinutes = 25,
            pomodoroBreakMinutes = 5,
            pomodoroCycles = 3
        )
        assertFalse(repo.getFocusModeOnce().isBreakPhase)

        // Skip Work Round 1 -> enters Break Round 1
        val toBreak = repo.skipPomodoroPhase()
        assertTrue(toBreak is FocusTransitionEvent.StartedBreak)
        assertTrue(repo.getFocusModeOnce().isBreakPhase)
        assertEquals(1, repo.getFocusModeOnce().currentCycle)

        // Skip Break Round 1 -> enters Work Round 2
        val toWork2 = repo.skipPomodoroPhase()
        assertTrue(toWork2 is FocusTransitionEvent.StartedWork)
        assertFalse(repo.getFocusModeOnce().isBreakPhase)
        assertEquals(2, repo.getFocusModeOnce().currentCycle)
    }

    @Test
    fun `focus and blocks paused notifications prevent stopping focus from drawer while keeping Break Skip to Focus and Enable Blocks`() {
        val controller = org.robolectric.Robolectric.buildService(SessionTimerService::class.java).create()
        val service = controller.get()

        // 1. Pomodoro Work notification -> MUST NOT expose "Stop Focus" or "Skip to Break"
        val pomoWork = com.example.data.local.FocusModePrefs(
            label = "Study Sprint",
            startedAtMillis = System.currentTimeMillis(),
            endsAtMillis = System.currentTimeMillis() + 25 * 60_000L,
            durationMinutes = 25,
            timerMode = FocusPresetEntity.TIMER_MODE_POMODORO,
            isBreakPhase = false,
            currentCycle = 1,
            totalCycles = 4,
            pomodoroWorkMinutes = 25,
            pomodoroBreakMinutes = 5
        )
        val pomoWorkNotif = service.buildFocusModeNotification(pomoWork, 1500L)
        val workActionTitles = pomoWorkNotif.actions?.map { it.title.toString() }.orEmpty()
        assertFalse("Stop Focus must not appear in notification drawer, got $workActionTitles", "Stop Focus" in workActionTitles)
        assertFalse("Skip to Break must not appear in notification drawer, got $workActionTitles", "Skip to Break" in workActionTitles)
        assertTrue("Focus notification must remain ongoing", (pomoWorkNotif.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)

        // 2. Pomodoro Break notification -> allows "Skip to Focus" (tightening focus) but NOT "Stop Focus"
        val pomoBreakNotif = service.buildFocusModeNotification(pomoWork.copy(isBreakPhase = true), 300L)
        val breakActionTitles = pomoBreakNotif.actions?.map { it.title.toString() }.orEmpty()
        assertTrue("Expected Skip to Focus action, got $breakActionTitles", "Skip to Focus" in breakActionTitles)
        assertFalse("Stop Focus must not appear in notification drawer, got $breakActionTitles", "Stop Focus" in breakActionTitles)

        // 3. Fixed Focus notification -> NO stop or skip actions at all
        val fixedFocus = com.example.data.local.FocusModePrefs(
            label = "Deep Work",
            startedAtMillis = System.currentTimeMillis(),
            endsAtMillis = System.currentTimeMillis() + 45 * 60_000L,
            durationMinutes = 45,
            timerMode = FocusPresetEntity.TIMER_MODE_FIXED
        )
        val fixedNotif = service.buildFocusModeNotification(fixedFocus, 2700L)
        val fixedActionTitles = fixedNotif.actions?.map { it.title.toString() }.orEmpty()
        assertTrue("Fixed focus notification must not expose stop actions, got $fixedActionTitles", fixedActionTitles.isEmpty())

        // 4. Pause All Blocks notification -> shows time left and "Enable Blocks" action
        val pausedNotif = service.buildBlocksPausedNotification(600L)
        val pausedActionTitles = pausedNotif.actions?.map { it.title.toString() }.orEmpty()
        assertTrue("Expected Enable Blocks action, got $pausedActionTitles", "Enable Blocks" in pausedActionTitles)
        controller.destroy()
    }

    @Test
    fun `MindfulGateActivity shows top-right Still Point button and auto-finishes on ACTION_SCREEN_OFF`() {
        val intent = MindfulGateActivity.createIntent(
            context = context,
            packageName = "com.example.testapp",
            mode = MindfulGateActivity.MODE_INTERCEPT
        )
        val activityController = org.robolectric.Robolectric.buildActivity(MindfulGateActivity::class.java, intent)
            .create()
            .start()
            .resume()
        val activity = activityController.get()
        assertFalse(activity.isFinishing)

        // Simulate phone screen turning off -> MindfulGateActivity should immediately redirect & finish
        context.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("MindfulGateActivity should finish when screen turns off", activity.isFinishing)
        activityController.pause().stop().destroy()
    }

    @Test
    fun `UsageStatsReader accurately filters previous day, deduplicates intra-app opens, stops on screen off, and suppresses pre-gate flashes`() {
        val dayStart = 1_700_000_000_000L
        val min = 60_000L
        val selfPkg = "com.example"
        val launcher = "com.android.launcher3"
        val youtube = "com.google.android.youtube"
        val insta = "com.instagram.android"

        val events = listOf(
            // Previous-day event BEFORE dayStart -> MUST be ignored!
            com.example.data.system.RawUsageEvent(youtube, "MainActivity", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart - 30 * min),
            com.example.data.system.RawUsageEvent(youtube, "MainActivity", UsageStatsReader.EVENT_ACTIVITY_PAUSED, dayStart - 5 * min),

            // 1) User taps YouTube -> Mindful Gate intercepts after 400ms -> user RESISTS -> goes to launcher
            com.example.data.system.RawUsageEvent(youtube, "Home", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 1 * min),
            com.example.data.system.RawUsageEvent(selfPkg, "MindfulGateActivity", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 1 * min + 400L),
            com.example.data.system.RawUsageEvent(launcher, "Launcher", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 1 * min + 11_000L),

            // 2) User taps YouTube -> Mindful Gate intercepts (300ms) -> user CONTINUES -> watches 10m across 2 activities (Home -> Watch)
            com.example.data.system.RawUsageEvent(youtube, "Home", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 5 * min),
            com.example.data.system.RawUsageEvent(selfPkg, "MindfulGateActivity", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 5 * min + 300L),
            com.example.data.system.RawUsageEvent(youtube, "Home", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 5 * min + 10_000L),
            // Intra-app switch to WatchActivity + delayed Home PAUSED must NOT inflate opens or drop remaining time!
            com.example.data.system.RawUsageEvent(youtube, "WatchActivity", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 8 * min + 10_000L),
            com.example.data.system.RawUsageEvent(youtube, "Home", UsageStatsReader.EVENT_ACTIVITY_PAUSED, dayStart + 8 * min + 10_200L),
            // Screen turns off after 10 minutes total -> must NOT count hours after screen off!
            com.example.data.system.RawUsageEvent("android", null, UsageStatsReader.EVENT_SCREEN_NON_INTERACTIVE, dayStart + 15 * min + 10_000L),

            // 3) Later user opens Instagram for 4m, switches directly to launcher without PAUSED event
            com.example.data.system.RawUsageEvent(insta, "Feed", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 60 * min),
            com.example.data.system.RawUsageEvent(launcher, "Launcher", UsageStatsReader.EVENT_ACTIVITY_RESUMED, dayStart + 64 * min)
        )

        val result = UsageStatsReader.computeDailyUsageFromEvents(
            events = events,
            dayStartMs = dayStart,
            dayEndMs = dayStart + 180 * min,
            ignoredPackages = setOf(selfPkg, launcher) + UsageStatsReader.TRANSIENT_OVERLAY_PACKAGES,
            selfPackage = selfPkg,
            includeOngoingSessionAtEnd = false
        )

        // YouTube: 1 genuine open (resisted flash & intra-app transition excluded), exactly 10 minutes
        val ytUsage = result[youtube]
        assertNotNull(ytUsage)
        assertEquals(1, ytUsage!!.opensCount)
        assertEquals(10, ytUsage.minutes)

        // Instagram: 1 open, 4 minutes (did NOT leak to dayEndMs!)
        val igUsage = result[insta]
        assertNotNull(igUsage)
        assertEquals(1, igUsage!!.opensCount)
        assertEquals(4, igUsage.minutes)

        // Still Point and launcher excluded from user screen time
        assertNull(result[selfPkg])
        assertNull(result[launcher])
    }

    @Test
    fun `previous day opens and minutes are automatically zeroed on new day evaluation and increments`() = runTest {
        val yesterday = DateUtils.dateKeyDaysAgo(1)
        val groupId = repo.createOrUpdateGroup(
            AppGroupEntity(name = "Daily Social", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        )
        // Simulate yesterday's exhausted app rule & group usage still in DB before morning reset
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.stale.social",
                appName = "Stale Social",
                groupId = groupId,
                individualLimitMinutes = 20,
                minutesUsedToday = 20,
                maxDailyOpens = 3,
                opensToday = 3,
                pausesCompletedToday = 3,
                pausesResistedToday = 2,
                lastResetDate = yesterday
            )
        )

        // Evaluating on today MUST treat yesterday's opens and minutes as 0 (not blocked!)
        val evalBeforeOpen = repo.evaluatePackage("com.stale.social")
        assertNotNull(evalBeforeOpen)
        assertEquals(0, evalBeforeOpen!!.effectiveOpensToday)
        assertEquals(0, evalBeforeOpen.effectiveIndividualUsedMinutes)
        assertEquals(0, evalBeforeOpen.groupUsedMinutes)
        assertNull(evalBeforeOpen.blockReason)

        // Group observable must also reflect 0 minutes today instead of yesterday's 20m
        val groups = repo.observeGroupsWithUsage().first()
        val group = groups.first { it.group.id == groupId }
        assertEquals(0, group.totalMinutesToday)

        // Opening once today must set opensToday = 1 (NOT 3 + 1 = 4!)
        repo.startTimedSession("com.stale.social", "Stale Social", plannedMinutes = 5)
        val evalAfterFirstOpen = repo.evaluatePackage("com.stale.social")!!
        assertEquals(1, evalAfterFirstOpen.effectiveOpensToday)
        assertEquals(DateUtils.todayKey(), evalAfterFirstOpen.rule.lastResetDate)
    }

    @Test
    fun `HomeScreen displays Today app usage alongside 7-day Top Apps and updates statistics when another day bar is tapped`() = runBlocking<Unit> {
        val today = DateUtils.todayKey()
        val yesterday = DateUtils.dateKeyDaysAgo(1)
        val days = (6 downTo 0).map { daysAgo ->
            val key = DateUtils.dateKeyDaysAgo(daysAgo)
            when (daysAgo) {
                0 -> com.example.data.system.DayReportPoint(
                    dateKey = key,
                    dayLabel = DateUtils.dayLabel(key),
                    totalMinutes = 45,
                    goalMinutes = 120,
                    pausesResisted = 2,
                    pausesCompleted = 3,
                    websitesBlocked = 1
                )
                1 -> com.example.data.system.DayReportPoint(
                    dateKey = key,
                    dayLabel = DateUtils.dayLabel(key),
                    totalMinutes = 95,
                    goalMinutes = 120,
                    pausesResisted = 5,
                    pausesCompleted = 6,
                    websitesBlocked = 4
                )
                else -> com.example.data.system.DayReportPoint(
                    dateKey = key,
                    dayLabel = DateUtils.dayLabel(key),
                    totalMinutes = 30,
                    goalMinutes = 120,
                    pausesResisted = 1,
                    pausesCompleted = 1,
                    websitesBlocked = 0
                )
            }
        }
        val todayApps = listOf(
            com.example.data.local.AppDailyStatEntity(
                dateKey = today,
                packageName = "com.today.reader",
                appName = "Today Reader",
                minutesUsed = 35,
                opensCount = 4
            )
        )
        val yesterdayApps = listOf(
            com.example.data.local.AppDailyStatEntity(
                dateKey = yesterday,
                packageName = "com.yesterday.video",
                appName = "Yesterday Video",
                minutesUsed = 75,
                opensCount = 9
            )
        )
        val topWeekApps = listOf(
            com.example.data.local.AppDailyStatEntity(
                dateKey = DateUtils.dateKeyDaysAgo(6),
                packageName = "com.yesterday.video",
                appName = "Yesterday Video",
                minutesUsed = 140,
                opensCount = 15
            ),
            com.example.data.local.AppDailyStatEntity(
                dateKey = DateUtils.dateKeyDaysAgo(6),
                packageName = "com.today.reader",
                appName = "Today Reader",
                minutesUsed = 80,
                opensCount = 10
            )
        )
        val report = com.example.data.system.WeeklyReportSummary(
            days = days,
            totalMinutesThisWeek = days.sumOf { it.totalMinutes },
            averageDailyMinutes = days.sumOf { it.totalMinutes } / 7,
            percentDeltaVsLastWeek = -10,
            totalPausesResisted = days.sumOf { it.pausesResisted },
            totalWebsitesBlocked = days.sumOf { it.websitesBlocked },
            daysUnderGoal = 7,
            topApps = topWeekApps,
            appsByDate = mapOf(
                today to todayApps,
                yesterday to yesterdayApps
            )
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            todayStat = com.example.data.local.DailyStatEntity(
                dateKey = today,
                totalMinutes = 45,
                pausesResisted = 2,
                websitesBlocked = 1,
                goalMinutes = 120
            ),
            weeklyReport = report
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.HomeScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onEndActiveSession = {},
                    onOpenSetup = {},
                    onOpenSettings = {},
                    onNavigateToLimits = {},
                    onUpdateDailyGoal = {},
                    onShareWeeklyReport = {},
                    onRequestUsageAccess = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Initially shows Today's screen time (45m), explicit Today pill on 7-day chart, and Today's App Usage alongside Top Apps (7 Days)
        composeRule.onNodeWithText("TODAY'S SCREEN TIME").assertExists()
        composeRule.onNodeWithTag("weekly_bar_today_badge", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("45m").assertExists()
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(hasTestTag("home_day_app_com.today.reader"))
        composeRule.onNodeWithTag("home_day_app_com.today.reader").assertExists()
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(hasTestTag("home_top_app_com.yesterday.video"))
        composeRule.onNodeWithTag("home_top_app_com.yesterday.video").assertExists()

        // Scroll back to top and tap Yesterday's bar (index 5 out of 0..6) on the 7-day chart
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(hasTestTag("home_screentime_overview_card"))
        composeRule.onNodeWithTag("weekly_bar_day_5").performClick()
        composeRule.waitForIdle()

        // Hero card and per-day app usage now show Yesterday's statistics while Today badge remains clearly marked!
        composeRule.onNodeWithText("YESTERDAY SCREEN TIME").assertExists()
        composeRule.onNodeWithTag("weekly_bar_today_badge", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("1h 35m").assertExists()
        composeRule.onNodeWithTag("home_back_to_today_button").assertExists()
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(hasTestTag("home_day_app_com.yesterday.video"))
        composeRule.onNodeWithTag("home_day_app_com.yesterday.video").assertExists()
        composeRule.onNodeWithText("Yesterday's App Usage").assertExists()

        // Tap Back to Today -> restores Today's statistics
        composeRule.onNodeWithTag("home_screen_lazy")
            .performScrollToNode(hasTestTag("home_settings_button"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_back_to_today_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TODAY'S SCREEN TIME").assertExists()
        composeRule.onNodeWithText("45m").assertExists()
    }

    @Test
    fun `gemini and google assistant activities are exempted from google app limits and usage tracking`() {
        // Gemini / Google Assistant / Voice Interaction / Circle to Search inside Google app MUST be exempted
        val assistantClasses = listOf(
            "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity",
            "com.google.android.apps.gsa.staticplugins.opa.OpaActivity",
            "com.google.android.apps.gsa.staticplugins.opa.zero.OpaZeroActivity",
            "com.google.android.voiceinteraction.GsaVoiceInteractionService",
            "com.google.android.apps.search.omnient.host.activity.OmnientActivity",
            "com.google.android.apps.search.assistant.surfaces.voice.ui.voiceplate.VoicePlateActivity",
            "com.google.android.apps.gsa.nga.engine.NgaActivity",
            "com.google.android.apps.bard.shellapp.BardEntryPointActivity"
        )
        assistantClasses.forEach { cls ->
            assertTrue("Expected Assistant/Gemini exemption for $cls", StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(cls))
        }

        // Regular Google Search / Discover activities MUST NOT be exempted
        val regularGoogleClasses = listOf(
            "com.google.android.googlequicksearchbox.SearchActivity",
            "com.google.android.apps.gsa.velvet.ui.VelvetActivity",
            "com.google.android.apps.gsa.searchnow.SearchNowActivity",
            "com.google.android.apps.search.googleapp.activity.GoogleAppActivity"
        )
        regularGoogleClasses.forEach { cls ->
            assertFalse("Regular Google Search class $cls should NOT be exempted", StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(cls))
            assertTrue("Regular Google Search class $cls should be recognized as regular search", StillpointAccessibilityService.isRegularGoogleSearchClassName(cls))
        }

        // UsageStatsReader must also ignore Gemini/Assistant sessions inside Google app so Gemini never burns Google App's daily limit
        val dayStart = 1_700_000_000_000L
        val min = 60_000L
        val googlePkg = StillpointAccessibilityService.GOOGLE_APP_PACKAGE
        val events = listOf(
            com.example.data.system.RawUsageEvent(
                googlePkg,
                "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity",
                UsageStatsReader.EVENT_ACTIVITY_RESUMED,
                dayStart + 1 * min
            ),
            com.example.data.system.RawUsageEvent(
                googlePkg,
                "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity",
                UsageStatsReader.EVENT_ACTIVITY_PAUSED,
                dayStart + 11 * min
            ),
            com.example.data.system.RawUsageEvent(
                googlePkg,
                "com.google.android.googlequicksearchbox.SearchActivity",
                UsageStatsReader.EVENT_ACTIVITY_RESUMED,
                dayStart + 20 * min
            ),
            com.example.data.system.RawUsageEvent(
                googlePkg,
                "com.google.android.googlequicksearchbox.SearchActivity",
                UsageStatsReader.EVENT_ACTIVITY_PAUSED,
                dayStart + 23 * min
            )
        )
        val usage = UsageStatsReader.computeDailyUsageFromEvents(
            events = events,
            dayStartMs = dayStart,
            dayEndMs = dayStart + 60 * min
        )
        assertEquals(3, usage[googlePkg]?.minutes)
        assertEquals(1, usage[googlePkg]?.opensCount)
    }

    @Test
    fun `mindful pause disabled per-app, per-website, or globally skips pause popup while enforcing all other limits`() = runTest {
        // App with Mindful Pause OFF but 20m daily limit & 3 daily opens
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.nopause.app",
                appName = "NoPause App",
                individualLimitMinutes = 20,
                minutesUsedToday = 5,
                mindfulPauseSeconds = 10,
                mindfulPauseEnabled = false,
                maxDailyOpens = 3,
                opensToday = 1,
                isEnabled = true
            )
        )
        val withinLimitsApp = requireNotNull(repo.evaluatePackage("com.nopause.app"))
        assertNull(withinLimitsApp.blockReason)
        assertFalse(
            "Should NOT launch Mindful Pause when mindfulPauseEnabled=false and within limits",
            StillpointAccessibilityService.shouldLaunchMindfulGateForApp(withinLimitsApp, shieldEnabled = true, globalMindfulPauseEnabled = true)
        )

        // Passive opens accumulate toward maxDailyOpens without incrementing pausesCompletedToday
        repo.recordPassiveAppOpen("com.nopause.app", "NoPause App")
        repo.recordPassiveAppOpen("com.nopause.app", "NoPause App")
        val maxOpensReachedApp = requireNotNull(repo.evaluatePackage("com.nopause.app"))
        assertEquals(BlockReason.DAILY_OPENS_REACHED, maxOpensReachedApp.blockReason)
        assertEquals(0, maxOpensReachedApp.rule.pausesCompletedToday)
        assertTrue(
            "MUST still launch Limit Reached gate when max daily opens hit even with Mindful Pause OFF",
            StillpointAccessibilityService.shouldLaunchMindfulGateForApp(maxOpensReachedApp, shieldEnabled = true, globalMindfulPauseEnabled = false)
        )

        // Website with Mindful Pause OFF but 10m individual limit
        repo.saveWebsiteRule(
            rawDomain = "nopause.example.com",
            groupId = null,
            individualLimitMinutes = 10,
            mindfulPauseSeconds = 10,
            maxDailyOpens = 5,
            isManuallyBlocked = false,
            mindfulPauseEnabled = false
        )
        val withinLimitsSite = requireNotNull(repo.evaluateWebsite("nopause.example.com"))
        assertFalse(
            StillpointAccessibilityService.shouldLaunchMindfulGateForWebsite(withinLimitsSite, shieldEnabled = true, globalMindfulPauseEnabled = true)
        )
        repeat(10) { repo.recordWebsiteBrowseMinute("nopause.example.com") }
        val limitReachedSite = requireNotNull(repo.evaluateWebsite("nopause.example.com"))
        assertEquals(BlockReason.INDIVIDUAL_TIME_REACHED, limitReachedSite.blockReason)
        assertTrue(
            StillpointAccessibilityService.shouldLaunchMindfulGateForWebsite(limitReachedSite, shieldEnabled = true, globalMindfulPauseEnabled = false)
        )

        // Global Mindful Pause OFF disables pause popups even for apps with mindfulPauseEnabled=true, while still enforcing Focus Mode
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.globalpause.app",
                appName = "Global Pause App",
                individualLimitMinutes = 30,
                mindfulPauseSeconds = 15,
                mindfulPauseEnabled = true,
                isEnabled = true
            )
        )
        val normalEval = requireNotNull(repo.evaluatePackage("com.globalpause.app"))
        assertTrue(StillpointAccessibilityService.shouldLaunchMindfulGateForApp(normalEval, shieldEnabled = true, globalMindfulPauseEnabled = true))
        assertFalse(StillpointAccessibilityService.shouldLaunchMindfulGateForApp(normalEval, shieldEnabled = true, globalMindfulPauseEnabled = false))

        repo.startFocusMode(
            label = "Deep Focus",
            durationMinutes = 30,
            blockedPackages = setOf("com.globalpause.app"),
            blockedDomains = emptySet()
        )
        val focusEval = requireNotNull(repo.evaluatePackage("com.globalpause.app"))
        assertEquals(BlockReason.FOCUS_MODE_ACTIVE, focusEval.blockReason)
        assertTrue(StillpointAccessibilityService.shouldLaunchMindfulGateForApp(focusEval, shieldEnabled = true, globalMindfulPauseEnabled = false))
    }

    @Test
    fun `MindfulGateActivity tracks visible gate target and ignores duplicate onNewIntent for same app`() {
        MindfulGateActivity.resetActiveGateTrackingForTests()
        val playStorePkg = "com.android.vending"
        val intent = MindfulGateActivity.createIntent(context, playStorePkg, MindfulGateActivity.MODE_INTERCEPT)
        val controller = org.robolectric.Robolectric.buildActivity(MindfulGateActivity::class.java, intent)
            .create()
            .start()
            .resume()

        assertTrue(MindfulGateActivity.isCurrentlyVisible())
        assertTrue(MindfulGateActivity.isShowingGateFor(packageName = playStorePkg, mode = MindfulGateActivity.MODE_INTERCEPT))
        assertFalse(MindfulGateActivity.isShowingGateFor(packageName = "com.other.app", mode = MindfulGateActivity.MODE_INTERCEPT))

        assertTrue(
            MindfulGateActivity.isDuplicateGateTarget(
                currentMode = MindfulGateActivity.MODE_INTERCEPT,
                currentPackage = playStorePkg,
                currentDomain = "",
                incomingMode = MindfulGateActivity.MODE_INTERCEPT,
                incomingPackage = playStorePkg,
                incomingDomain = ""
            )
        )
        assertFalse(
            MindfulGateActivity.isDuplicateGateTarget(
                currentMode = MindfulGateActivity.MODE_INTERCEPT,
                currentPackage = playStorePkg,
                currentDomain = "",
                incomingMode = MindfulGateActivity.MODE_INTERCEPT,
                incomingPackage = "com.other.app",
                incomingDomain = ""
            )
        )

        // Sending a duplicate intent for the exact same app must NOT recreate/reopen the activity
        val activityBefore = controller.get()
        controller.newIntent(MindfulGateActivity.createIntent(context, playStorePkg, MindfulGateActivity.MODE_INTERCEPT))
        assertFalse(activityBefore.isFinishing)

        controller.pause().stop().destroy()
        assertFalse(MindfulGateActivity.isCurrentlyVisible())
    }

    @Test
    fun `double-tap overlay hide logic and MiniCircularTimerView progress updates work accurately`() {
        // Double-tap detection within 350ms window
        assertTrue(SessionTimerService.isDoubleTapWithinWindow(previousTapMs = 1000L, currentTapMs = 1250L))
        assertFalse(SessionTimerService.isDoubleTapWithinWindow(previousTapMs = 1000L, currentTapMs = 1500L))
        assertFalse(SessionTimerService.isDoubleTapWithinWindow(previousTapMs = 0L, currentTapMs = 100L))

        // 10-second hide window check
        val hideUntil = 10_000L + SessionTimerService.OVERLAY_DOUBLE_TAP_HIDE_MS
        assertEquals(20_000L, hideUntil)
        assertTrue(SessionTimerService.shouldHideOverlayAt(nowMs = 15_000L, hiddenUntilMs = hideUntil))
        assertFalse(SessionTimerService.shouldHideOverlayAt(nowMs = 20_000L, hiddenUntilMs = hideUntil))
        assertFalse(SessionTimerService.shouldHideOverlayAt(nowMs = 25_000L, hiddenUntilMs = hideUntil))

        // MiniCircularTimerView safely updates countdown, progress clamping, and warning state
        val miniView = com.example.service.MiniCircularTimerView(context)
        miniView.update(countdown = "04:30", progress = 0.75f, isWarning = false)
        assertEquals("04:30", miniView.currentCountdown())
        assertEquals(0.75f, miniView.currentProgress(), 0.001f)
        assertFalse(miniView.isWarningState())

        miniView.update(countdown = "00:15", progress = Float.NaN, isWarning = true)
        assertEquals("00:15", miniView.currentCountdown())
        assertEquals(0f, miniView.currentProgress(), 0.001f)
        assertTrue(miniView.isWarningState())
    }

    private fun scrollSettingsIntoView(tag: String) {
        if (composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()) {
            try {
                composeRule.onNodeWithTag("settings_lazy_column")
                    .performScrollToNode(hasTestTag(tag))
                composeRule.waitForIdle()
            } catch (_: Throwable) {
            }
        }
        repeat(6) {
            val viewport = composeRule.onNodeWithTag("settings_lazy_column")
                .fetchSemanticsNode().boundsInRoot
            val targetNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
            val targetTop = targetNode.positionInRoot.y
            val targetBottom = targetTop + targetNode.size.height
            val viewportCenterY = (viewport.top + viewport.bottom) / 2f
            val targetCenterY = (targetTop + targetBottom) / 2f
            val fullyVisible = targetTop >= viewport.top + 4f &&
                targetBottom <= viewport.bottom - 4f
            if (fullyVisible) {
                return
            }
            val deltaY = targetCenterY - viewportCenterY
            if (kotlin.math.abs(deltaY) < 1f) return
            composeRule.onNodeWithTag("settings_lazy_column")
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, deltaY) }
            composeRule.waitForIdle()
        }
    }

    private fun scrollSettingsAndClick(tag: String) {
        scrollSettingsIntoView(tag)
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `SettingsScreen and AppRuleSetupScreen expose Mindful Pause off switches and Mini Circular Clock option`() {
        var compactToggledTo: Boolean? = null
        var globalPauseToggledTo: Boolean? = null
        val settingsState = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                floatingTimerPreferred = true,
                compactTimerOverlay = false,
                mindfulPauseGloballyEnabled = true
            )
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = settingsState,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onToggleCompactTimer = { compactToggledTo = it },
                    onToggleGlobalMindfulPause = { globalPauseToggledTo = it }
                )
            }
        }
        composeRule.waitForIdle()

        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsAndClick("settings_global_mindful_pause_switch")
        scrollSettingsAndClick("settings_compact_timer_switch")

        assertEquals(false, globalPauseToggledTo)
        assertEquals(true, compactToggledTo)
    }

    @Test
    fun `AppRuleSetupScreen allows turning off Mindful Pause while saving daily limit and opens`() {
        var savedPauseEnabled: Boolean? = null
        var savedLimit: Int? = null
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.AppRuleSetupScreen(
                    appName = "Test App",
                    packageName = "com.test.app",
                    groups = emptyList(),
                    initialGroupId = null,
                    initialLimitMinutes = 30,
                    initialPauseSeconds = 10,
                    initialMindfulPauseEnabled = true,
                    initialMaxOpens = 5,
                    initialManuallyBlocked = false,
                    isExisting = false,
                    onDismiss = {},
                    onSave = { _, indLimit, _, _, _, pauseEnabled, _, _, _, _ ->
                        savedLimit = indLimit
                        savedPauseEnabled = pauseEnabled
                    },
                    onRemove = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_mindful_pause_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_app_rule_button").performClick()
        composeRule.waitForIdle()

        assertEquals(30, savedLimit)
        assertEquals(false, savedPauseEnabled)
    }

    @Test
    fun `isStillpointOwnActivityClass ignores overlay views so double-tapping timer never ends session`() {
        assertTrue(StillpointAccessibilityService.isStillpointOwnActivityClass("com.example.MainActivity"))
        assertTrue(StillpointAccessibilityService.isStillpointOwnActivityClass("com.example.service.MindfulGateActivity"))
        assertFalse(StillpointAccessibilityService.isStillpointOwnActivityClass("com.example.service.MiniCircularTimerView"))
        assertFalse(StillpointAccessibilityService.isStillpointOwnActivityClass("android.widget.LinearLayout"))
        assertFalse(StillpointAccessibilityService.isStillpointOwnActivityClass("android.widget.FrameLayout"))
        assertFalse(StillpointAccessibilityService.isStillpointOwnActivityClass(null))
        assertFalse(StillpointAccessibilityService.isStillpointOwnActivityClass(""))
    }

    @Test
    fun `theme preset Frutiger Aero, custom accent, dark mode, and pause visual style persist in preferences`() = runTest {
        repo.setThemePreset(com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO)
        repo.setThemeDarkMode(com.example.data.local.StillpointSettings.THEME_DARK_MODE_LIGHT)
        repo.setCustomAccentColorArgb(0xFF008CE6L)
        repo.setMindfulPauseVisualStyle(com.example.data.local.StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER)

        val saved = prefs.getSettingsOnce()
        assertEquals(com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO, saved.themePreset)
        assertEquals(com.example.data.local.StillpointSettings.THEME_DARK_MODE_LIGHT, saved.themeDarkMode)
        assertEquals(0xFF008CE6L, saved.customAccentColorArgb)
        assertEquals(
            com.example.data.local.StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER,
            saved.mindfulPauseVisualStyle
        )
        // Restore defaults so shared DataStore stays isolated for subsequent tests
        repo.setThemePreset(com.example.data.local.StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM)
        repo.setThemeDarkMode(com.example.data.local.StillpointSettings.THEME_DARK_MODE_SYSTEM)
        repo.setCustomAccentColorArgb(0L)
        repo.setMindfulPauseVisualStyle(com.example.data.local.StillpointSettings.PAUSE_STYLE_PULSING_RING)
    }

    @Test
    fun `applyCustomAccentToColorScheme derives distinct primary and container colors from seed`() {
        val base = androidx.compose.material3.lightColorScheme()
        val customized = com.example.ui.theme.applyCustomAccentToColorScheme(
            base = base,
            seedArgb = 0xFF008CE6L,
            darkTheme = false,
            isAero = true
        )
        assertNotEquals(base.primary, customized.primary)
        assertNotEquals(base.primaryContainer, customized.primaryContainer)
        // Zero seed returns base unchanged
        val unchanged = com.example.ui.theme.applyCustomAccentToColorScheme(
            base = base,
            seedArgb = 0L,
            darkTheme = false,
            isAero = false
        )
        assertEquals(base.primary, unchanged.primary)
    }

    @Test
    fun `SettingsScreen renders Frutiger Aero theme, custom accent picker, and Mindful Pause visual style controls`() {
        var selectedTheme: String? = null
        var selectedDarkMode: String? = null
        var selectedAccent: Long? = null
        var selectedPauseStyle: String? = null

        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                mindfulPauseGloballyEnabled = true,
                mindfulPauseVisualStyle = com.example.data.local.StillpointSettings.PAUSE_STYLE_PULSING_RING,
                themePreset = com.example.data.local.StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM
            )
        )
        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
                aeroAnimatedBubbles = false
            ) {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onSelectMindfulPauseStyle = { selectedPauseStyle = it },
                    onSelectThemePreset = { selectedTheme = it },
                    onSelectThemeDarkMode = { selectedDarkMode = it },
                    onSelectCustomAccentColor = { selectedAccent = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Expand Appearance & Motion shade
        scrollSettingsAndClick("settings_shade_appearance")

        // Select Frutiger Aero theme preset and verify description is shown intact
        composeRule.onNodeWithText("Sunlit sky & aqua glass").assertExists()
        scrollSettingsAndClick("settings_theme_preset_frutiger_aero")
        // Select Dark mode
        scrollSettingsAndClick("settings_dark_mode_dark")
        // Open custom accent dialog and apply
        scrollSettingsAndClick("settings_custom_accent_button")
        composeRule.onNodeWithTag("custom_accent_dialog").assertExists()
        composeRule.onNodeWithTag("custom_accent_apply_button").performClick()
        composeRule.waitForIdle()

        // Return to Settings root and open Mindful Pause & Timers page to select Countdown style
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsAndClick("settings_pause_style_timer")

        assertEquals(com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO, selectedTheme)
        assertEquals(com.example.data.local.StillpointSettings.THEME_DARK_MODE_DARK, selectedDarkMode)
        assertEquals(com.example.data.local.StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER, selectedPauseStyle)
        assertTrue((selectedAccent ?: 0L) != 0L)
    }

    @Test
    fun `default theme preset is System dynamic theming`() = runTest {
        val defaultSettings = com.example.data.local.StillpointSettings()
        assertEquals(
            com.example.data.local.StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM,
            defaultSettings.themePreset
        )
        assertEquals(
            com.example.ui.theme.AppThemePreset.DYNAMIC_SYSTEM,
            com.example.ui.theme.AppThemePreset.fromId(null)
        )
        val storedDefaults = prefs.getSettingsOnce()
        assertEquals(
            com.example.data.local.StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM,
            storedDefaults.themePreset
        )
    }

    @Test
    fun `all theme presets and custom accents maintain readable WCAG text contrast in light and dark modes`() {
        val testSeeds = listOf(0L, 0xFFFFD600L, 0xFF167FD4L, 0xFF1E6F5CL, 0xFFD94E78L)
        for (preset in com.example.ui.theme.AppThemePreset.entries) {
            for (dark in listOf(false, true)) {
                val base = com.example.ui.theme.colorSchemeForPreset(preset, dark)
                for (seed in testSeeds) {
                    val scheme = com.example.ui.theme.applyCustomAccentToColorScheme(
                        base = base,
                        seedArgb = seed,
                        darkTheme = dark,
                        isAero = preset == com.example.ui.theme.AppThemePreset.FRUTIGER_AERO
                    )
                    val bgContrast = androidx.core.graphics.ColorUtils.calculateContrast(
                        scheme.onBackground.value.shr(32).toInt(),
                        scheme.background.value.shr(32).toInt()
                    )
                    val surfaceContrast = androidx.core.graphics.ColorUtils.calculateContrast(
                        scheme.onSurface.value.shr(32).toInt(),
                        scheme.surfaceContainerLow.value.shr(32).toInt()
                    )
                    val variantContrast = androidx.core.graphics.ColorUtils.calculateContrast(
                        scheme.onSurfaceVariant.value.shr(32).toInt(),
                        scheme.surfaceContainerLow.value.shr(32).toInt()
                    )
                    val primaryContrast = androidx.core.graphics.ColorUtils.calculateContrast(
                        scheme.onPrimary.value.shr(32).toInt(),
                        scheme.primary.value.shr(32).toInt()
                    )
                    val primaryContainerContrast = androidx.core.graphics.ColorUtils.calculateContrast(
                        scheme.onPrimaryContainer.value.shr(32).toInt(),
                        scheme.primaryContainer.value.shr(32).toInt()
                    )
                    assertTrue(
                        "Low bg contrast ($bgContrast) for $preset dark=$dark seed=$seed",
                        bgContrast >= 7.0
                    )
                    assertTrue(
                        "Low surface contrast ($surfaceContrast) for $preset dark=$dark seed=$seed",
                        surfaceContrast >= 7.0
                    )
                    assertTrue(
                        "Low variant contrast ($variantContrast) for $preset dark=$dark seed=$seed",
                        variantContrast >= 4.5
                    )
                    assertTrue(
                        "Low primary contrast ($primaryContrast) for $preset dark=$dark seed=$seed",
                        primaryContrast >= 4.5
                    )
                    assertTrue(
                        "Low primaryContainer contrast ($primaryContainerContrast) for $preset dark=$dark seed=$seed",
                        primaryContainerContrast >= 4.5
                    )
                }
            }
        }
    }

    @Test
    fun `StillpointTheme and Aero card provide high-contrast LocalContentColor in Dark mode`() {
        var rootContentColor = androidx.compose.ui.graphics.Color.Unspecified
        var cardContentColor = androidx.compose.ui.graphics.Color.Unspecified
        var cardBgColor = androidx.compose.ui.graphics.Color.Unspecified

        composeRule.setContent {
            StillpointTheme(
                darkTheme = true,
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO
            ) {
                com.example.ui.theme.StillpointAppBackdrop {
                    rootContentColor = androidx.compose.material3.LocalContentColor.current
                    cardBgColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow
                    com.example.ui.theme.StillpointSurfaceCard(containerColor = cardBgColor) {
                        cardContentColor = androidx.compose.material3.LocalContentColor.current
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertNotEquals(androidx.compose.ui.graphics.Color.Black, rootContentColor)
        assertNotEquals(androidx.compose.ui.graphics.Color.Black, cardContentColor)
        val contrast = androidx.core.graphics.ColorUtils.calculateContrast(
            cardContentColor.value.shr(32).toInt(),
            cardBgColor.value.shr(32).toInt()
        )
        assertTrue("Aero dark card text contrast was too low: $contrast", contrast >= 7.0)
    }

    @Test
    fun `MindfulGateActivity clears visibility and finishes on stop when backgrounded so reopening app always shows gate`() {
        MindfulGateActivity.resetActiveGateTrackingForTests()
        val guardedPkg = "com.social.feed"
        val intent = MindfulGateActivity.createIntent(context, guardedPkg, MindfulGateActivity.MODE_INTERCEPT)
        val controller = org.robolectric.Robolectric.buildActivity(MindfulGateActivity::class.java, intent)
            .create()
            .start()
            .resume()

        assertTrue(MindfulGateActivity.isCurrentlyVisible())
        assertTrue(MindfulGateActivity.isShowingGateFor(packageName = guardedPkg, mode = MindfulGateActivity.MODE_INTERCEPT))

        // Simulate user swiping Home or switching away via Recents (onPause -> onStop without onDestroy)
        controller.pause().stop()

        assertFalse(
            "Backgrounded gate must not keep isCurrentlyVisible=true and suppress future intercepts",
            MindfulGateActivity.isCurrentlyVisible()
        )
        assertFalse(
            "Backgrounded gate must not keep isShowingGateFor=true for the guarded app",
            MindfulGateActivity.isShowingGateFor(packageName = guardedPkg, mode = MindfulGateActivity.MODE_INTERCEPT)
        )
        assertTrue("Abandoned backgrounded gate should finish cleanly", controller.get().isFinishing)
        controller.destroy()
    }

    @Test
    fun `foreground transition detection catches Recents and splash transitions while ignoring background window noise`() {
        val targetPkg = "com.limited.app"
        val launcherPkg = "com.google.android.apps.nexuslauncher"

        // Window state change is always a foreground transition
        assertTrue(
            StillpointAccessibilityService.shouldTreatEventAsForegroundTransition(
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                eventPkg = targetPkg,
                activeWindowPkg = targetPkg,
                lastForegroundPkg = targetPkg
            )
        )

        // TYPE_WINDOWS_CHANGED detects app switch when package changed
        assertTrue(
            StillpointAccessibilityService.shouldTreatEventAsForegroundTransition(
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                eventPkg = targetPkg,
                activeWindowPkg = targetPkg,
                lastForegroundPkg = launcherPkg
            )
        )
        assertFalse(
            StillpointAccessibilityService.shouldTreatEventAsForegroundTransition(
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                eventPkg = targetPkg,
                activeWindowPkg = targetPkg,
                lastForegroundPkg = targetPkg
            )
        )

        // TYPE_WINDOW_CONTENT_CHANGED triggers transition ONLY when package differs AND matches active window
        assertTrue(
            StillpointAccessibilityService.shouldTreatEventAsForegroundTransition(
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventPkg = targetPkg,
                activeWindowPkg = targetPkg,
                lastForegroundPkg = launcherPkg
            )
        )
        assertFalse(
            "Background window content updates must not trigger false foreground switch",
            StillpointAccessibilityService.shouldTreatEventAsForegroundTransition(
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventPkg = targetPkg,
                activeWindowPkg = launcherPkg,
                lastForegroundPkg = launcherPkg
            )
        )

        // Clearing recently-authorized state immediately re-enables interception
        StillpointAccessibilityService.markRecentlyAuthorized(targetPkg)
        assertTrue(StillpointAccessibilityService.isRecentlyAuthorized(targetPkg))
        StillpointAccessibilityService.clearRecentlyAuthorized()
        assertFalse(StillpointAccessibilityService.isRecentlyAuthorized(targetPkg))
    }

    @Test
    fun `MindfulPauseFlowContent omits inline visual style toggle and respects settings style`() {
        val sampleEval = com.example.service.GateEvaluation(
            displayName = "Focus Test App",
            targetPackage = "com.test.limited",
            targetDomain = "",
            mindfulPauseSeconds = 10,
            maxDailyOpens = 5,
            effectiveOpensToday = 1,
            individualLimitMinutes = 30,
            effectiveIndividualUsedMinutes = 5,
            remainingAllowedMinutes = 25,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )

        val currentStyle = androidx.compose.runtime.mutableStateOf(
            com.example.data.local.StillpointSettings.PAUSE_STYLE_PULSING_RING
        )
        composeRule.setContent {
            StillpointTheme(darkTheme = true) {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = sampleEval,
                    appIcon = null,
                    isScreenInteractive = false,
                    pauseVisualStyle = currentStyle.value,
                    onResistAndClose = {},
                    onStartTimedSession = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Inline toggle buttons must NOT appear on Mindful Pause screen (configured in Settings only)
        composeRule.onNodeWithTag("gate_pause_style_ring").assertDoesNotExist()
        composeRule.onNodeWithTag("gate_pause_style_timer").assertDoesNotExist()
        composeRule.onNodeWithTag("gate_visual_pulsing_ring").assertExists()

        // Switching preference style updates visual while still showing no inline switcher
        composeRule.runOnIdle {
            currentStyle.value = com.example.data.local.StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_pause_style_ring").assertDoesNotExist()
        composeRule.onNodeWithTag("gate_pause_style_timer").assertDoesNotExist()
        composeRule.onNodeWithTag("gate_visual_countdown_timer").assertExists()
        // Countdown visual must NOT show redundant "of 10s" caption
        composeRule.onNodeWithText("of 10s").assertDoesNotExist()
    }

    @Test
    fun `animation speed multiplier persists from 0_25x to 3x and scales StillpointMotion durations accurately`() = runTest {
        repo.setAnimationSpeedMultiplier(2.5f)
        assertEquals(2.5f, prefs.getSettingsOnce().animationSpeedMultiplier, 0.001f)
        repo.setAnimationSpeedMultiplier(0.25f)
        assertEquals(0.25f, prefs.getSettingsOnce().animationSpeedMultiplier, 0.001f)
        repo.setAnimationSpeedMultiplier(5.0f) // clamped to 3.0x
        assertEquals(3.0f, prefs.getSettingsOnce().animationSpeedMultiplier, 0.001f)
        // Restore default
        repo.setAnimationSpeedMultiplier(1.0f)

        val previousMult = com.example.ui.theme.StillpointMotion.currentSpeedMultiplier
        try {
            com.example.ui.theme.StillpointMotion.currentSpeedMultiplier = 3.0f
            val turboMs = com.example.ui.theme.StillpointMotion.duration(300)

            com.example.ui.theme.StillpointMotion.currentSpeedMultiplier = 1.0f
            val normalMs = com.example.ui.theme.StillpointMotion.duration(300)

            com.example.ui.theme.StillpointMotion.currentSpeedMultiplier = 0.25f
            val slowMs = com.example.ui.theme.StillpointMotion.duration(300)

            assertTrue("Expected turbo ($turboMs) < normal ($normalMs) < slow ($slowMs)", turboMs < normalMs && normalMs < slowMs)
        } finally {
            com.example.ui.theme.StillpointMotion.currentSpeedMultiplier = previousMult
        }
    }

    @Test
    fun `SettingsScreen Appearance page renders animation speed slider with reset and moving bubbles toggle`() {
        var selectedMultiplier: Float? = null
        var bubblesToggled: Boolean? = null
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                themePreset = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
                animationSpeedMultiplier = 2.0f,
                aeroAnimatedBubbles = true
            )
        )
        composeRule.setContent {
            StillpointTheme(
                themePresetId = state.settings.themePreset,
                animationSpeedMultiplier = state.settings.animationSpeedMultiplier,
                aeroAnimatedBubbles = state.settings.aeroAnimatedBubbles
            ) {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onSelectAnimationSpeedMultiplier = { selectedMultiplier = it },
                    onToggleAeroAnimatedBubbles = { bubblesToggled = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Navigate into Appearance & Motion sub-page
        scrollSettingsAndClick("settings_shade_appearance")
        composeRule.onNodeWithTag("settings_subpage_appearance").assertExists()

        scrollSettingsAndClick("settings_aero_bubbles_switch")
        assertEquals(false, bubblesToggled)

        scrollSettingsIntoView("settings_animation_speed_selector")
        composeRule.onNodeWithTag("settings_animation_speed_selector").assertExists()
        composeRule.onNodeWithTag("settings_anim_speed_200").assertDoesNotExist()
        scrollSettingsAndClick("settings_animation_speed_reset")
        assertEquals(1.0f, selectedMultiplier ?: 0f, 0.01f)
    }

    @Test
    fun `HomeScreen Show all smoothly expands and collapses overflow apps without snapping back`() {
        val todayKey = DateUtils.todayKey()
        val fiveApps = (1..5).map { idx ->
            com.example.data.local.AppDailyStatEntity(
                dateKey = todayKey,
                packageName = "com.demo.app$idx",
                appName = "Demo App $idx",
                minutesUsed = (6 - idx) * 10,
                opensCount = idx
            )
        }
        val dayPoint = com.example.data.system.DayReportPoint(
            dateKey = todayKey,
            dayLabel = "Today",
            totalMinutes = 150,
            goalMinutes = 180,
            pausesResisted = 2,
            pausesCompleted = 1,
            websitesBlocked = 0
        )
        val report = com.example.data.system.WeeklyReportSummary(
            days = listOf(dayPoint),
            totalMinutesThisWeek = 150,
            averageDailyMinutes = 150,
            percentDeltaVsLastWeek = null,
            totalPausesResisted = 2,
            totalWebsitesBlocked = 0,
            daysUnderGoal = 1,
            topApps = fiveApps,
            appsByDate = mapOf(todayKey to fiveApps)
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            weeklyReport = report
        )
        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO
            ) {
                com.example.ui.screens.HomeScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onEndActiveSession = {},
                    onOpenSetup = {},
                    onOpenSettings = {},
                    onNavigateToLimits = {},
                    onUpdateDailyGoal = {},
                    onShareWeeklyReport = {},
                    onRequestUsageAccess = {}
                )
            }
        }
        composeRule.waitForIdle()

        // First 3 apps visible; 4th & 5th hidden before clicking Show all
        composeRule.onNodeWithTag("home_screen_lazy").performScrollToNode(hasTestTag("home_day_apps_show_all_button"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Demo App 1").assertExists()
        composeRule.onNodeWithText("Demo App 5").assertDoesNotExist()

        // Click "Show all (5)" -> overflow apps appear and stay visible
        composeRule.onNodeWithTag("home_day_apps_show_all_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Demo App 4").assertExists()
        composeRule.onNodeWithText("Demo App 5").assertExists()

        // Click "Show less" -> overflow apps collapse cleanly
        composeRule.onNodeWithTag("home_day_apps_show_all_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Demo App 5").assertDoesNotExist()
    }

    @Test
    fun `Frutiger Aero StillpointDialog and glossy buttons render and trigger actions cleanly`() {
        var confirmed = false
        var outlinedClicked = false
        var tonalClicked = false

        composeRule.setContent {
            StillpointTheme(
                darkTheme = false,
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO
            ) {
                com.example.ui.theme.StillpointDialog(
                    onDismissRequest = {},
                    title = { androidx.compose.material3.Text("Aero Glass Popup") },
                    text = {
                        androidx.compose.foundation.layout.Column {
                            com.example.ui.theme.StillpointTonalButton(
                                onClick = { tonalClicked = true },
                                modifier = androidx.compose.ui.Modifier.testTag("aero_tonal_btn")
                            ) {
                                androidx.compose.material3.Text("Tonal")
                            }
                            com.example.ui.theme.StillpointOutlinedButton(
                                onClick = { outlinedClicked = true },
                                modifier = androidx.compose.ui.Modifier.testTag("aero_outlined_btn")
                            ) {
                                androidx.compose.material3.Text("Outlined")
                            }
                        }
                    },
                    confirmButton = {
                        com.example.ui.theme.StillpointButton(
                            onClick = { confirmed = true },
                            modifier = androidx.compose.ui.Modifier.testTag("aero_primary_btn")
                        ) {
                            androidx.compose.material3.Text("Confirm")
                        }
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Aero Glass Popup").assertExists()
        composeRule.onNodeWithTag("aero_tonal_btn").performClick()
        composeRule.onNodeWithTag("aero_outlined_btn").performClick()
        composeRule.onNodeWithTag("aero_primary_btn").performClick()
        composeRule.waitForIdle()

        assertTrue(tonalClicked)
        assertTrue(outlinedClicked)
        assertTrue(confirmed)
    }

    @Test
    fun `theme presets only include System and Frutiger Aero and legacy IDs fall back to System`() {
        val entries = com.example.ui.theme.AppThemePreset.entries
        assertEquals(2, entries.size)
        assertEquals(
            setOf(
                com.example.ui.theme.AppThemePreset.DYNAMIC_SYSTEM,
                com.example.ui.theme.AppThemePreset.FRUTIGER_AERO
            ),
            entries.toSet()
        )
        assertEquals(
            com.example.ui.theme.AppThemePreset.DYNAMIC_SYSTEM,
            com.example.ui.theme.AppThemePreset.fromId("organic_sage")
        )
        assertEquals(
            com.example.ui.theme.AppThemePreset.DYNAMIC_SYSTEM,
            com.example.ui.theme.AppThemePreset.fromId("midnight_aurora")
        )
        assertEquals(
            com.example.ui.theme.AppThemePreset.FRUTIGER_AERO,
            com.example.ui.theme.AppThemePreset.fromId("frutiger_aero")
        )
    }

    @Test
    fun `focus sessions and paused blocks use separate notification channels and IDs`() {
        assertTrue(StillpointApp.CHANNEL_FOCUS_MODE != StillpointApp.CHANNEL_BLOCKS_PAUSED)
        assertTrue(StillpointApp.CHANNEL_FOCUS_MODE != StillpointApp.CHANNEL_SESSION_TIMER)
        assertTrue(StillpointApp.CHANNEL_BLOCKS_PAUSED != StillpointApp.CHANNEL_SESSION_TIMER)
    }

    @Test
    fun `PasscodeHasher hashes with unique salts and verifies passcodes in constant time`() {
        assertTrue(com.example.data.local.PasscodeHasher.isValidFormat("1234"))
        assertTrue(com.example.data.local.PasscodeHasher.isValidFormat("98765432"))
        assertFalse(com.example.data.local.PasscodeHasher.isValidFormat("123"))
        assertFalse(com.example.data.local.PasscodeHasher.isValidFormat("12ab"))

        val salt1 = com.example.data.local.PasscodeHasher.generateSalt()
        val salt2 = com.example.data.local.PasscodeHasher.generateSalt()
        val hash1 = com.example.data.local.PasscodeHasher.hashPasscode("4242", salt1)
        val hash2 = com.example.data.local.PasscodeHasher.hashPasscode("4242", salt2)
        assertTrue(salt1 != salt2)
        assertTrue(hash1 != hash2)
        assertFalse(hash1.contains("4242"))

        assertTrue(com.example.data.local.PasscodeHasher.verifyPasscode("4242", salt1, hash1))
        assertFalse(com.example.data.local.PasscodeHasher.verifyPasscode("4243", salt1, hash1))
        assertFalse(com.example.data.local.PasscodeHasher.verifyPasscode("", salt1, hash1))
    }

    @Test
    fun `SettingsScreen stays accessible while Pause Difficulty is locked behind passcode and displays exact dots for 6-digit PIN`() {
        val salt = com.example.data.local.PasscodeHasher.generateSalt()
        val hash = com.example.data.local.PasscodeHasher.hashPasscode("135790", salt)
        val unlockedState = androidx.compose.runtime.mutableStateOf(false)
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                settingsPasscodeHash = hash,
                settingsPasscodeSalt = salt,
                settingsPasscodeLength = 6
            )
        )

        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
                aeroAnimatedBubbles = false
            ) {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    isSettingsUnlocked = unlockedState.value,
                    onVerifySettingsPasscode = { attempt ->
                        com.example.data.local.PasscodeHasher.verifyPasscode(attempt, salt, hash)
                    },
                    onUnlockSettings = { unlockedState.value = true },
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Settings itself is NOT locked — shades are immediately visible, and pause protection is contained inside
        composeRule.onNodeWithTag("settings_lock_screen").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_pause_difficulty_section").assertDoesNotExist()
        scrollSettingsAndClick("settings_shade_security")

        // Pause Blocks Difficulty IS locked behind passcode inside the expanded shade
        scrollSettingsIntoView("settings_pause_difficulty_locked_card")
        composeRule.onNodeWithTag("settings_pause_difficulty_locked_card").assertExists()
        scrollSettingsAndClick("settings_unlock_pause_difficulty_button")

        // Unlock keypad shows all 6 dots for a 6-digit passcode
        composeRule.onNodeWithTag("pin_dot_0").assertExists()
        composeRule.onNodeWithTag("pin_dot_5").assertExists()
        composeRule.onNodeWithTag("pin_dot_6").assertDoesNotExist()

        // Entering the 6-digit passcode unlocks Pause Difficulty controls inside the shade
        listOf("1", "3", "5", "7", "9", "0").forEach { d ->
            composeRule.onNodeWithTag("settings_pin_digit_$d").performScrollTo().performClick()
        }
        composeRule.waitForIdle()
        assertTrue(unlockedState.value)
        scrollSettingsIntoView("settings_pause_difficulty_disabled")
        composeRule.onNodeWithTag("settings_pause_difficulty_disabled").assertExists()
    }

    @Test
    fun `PauseBlocksFrictionDialog enforces custom passphrase and custom wait seconds`() {
        var confirmed = false
        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO
            ) {
                com.example.ui.components.PauseBlocksFrictionDialog(
                    difficulty = com.example.data.local.StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
                    isPasscodeRequired = false,
                    onVerifyPasscode = { false },
                    onPassed = { confirmed = true },
                    onDismiss = {},
                    overrideWaitSeconds = 0,
                    customWaitSeconds = 45,
                    customPhrase = "Stay intentional today"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pause_friction_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_friction_confirm_button").performClick()
        composeRule.waitForIdle()
        assertFalse(confirmed)
        composeRule.onNodeWithTag("pause_friction_phrase_input")
            .performTextInput("Stay intentional today")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pause_friction_confirm_button").performClick()
        composeRule.waitForIdle()
        assertTrue(confirmed)
    }

    @Test
    fun `Pause All Blocks is blocked when difficulty is set to disabled`() = runTest {
        repo.setPauseBlocksDifficulty(com.example.data.local.StillpointSettings.PAUSE_DIFFICULTY_DISABLED)
        assertTrue(prefs.getSettingsOnce().isPauseBlocksDisabled)
        val result = repo.pauseAllBlocksForMinutes(15)
        assertEquals(0L, result)
        assertEquals(0L, prefs.getSettingsOnce().blocksPausedUntilMillis)
        // Restore default
        repo.setPauseBlocksDifficulty(com.example.data.local.StillpointSettings.PAUSE_DIFFICULTY_EASY)
    }

    @Test
    fun `ruleset schedules evaluate precedence, overnight wrap-around, and weekly visualizer grid accurately`() {
        val rules = listOf(
            com.example.data.local.ScheduleTimeRule(
                id = "r1",
                mode = com.example.data.local.ScheduleRuleMode.LIMITS_ACTIVE,
                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                startMinutesOfDay = 0,
                endMinutesOfDay = 0 // 24h limits active
            ),
            com.example.data.local.ScheduleTimeRule(
                id = "r2",
                mode = com.example.data.local.ScheduleRuleMode.LIMITS_DISABLED,
                daysMask = BlockingScheduleEntity.WEEKEND_MASK,
                startMinutesOfDay = 12 * 60,
                endMinutesOfDay = 18 * 60 // Sat-Sun 12pm-6pm disabled
            ),
            com.example.data.local.ScheduleTimeRule(
                id = "r3",
                mode = com.example.data.local.ScheduleRuleMode.FULL_BLOCK,
                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                startMinutesOfDay = 23 * 60,
                endMinutesOfDay = 6 * 60 // Overnight 11pm-6am full block
            )
        )
        val encoded = DateUtils.encodeScheduleRules(rules)
        assertTrue(encoded.startsWith(DateUtils.SCHEDULE_RULESET_PREFIX))

        val sched = BlockingScheduleEntity(
            name = "Weekly Ruleset",
            startMinutesOfDay = 0,
            endMinutesOfDay = 0,
            dayRulesJson = encoded,
            isEnabled = true
        )
        val reparsed = DateUtils.parseScheduleRules(sched)
        assertEquals(3, reparsed.size)

        // Monday 10:00 AM -> LIMITS_ACTIVE
        val mon10am = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 6, 10, 0, 0) // Monday
        }
        assertEquals(
            com.example.data.local.ScheduleRuleMode.LIMITS_ACTIVE,
            DateUtils.evaluateEffectiveScheduleModeAt(sched, mon10am)
        )

        // Saturday 2:00 PM -> LIMITS_DISABLED overrides LIMITS_ACTIVE
        val sat2pm = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 11, 14, 0, 0) // Saturday
        }
        assertEquals(
            com.example.data.local.ScheduleRuleMode.LIMITS_DISABLED,
            DateUtils.evaluateEffectiveScheduleModeAt(sched, sat2pm)
        )

        // Sunday 2:00 AM -> FULL_BLOCK overnight from Saturday 11pm overrides everything
        val sun2am = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 12, 2, 0, 0) // Sunday
        }
        assertEquals(
            com.example.data.local.ScheduleRuleMode.FULL_BLOCK,
            DateUtils.evaluateEffectiveScheduleModeAt(sched, sun2am)
        )

        // Weekly grid check: 7 days x 96 quarter-hour slots
        val grid = DateUtils.buildWeeklyScheduleGrid(reparsed)
        assertEquals(7, grid.size)
        assertEquals(96, grid[0].size)
        assertEquals(com.example.data.local.ScheduleRuleMode.LIMITS_ACTIVE, grid[0][10 * 4]) // Mon 10:00
        assertEquals(com.example.data.local.ScheduleRuleMode.LIMITS_DISABLED, grid[5][14 * 4]) // Sat 14:00
        assertEquals(com.example.data.local.ScheduleRuleMode.FULL_BLOCK, grid[6][2 * 4]) // Sun 02:00

        // Render WeeklyScheduleVisualizer in Compose and tap a day row
        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO
            ) {
                com.example.ui.components.WeeklyScheduleVisualizer(rules = reparsed)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("weekly_schedule_visualizer").assertIsDisplayed()
        composeRule.onNodeWithTag("visualizer_day_row_5").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("visualizer_selected_day_summary").assertIsDisplayed()
    }

    @Test
    fun `LimitsScreen passcode lock protects both individual limits and group member limits`() {
        val salt = com.example.data.local.PasscodeHasher.generateSalt()
        val hash = com.example.data.local.PasscodeHasher.hashPasscode("2468", salt)
        val unlockedState = androidx.compose.runtime.mutableStateOf(false)
        val group = AppGroupEntity(id = 7L, name = "Social", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        val groupRule = AppRuleEntity(packageName = "com.group.member", appName = "GroupMember", groupId = 7L)
        val indivRule = AppRuleEntity(packageName = "com.indiv.app", appName = "IndivApp", groupId = null)
        val groupEval = com.example.data.system.RuleEvaluation(
            rule = groupRule,
            group = group,
            effectiveIndividualUsedMinutes = 5,
            effectiveOpensToday = 1,
            groupUsedMinutes = 5,
            remainingAllowedMinutes = 25,
            blockReason = null
        )
        val indivEval = com.example.data.system.RuleEvaluation(
            rule = indivRule,
            group = null,
            effectiveIndividualUsedMinutes = 10,
            effectiveOpensToday = 2,
            groupUsedMinutes = 0,
            remainingAllowedMinutes = 20,
            blockReason = null
        )
        val groupWithUsage = com.example.data.system.GroupWithUsage(
            group = group,
            apps = listOf(groupEval),
            websites = emptyList(),
            websiteEvaluations = emptyList(),
            schedules = emptyList(),
            totalMinutesToday = 5
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                settingsPasscodeHash = hash,
                settingsPasscodeSalt = salt,
                settingsPasscodeLength = 4
            ),
            groups = listOf(groupWithUsage),
            allRules = listOf(groupEval, indivEval)
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.LimitsScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    isLimitsUnlocked = unlockedState.value,
                    onVerifyPasscode = { attempt ->
                        com.example.data.local.PasscodeHasher.verifyPasscode(attempt, salt, hash)
                    },
                    onUnlockLimits = { unlockedState.value = true },
                    onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteGroup = { _, _ -> },
                    onApplyAppChecklist = { _, _, _ -> },
                    onSaveAppRule = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleManualBlock = {},
                    onRemoveAppRule = {},
                    onTestAppGate = {},
                    onSaveWebsiteRule = { _, _, _, _, _, _, _, _, _, _ -> },
                    onToggleWebsiteManualBlock = {},
                    onDeleteWebsite = {},
                    onAddWebsitePack = { _, _ -> },
                    onTestWebsiteGate = {},
                    onSaveSchedule = {},
                    onToggleSchedule = {},
                    onDeleteSchedule = {},
                    onOpenSetup = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Tapping an individual limit while locked must prompt for passcode (NOT open editor)
        composeRule.onNodeWithTag("app_rule_row_com.indiv.app").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_pin_digit_2").assertExists()
        composeRule.onNodeWithTag("save_app_rule_button").assertDoesNotExist()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // 2. Expanding group shade and tapping a limit under an app group must ALSO prompt for passcode
        composeRule.onNodeWithTag("group_card_apps_shade_7").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_rule_row_com.group.member").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_pin_digit_2").assertExists()

        // 3. Entering the correct passcode unlocks and opens the member app editor
        listOf("2", "4", "6", "8").forEach { d ->
            composeRule.onNodeWithTag("settings_pin_digit_$d").performClick()
        }
        composeRule.waitForIdle()
        assertTrue(unlockedState.value)
        composeRule.onNodeWithTag("save_app_rule_button").assertExists()
    }

    @Test
    fun `GroupSetupScreen displays connected app pull-down drawer and locks existing guarded apps`() {
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = listOf(
                InstalledAppInfo("com.guarded.app", "Guarded App"),
                InstalledAppInfo("com.free.app", "Free App")
            )
        )
        var unlockRequested = 0
        var savedPackages: Set<String> = emptySet()

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.GroupSetupScreen(
                    initialGroupWithUsage = null,
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    lockedExistingPackages = setOf("com.guarded.app"),
                    onRequestUnlock = { unlockRequested++ },
                    onDismiss = {},
                    onSaveGroupWithMembers = { _, _, _, _, apps, _, _, _, _, _, _, _, _ ->
                        savedPackages = apps.map { it.packageName }.toSet()
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("group_name_input").performTextInput("Focus Bundle")
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_apps_shade_toggle"))
        composeRule.onNodeWithTag("group_apps_shade_toggle").performClick()
        composeRule.waitForIdle()

        // Drawer controls and collapse footer are part of the connected pull-down drawer
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_setup_shade_drawer_controls"))
        composeRule.onNodeWithTag("group_setup_shade_drawer_controls").assertExists()

        // Tapping a locked existing app prompts unlock and does NOT select it
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_app_row_com.guarded.app"))
        composeRule.onNodeWithTag("group_app_row_com.guarded.app").performClick()
        composeRule.waitForIdle()
        assertEquals(1, unlockRequested)

        // Tapping a free app selects it cleanly
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_app_row_com.free.app"))
        composeRule.onNodeWithTag("group_app_row_com.free.app").performClick()
        composeRule.waitForIdle()

        // Collapse footer closes the drawer cleanly
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_setup_shade_collapse_button"))
        composeRule.onNodeWithTag("group_setup_shade_collapse_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("group_setup_shade_drawer_controls").assertDoesNotExist()

        composeRule.onNodeWithTag("save_group_button").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf("com.free.app"), savedPackages)
    }

    @Test
    fun `SettingsScreen animation speed reset button restores default multiplier`() {
        var appliedSpeed = 1.75f
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(animationSpeedMultiplier = 1.75f)
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onSelectAnimationSpeedMultiplier = { appliedSpeed = it }
                )
            }
        }
        composeRule.waitForIdle()

        scrollSettingsAndClick("settings_shade_appearance")
        scrollSettingsIntoView("settings_animation_speed_slider")
        composeRule.onNodeWithTag("settings_animation_speed_slider").assertExists()
        composeRule.onNodeWithTag("settings_anim_speed_200").assertDoesNotExist()
        scrollSettingsAndClick("settings_animation_speed_reset")
        assertEquals(1.0f, appliedSpeed, 0.01f)
    }

    @Test
    fun `StillpointSettings modular pause flags combine independently`() {
        val phraseOnly = com.example.data.local.StillpointSettings(
            pauseRequirePhrase = true,
            pauseRequireWait = false,
            pauseRequirePasscode = false,
            pauseBlocksDisabled = false
        )
        assertTrue(phraseOnly.effectivePauseRequirePhrase)
        assertFalse(phraseOnly.effectivePauseRequireWait)
        assertFalse(phraseOnly.effectivePauseRequirePasscode)
        assertTrue(phraseOnly.hasAnyPauseFriction)
        assertFalse(phraseOnly.isPauseBlocksDisabled)

        val salt = com.example.data.local.PasscodeHasher.generateSalt()
        val hash = com.example.data.local.PasscodeHasher.hashPasscode("1357", salt)
        val passcodeOnly = com.example.data.local.StillpointSettings(
            settingsPasscodeHash = hash,
            settingsPasscodeSalt = salt,
            settingsPasscodeLength = 4,
            pauseRequirePasscode = true,
            pauseRequireWait = false,
            pauseRequirePhrase = false
        )
        assertTrue(passcodeOnly.effectivePauseRequirePasscode)
        assertFalse(passcodeOnly.effectivePauseRequireWait)
        assertFalse(passcodeOnly.effectivePauseRequirePhrase)
        assertTrue(passcodeOnly.hasAnyPauseFriction)

        val disabled = com.example.data.local.StillpointSettings(
            pauseBlocksDisabled = true,
            pauseRequireWait = true
        )
        assertTrue(disabled.isPauseBlocksDisabled)
        assertFalse(disabled.hasAnyPauseFriction)
    }

    @Test
    fun `SettingsScreen places Pause All Blocks at top, nests Mini Clock under Floating Timer, and exposes modular pause toggles`() {
        var waitToggled: Boolean? = null
        var phraseToggled: Boolean? = null
        var disabledToggled: Boolean? = null
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                floatingTimerPreferred = true,
                compactTimerOverlay = false
            )
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onTogglePauseBlocksDisabled = { disabledToggled = it },
                    onTogglePauseRequireWait = { waitToggled = it },
                    onTogglePauseRequirePhrase = { phraseToggled = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Pause All Blocks card sits at the top of Settings with restored full-width buttons
        composeRule.onNodeWithTag("settings_pause_blocks_card").assertExists()
        composeRule.onNodeWithTag("settings_pause_blocks_button").assertExists()
        composeRule.onNodeWithText("Pause All Blocks…").assertExists()
        composeRule.onNodeWithText("Pause Specific Apps or Groups…").assertExists()

        // Passcode & Pause Protection controls are completely hidden until the pull-down is expanded
        composeRule.onNodeWithTag("settings_pause_difficulty_section").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_pause_toggle_wait").assertDoesNotExist()

        // Mini Circular Clock is nested inside Floating Session Timer group under Timers shade
        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsIntoView("settings_compact_timer_suboption")
        composeRule.onNodeWithTag("settings_compact_timer_suboption").assertExists()
        composeRule.onNodeWithTag("settings_compact_timer_switch").assertExists()

        // Return to Settings root, then open Passcode & Pause Protection sub-page
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        scrollSettingsAndClick("settings_shade_security")

        composeRule.onNodeWithTag("settings_pause_difficulty_section").assertExists()
        scrollSettingsAndClick("settings_pause_toggle_wait")
        assertEquals(true, waitToggled)

        scrollSettingsAndClick("settings_pause_toggle_phrase")
        assertEquals(true, phraseToggled)

        scrollSettingsAndClick("settings_pause_difficulty_disabled")
        assertEquals(true, disabledToggled)

        // Return to Settings root where Protections Ready card sits below About & Guide
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        scrollSettingsIntoView("settings_permissions_card")
        composeRule.onNodeWithTag("settings_permissions_card").assertExists()
    }

    @Test
    fun `FocusScreen displays Quick Focus launchpad and rich profile card when one profile exists`() {
        val group = AppGroupEntity(id = 4L, name = "Social Media", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        val rule = AppRuleEntity(packageName = "com.social.app", appName = "SocialApp", groupId = 4L)
        val eval = com.example.data.system.RuleEvaluation(
            rule = rule,
            group = group,
            effectiveIndividualUsedMinutes = 5,
            effectiveOpensToday = 1,
            groupUsedMinutes = 5,
            remainingAllowedMinutes = 25,
            blockReason = null
        )
        val preset = FocusPresetEntity(
            id = 11L,
            name = "Deep Study",
            timerMode = FocusPresetEntity.TIMER_MODE_FIXED,
            durationMinutes = 45,
            targetGroupIdsCsv = "4"
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            groups = listOf(
                com.example.data.system.GroupWithUsage(
                    group = group,
                    apps = listOf(eval),
                    websites = emptyList(),
                    websiteEvaluations = emptyList(),
                    schedules = emptyList(),
                    totalMinutesToday = 5
                )
            ),
            allRules = listOf(eval),
            focusPresets = listOf(preset)
        )
        var startedQuickLabel: String? = null

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.FocusScreen(
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onStartFocusSession = { label, _, _, _, _, _, _, _, _ ->
                        startedQuickLabel = label
                    },
                    onStartPreset = {},
                    onSkipBreak = {},
                    onRequestEndFocusEarly = {},
                    onSaveFocusPreset = {},
                    onDeleteFocusPreset = {},
                    onSaveFocusGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("focus_quick_launch_card").assertExists()
        composeRule.onNodeWithTag("focus_quick_start_button").performClick()
        composeRule.waitForIdle()
        assertNotNull(startedQuickLabel)

        composeRule.onNodeWithTag("focus_screen_lazy")
            .performScrollToNode(hasTestTag("focus_profile_card_11"))
        composeRule.onNodeWithTag("focus_profile_card_11").assertExists()
        composeRule.onNodeWithTag("create_focus_profile_button").assertExists()
        composeRule.onNodeWithTag("focus_add_another_profile_card").assertDoesNotExist()
        composeRule.onNodeWithTag("focus_shield_summary_card").assertDoesNotExist()
    }

    @Test
    fun `ScheduleSetupScreen scopes strictly to individual limit with no multi-target pickers`() {
        val group1 = AppGroupEntity(id = 1L, name = "Social", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        val group2 = AppGroupEntity(id = 2L, name = "Games", dailyLimitMinutes = 45, colorArgb = 0xFFD68A18)
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            groups = listOf(
                com.example.data.system.GroupWithUsage(group1, emptyList(), emptyList(), emptyList(), emptyList(), 0),
                com.example.data.system.GroupWithUsage(group2, emptyList(), emptyList(), emptyList(), emptyList(), 0)
            ),
            installedApps = listOf(InstalledAppInfo("com.example.game", "Game"))
        )
        var savedSchedule: BlockingScheduleEntity? = null

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.ScheduleSetupScreen(
                    initial = BlockingScheduleEntity(
                        id = 9L,
                        name = "Social Workday",
                        startMinutesOfDay = 9 * 60,
                        endMinutesOfDay = 17 * 60,
                        targetGroupIdsCsv = "1"
                    ),
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    lockedTargetLabel = "Group: Social",
                    onSave = { savedSchedule = it },
                    onCancel = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("schedule_target_banner").assertExists()
        composeRule.onNodeWithTag("schedule_group_card_1").assertDoesNotExist()
        composeRule.onNodeWithTag("schedule_group_card_2").assertDoesNotExist()
        composeRule.onNodeWithTag("schedule_apps_shade_toggle").assertDoesNotExist()

        composeRule.onNodeWithTag("save_schedule_button").performClick()
        composeRule.waitForIdle()
        assertEquals("1", savedSchedule?.targetGroupIdsCsv)
        assertEquals("", savedSchedule?.targetPackagesCsv)
        assertEquals("", savedSchedule?.targetDomainsCsv)
    }

    @Test
    fun `GroupSetupScreen allows at most one schedule per limit`() {
        val group = AppGroupEntity(id = 4L, name = "Video", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        val existingSchedule = BlockingScheduleEntity(
            id = 21L,
            name = "Video Schedule",
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 17 * 60,
            targetGroupIdsCsv = "4"
        )
        val groupWithUsage = com.example.data.system.GroupWithUsage(
            group = group,
            apps = emptyList(),
            websites = emptyList(),
            websiteEvaluations = emptyList(),
            schedules = listOf(existingSchedule),
            totalMinutesToday = 0
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            groups = listOf(groupWithUsage),
            schedules = listOf(existingSchedule),
            installedApps = listOf(InstalledAppInfo("com.example.video", "VideoApp"))
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.GroupSetupScreen(
                    initialGroupWithUsage = groupWithUsage,
                    uiState = state,
                    appsProvider = InstalledAppsProvider(context),
                    onToggleSchedule = {},
                    onSaveSchedule = {},
                    onDeleteSchedule = {},
                    onDismiss = {},
                    onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("group_setup_add_schedule_button").assertDoesNotExist()
    }

    @Test
    fun `Firefox Compose merged URL labels and display focus extract domains reliably`() {
        // Modern Firefox Fenix often merges domain + placeholder hint into one accessibility label
        assertEquals(
            "reddit.com",
            StillpointAccessibilityService.extractDomainCandidateFromText("reddit.com, Search or enter address")
        )
        assertEquals(
            "https://m.youtube.com/watch?v=abc",
            StillpointAccessibilityService.extractDomainCandidateFromText("https://m.youtube.com/watch?v=abc • Search or enter address")
        )
        assertNull(
            StillpointAccessibilityService.extractDomainCandidateFromText("Search or enter address")
        )

        val mergedClassified = StillpointAccessibilityService.classifyUrlBarText(
            viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_display_toolbar",
            text = "reddit.com, Search or enter address",
            isFocused = false,
            isEditable = false
        )
        assertEquals(StillpointAccessibilityService.BrowserLocation.Domain("reddit.com"), mergedClassified)

        // When keyboard is closed (allowFocusedDisplay = true), non-editable Firefox display bar still resolves domain
        val focusedDisplayClassified = StillpointAccessibilityService.classifyUrlBarText(
            viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            text = "youtube.com",
            isFocused = true,
            isEditable = false,
            allowFocusedDisplay = true
        )
        assertEquals(StillpointAccessibilityService.BrowserLocation.Domain("youtube.com"), focusedDisplayClassified)

        // But editable Firefox address bar while typing MUST remain suppressed even with allowFocusedDisplay = true
        val editableClassified = StillpointAccessibilityService.classifyUrlBarText(
            viewId = "org.mozilla.firefox:id/mozac_browser_toolbar_edit_url_view",
            text = "youtube.com",
            isFocused = true,
            isEditable = true,
            allowFocusedDisplay = true
        )
        assertNull(editableClassified)
        assertTrue(StillpointAccessibilityService.isBrowserPackage("org.mozilla.firefox_nightly"))
        assertTrue(StillpointAccessibilityService.isBrowserPackage("org.mozilla.fenix.debug"))
    }

    @Test
    fun `YouTube Shorts node hints detect active Shorts player without matching regular YouTube feed`() {
        assertTrue(
            StillpointAccessibilityService.isYouTubeShortsNodeHint(
                viewId = "com.google.android.youtube:id/reel_watch_player",
                contentDesc = "",
                text = "",
                isSelected = false
            )
        )
        assertTrue(
            StillpointAccessibilityService.isYouTubeShortsNodeHint(
                viewId = "com.google.android.youtube:id/reel_recycler",
                contentDesc = "",
                text = "",
                isSelected = false
            )
        )
        assertTrue(
            StillpointAccessibilityService.isYouTubeShortsNodeHint(
                viewId = "",
                contentDesc = "Shorts",
                text = "Shorts",
                isSelected = true
            )
        )
        // Regular YouTube Home tab or unselected Shorts shelf should NOT trigger Shorts enforcement
        assertFalse(
            StillpointAccessibilityService.isYouTubeShortsNodeHint(
                viewId = "com.google.android.youtube:id/shorts_shelf_header",
                contentDesc = "Shorts",
                text = "Shorts",
                isSelected = false
            )
        )
        assertTrue(InstalledAppsProvider.isYouTubeShortsPackage(InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE))
        assertEquals(
            InstalledAppsProvider.YOUTUBE_PACKAGE,
            InstalledAppsProvider.hostPackageOf(InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE)
        )
    }

    @Test
    fun `single-app pause isolates target app and Mindful Pause presence check only applies over 10 seconds`() = runTest {
        val targetPkg = "com.example.distracting"
        val otherPkg = "com.example.other"
        repo.pauseAppBlocksForMinutes(targetPkg, 15)
        val pausedSettings = prefs.getSettingsOnce()
        assertTrue(pausedSettings.isAppPausedAt(targetPkg))
        assertFalse(pausedSettings.isAppPausedAt(otherPkg))
        assertTrue(pausedSettings.appPausedRemainingSecondsAt(targetPkg) > 0L)

        repo.resumeAppBlocksNow(targetPkg)
        val resumedSettings = prefs.getSettingsOnce()
        assertFalse(resumedSettings.isAppPausedAt(targetPkg))

        // Presence check setting persists and strictly requires pauseSeconds > 10
        repo.setMindfulPausePresenceCheckEnabled(true)
        assertTrue(prefs.getSettingsOnce().mindfulPausePresenceCheckEnabled)
        assertFalse(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = true, totalPauseSeconds = 5))
        assertFalse(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = true, totalPauseSeconds = 10))
        assertTrue(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = true, totalPauseSeconds = 11))
        assertFalse(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = false, totalPauseSeconds = 30))
        repo.setMindfulPausePresenceCheckEnabled(false)
    }

    @Test
    fun `YouTube Shorts is always pinned at index 0 in app selection ordering`() {
        val sample = listOf(
            InstalledAppInfo("com.alpha.app", "Alpha"),
            InstalledAppInfo("com.beta.app", "Beta"),
            InstalledAppInfo(
                InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE,
                InstalledAppsProvider.YOUTUBE_SHORTS_DISPLAY_NAME
            ),
            InstalledAppInfo(InstalledAppsProvider.YOUTUBE_PACKAGE, "YouTube")
        )
        val sortedDefault = InstalledAppsProvider.sortWithYouTubeShortsFirst(sample)
        assertEquals(InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE, sortedDefault.first().packageName)

        // Even when other apps are checked/pinned in a group or checklist, YouTube Shorts remains first
        val sortedWithPinned = InstalledAppsProvider.sortWithYouTubeShortsFirst(
            sample,
            pinnedPackages = setOf("com.beta.app")
        )
        assertEquals(InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE, sortedWithPinned[0].packageName)
        assertEquals("com.beta.app", sortedWithPinned[1].packageName)
    }

    @Test
    fun `Chrome tab close helpers match subdomains active tab menu and action_button safely`() {
        val ytKeywords = StillpointAccessibilityService.extractDomainMatchKeywords("https://m.youtube.com/watch?v=123")
        assertTrue("Expected youtube keyword in $ytKeywords", "youtube" in ytKeywords)
        val redditKeywords = StillpointAccessibilityService.extractDomainMatchKeywords("old.reddit.com")
        assertTrue("Expected reddit keyword in $redditKeywords", "reddit" in redditKeywords)

        assertTrue(StillpointAccessibilityService.isCloseActiveTabMenuLabel("Close tab"))
        assertTrue(StillpointAccessibilityService.isCloseActiveTabMenuLabel("Close current tab"))
        assertFalse(StillpointAccessibilityService.isCloseActiveTabMenuLabel("Close all tabs"))
        assertFalse(StillpointAccessibilityService.isCloseActiveTabMenuLabel("Close other tabs"))

        assertTrue(
            StillpointAccessibilityService.isSingleTabCloseCandidate(
                viewId = "com.android.chrome:id/action_button",
                contentDesc = "Close YouTube tab",
                domainHint = "youtube"
            )
        )
        assertFalse(
            StillpointAccessibilityService.isSingleTabCloseCandidate(
                viewId = "com.android.chrome:id/action_button",
                contentDesc = "Close all tabs",
                domainHint = "youtube"
            )
        )
    }

    @Test
    fun `selective pause pauses selected apps and app groups independently and resumes cleanly`() = runTest {
        repo.pauseSelectedLimitsForMinutes(
            packages = setOf("com.example.one"),
            groupIds = setOf(7L),
            minutes = 20
        )
        val paused = prefs.getSettingsOnce()
        assertTrue(paused.isAppPausedAt("com.example.one"))
        assertFalse(paused.isAppPausedAt("com.example.two"))
        assertTrue(paused.isGroupPausedAt(7L))
        assertFalse(paused.isGroupPausedAt(8L))
        assertTrue(paused.isAppOrGroupPausedAt("com.example.member", 7L))
        assertFalse(paused.isAppOrGroupPausedAt("com.example.member", 8L))

        repo.resumeGroupBlocksNow(7L)
        val afterGroupResume = prefs.getSettingsOnce()
        assertFalse(afterGroupResume.isGroupPausedAt(7L))
        assertTrue(afterGroupResume.isAppPausedAt("com.example.one"))

        repo.resumeAllSelectivePausesNow()
        val afterClearAll = prefs.getSettingsOnce()
        assertFalse(afterClearAll.isAppPausedAt("com.example.one"))
        assertFalse(afterClearAll.isGroupPausedAt(7L))
    }

    @Test
    fun `SettingsScreen offers Pause Specific Apps or Groups under Pause All Blocks`() {
        val group = AppGroupEntity(id = 11L, name = "Social", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C)
        val rule = AppRuleEntity(packageName = "com.social.app", appName = "Social App", groupId = 11L)
        val eval = com.example.data.system.RuleEvaluation(
            rule = rule,
            group = group,
            groupUsedMinutes = 5,
            effectiveIndividualUsedMinutes = 5,
            effectiveOpensToday = 1,
            remainingAllowedMinutes = 25,
            blockReason = null
        )
        val grpUsage = com.example.data.system.GroupWithUsage(
            group = group,
            apps = listOf(eval),
            websites = emptyList(),
            websiteEvaluations = emptyList(),
            schedules = emptyList(),
            totalMinutesToday = 5
        )
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            groups = listOf(grpUsage),
            allRules = listOf(eval)
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_pause_selective_button").assertExists().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selective_pause_picker_dialog").assertExists()
        composeRule.onNodeWithTag("selective_pause_group_11").assertExists()
        composeRule.onNodeWithTag("selective_pause_app_com.social.app").assertExists()
    }

    @Test
    fun `GrayscaleController formats ADB grant command and safely no-ops without WRITE_SECURE_SETTINGS`() {
        val cmd = com.example.data.system.GrayscaleController.adbGrantCommandForPackage("com.example.stillpoint")
        assertEquals("adb shell pm grant com.example.stillpoint android.permission.WRITE_SECURE_SETTINGS", cmd)

        // Without WRITE_SECURE_SETTINGS granted in Robolectric test environment, calls must not throw
        assertFalse(com.example.data.system.GrayscaleController.hasWriteSecureSettingsPermission(context))
        assertFalse(com.example.data.system.GrayscaleController.setGrayscaleEnabled(context, true))
        com.example.data.system.GrayscaleController.restoreIfAppliedByStillpoint(context)
    }

    @Test
    fun `ScheduleRuleMode GRAYSCALE encodes decodes and prioritizes cleanly in WeeklyScheduleVisualizer grid`() {
        val rules = listOf(
            com.example.data.local.ScheduleTimeRule(
                mode = com.example.data.local.ScheduleRuleMode.GRAYSCALE,
                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                startMinutesOfDay = 20 * 60,
                endMinutesOfDay = 23 * 60
            ),
            com.example.data.local.ScheduleTimeRule(
                mode = com.example.data.local.ScheduleRuleMode.LIMITS_ACTIVE,
                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                startMinutesOfDay = 9 * 60,
                endMinutesOfDay = 22 * 60
            )
        )
        val encoded = DateUtils.encodeScheduleRules(rules)
        val schedule = BlockingScheduleEntity(
            id = 55L,
            name = "Evening Grayscale",
            startMinutesOfDay = 20 * 60,
            endMinutesOfDay = 23 * 60,
            dayRulesJson = encoded
        )
        val singleGrayscaleSchedule = BlockingScheduleEntity(
            id = 56L,
            name = "Only Grayscale",
            startMinutesOfDay = 20 * 60,
            endMinutesOfDay = 23 * 60,
            dayRulesJson = DateUtils.encodeScheduleRules(listOf(rules.first()))
        )
        val parsed = DateUtils.parseScheduleRules(schedule)
        assertEquals(2, parsed.size)
        assertTrue(parsed.any { it.mode == com.example.data.local.ScheduleRuleMode.GRAYSCALE })
        assertEquals("GRAYSCALE", DateUtils.formatScheduleModeBadge(singleGrayscaleSchedule))

        val grid = DateUtils.buildWeeklyScheduleGrid(parsed)
        // 21:00 on Monday (index 0) overlaps LIMITS_ACTIVE & GRAYSCALE -> GRAYSCALE takes visual priority
        assertEquals(com.example.data.local.ScheduleRuleMode.GRAYSCALE, grid[0][21])
        // 14:00 on Monday -> LIMITS_ACTIVE
        assertEquals(com.example.data.local.ScheduleRuleMode.LIMITS_ACTIVE, grid[0][14])

        val cal21 = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 21)
            set(Calendar.MINUTE, 0)
        }
        val cal14 = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
        }
        // Scheduled GRAYSCALE activates at 21:00 and stays off at 14:00 even if staticEnabled is false
        assertTrue(
            StillpointRepository.resolveGrayscaleActiveNow(
                staticEnabled = false,
                limitsActiveNow = true,
                matchingSchedules = listOf(schedule),
                cal = cal21
            )
        )
        assertFalse(
            StillpointRepository.resolveGrayscaleActiveNow(
                staticEnabled = false,
                limitsActiveNow = true,
                matchingSchedules = listOf(schedule),
                cal = cal14
            )
        )
    }

    @Test
    fun `grayscaleEnabled persists across groups individual apps and websites with group inheritance`() = runTest {
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Calm Social",
            dailyLimitMinutes = 30,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(InstalledAppInfo("com.example.social", "Social")),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("reddit.com"),
            grayscaleEnabled = true
        )
        assertTrue(groupId > 0L)

        // Member app and website inherit grayscale from their group
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.example.social"))
        assertTrue(repo.shouldApplyGrayscaleForWebsite("reddit.com", "com.android.chrome"))
        assertFalse(repo.shouldApplyGrayscaleForPackage("com.example.unmonitored"))

        // Standalone individual app with grayscale enabled
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.example.news",
                appName = "News",
                individualLimitMinutes = 20,
                grayscaleEnabled = true
            )
        )
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.example.news"))

        // Standalone website with grayscale enabled
        repo.saveWebsiteRule(
            rawDomain = "x.com",
            groupId = null,
            individualLimitMinutes = 15,
            mindfulPauseSeconds = 10,
            maxDailyOpens = 0,
            isManuallyBlocked = false,
            mindfulPauseEnabled = true,
            grayscaleEnabled = true
        )
        assertTrue(repo.shouldApplyGrayscaleForWebsite("x.com", "com.android.chrome"))
    }

    @Test
    fun `SetupScreen displays Grayscale ADB grant card`() {
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            permissions = com.example.ui.PermissionSnapshot(hasWriteSecureSettings = false)
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SetupScreen(
                    permissions = state.permissions,
                    onBack = {},
                    onRefresh = {},
                    onRequestAccessibility = {},
                    onRequestBackgroundBattery = {},
                    onRequestUsageAccess = {},
                    onRequestNotifications = {},
                    onRequestOverlayPermission = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_grayscale_adb_card").assertExists()
        composeRule.onNodeWithTag("setup_copy_adb_command_button").assertExists()
        composeRule.onNodeWithTag("setup_check_grayscale_status_button").assertExists()
    }

    @Test
    fun `GroupSetupScreen and ScheduleSetupScreen expose grayscale toggles and rule mode`() {
        var savedGroupGrayscale = false
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            permissions = com.example.ui.PermissionSnapshot(hasWriteSecureSettings = false)
        )
        val showGroupEditor = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            StillpointTheme {
                if (showGroupEditor.value) {
                    com.example.ui.screens.GroupSetupScreen(
                        initialGroupWithUsage = null,
                        uiState = state,
                        appsProvider = InstalledAppsProvider(context),
                        onDismiss = {},
                        onSaveGroupWithMembers = { _, _, _, _, _, _, _, _, _, gray, _, _, _ ->
                            savedGroupGrayscale = gray
                        }
                    )
                } else {
                    com.example.ui.screens.ScheduleSetupScreen(
                        initial = BlockingScheduleEntity(
                            name = "Social Schedule",
                            startMinutesOfDay = 20 * 60,
                            endMinutesOfDay = 23 * 60,
                            targetGroupIdsCsv = "1"
                        ),
                        uiState = state,
                        appsProvider = InstalledAppsProvider(context),
                        lockedTargetLabel = "Group: Social",
                        onSave = {},
                        onCancel = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("group_name_input").performTextInput("Mono Group")
        composeRule.onNodeWithTag("group_setup_lazy_column")
            .performScrollToNode(hasTestTag("group_setup_grayscale_switch"))
        composeRule.onNodeWithTag("group_setup_grayscale_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_group_button").performClick()
        composeRule.waitForIdle()
        assertTrue(savedGroupGrayscale)

        showGroupEditor.value = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("schedule_preset_evening_grayscale").assertExists()
        composeRule.onNodeWithTag("schedule_setup_lazy")
            .performScrollToNode(hasTestTag("schedule_add_rule_button"))
        composeRule.onNodeWithTag("schedule_add_rule_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rule_mode_GRAYSCALE").assertExists().performClick()
        composeRule.onNodeWithTag("schedule_rule_save_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `post-exit settle protection and UsageStats foreground resolution suppress re-trigger on app close`() {
        StillpointAccessibilityService.resetAssistantAndExitTrackingForTests()
        val now = System.currentTimeMillis()
        StillpointAccessibilityService.markRecentlyExited("com.android.chrome", durationMs = 2_400L)
        assertTrue(StillpointAccessibilityService.isRecentlyExited("com.android.chrome", nowMs = now + 500L))
        assertFalse(StillpointAccessibilityService.isRecentlyExited("com.android.chrome", nowMs = now + 3_000L))
        StillpointAccessibilityService.resetAssistantAndExitTrackingForTests()

        assertTrue(StillpointAccessibilityService.isClosingOrTransientEventClass("android.widget.Toast"))
        assertTrue(StillpointAccessibilityService.isClosingOrTransientEventClass("android.widget.PopupWindow\$PopupDecorView"))
        assertTrue(StillpointAccessibilityService.isClosingOrTransientEventClass("com.google.android.material.snackbar.Snackbar"))
        assertFalse(StillpointAccessibilityService.isClosingOrTransientEventClass("org.chromium.chrome.browser.ChromeTabbedActivity"))

        // Closing Google/Play Store/Chrome clears foreground package so UsageStats polling doesn't re-trigger gate
        val closedEvents = listOf(
            com.example.data.system.RawUsageEvent(
                packageName = "com.android.vending",
                className = "com.android.vending.AssetBrowserActivity",
                eventType = UsageStatsReader.EVENT_ACTIVITY_RESUMED,
                timestamp = 1_000L
            ),
            com.example.data.system.RawUsageEvent(
                packageName = "com.android.vending",
                className = "com.android.vending.AssetBrowserActivity",
                eventType = UsageStatsReader.EVENT_ACTIVITY_PAUSED,
                timestamp = 2_000L
            )
        )
        assertNull(UsageStatsReader.resolveCurrentForegroundPackage(closedEvents))

        val openEvents = listOf(
            com.example.data.system.RawUsageEvent(
                packageName = "com.android.chrome",
                className = "org.chromium.chrome.browser.ChromeTabbedActivity",
                eventType = UsageStatsReader.EVENT_ACTIVITY_RESUMED,
                timestamp = 1_000L
            )
        )
        assertEquals("com.android.chrome", UsageStatsReader.resolveCurrentForegroundPackage(openEvents))
    }

    @Test
    fun `Gemini camera and Voice Assistant activities are exempted while regular Google Search is detected`() {
        assertTrue(
            StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(
                "com.google.android.apps.search.assistant.surfaces.voice.robin.main.RobinActivity"
            )
        )
        assertTrue(
            StillpointAccessibilityService.isGoogleCameraOrLensClassName(
                "com.google.android.apps.search.lens.CameraViewfinderActivity"
            )
        )
        assertTrue(
            StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(
                "com.google.android.apps.gsa.staticplugins.opa.OpaActivity"
            )
        )
        assertFalse(
            StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(
                "com.google.android.apps.search.googleapp.activity.GoogleAppActivity"
            )
        )
        assertFalse(
            StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(
                "com.google.android.apps.gsa.binaries.velvet.app.VelvetRootActivity"
            )
        )
        assertFalse(
            StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(
                "com.google.android.googlequicksearchbox.SearchOverlayActivity"
            )
        )
        assertTrue(
            StillpointAccessibilityService.isRegularGoogleSearchClassName(
                "com.google.android.apps.gsa.binaries.velvet.app.VelvetRootActivity"
            )
        )
        assertTrue(
            StillpointAccessibilityService.isRegularGoogleSearchClassName(
                "com.google.android.apps.search.googleapp.searchwidget.SearchWidgetActivity"
            )
        )

        assertTrue(StillpointAccessibilityService.isCameraOrMediaPickerPackage("com.google.android.GoogleCamera"))
        assertTrue(StillpointAccessibilityService.isCameraOrMediaPickerPackage("com.android.providers.media.module"))
        assertFalse(StillpointAccessibilityService.isCameraOrMediaPickerPackage("com.android.chrome"))
    }

    @Test
    fun `embedded Custom Tab website resume returns to host app instead of opening standalone browser`() {
        assertTrue(
            StillpointAccessibilityService.isCustomTabClassName(
                "org.chromium.chrome.browser.customtabs.CustomTabActivity"
            )
        )
        assertTrue(
            StillpointAccessibilityService.isCustomTabClassName(
                "org.mozilla.fenix.customtabs.ExternalAppBrowserActivity"
            )
        )
        assertFalse(
            StillpointAccessibilityService.isCustomTabClassName(
                "org.chromium.chrome.browser.ChromeTabbedActivity"
            )
        )

        // Link opened inside Messages or Discord (Custom Tab): must NOT launch standalone Chrome
        assertFalse(
            MindfulGateActivity.shouldLaunchExternalBrowserOnWebsiteResume(
                isEmbeddedWeb = true,
                launchedFromStillpoint = false,
                browserPackage = "com.android.chrome"
            )
        )
        // Live standalone Chrome tab already behind overlay: finishAndRemoveTask returns straight to tab
        assertFalse(
            MindfulGateActivity.shouldLaunchExternalBrowserOnWebsiteResume(
                isEmbeddedWeb = false,
                launchedFromStillpoint = false,
                browserPackage = "com.android.chrome"
            )
        )
        // Launched explicitly from Still Point's "Test Gate" action: MUST open external browser
        assertTrue(
            MindfulGateActivity.shouldLaunchExternalBrowserOnWebsiteResume(
                isEmbeddedWeb = false,
                launchedFromStillpoint = true,
                browserPackage = "com.android.chrome"
            )
        )
    }

    @Test
    fun `non-launcher system apps like Settings are retained in screen time and resolved with readable labels`() {
        assertEquals("Settings", InstalledAppsProvider.formatFallbackAppLabel("com.android.settings"))
        assertEquals("Google Play Store", InstalledAppsProvider.formatFallbackAppLabel("com.android.vending"))
        assertEquals("Phone", InstalledAppsProvider.formatFallbackAppLabel("com.google.android.dialer"))

        val events = listOf(
            com.example.data.system.RawUsageEvent(
                packageName = "com.android.settings",
                className = "com.android.settings.Settings",
                eventType = UsageStatsReader.EVENT_ACTIVITY_RESUMED,
                timestamp = 10_000L
            ),
            com.example.data.system.RawUsageEvent(
                packageName = "com.android.settings",
                className = "com.android.settings.Settings",
                eventType = UsageStatsReader.EVENT_ACTIVITY_PAUSED,
                timestamp = 10_000L + 12 * 60_000L
            )
        )
        val usage = UsageStatsReader.computeDailyUsageFromEvents(
            events = events,
            dayStartMs = 0L,
            dayEndMs = 24 * 60 * 60_000L,
            ignoredPackages = emptySet()
        )
        assertEquals(12, usage["com.android.settings"]?.minutes)
    }

    @Test
    fun `ignored overview apps are excluded from weekly overview and daily totals`() = runTest {
        val today = DateUtils.todayKey()
        db.stillpointDao().upsertDailyStat(
            com.example.data.local.DailyStatEntity(
                dateKey = today,
                totalMinutes = 90
            )
        )
        db.stillpointDao().upsertAppDailyStat(
            com.example.data.local.AppDailyStatEntity(
                dateKey = today,
                packageName = "com.android.settings",
                appName = "Settings",
                minutesUsed = 35
            )
        )
        db.stillpointDao().upsertAppDailyStat(
            com.example.data.local.AppDailyStatEntity(
                dateKey = today,
                packageName = "com.example.social",
                appName = "Social",
                minutesUsed = 55
            )
        )

        // Before ignoring Settings: total is 90m and both apps appear
        val reportBefore = repo.observeWeeklyReport().first()
        assertEquals(90, reportBefore.totalMinutesThisWeek)
        assertTrue(reportBefore.topApps.any { it.packageName == "com.android.settings" })

        // Ignore Settings in Weekly Overview
        repo.setIgnoredOverviewPackages(setOf("com.android.settings"))
        val settingsAfter = prefs.settingsFlow.first()
        assertEquals(setOf("com.android.settings"), settingsAfter.ignoredOverviewPackages)

        val reportAfter = repo.observeWeeklyReport().first()
        assertEquals(55, reportAfter.totalMinutesThisWeek)
        assertFalse(reportAfter.topApps.any { it.packageName == "com.android.settings" })
        assertTrue(reportAfter.topApps.any { it.packageName == "com.example.social" })

        val todayStatAfter = repo.observeTodayStat().first()
        assertEquals(55, todayStatAfter.totalMinutes)
        assertEquals(55, repo.getTodayTotalScreenTimeMinutes())
    }

    @Test
    fun `SettingsScreen lets user pick ignored apps for weekly overview`() {
        var savedIgnored: Set<String> = emptySet()
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            installedApps = listOf(
                InstalledAppInfo("com.android.settings", "Settings"),
                InstalledAppInfo("com.example.social", "Social")
            )
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onUpdateIgnoredOverviewPackages = { savedIgnored = it }
                )
            }
        }
        composeRule.waitForIdle()
        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsAndClick("settings_ignored_overview_apps_row")
        composeRule.onNodeWithTag("ignored_overview_apps_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ignored_overview_app_com.android.settings").performClick()
        composeRule.onNodeWithTag("save_ignored_overview_apps_button").performClick()
        composeRule.waitForIdle()

        assertEquals(setOf("com.android.settings"), savedIgnored)
    }

    @Test
    fun `MindfulPauseFlowContent displays compact current app pill and unified toggleable metrics`() {
        val eval = com.example.service.GateEvaluation(
            displayName = "Instagram",
            targetPackage = "com.instagram.android",
            targetDomain = "",
            mindfulPauseSeconds = 0,
            maxDailyOpens = 10,
            effectiveOpensToday = 4,
            individualLimitMinutes = 30,
            effectiveIndividualUsedMinutes = 18,
            remainingAllowedMinutes = 12,
            groupName = "Social Media",
            groupDailyLimitMinutes = 45,
            groupUsedMinutes = 27,
            groupOpensToday = 7,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = eval,
                    appIcon = null,
                    totalScreenTimeTodayMinutes = 135,
                    dailyGoalMinutes = 120,
                    showOpensMetric = true,
                    showTimeRemainingMetric = true,
                    showTotalScreenTimeMetric = true,
                    onResistAndClose = {},
                    onStartTimedSession = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_app_header_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stats_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_opens").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_app_used").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_time").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_total_screen_time").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_group").assertDoesNotExist()
        composeRule.onNodeWithText("18m").assertIsDisplayed()
    }

    @Test
    fun `MindfulPauseFlowContent renders enlarged pulsing ring and countdown timer visuals`() {
        val eval = com.example.service.GateEvaluation(
            displayName = "Google",
            targetPackage = StillpointAccessibilityService.GOOGLE_APP_PACKAGE,
            targetDomain = "",
            mindfulPauseSeconds = 8,
            maxDailyOpens = 10,
            effectiveOpensToday = 3,
            individualLimitMinutes = 30,
            effectiveIndividualUsedMinutes = 11,
            remainingAllowedMinutes = 19,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0,
            groupOpensToday = 0,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )
        val styleState = androidx.compose.runtime.mutableStateOf(
            com.example.data.local.StillpointSettings.PAUSE_STYLE_PULSING_RING
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = eval,
                    appIcon = null,
                    pauseVisualStyle = styleState.value,
                    totalScreenTimeTodayMinutes = 65,
                    dailyGoalMinutes = 120,
                    onResistAndClose = {},
                    onStartTimedSession = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_visual_pulsing_ring").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_app_used").assertIsDisplayed()

        styleState.value = com.example.data.local.StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_visual_countdown_timer").assertIsDisplayed()
    }

    @Test
    fun `MindfulPauseFlowContent respects individual metric visibility toggles and hides panel when all disabled`() {
        val eval = com.example.service.GateEvaluation(
            displayName = "Reddit",
            targetPackage = "com.reddit.frontpage",
            targetDomain = "",
            mindfulPauseSeconds = 0,
            maxDailyOpens = 8,
            effectiveOpensToday = 2,
            individualLimitMinutes = 30,
            effectiveIndividualUsedMinutes = 10,
            remainingAllowedMinutes = 20,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0,
            groupOpensToday = 0,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )

        val showOpens = androidx.compose.runtime.mutableStateOf(true)
        val showTime = androidx.compose.runtime.mutableStateOf(false)
        val showTotal = androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            StillpointTheme {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = eval,
                    appIcon = null,
                    totalScreenTimeTodayMinutes = 80,
                    dailyGoalMinutes = 120,
                    showOpensMetric = showOpens.value,
                    showTimeRemainingMetric = showTime.value,
                    showTotalScreenTimeMetric = showTotal.value,
                    onResistAndClose = {},
                    onStartTimedSession = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_stats_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_opens").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_stat_app_used").assertDoesNotExist()
        composeRule.onNodeWithTag("gate_stat_time").assertDoesNotExist()
        composeRule.onNodeWithTag("gate_stat_total_screen_time").assertDoesNotExist()

        showOpens.value = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_stats_panel").assertDoesNotExist()
    }

    @Test
    fun `resolveGoverningTimeMetric follows tighter group limit or individual limit or usage fallback`() {
        val groupTighter = com.example.service.GateEvaluation(
            displayName = "Instagram",
            targetPackage = "com.instagram.android",
            targetDomain = "",
            mindfulPauseSeconds = 5,
            maxDailyOpens = 10,
            effectiveOpensToday = 2,
            individualLimitMinutes = 60,
            effectiveIndividualUsedMinutes = 10, // 50m individual remaining
            remainingAllowedMinutes = 15,
            groupName = "Social",
            groupDailyLimitMinutes = 45,
            groupUsedMinutes = 30, // 15m group remaining (tighter)
            groupOpensToday = 5,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )
        val groupMetric = com.example.service.resolveGoverningTimeMetric(groupTighter)
        assertEquals("TIME LEFT", groupMetric.label)
        assertEquals("15m", groupMetric.primaryValue)
        assertEquals("Social limit", groupMetric.subtitle)
        assertEquals("10m", groupMetric.appUsedValue)
        assertTrue(groupMetric.hasTimeLimit)
        assertFalse(groupMetric.isExhausted)

        val indivTighter = groupTighter.copy(
            individualLimitMinutes = 20,
            effectiveIndividualUsedMinutes = 12, // 8m individual remaining (tighter than 15m group)
            remainingAllowedMinutes = 8
        )
        val indivMetric = com.example.service.resolveGoverningTimeMetric(indivTighter)
        assertEquals("TIME LEFT", indivMetric.label)
        assertEquals("8m", indivMetric.primaryValue)
        assertEquals("of 20m", indivMetric.subtitle)
        assertEquals("12m", indivMetric.appUsedValue)
        assertTrue(indivMetric.hasTimeLimit)
        assertFalse(indivMetric.isExhausted)

        val unlimitedWebsite = groupTighter.copy(
            displayName = "reddit.com",
            targetPackage = "",
            targetDomain = "reddit.com",
            individualLimitMinutes = 0,
            effectiveIndividualUsedMinutes = 14,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0
        )
        val fallbackMetric = com.example.service.resolveGoverningTimeMetric(unlimitedWebsite)
        assertEquals("SITE TIME", fallbackMetric.label)
        assertEquals("14m", fallbackMetric.primaryValue)
        assertEquals("Used today", fallbackMetric.subtitle)
        assertEquals("14m", fallbackMetric.appUsedValue)
        assertFalse(fallbackMetric.hasTimeLimit)
    }

    @Test
    fun `SettingsScreen toggles Mindful Pause metric visibility and PreferencesRepository persists them`() = runTest {
        prefs.setMindfulPauseShowOpens(false)
        prefs.setMindfulPauseShowTimeRemaining(false)
        prefs.setMindfulPauseShowTotalScreenTime(false)
        val saved = prefs.settingsFlow.first()
        assertFalse(saved.mindfulPauseShowOpens)
        assertFalse(saved.mindfulPauseShowTimeRemaining)
        assertFalse(saved.mindfulPauseShowTotalScreenTime)

        var toggledOpens: Boolean? = null
        var toggledTime: Boolean? = null
        var toggledTotal: Boolean? = null

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = StillpointUiState(hasLoadedPrefs = true),
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onToggleMindfulPauseShowOpens = { toggledOpens = it },
                    onToggleMindfulPauseShowTimeRemaining = { toggledTime = it },
                    onToggleMindfulPauseShowTotalScreenTime = { toggledTotal = it }
                )
            }
        }
        composeRule.waitForIdle()
        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsAndClick("settings_metric_show_opens_switch")
        scrollSettingsAndClick("settings_metric_show_time_switch")
        scrollSettingsAndClick("settings_metric_show_total_screen_time_switch")

        assertEquals(false, toggledOpens)
        assertEquals(false, toggledTime)
        assertEquals(false, toggledTotal)
    }

    @Test
    fun `embedded web gate intent and resume helper keep user inside host app instead of launching standalone browser`() {
        assertFalse(
            MindfulGateActivity.shouldLaunchStandaloneAppOnResume(
                targetPackage = "com.android.chrome",
                isEmbeddedWeb = true
            )
        )
        assertTrue(
            MindfulGateActivity.shouldLaunchStandaloneAppOnResume(
                targetPackage = "com.android.chrome",
                isEmbeddedWeb = false
            )
        )
        assertFalse(
            MindfulGateActivity.shouldLaunchExternalBrowserOnWebsiteResume(
                isEmbeddedWeb = true,
                launchedFromStillpoint = false,
                browserPackage = "com.android.chrome"
            )
        )

        val intent = MindfulGateActivity.createIntent(
            context = context,
            packageName = "com.android.chrome",
            isEmbeddedWeb = true,
            hostAppPackage = "com.discord"
        )
        assertTrue(intent.getBooleanExtra(MindfulGateActivity.EXTRA_IS_EMBEDDED_WEB, false))
        assertEquals("com.discord", intent.getStringExtra(MindfulGateActivity.EXTRA_HOST_APP_PACKAGE))
        assertEquals("com.android.chrome", intent.getStringExtra(MindfulGateActivity.EXTRA_BROWSER_PACKAGE))
    }

    @Test
    fun `isEmbeddedWebCloseLabel matches Custom Tab close buttons and rejects destructive or search labels`() {
        assertTrue(StillpointAccessibilityService.isEmbeddedWebCloseLabel(contentDesc = "Close tab"))
        assertTrue(StillpointAccessibilityService.isEmbeddedWebCloseLabel(contentDesc = "Close"))
        assertTrue(StillpointAccessibilityService.isEmbeddedWebCloseLabel(contentDesc = "Close Custom Tab"))
        assertTrue(
            StillpointAccessibilityService.isEmbeddedWebCloseLabel(
                contentDesc = "",
                viewId = "com.android.chrome:id/close_button"
            )
        )
        assertTrue(
            StillpointAccessibilityService.isEmbeddedWebCloseLabel(
                contentDesc = "",
                text = "Done"
            )
        )
        assertFalse(StillpointAccessibilityService.isEmbeddedWebCloseLabel(contentDesc = "Close all tabs"))
        assertFalse(StillpointAccessibilityService.isEmbeddedWebCloseLabel(contentDesc = "Clear search"))
    }

    @Test
    fun `overlapping Grayscale and Full Block schedule rules flag dual slot state and display split legend in WeeklyScheduleVisualizer`() {
        val rules = listOf(
            com.example.data.local.ScheduleTimeRule(
                mode = com.example.data.local.ScheduleRuleMode.GRAYSCALE,
                daysMask = 1 shl 0, // Monday
                startMinutesOfDay = 9 * 60,
                endMinutesOfDay = 15 * 60
            ),
            com.example.data.local.ScheduleTimeRule(
                mode = com.example.data.local.ScheduleRuleMode.FULL_BLOCK,
                daysMask = 1 shl 0, // Monday
                startMinutesOfDay = 11 * 60,
                endMinutesOfDay = 13 * 60
            )
        )

        val slotGrid = DateUtils.buildWeeklyScheduleSlotGrid(rules)
        // 9:30 AM (slot 38): Grayscale only
        val grayOnly = slotGrid[0][38]
        assertEquals(com.example.data.local.ScheduleRuleMode.GRAYSCALE, grayOnly.primaryMode)
        assertTrue(grayOnly.hasGrayscale)
        assertFalse(grayOnly.hasFullBlock)
        assertFalse(grayOnly.isGrayscaleAndFullBlock)

        // 12:00 PM (slot 48): Grayscale + Full Block overlap
        val dualSlot = slotGrid[0][48]
        assertEquals(com.example.data.local.ScheduleRuleMode.FULL_BLOCK, dualSlot.primaryMode)
        assertTrue(dualSlot.hasGrayscale)
        assertTrue(dualSlot.hasFullBlock)
        assertTrue(dualSlot.isGrayscaleAndFullBlock)

        // 2:00 PM (slot 56): Grayscale only again
        val afterOverlap = slotGrid[0][56]
        assertEquals(com.example.data.local.ScheduleRuleMode.GRAYSCALE, afterOverlap.primaryMode)
        assertFalse(afterOverlap.isGrayscaleAndFullBlock)

        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
                themeDarkModeId = com.example.data.local.StillpointSettings.THEME_DARK_MODE_LIGHT
            ) {
                com.example.ui.components.WeeklyScheduleVisualizer(rules = rules)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("weekly_visualizer_legend_dual").assertExists()
        composeRule.onNodeWithTag("weekly_visualizer_day_0").performClick()
        composeRule.waitForIdle()
        val summaryText = composeRule.onNodeWithTag("weekly_visualizer_selected_summary")
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString(" ") { it.text }
        assertTrue(
            "Expected Monday summary to show Grayscale + Full Block, got: $summaryText",
            summaryText.contains("Grayscale + Full Block")
        )
    }

    @Test
    fun `MindfulPauseFlowContent inherits Light and Dark Frutiger Aero theme polarity cleanly`() {
        val eval = com.example.service.GateEvaluation(
            displayName = "YouTube",
            targetPackage = "com.google.android.youtube",
            targetDomain = "",
            mindfulPauseSeconds = 5,
            maxDailyOpens = 10,
            effectiveOpensToday = 2,
            individualLimitMinutes = 30,
            effectiveIndividualUsedMinutes = 8,
            remainingAllowedMinutes = 22,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )
        var capturedIsDark: Boolean? = null
        var capturedIsAero: Boolean? = null

        composeRule.setContent {
            StillpointTheme(
                themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
                themeDarkModeId = com.example.data.local.StillpointSettings.THEME_DARK_MODE_LIGHT,
                aeroAnimatedBubbles = false
            ) {
                val style = com.example.ui.theme.LocalStillpointThemeStyle.current
                capturedIsDark = style.isDark
                capturedIsAero = style.isSkeuomorphicAero
                com.example.ui.theme.StillpointAppBackdrop {
                    com.example.service.MindfulPauseFlowContent(
                        evaluation = eval,
                        appIcon = null,
                        pauseVisualStyle = com.example.data.local.StillpointSettings.PAUSE_STYLE_COUNTDOWN_TIMER,
                        totalScreenTimeTodayMinutes = 42,
                        dailyGoalMinutes = 120,
                        onResistAndClose = {},
                        onStartTimedSession = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(false, capturedIsDark)
        assertEquals(true, capturedIsAero)
        composeRule.onNodeWithTag("gate_app_header_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_visual_countdown_timer").assertIsDisplayed()
        composeRule.onNodeWithTag("resist_close_button").assertIsDisplayed()
    }

    @Test
    fun `default mindful pause session duration persists in PreferencesRepository and initializes MindfulPauseFlowContent`() = runTest {
        assertEquals(10, prefs.getSettingsOnce().defaultMindfulSessionMinutes)
        prefs.setDefaultMindfulSessionMinutes(25)
        assertEquals(25, prefs.getSettingsOnce().defaultMindfulSessionMinutes)
        // Clamped within 1..60
        prefs.setDefaultMindfulSessionMinutes(999)
        assertEquals(60, prefs.getSettingsOnce().defaultMindfulSessionMinutes)
        prefs.setDefaultMindfulSessionMinutes(0)
        assertEquals(1, prefs.getSettingsOnce().defaultMindfulSessionMinutes)
        prefs.setDefaultMindfulSessionMinutes(20)

        var startedDuration: Int? = null
        val eval = com.example.service.GateEvaluation(
            displayName = "Reddit",
            targetPackage = "com.reddit.frontpage",
            targetDomain = "",
            mindfulPauseSeconds = 0,
            maxDailyOpens = 10,
            effectiveOpensToday = 1,
            individualLimitMinutes = 45,
            effectiveIndividualUsedMinutes = 5,
            remainingAllowedMinutes = 40,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = eval,
                    appIcon = null,
                    defaultSessionMinutes = 20,
                    onResistAndClose = {},
                    onStartTimedSession = { startedDuration = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("start_timed_session_button").performClick()
        composeRule.waitForIdle()
        assertEquals(20, startedDuration)
    }

    @Test
    fun `SettingsScreen exposes Default App Open Time and Lock Groups at Daily Goal controls`() {
        val groupSocial = AppGroupEntity(id = 10L, name = "Social Media", dailyLimitMinutes = 30, colorArgb = 0xFF1E6F5C, lockAfterDailyGoal = false)
        val groupGames = AppGroupEntity(id = 20L, name = "Games", dailyLimitMinutes = 45, colorArgb = 0xFFD68A18, lockAfterDailyGoal = true)
        val state = StillpointUiState(
            hasLoadedPrefs = true,
            settings = com.example.data.local.StillpointSettings(
                dailyGoalMinutes = 120,
                defaultMindfulSessionMinutes = 15
            ),
            groups = listOf(
                com.example.data.system.GroupWithUsage(groupSocial, emptyList(), emptyList(), emptyList(), emptyList(), 0),
                com.example.data.system.GroupWithUsage(groupGames, emptyList(), emptyList(), emptyList(), emptyList(), 0)
            )
        )
        var savedLockedGroups: Set<Long>? = null
        var savedDefaultMinutes: Int? = null

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = state,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onUpdateDefaultMindfulSessionMinutes = { savedDefaultMinutes = it },
                    onUpdateDailyGoalLockedGroups = { savedLockedGroups = it }
                )
            }
        }
        composeRule.waitForIdle()

        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsIntoView("settings_default_session_duration_row")
        composeRule.onNodeWithTag("settings_default_session_duration_row").assertExists()
        composeRule.onNodeWithTag("settings_default_session_duration_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dial_toggle_input_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dial_numeric_input").performTextReplacement("20")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dial_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(20, savedDefaultMinutes)

        scrollSettingsAndClick("settings_daily_goal_locked_groups_row")
        composeRule.onNodeWithTag("daily_goal_locked_groups_dialog").assertExists()
        composeRule.onNodeWithTag("daily_goal_lock_group_row_10").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daily_goal_lock_groups_save_button").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf(10L, 20L), savedLockedGroups)
    }

    @Test
    fun `lockAfterDailyGoal locks selected app groups and their websites once daily screen time goal is reached`() = runTest {
        prefs.setDailyGoalMinutes(60)
        val lockedGroupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Entertainment",
            dailyLimitMinutes = 120,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(InstalledAppInfo("com.ent.video", "Video")),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("videos.example.com"),
            lockAfterDailyGoal = true
        )
        val openGroupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Utility",
            dailyLimitMinutes = 120,
            colorArgb = 0xFF2D5F8B,
            selectedApps = listOf(InstalledAppInfo("com.util.notes", "Notes")),
            selectedWebsiteIds = emptySet(),
            newDomains = emptyList(),
            lockAfterDailyGoal = false
        )

        // Below daily goal (30m < 60m) -> neither group is locked
        db.stillpointDao().upsertDailyStat(
            com.example.data.local.DailyStatEntity(
                dateKey = DateUtils.todayKey(),
                totalMinutes = 30,
                goalMinutes = 60
            )
        )
        assertNull(repo.evaluatePackage("com.ent.video")?.blockReason)
        assertNull(repo.evaluateWebsite("videos.example.com")?.blockReason)
        assertNull(repo.evaluatePackage("com.util.notes")?.blockReason)

        // Reach daily goal (60m >= 60m) -> lockedGroupId apps & websites blocked with DAILY_GOAL_REACHED, openGroupId still allowed
        db.stillpointDao().upsertDailyStat(
            com.example.data.local.DailyStatEntity(
                dateKey = DateUtils.todayKey(),
                totalMinutes = 60,
                goalMinutes = 60
            )
        )
        val lockedAppEval = requireNotNull(repo.evaluatePackage("com.ent.video"))
        assertEquals(BlockReason.DAILY_GOAL_REACHED, lockedAppEval.blockReason)
        assertEquals(0, lockedAppEval.remainingAllowedMinutes)

        val lockedSiteEval = requireNotNull(repo.evaluateWebsite("videos.example.com"))
        assertEquals(BlockReason.DAILY_GOAL_REACHED, lockedSiteEval.blockReason)
        assertEquals(0, lockedSiteEval.remainingAllowedMinutes)

        val unlockedAppEval = requireNotNull(repo.evaluatePackage("com.util.notes"))
        assertNull(unlockedAppEval.blockReason)

        // Updating selection via setGroupsLockedAfterDailyGoal flips locking between groups
        repo.setGroupsLockedAfterDailyGoal(setOf(openGroupId))
        assertNull(repo.evaluatePackage("com.ent.video")?.blockReason)
        assertEquals(BlockReason.DAILY_GOAL_REACHED, repo.evaluatePackage("com.util.notes")?.blockReason)
        assertTrue(lockedGroupId != openGroupId)
    }

    @Test
    fun `grayscaleExemptFromGroup disables group grayscale for a specific app across static and scheduled group grayscale`() = runTest {
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Social Mono",
            dailyLimitMinutes = 60,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(
                InstalledAppInfo("com.mono.exempt", "Exempt App"),
                InstalledAppInfo("com.mono.normal", "Normal App")
            ),
            selectedWebsiteIds = emptySet(),
            newDomains = emptyList(),
            grayscaleEnabled = true
        )

        // Initially both apps inherit group grayscale
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.mono.exempt"))
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.mono.normal"))

        // Opting com.mono.exempt out of group grayscale disables grayscale for it while keeping com.mono.normal grayscale
        val existingRule = requireNotNull(db.stillpointDao().getAppRule("com.mono.exempt"))
        repo.upsertAppRule(existingRule.copy(grayscaleExemptFromGroup = true))
        assertFalse(repo.shouldApplyGrayscaleForPackage("com.mono.exempt"))
        assertFalse(requireNotNull(repo.evaluatePackage("com.mono.exempt")).grayscaleActiveNow)
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.mono.normal"))
        assertTrue(requireNotNull(repo.evaluatePackage("com.mono.normal")).grayscaleActiveNow)

        // Even with an all-day group GRAYSCALE schedule when static group grayscale is off, exempt app stays in color
        val group = requireNotNull(db.stillpointDao().getGroupById(groupId))
        repo.createOrUpdateGroup(group.copy(grayscaleEnabled = false))
        val allDayGrayRule = DateUtils.encodeScheduleRules(
            listOf(
                com.example.data.local.ScheduleTimeRule(
                    mode = com.example.data.local.ScheduleRuleMode.GRAYSCALE,
                    daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                    startMinutesOfDay = 0,
                    endMinutesOfDay = 0
                )
            )
        )
        repo.saveSchedule(
            BlockingScheduleEntity(
                name = "All-day Group Grayscale",
                startMinutesOfDay = 0,
                endMinutesOfDay = 0,
                daysOfWeekMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                dayRulesJson = allDayGrayRule,
                targetGroupIdsCsv = groupId.toString(),
                isEnabled = true
            )
        )
        assertFalse(repo.shouldApplyGrayscaleForPackage("com.mono.exempt"))
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.mono.normal"))
    }

    @Test
    fun `AppRuleSetupScreen shows Disable Group Grayscale toggle under grayscale-enabled group and saves opt-out`() {
        val grayGroup = AppGroupEntity(
            id = 55L,
            name = "Grayscale Social",
            dailyLimitMinutes = 45,
            colorArgb = 0xFF1E6F5C,
            grayscaleEnabled = true
        )
        var savedExempt: Boolean? = null
        var savedIndividualGray: Boolean? = null

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.AppRuleSetupScreen(
                    appName = "Photo App",
                    packageName = "com.photo.app",
                    groups = listOf(grayGroup),
                    initialGroupId = 55L,
                    initialLimitMinutes = 30,
                    initialPauseSeconds = 10,
                    initialMaxOpens = 5,
                    initialManuallyBlocked = false,
                    initialGrayscaleEnabled = false,
                    initialGrayscaleExemptFromGroup = false,
                    isExisting = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, gray, exempt, _, _ ->
                        savedIndividualGray = gray
                        savedExempt = exempt
                    },
                    onRemove = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_disable_group_grayscale_card").performScrollTo().assertExists()
        composeRule.onNodeWithTag("app_disable_group_grayscale_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_app_rule_button").performClick()
        composeRule.waitForIdle()

        assertEquals(true, savedExempt)
        assertEquals(false, savedIndividualGray)
    }

    @Test
    fun `Google Lens and Google Translate photo mode are exempted from Google app limits while regular Google Search still triggers`() {
        StillpointAccessibilityService.resetAssistantAndExitTrackingForTests()

        // 1. Standalone Google Lens package is exempt
        assertTrue(StillpointAccessibilityService.isGoogleCameraOrLensClassName("com.google.android.apps.search.lens.LensActivity"))
        assertTrue(StillpointAccessibilityService.isGoogleCameraOrLensClassName("com.google.android.apps.search.googleapp.lens.LensActivity"))
        assertTrue(StillpointAccessibilityService.isGoogleCameraOrLensClassName("com.google.android.apps.gsa.staticplugins.lens.LensActivity"))
        assertTrue(StillpointAccessibilityService.isGoogleCameraOrLensClassName("com.google.android.apps.search.lens.translate.TranslateCameraActivity"))
        assertTrue(StillpointAccessibilityService.isGoogleCameraOrLensClassName("com.google.lens.sdk.LensApiActivity"))

        // Compound googleapp + lens class MUST NOT be misclassified as regular Google Search
        assertFalse(
            StillpointAccessibilityService.isRegularGoogleSearchClassName(
                "com.google.android.apps.search.googleapp.lens.LensActivity"
            )
        )

        // Direct Google Lens activity inside Google app is exempt WITHOUT needing Gemini trampoline
        assertTrue(
            StillpointAccessibilityService.shouldExemptGoogleAppClass(
                eventClassName = "com.google.android.apps.search.lens.LensActivity"
            )
        )
        assertTrue(
            StillpointAccessibilityService.shouldExemptGoogleAppClass(
                eventClassName = "com.google.android.apps.search.googleapp.lens.LensActivity"
            )
        )

        // 2. Google Translate photo mode handing off to Google app generic container IS exempt
        val now = System.currentTimeMillis()
        StillpointAccessibilityService.markTranslateOrLensTrampolineForTests(
            fromPackage = StillpointAccessibilityService.GOOGLE_TRANSLATE_PACKAGE,
            nowMs = now
        )
        assertTrue(StillpointAccessibilityService.isGoogleExemptFeatureSessionActive(now + 200L))
        assertTrue(
            StillpointAccessibilityService.shouldExemptGoogleAppClass(
                eventClassName = "com.google.android.apps.search.googleapp.activity.GoogleAppActivity",
                nowMs = now + 200L,
                hasLensUiMarkers = false,
                hasRegularGoogleSearchMarkers = false
            )
        )
        // Generic container with explicit Lens UI markers is always exempt
        assertTrue(
            StillpointAccessibilityService.shouldExemptGoogleAppClass(
                eventClassName = "com.google.android.apps.search.googleapp.activity.GoogleAppActivity",
                nowMs = now + 60_000L,
                hasLensUiMarkers = true,
                hasRegularGoogleSearchMarkers = false
            )
        )

        // 3. Regular Google Search / Discover without Lens/Translate context MUST NOT be exempt
        StillpointAccessibilityService.resetAssistantAndExitTrackingForTests()
        assertFalse(StillpointAccessibilityService.isGoogleExemptFeatureSessionActive(now))
        assertFalse(
            StillpointAccessibilityService.shouldExemptGoogleAppClass(
                eventClassName = "com.google.android.googlequicksearchbox.SearchActivity",
                nowMs = now,
                hasLensUiMarkers = false,
                hasRegularGoogleSearchMarkers = true
            )
        )
        assertFalse(
            StillpointAccessibilityService.shouldExemptGoogleAppClass(
                eventClassName = "com.google.android.apps.search.googleapp.activity.GoogleAppActivity",
                nowMs = now,
                hasLensUiMarkers = false,
                hasRegularGoogleSearchMarkers = false
            )
        )
    }

    @Test
    fun `limits backup and restore round-trips all groups apps websites schedules focus presets and limit settings with remapped group IDs`() = runTest {
        // 1. Seed a rich configuration covering groups, apps, websites, schedules, focus presets, and settings
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Social & Video",
            dailyLimitMinutes = 45,
            colorArgb = 0xFF1E6F5C,
            selectedApps = listOf(
                InstalledAppInfo("com.social.one", "Social One"),
                InstalledAppInfo("com.social.two", "Social Two")
            ),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("news.example.com"),
            grayscaleEnabled = true,
            lockAfterDailyGoal = true
        )
        val ruleTwo = requireNotNull(db.stillpointDao().getAppRule("com.social.two"))
        repo.upsertAppRule(ruleTwo.copy(grayscaleExemptFromGroup = true, maxDailyOpens = 7))

        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.solo.game",
                appName = "Solo Game",
                individualLimitMinutes = 25,
                mindfulPauseSeconds = 15,
                maxDailyOpens = 4,
                grayscaleEnabled = true
            )
        )
        repo.saveSchedule(
            BlockingScheduleEntity(
                name = "Night Wind Down",
                startMinutesOfDay = 22 * 60,
                endMinutesOfDay = 7 * 60,
                daysOfWeekMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                targetGroupIdsCsv = groupId.toString(),
                targetPackagesCsv = "com.solo.game",
                targetDomainsCsv = "news.example.com",
                isEnabled = true
            )
        )
        repo.saveFocusPreset(
            FocusPresetEntity(
                name = "Study Lock",
                durationMinutes = 50,
                targetGroupIdsCsv = groupId.toString(),
                targetPackagesCsv = "com.solo.game",
                targetDomainsCsv = "news.example.com"
            )
        )
        prefs.setDailyGoalMinutes(95)
        prefs.setDefaultMindfulSessionMinutes(12)
        prefs.setIgnoredOverviewPackages(setOf("com.android.settings"))
        prefs.setAppGuardSelectionMode(
            allAppsExceptMode = true,
            excludedPackages = setOf("com.keep.open"),
            autoGuardGroupId = groupId
        )

        // 2. Export backup JSON and parse summary
        val (exportedJson, exportSummary) = repo.exportLimitsBackupJson()
        assertEquals(1, exportSummary.groupCount)
        assertEquals(3, exportSummary.appRuleCount)
        val parsedSummary = repo.parseLimitsBackupSummary(exportedJson)
        assertEquals(1, parsedSummary.groupCount)
        assertEquals(3, parsedSummary.appRuleCount)
        assertEquals(1, parsedSummary.websiteCount)
        assertEquals(1, parsedSummary.scheduleCount)
        assertEquals(1, parsedSummary.focusPresetCount)

        // 3. Wipe and mutate everything to simulate a fresh install / different state
        db.stillpointDao().clearAllFocusPresets()
        db.stillpointDao().clearAllSchedules()
        db.stillpointDao().clearAllBlockedWebsites()
        db.stillpointDao().clearAllAppRules()
        db.stillpointDao().clearAllGroups()
        prefs.setDailyGoalMinutes(180)
        prefs.setDefaultMindfulSessionMinutes(30)
        prefs.setIgnoredOverviewPackages(emptySet())
        prefs.setAppGuardSelectionMode(allAppsExceptMode = false, excludedPackages = emptySet(), autoGuardGroupId = null)

        // Insert a dummy group first so newly restored group IDs are guaranteed to differ from original groupId
        val dummyId = repo.createOrUpdateGroup(AppGroupEntity(name = "Temp Dummy", dailyLimitMinutes = 10, colorArgb = 0xFF000000))
        assertTrue(dummyId > 0L)

        // 4. Restore from exported JSON
        val restoredSummary = repo.restoreLimitsBackupJson(exportedJson)
        assertEquals(1, restoredSummary.groupCount)
        assertEquals(3, restoredSummary.appRuleCount)

        val restoredGroups = db.stillpointDao().getGroupsOnce()
        assertEquals(1, restoredGroups.size)
        val restoredGroup = restoredGroups.first()
        assertEquals("Social & Video", restoredGroup.name)
        assertEquals(45, restoredGroup.dailyLimitMinutes)
        assertTrue(restoredGroup.grayscaleEnabled)
        assertTrue(restoredGroup.lockAfterDailyGoal)

        // Verify all foreign keys (app rules, websites, schedules, focus presets, autoGuardDefaultGroupId) remapped to restoredGroup.id
        val restoredRuleOne = requireNotNull(db.stillpointDao().getAppRule("com.social.one"))
        val restoredRuleTwo = requireNotNull(db.stillpointDao().getAppRule("com.social.two"))
        val restoredSolo = requireNotNull(db.stillpointDao().getAppRule("com.solo.game"))
        assertEquals(restoredGroup.id, restoredRuleOne.groupId)
        assertEquals(restoredGroup.id, restoredRuleTwo.groupId)
        assertTrue(restoredRuleTwo.grayscaleExemptFromGroup)
        assertEquals(7, restoredRuleTwo.maxDailyOpens)
        assertNull(restoredSolo.groupId)
        assertTrue(restoredSolo.grayscaleEnabled)

        val restoredSites = db.stillpointDao().getAllBlockedWebsitesOnce()
        assertEquals(1, restoredSites.size)
        assertEquals("news.example.com", restoredSites.first().domain)
        assertEquals(restoredGroup.id, restoredSites.first().groupId)

        val restoredSchedules = db.stillpointDao().getSchedulesOnce()
        assertEquals(1, restoredSchedules.size)
        assertEquals(restoredGroup.id.toString(), restoredSchedules.first().targetGroupIdsCsv)

        val restoredPresets = db.stillpointDao().getFocusPresetsOnce()
        assertEquals(1, restoredPresets.size)
        assertEquals(restoredGroup.id.toString(), restoredPresets.first().targetGroupIdsCsv)

        val restoredSettings = prefs.getSettingsOnce()
        assertEquals(95, restoredSettings.dailyGoalMinutes)
        assertEquals(12, restoredSettings.defaultMindfulSessionMinutes)
        assertEquals(setOf("com.android.settings"), restoredSettings.ignoredOverviewPackages)
        assertTrue(restoredSettings.allAppsExceptMode)
        assertEquals(setOf("com.keep.open"), restoredSettings.excludedPackages)
        assertEquals(restoredGroup.id, restoredSettings.autoGuardDefaultGroupId)

        // 5. Invalid JSON is safely rejected
        assertTrue(runCatching { repo.parseLimitsBackupSummary("not valid json") }.isFailure)
        assertTrue(runCatching { repo.restoreLimitsBackupJson("{\"schema\":\"unknown\"}") }.isFailure)
    }

    @Test
    fun `SettingsScreen backup shade exports and gates restore behind passcode when locked`() {
        var exportClicks = 0
        var importClicks = 0
        val lockedSettings = com.example.data.local.StillpointSettings(
            settingsPasscodeHash = "stub_hash",
            settingsPasscodeSalt = "stub_salt",
            settingsPasscodeLength = 4
        )
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = StillpointUiState(settings = lockedSettings),
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    isSettingsUnlocked = false,
                    onVerifySettingsPasscode = { it == "1234" },
                    onExportLimitsBackup = { exportClicks++ },
                    onImportLimitsBackup = { importClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        // Expand Backup & Restore shade
        scrollSettingsAndClick("settings_shade_backup")

        // Back Up triggers immediately
        scrollSettingsAndClick("settings_backup_limits_button")
        assertEquals(1, exportClicks)

        // Restore is gated behind passcode when locked
        scrollSettingsAndClick("settings_restore_limits_button")
        assertEquals(0, importClicks)
        composeRule.onNodeWithTag("settings_lock_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_pin_digit_1").performClick()
        composeRule.onNodeWithTag("settings_pin_digit_2").performClick()
        composeRule.onNodeWithTag("settings_pin_digit_3").performClick()
        composeRule.onNodeWithTag("settings_pin_digit_4").performClick()
        composeRule.waitForIdle()
        assertEquals(1, importClicks)
    }

    @Test
    fun `MindfulPauseFlowContent keeps long app name header pill non-overlapping with top-right Still Point button`() {
        val eval = com.example.service.GateEvaluation(
            displayName = "Super Extraordinarily Long Application Name That Previously Overlapped",
            targetPackage = "com.example.very.long.app",
            targetDomain = "",
            mindfulPauseSeconds = 10,
            maxDailyOpens = 10,
            effectiveOpensToday = 4,
            individualLimitMinutes = 60,
            effectiveIndividualUsedMinutes = 15,
            remainingAllowedMinutes = 45,
            groupName = null,
            groupDailyLimitMinutes = 0,
            groupUsedMinutes = 0,
            blockReason = null,
            activeScheduleName = null,
            activeScheduleEndTime = null
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = eval,
                    appIcon = null,
                    topBarEndContent = {
                        com.example.service.GateOpenStillpointButton(onClick = {})
                    },
                    onResistAndClose = {},
                    onStartTimedSession = {}
                )
            }
        }
        composeRule.waitForIdle()

        val appPillBounds = composeRule.onNodeWithTag("gate_app_header_pill").getBoundsInRoot()
        val stillpointBtnBounds = composeRule.onNodeWithTag("gate_open_stillpoint_button").getBoundsInRoot()
        assertTrue(
            "Expected app pill right (${appPillBounds.right}) <= Still Point button left (${stillpointBtnBounds.left})",
            appPillBounds.right <= stillpointBtnBounds.left
        )
    }

    @Test
    fun `SingleAppPickerScreen renders under Frutiger Aero theme and SystemUI FGS stop dialog detection protects Still Point`() {
        val apps = (1..25).map { i ->
            InstalledAppInfo("com.test.app$i", "Test App $i")
        }
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.setContent {
                StillpointTheme(
                    themePresetId = com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
                    aeroAnimatedBubbles = true
                ) {
                    com.example.ui.screens.SingleAppPickerScreen(
                        installedApps = apps,
                        appsProvider = InstalledAppsProvider(context),
                        existingRulePackages = emptySet(),
                        onDismiss = {},
                        onSelectApp = {}
                    )
                }
            }
            composeRule.mainClock.advanceTimeBy(160L)
            composeRule.onNodeWithTag("single_picker_lazy").assertIsDisplayed()
            composeRule.onNodeWithTag("single_picker_lazy").performTouchInput { swipeUp() }
            composeRule.mainClock.advanceTimeBy(160L)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        // Verify SystemUI "Active apps -> Still Point [Stop]" FGS Task Manager detection
        assertTrue(
            StillpointAccessibilityService.isSystemUiStopStillpointDialogContent(
                texts = listOf("Active apps", "Still Point", "Active since 10:00 AM", "Stop"),
                viewIds = listOf("com.android.systemui:id/fgs_manager_app_item_stop_button")
            )
        )
        assertTrue(
            StillpointAccessibilityService.isSystemUiStopStillpointDialogContent(
                texts = listOf("1 app is active", "Still Point", "Stop"),
                viewIds = emptyList()
            )
        )
        // Normal notification drawer with Still Point's own ongoing notification MUST NOT trigger false dismissal
        assertFalse(
            StillpointAccessibilityService.isSystemUiStopStillpointDialogContent(
                texts = listOf("Still Point", "Deep Work Active", "25m remaining • Distractions shielded"),
                viewIds = listOf("com.android.systemui:id/notification_stack_scroller")
            )
        )
        // Stopping a different app in Active apps MUST NOT be blocked
        assertFalse(
            StillpointAccessibilityService.isSystemUiStopStillpointDialogContent(
                texts = listOf("Active apps", "Music Player", "Stop"),
                viewIds = listOf("com.android.systemui:id/fgs_manager_app_item_stop_button")
            )
        )
    }

    @Test
    fun `Backup v2 embeds grouped app limits under groups and exports individual app limits cleanly`() = runTest {
        val groupId = repo.saveGroupWithMembers(
            id = 0L,
            name = "Social Circle",
            dailyLimitMinutes = 40,
            colorArgb = 0xFF3366FFL,
            selectedApps = listOf(
                InstalledAppInfo("com.grouped.alpha", "Alpha"),
                InstalledAppInfo("com.grouped.beta", "Beta")
            ),
            selectedWebsiteIds = emptySet(),
            newDomains = listOf("feed.example.org"),
            allAppsExcept = false,
            excludedPackages = emptySet(),
            grayscaleEnabled = true,
            lockAfterDailyGoal = false,
            fixedSessionMinutes = 10,
            reopenCooldownMinutes = 15
        )
        assertTrue(groupId > 0L)

        // Add an individual standalone app limit (not in any group)
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.solo.puzzle",
                appName = "Solo Puzzle",
                groupId = null,
                individualLimitMinutes = 25,
                mindfulPauseSeconds = 8,
                fixedSessionMinutes = 5,
                reopenCooldownMinutes = 20
            )
        )
        repo.setFloatingTimerScale(1.25f)
        repo.setFloatingTimerOpacity(0.65f)

        val (json, summary) = repo.exportLimitsBackupJson()
        assertEquals(1, summary.groupCount)
        assertEquals(3, summary.appRuleCount)
        assertEquals(2, summary.groupedAppRuleCount)
        assertEquals(1, summary.individualAppRuleCount)

        // Inspect JSON structure directly to guarantee nested grouped apps AND individualAppRules exist
        val root = org.json.JSONObject(json)
        assertEquals(2, root.getInt("schemaVersion"))
        val groupsArr = root.getJSONArray("groups")
        assertEquals(1, groupsArr.length())
        val firstGroupJson = groupsArr.getJSONObject(0)
        assertEquals(2, firstGroupJson.getJSONArray("appRules").length())
        assertEquals(10, firstGroupJson.getInt("fixedSessionMinutes"))
        assertEquals(15, firstGroupJson.getInt("reopenCooldownMinutes"))
        val soloArr = root.getJSONArray("individualAppRules")
        assertEquals(1, soloArr.length())
        assertEquals("com.solo.puzzle", soloArr.getJSONObject(0).getString("packageName"))
        assertEquals(5, soloArr.getJSONObject(0).getInt("fixedSessionMinutes"))
        assertEquals(20, soloArr.getJSONObject(0).getInt("reopenCooldownMinutes"))

        // Wipe everything and restore
        db.stillpointDao().clearAllAppRules()
        db.stillpointDao().clearAllBlockedWebsites()
        db.stillpointDao().clearAllGroups()
        repo.setFloatingTimerScale(1.0f)
        repo.setFloatingTimerOpacity(0.96f)

        val restored = repo.restoreLimitsBackupJson(json)
        assertEquals(1, restored.groupCount)
        assertEquals(2, restored.groupedAppRuleCount)
        assertEquals(1, restored.individualAppRuleCount)

        val restoredGroup = db.stillpointDao().getGroupsOnce().single()
        assertEquals(10, restoredGroup.fixedSessionMinutes)
        assertEquals(15, restoredGroup.reopenCooldownMinutes)

        val alpha = requireNotNull(db.stillpointDao().getAppRule("com.grouped.alpha"))
        val beta = requireNotNull(db.stillpointDao().getAppRule("com.grouped.beta"))
        val solo = requireNotNull(db.stillpointDao().getAppRule("com.solo.puzzle"))
        assertEquals(restoredGroup.id, alpha.groupId)
        assertEquals(restoredGroup.id, beta.groupId)
        assertNull(solo.groupId)
        assertEquals(25, solo.individualLimitMinutes)
        assertEquals(5, solo.fixedSessionMinutes)
        assertEquals(20, solo.reopenCooldownMinutes)

        val restoredPrefs = prefs.getSettingsOnce()
        assertEquals(1.25f, restoredPrefs.floatingTimerScale, 0.01f)
        assertEquals(0.65f, restoredPrefs.floatingTimerOpacity, 0.01f)
    }

    @Test
    fun `Pause Grayscale disables black and white globally while keeping blocking limits enforced`() = runTest {
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.gray.blocked",
                appName = "Gray Blocked",
                isManuallyBlocked = true,
                grayscaleEnabled = true
            )
        )

        // Before pause: both grayscale and block are active
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.gray.blocked"))
        assertEquals(BlockReason.MANUALLY_BLOCKED, repo.evaluatePackage("com.gray.blocked")?.blockReason)

        // Pause grayscale for 15 minutes
        repo.pauseGrayscaleForMinutes(15)
        assertFalse(repo.shouldApplyGrayscaleForPackage("com.gray.blocked"))
        // Manual block MUST still be enforced!
        assertEquals(BlockReason.MANUALLY_BLOCKED, repo.evaluatePackage("com.gray.blocked")?.blockReason)

        // Resume grayscale immediately
        repo.resumeGrayscaleNow()
        assertTrue(repo.shouldApplyGrayscaleForPackage("com.gray.blocked"))
    }

    @Test
    fun `Preset session length and reopen cooldown enforce at repository and MindfulGateActivity UI`() = runTest {
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.cooldown.app",
                appName = "Cooldown App",
                individualLimitMinutes = 60,
                mindfulPauseSeconds = 0,
                fixedSessionMinutes = 7,
                reopenCooldownMinutes = 10
            )
        )

        val initialEval = requireNotNull(repo.evaluatePackage("com.cooldown.app"))
        assertEquals(7, initialEval.effectiveFixedSessionMinutes)
        assertEquals(10, initialEval.effectiveReopenCooldownMinutes)
        assertNull(initialEval.blockReason)

        // Arm reopen cooldown (simulating exiting a session)
        repo.armReopenCooldownForPackage("com.cooldown.app")
        val cooldownEval = requireNotNull(repo.evaluatePackage("com.cooldown.app"))
        assertEquals(BlockReason.REOPEN_COOLDOWN, cooldownEval.blockReason)
        assertTrue(cooldownEval.reopenCooldownRemainingSeconds > 0L)

        // Verify Preset Session Length UI hides duration picker and locks to preset
        var launchedMinutes = -1
        composeRule.setContent {
            StillpointTheme {
                com.example.service.MindfulPauseFlowContent(
                    evaluation = com.example.service.GateEvaluation(
                        displayName = "Cooldown App",
                        targetPackage = "com.cooldown.app",
                        targetDomain = "",
                        mindfulPauseSeconds = 0,
                        maxDailyOpens = 0,
                        effectiveOpensToday = 1,
                        individualLimitMinutes = 60,
                        effectiveIndividualUsedMinutes = 5,
                        remainingAllowedMinutes = 55,
                        groupName = null,
                        groupDailyLimitMinutes = 0,
                        groupUsedMinutes = 0,
                        blockReason = null,
                        activeScheduleName = null,
                        activeScheduleEndTime = null,
                        fixedSessionMinutes = 7
                    ),
                    appIcon = null,
                    onResistAndClose = {},
                    onStartTimedSession = { launchedMinutes = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_preset_session_card").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_preset_session_badge").assertExists()
        composeRule.onNodeWithTag("duration_chip_5").assertDoesNotExist()
        composeRule.onNodeWithTag("start_timed_session_button").performClick()
        composeRule.waitForIdle()
        assertEquals(7, launchedMinutes)
    }

    @Test
    fun `SettingsScreen nests Pause Grayscale inside Pause Blocks when used, hides redundant top buttons, and uses slider Reset buttons`() {
        var pausedGrayscaleMinutes = 0
        var lastScale = 1.25f
        var lastOpacity = 0.65f

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = StillpointUiState(
                        groups = listOf(
                            com.example.data.system.GroupWithUsage(
                                group = AppGroupEntity(
                                    id = 1L,
                                    name = "Social",
                                    dailyLimitMinutes = 30,
                                    colorArgb = 0xFF0077CC,
                                    grayscaleEnabled = true
                                ),
                                apps = emptyList(),
                                totalMinutesToday = 0
                            )
                        ),
                        settings = com.example.data.local.StillpointSettings(
                            floatingTimerPreferred = true,
                            floatingTimerScale = 1.25f,
                            floatingTimerOpacity = 0.65f
                        )
                    ),
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onPauseGrayscale = { pausedGrayscaleMinutes = it },
                    onResumeGrayscale = {},
                    onFloatingTimerScaleChange = { lastScale = it },
                    onFloatingTimerOpacityChange = { lastOpacity = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Pause All Blocks remains intact at top with Pause Grayscale nested inside when grayscale is used
        composeRule.onNodeWithTag("settings_pause_blocks_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_pause_blocks_button").assertExists()
        composeRule.onNodeWithTag("settings_pause_selective_button").assertExists()
        composeRule.onNodeWithTag("settings_pause_grayscale_section").assertExists()
        composeRule.onNodeWithTag("settings_pause_grayscale_button").assertExists()
        // Redundant top quick-glance Theme/Goal/Permissions row is removed
        composeRule.onNodeWithTag("settings_quick_glance_row").assertDoesNotExist()

        // Open Mindful Pause & Timers sub-page to verify overlay size & opacity reset controls + live preview
        scrollSettingsAndClick("settings_shade_timers")
        composeRule.onNodeWithTag("settings_subpage_timers").assertExists()
        scrollSettingsIntoView("settings_overlay_live_preview")
        composeRule.onNodeWithTag("settings_overlay_live_preview").assertExists()
        composeRule.onNodeWithTag("settings_overlay_size_preset_120").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_overlay_opacity_preset_70").assertDoesNotExist()
        scrollSettingsAndClick("settings_overlay_size_reset")
        assertEquals(com.example.data.local.StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE, lastScale, 0.01f)
        scrollSettingsAndClick("settings_overlay_opacity_reset")
        assertEquals(com.example.data.local.StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY, lastOpacity, 0.01f)

        // Verify MiniCircularTimerView actually updates its scale
        val miniView = com.example.service.MiniCircularTimerView(context)
        miniView.update(
            countdown = "05:00",
            progress = 0.5f,
            isWarning = false,
            accentColor = android.graphics.Color.GREEN,
            scale = 1.35f
        )
        assertEquals(1.35f, miniView.currentScale(), 0.01f)
        assertEquals(0, pausedGrayscaleMinutes)
    }

    @Test
    fun `Redesigned OnboardingScreen walks through features, theme picker, first limit setup, daily goal, and permissions`() {
        var selectedTheme = ""
        var savedGroupName = ""
        var savedAppsCount = 0
        var completed = false

        val fakeApps = listOf(
            InstalledAppInfo("com.example.social", "Social Hub"),
            InstalledAppInfo("com.example.video", "Video Stream")
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.OnboardingScreen(
                    permissions = com.example.ui.PermissionSnapshot(),
                    initialDailyGoalMinutes = 120,
                    onRefreshPermissions = {},
                    onRequestAccessibility = {},
                    onRequestBackgroundBattery = {},
                    onRequestUsageAccess = {},
                    onRequestNotifications = {},
                    onRequestOverlayPermission = {},
                    onUpdateDailyGoal = {},
                    onCompleteOnboarding = { completed = true },
                    installedApps = fakeApps,
                    onSelectThemePreset = { selectedTheme = it },
                    onSaveFirstGroup = { name, _, _, _, apps, onSaved ->
                        savedGroupName = name
                        savedAppsCount = apps.size
                        onSaved()
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Step 1: Features Tour
        composeRule.onNodeWithTag("onboarding_step_features").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        // Step 2: Live Theme Picker
        composeRule.onNodeWithTag("onboarding_step_theme").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_theme_preset_frutiger_aero").performClick()
        composeRule.waitForIdle()
        assertEquals(com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO, selectedTheme)
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        // Step 3: Set Up Your First Limit
        composeRule.onNodeWithTag("onboarding_step_first_limit").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_app_option_com.example.social").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_save_first_limit_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Social & Feeds", savedGroupName)
        assertEquals(1, savedAppsCount)
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        // Step 4: Daily Goal
        composeRule.onNodeWithTag("onboarding_step_goal").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_goal_dial_button").assertExists()
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()

        // Step 5: Permissions & Finish
        composeRule.onNodeWithTag("onboarding_step_permissions").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_accessibility_button").assertExists()
        composeRule.onNodeWithTag("onboarding_finish_button").performClick()
        composeRule.waitForIdle()
        assertTrue(completed)
    }

    @Test
    fun `Pause Grayscale stays hidden when unused and appears inside Pause Blocks when grayscale schedule exists`() {
        val noGrayscaleState = StillpointUiState(hasLoadedPrefs = true)
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = noGrayscaleState,
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_pause_blocks_card").assertExists()
        composeRule.onNodeWithTag("settings_pause_grayscale_section").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_pause_grayscale_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_quick_glance_row").assertDoesNotExist()
    }

    @Test
    fun `Presence check supports custom interval in logic, PreferencesRepository, and SettingsScreen`() = runTest {
        assertFalse(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = true, totalPauseSeconds = 20, intervalSeconds = 20))
        assertTrue(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = true, totalPauseSeconds = 21, intervalSeconds = 20))
        assertTrue(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = true, totalPauseSeconds = 8, intervalSeconds = 5))
        assertFalse(com.example.service.shouldRunMindfulPresenceCheck(presenceCheckEnabled = false, totalPauseSeconds = 30, intervalSeconds = 5))

        prefs.setMindfulPausePresenceCheckIntervalSeconds(25)
        assertEquals(25, prefs.getSettingsOnce().mindfulPausePresenceCheckIntervalSeconds)
        prefs.setMindfulPausePresenceCheckIntervalSeconds(1)
        assertEquals(5, prefs.getSettingsOnce().mindfulPausePresenceCheckIntervalSeconds)
        prefs.setMindfulPausePresenceCheckIntervalSeconds(120)
        assertEquals(60, prefs.getSettingsOnce().mindfulPausePresenceCheckIntervalSeconds)

        var updatedInterval = 0
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = StillpointUiState(
                        hasLoadedPrefs = true,
                        settings = com.example.data.local.StillpointSettings(
                            mindfulPauseGloballyEnabled = true,
                            mindfulPausePresenceCheckEnabled = true,
                            mindfulPausePresenceCheckIntervalSeconds = 15
                        )
                    ),
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onUpdatePresenceCheckIntervalSeconds = { updatedInterval = it }
                )
            }
        }
        composeRule.waitForIdle()

        scrollSettingsAndClick("settings_shade_timers")
        scrollSettingsIntoView("settings_presence_check_interval_row")
        composeRule.onNodeWithTag("settings_presence_check_interval_value", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("15s", useUnmergedTree = true).assertExists()
        scrollSettingsAndClick("settings_presence_check_interval_row")
        composeRule.onNodeWithTag("dial_confirm_button").assertExists()
        composeRule.onNodeWithTag("dial_increment_button").performClick()
        composeRule.onNodeWithTag("dial_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(16, updatedInterval)
    }

    @Test
    fun `Reset All Settings and Delete All Limits work independently in repository and Backup sub-page`() = runTest {
        prefs.setThemePreset(com.example.data.local.StillpointSettings.THEME_PRESET_FRUTIGER_AERO)
        prefs.setDailyGoalMinutes(180)
        prefs.setMindfulPausePresenceCheckIntervalSeconds(25)
        prefs.setFloatingTimerScale(1.30f)
        prefs.setFloatingTimerOpacity(0.55f)
        val groupId = repo.createOrUpdateGroup(
            AppGroupEntity(
                name = "Social",
                dailyLimitMinutes = 30,
                grayscaleEnabled = true,
                colorArgb = 0xFF0077CC
            )
        )
        repo.upsertAppRule(
            AppRuleEntity(
                packageName = "com.example.solo",
                appName = "Solo",
                individualLimitMinutes = 20,
                grayscaleEnabled = true
            )
        )
        repo.saveSchedule(
            BlockingScheduleEntity(
                name = "Evening Grayscale",
                startMinutesOfDay = 20 * 60,
                endMinutesOfDay = 23 * 60,
                daysOfWeekMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                mode = BlockingScheduleEntity.MODE_FULL_BLOCK,
                targetGroupIdsCsv = groupId.toString(),
                isEnabled = true
            )
        )

        // Reset All Settings restores defaults while keeping all limits intact
        repo.resetAllSettingsToDefaults()
        val resetSettings = prefs.getSettingsOnce()
        assertEquals(com.example.data.local.StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM, resetSettings.themePreset)
        assertEquals(120, resetSettings.dailyGoalMinutes)
        assertEquals(com.example.data.local.StillpointSettings.DEFAULT_PRESENCE_CHECK_INTERVAL_SECONDS, resetSettings.mindfulPausePresenceCheckIntervalSeconds)
        assertEquals(com.example.data.local.StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE, resetSettings.floatingTimerScale, 0.01f)
        assertEquals(com.example.data.local.StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY, resetSettings.floatingTimerOpacity, 0.01f)
        assertEquals(1, db.stillpointDao().getGroupsOnce().size)
        assertNotNull(db.stillpointDao().getAppRule("com.example.solo"))
        assertEquals(1, db.stillpointDao().getSchedulesOnce().size)

        // Delete All Limits removes every limit without wiping custom settings
        prefs.setDailyGoalMinutes(95)
        repo.deleteAllLimits()
        assertTrue(db.stillpointDao().getGroupsOnce().isEmpty())
        assertNull(db.stillpointDao().getAppRule("com.example.solo"))
        assertTrue(db.stillpointDao().getAllBlockedWebsitesOnce().isEmpty())
        assertTrue(db.stillpointDao().getSchedulesOnce().isEmpty())
        assertEquals(95, prefs.getSettingsOnce().dailyGoalMinutes)

        // Verify confirmation dialogs & navigation in Settings Backup sub-page
        var resetClicked = false
        var deleteClicked = false
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = StillpointUiState(hasLoadedPrefs = true),
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onResetAllSettings = { resetClicked = true },
                    onDeleteAllLimits = { deleteClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        scrollSettingsAndClick("settings_shade_backup")
        composeRule.onNodeWithTag("settings_subpage_backup").assertExists()
        scrollSettingsIntoView("settings_reset_delete_section")

        scrollSettingsAndClick("settings_reset_all_settings_button")
        composeRule.onNodeWithTag("reset_settings_confirm_dialog").assertExists()
        composeRule.onNodeWithTag("reset_settings_confirm_button").performClick()
        composeRule.waitForIdle()
        assertTrue(resetClicked)

        scrollSettingsAndClick("settings_delete_all_limits_button")
        composeRule.onNodeWithTag("delete_all_limits_confirm_dialog").assertExists()
        composeRule.onNodeWithTag("delete_all_limits_confirm_button").performClick()
        composeRule.waitForIdle()
        assertTrue(deleteClicked)

        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_pause_blocks_card").assertExists()
    }

    @Test
    fun `CircularDialPickerDialog zero label renders cleanly alongside steppers`() {
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.components.CircularDialPickerDialog(
                    config = com.example.ui.components.DialPickerConfig(
                        title = "Mindful Pause",
                        subtitle = "Choose delay before opening",
                        initialValue = 0,
                        minValue = 0,
                        maxValue = 120,
                        step = 5,
                        unitSuffix = "s",
                        zeroLabel = "No Pause (0s)",
                        valueFormatter = { v -> if (v == 0) "No Pause (0s)" else "${v}s" }
                    ),
                    onDismiss = {},
                    onConfirm = {}
                )
            }
        }
        composeRule.waitForIdle()

        val readoutNode = composeRule.onNodeWithTag("dial_readout_text", useUnmergedTree = true)
            .assertExists()
            .fetchSemanticsNode()
        assertEquals(
            "No Pause (0s)",
            readoutNode.config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        )
        val decBounds = composeRule.onNodeWithTag("dial_decrement_button").assertExists().fetchSemanticsNode().boundsInRoot
        val incBounds = composeRule.onNodeWithTag("dial_increment_button").assertExists().fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("dial_unlimited_chip").assertExists()
        assertTrue(
            "Expected zero readout centered between - and + buttons without clipping, readout=${readoutNode.boundsInRoot}, dec=$decBounds, inc=$incBounds",
            readoutNode.boundsInRoot.width > 0f &&
                readoutNode.boundsInRoot.left >= decBounds.right - 2f &&
                readoutNode.boundsInRoot.right <= incBounds.left + 2f
        )
    }

    @Test
    fun `ScheduleRuleEditorDialog places all seven weekday buttons on one non-wrapping row`() {
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.ScheduleRuleEditorDialog(
                    initialRule = com.example.data.local.ScheduleTimeRule(
                        mode = com.example.data.local.ScheduleRuleMode.FULL_BLOCK,
                        daysMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                        startMinutesOfDay = 9 * 60,
                        endMinutesOfDay = 17 * 60
                    ),
                    isNew = true,
                    hasWriteSecureSettings = true,
                    onDismiss = {},
                    onSave = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("rule_days_row").assertExists()
        val dayIndices = (0..6).toList()
        val tops = dayIndices.map { idx ->
            composeRule.onNodeWithTag("rule_day_$idx").fetchSemanticsNode().boundsInRoot.top
        }
        val minTop = tops.min()
        val maxTop = tops.max()
        assertTrue("Expected all 7 weekdays on one row, got tops=$tops", (maxTop - minTop) <= 2f)
    }

    @Test
    fun `Group grayscale hides individual Enable Grayscale switch inside AppRuleSetupScreen`() {
        val grayGroup = AppGroupEntity(
            id = 88L,
            name = "Grayscale Group",
            dailyLimitMinutes = 30,
            grayscaleEnabled = true,
            colorArgb = 0xFF446688
        )

        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.AppRuleSetupScreen(
                    appName = "Feed App",
                    packageName = "com.feed.app",
                    groups = listOf(grayGroup),
                    initialGroupId = 88L,
                    initialLimitMinutes = 30,
                    initialPauseSeconds = 10,
                    initialMaxOpens = 5,
                    initialManuallyBlocked = false,
                    initialGrayscaleEnabled = false,
                    initialGrayscaleExemptFromGroup = false,
                    isExisting = true,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRemove = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_disable_group_grayscale_card").performScrollTo().assertExists()
        composeRule.onNodeWithTag("app_setup_grayscale_switch").assertDoesNotExist()
    }

    @Test
    fun `WebsiteRuleSetupScreen hides Enable Grayscale switch when assigned group has grayscale and supports seconds cooldown`() {
        val grayGroup = AppGroupEntity(
            id = 89L,
            name = "Grayscale Web Group",
            dailyLimitMinutes = 30,
            grayscaleEnabled = true,
            colorArgb = 0xFF446688
        )
        var savedCooldownSec = -1
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.WebsiteRuleSetupScreen(
                    initialSite = com.example.data.local.BlockedWebsiteEntity(
                        id = 12L,
                        domain = "news.example.com",
                        groupId = 89L,
                        individualLimitMinutes = 20,
                        reopenCooldownSeconds = 30
                    ),
                    initialGroupId = 89L,
                    groups = listOf(grayGroup),
                    onDismiss = {},
                    onSaveWebsiteRule = { _, _, _, _, _, _, _, _, _, cooldownSec ->
                        savedCooldownSec = cooldownSec
                    },
                    onDeleteWebsite = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("website_setup_grayscale_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("website_cooldown_section").performScrollTo().assertExists()
        val top0 = composeRule.onNodeWithTag("website_cooldown_section_chip_0").fetchSemanticsNode().boundsInRoot.top
        val top15 = composeRule.onNodeWithTag("website_cooldown_section_chip_15").fetchSemanticsNode().boundsInRoot.top
        val top30 = composeRule.onNodeWithTag("website_cooldown_section_chip_30").fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Expected cooldown chips on one row, tops=($top0,$top15,$top30)",
            kotlin.math.abs(top0 - top15) <= 2f && kotlin.math.abs(top15 - top30) <= 2f
        )

        composeRule.onNodeWithTag("website_cooldown_section_chip_15").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_website_dialog_button").performClick()
        composeRule.waitForIdle()
        assertEquals(15, savedCooldownSec)
    }

    @Test
    fun `Reopen cooldown works in seconds for both apps and websites including backup round-trip`() = runTest {
        assertEquals("Off", DateUtils.formatCooldownSeconds(0))
        assertEquals("30s", DateUtils.formatCooldownSeconds(30))
        assertEquals("1m 30s", DateUtils.formatCooldownSeconds(90))
        assertEquals("5m", DateUtils.formatCooldownSeconds(300))

        repo.saveWebsiteRule(
            rawDomain = "video.example.com",
            groupId = null,
            individualLimitMinutes = 30,
            mindfulPauseSeconds = 5,
            maxDailyOpens = 0,
            isManuallyBlocked = false,
            grayscaleEnabled = false,
            reopenCooldownSeconds = 45
        )
        val now = System.currentTimeMillis()
        val armedUntil = repo.armReopenCooldownForWebsite("video.example.com", nowMillis = now)
        assertEquals(now + 45_000L, armedUntil)

        val blockedEval = repo.evaluateWebsite("video.example.com")
        assertNotNull(blockedEval)
        assertEquals(com.example.data.system.BlockReason.REOPEN_COOLDOWN, blockedEval!!.blockReason)
        assertTrue(
            "Expected active cooldown remaining seconds > 0, got ${blockedEval.reopenCooldownRemainingSeconds}",
            blockedEval.reopenCooldownRemainingSeconds in 1L..45L
        )
        assertEquals(45, blockedEval.effectiveReopenCooldownSeconds)

        db.stillpointDao().setWebsiteReopenCooldownUntil("video.example.com", now - 1_000L)
        val clearEval = repo.evaluateWebsite("video.example.com")
        assertNotNull(clearEval)
        assertNotEquals(com.example.data.system.BlockReason.REOPEN_COOLDOWN, clearEval!!.blockReason)

        val (backupJson, _) = repo.exportLimitsBackupJson()
        repo.deleteAllLimits()
        assertTrue(db.stillpointDao().getAllBlockedWebsitesOnce().isEmpty())
        repo.restoreLimitsBackupJson(backupJson)
        val restoredSite = db.stillpointDao().getBlockedWebsiteByDomain("video.example.com")
        assertNotNull(restoredSite)
        assertEquals(45, restoredSite!!.reopenCooldownSeconds)
    }

    @Test
    fun `PauseBlocksFrictionDialog uses consistent PasscodeUnlockOverlay keypad when passcode is required`() {
        val salt = com.example.data.local.PasscodeHasher.generateSalt()
        val hash = com.example.data.local.PasscodeHasher.hashPasscode("2580", salt)
        var passed = false
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.components.PauseBlocksFrictionDialog(
                    difficulty = com.example.data.local.StillpointSettings.PAUSE_DIFFICULTY_STRICT,
                    isPasscodeRequired = true,
                    expectedPinLength = 4,
                    requireWait = false,
                    requirePhrase = false,
                    requirePasscode = true,
                    onVerifyPasscode = { pin -> com.example.data.local.PasscodeHasher.verifyPasscode(pin, salt, hash) },
                    onPassed = { passed = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_lock_screen").assertExists()
        composeRule.onNodeWithTag("pause_friction_pin_input").assertDoesNotExist()

        "2580".forEach { d ->
            composeRule.onNodeWithTag("settings_pin_digit_$d").performScrollTo().performClick()
        }
        composeRule.waitForIdle()
        assertTrue("Expected PauseBlocksFrictionDialog keypad to unlock and call onPassed", passed)
    }

    @Test
    fun `Settings passcode gates Pause Grayscale behind PasscodeUnlockOverlay before duration picker`() {
        val salt = com.example.data.local.PasscodeHasher.generateSalt()
        val hash = com.example.data.local.PasscodeHasher.hashPasscode("1357", salt)
        val grayGroup = AppGroupEntity(
            id = 42L,
            name = "Gray Group",
            dailyLimitMinutes = 30,
            grayscaleEnabled = true,
            colorArgb = 0xFF336699
        )
        var pausedGrayscaleMinutes = 0
        composeRule.setContent {
            StillpointTheme {
                com.example.ui.screens.SettingsScreen(
                    uiState = StillpointUiState(
                        hasLoadedPrefs = true,
                        groups = listOf(
                            com.example.data.system.GroupWithUsage(
                                group = grayGroup,
                                apps = emptyList(),
                                totalMinutesToday = 0
                            )
                        ),
                        settings = com.example.data.local.StillpointSettings(
                            settingsPasscodeHash = hash,
                            settingsPasscodeSalt = salt,
                            settingsPasscodeLength = 4
                        )
                    ),
                    onOpenPermissionsSetup = {},
                    onPauseAllBlocks = {},
                    onResumeAllBlocks = {},
                    onPauseGrayscale = { pausedGrayscaleMinutes = it },
                    onToggleFloatingTimer = {},
                    onUpdateDailyGoal = {},
                    onReplayOnboarding = {},
                    onVerifySettingsPasscode = { pin ->
                        com.example.data.local.PasscodeHasher.verifyPasscode(pin, salt, hash)
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_pause_grayscale_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lock_screen").assertExists()
        composeRule.onNodeWithTag("dial_confirm_button").assertDoesNotExist()

        "1357".forEach { d ->
            composeRule.onNodeWithTag("settings_pin_digit_$d").performScrollTo().performClick()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dial_confirm_button").assertExists().performClick()
        composeRule.waitForIdle()
        assertEquals(15, pausedGrayscaleMinutes)
    }
}
