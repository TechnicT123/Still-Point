package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "stillpoint_prefs")

data class ActiveSessionPrefs(
    val packageName: String = "",
    val appName: String = "",
    val startedAtMillis: Long = 0L,
    val endsAtMillis: Long = 0L,
    val plannedMinutes: Int = 0,
    val sessionLogId: Long = 0L,
    val targetDomain: String = ""
) {
    val isActive: Boolean
        get() = packageName.isNotEmpty() && endsAtMillis > System.currentTimeMillis()

    val isWebsiteSession: Boolean
        get() = targetDomain.isNotEmpty()
}

data class FocusModePrefs(
    val label: String = "Focus Mode",
    val startedAtMillis: Long = 0L,
    val endsAtMillis: Long = 0L,
    val durationMinutes: Int = 0,
    val blockedPackages: Set<String> = emptySet(),
    val blockedDomains: Set<String> = emptySet(),
    val blockedGroupIds: Set<Long> = emptySet(),
    val timerMode: String = FocusPresetEntity.TIMER_MODE_FIXED,
    val isBreakPhase: Boolean = false,
    val currentCycle: Int = 1,
    val totalCycles: Int = 1,
    val pomodoroWorkMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
    val isIndefinite: Boolean = false
) {
    fun isActiveAt(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return if (isIndefinite && !isPomodoro) {
            startedAtMillis > 0L
        } else {
            endsAtMillis > nowMillis
        }
    }

    val isActive: Boolean
        get() = isActiveAt()

    val isBlockingEnforcedNow: Boolean
        get() = isActive && !isBreakPhase

    val isPomodoro: Boolean
        get() = timerMode == FocusPresetEntity.TIMER_MODE_POMODORO
}

data class StillpointSettings(
    val dailyGoalMinutes: Int = 120,
    val shieldMonitoringEnabled: Boolean = true,
    val blocksPausedStartedAtMillis: Long = 0L,
    val blocksPausedUntilMillis: Long = 0L,
    val grayscalePausedStartedAtMillis: Long = 0L,
    val grayscalePausedUntilMillis: Long = 0L,
    val floatingTimerPreferred: Boolean = true,
    val compactTimerOverlay: Boolean = false,
    val floatingTimerScale: Float = DEFAULT_FLOATING_TIMER_SCALE,
    val floatingTimerOpacity: Float = DEFAULT_FLOATING_TIMER_OPACITY,
    val mindfulPauseGloballyEnabled: Boolean = true,
    val mindfulPauseVisualStyle: String = MINDFUL_PAUSE_STYLE_PULSING_RING,
    val mindfulPausePresenceCheckEnabled: Boolean = false,
    val mindfulPausePresenceCheckIntervalSeconds: Int = DEFAULT_PRESENCE_CHECK_INTERVAL_SECONDS,
    val defaultMindfulSessionMinutes: Int = DEFAULT_MINDFUL_SESSION_MINUTES,
    val mindfulPauseShowOpens: Boolean = true,
    val mindfulPauseShowTimeRemaining: Boolean = true,
    val mindfulPauseShowTotalScreenTime: Boolean = true,
    val pausedAppsUntilMillis: Map<String, Long> = emptyMap(),
    val pausedGroupsUntilMillis: Map<Long, Long> = emptyMap(),
    val themePreset: String = THEME_PRESET_DYNAMIC_SYSTEM,
    val themeDarkMode: String = THEME_DARK_MODE_SYSTEM,
    val customAccentColorArgb: Long = 0L,
    val animationSpeed: String = ANIMATION_SPEED_NORMAL,
    val animationSpeedMultiplier: Float = DEFAULT_ANIMATION_SPEED_MULTIPLIER,
    val aeroAnimatedBubbles: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val allAppsExceptMode: Boolean = false,
    val excludedPackages: Set<String> = emptySet(),
    val autoGuardDefaultGroupId: Long? = null,
    val settingsPasscodeHash: String = "",
    val settingsPasscodeSalt: String = "",
    val settingsPasscodeLength: Int = 0,
    val pauseBlocksDifficulty: String = PAUSE_DIFFICULTY_EASY,
    val pauseBlocksDisabled: Boolean = false,
    val pauseRequireWait: Boolean = false,
    val pauseRequirePhrase: Boolean = false,
    val pauseRequirePasscode: Boolean = false,
    val pauseWaitSeconds: Int = DEFAULT_PAUSE_WAIT_SECONDS,
    val pauseCustomPhrase: String = "",
    val ignoredOverviewPackages: Set<String> = emptySet()
) {
    fun isBlocksPausedAt(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return blocksPausedUntilMillis > nowMillis
    }

    fun isGrayscalePausedAt(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return grayscalePausedUntilMillis > nowMillis
    }

    fun grayscalePausedRemainingSecondsAt(nowMillis: Long = System.currentTimeMillis()): Long {
        return if (grayscalePausedUntilMillis > nowMillis) {
            ((grayscalePausedUntilMillis - nowMillis) + 999L) / 1000L
        } else {
            0L
        }
    }

    fun isAppPausedAt(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isBlocksPausedAt(nowMillis)) return true
        return (pausedAppsUntilMillis[packageName] ?: 0L) > nowMillis
    }

    fun isGroupPausedAt(groupId: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isBlocksPausedAt(nowMillis)) return true
        if (groupId == null) return false
        return (pausedGroupsUntilMillis[groupId] ?: 0L) > nowMillis
    }

    fun isAppOrGroupPausedAt(
        packageName: String,
        groupId: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return isAppPausedAt(packageName, nowMillis) || isGroupPausedAt(groupId, nowMillis)
    }

    fun appPausedRemainingSecondsAt(packageName: String, nowMillis: Long = System.currentTimeMillis()): Long {
        val until = pausedAppsUntilMillis[packageName] ?: 0L
        return if (until > nowMillis) ((until - nowMillis) + 999L) / 1000L else 0L
    }

    fun groupPausedRemainingSecondsAt(groupId: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val until = pausedGroupsUntilMillis[groupId] ?: 0L
        return if (until > nowMillis) ((until - nowMillis) + 999L) / 1000L else 0L
    }

    fun activePausedAppsAt(nowMillis: Long = System.currentTimeMillis()): Map<String, Long> {
        return pausedAppsUntilMillis.filterValues { it > nowMillis }
    }

    fun activePausedGroupsAt(nowMillis: Long = System.currentTimeMillis()): Map<Long, Long> {
        return pausedGroupsUntilMillis.filterValues { it > nowMillis }
    }

    val isSettingsPasscodeEnabled: Boolean
        get() = settingsPasscodeHash.isNotEmpty() && settingsPasscodeSalt.isNotEmpty()

    val isPauseBlocksDisabled: Boolean
        get() = pauseBlocksDisabled || pauseBlocksDifficulty == PAUSE_DIFFICULTY_DISABLED

    val effectivePauseRequireWait: Boolean
        get() = pauseRequireWait || pauseBlocksDifficulty in setOf(
            PAUSE_DIFFICULTY_WAIT,
            PAUSE_DIFFICULTY_PHRASE,
            PAUSE_DIFFICULTY_STRICT
        )

    val effectivePauseRequirePhrase: Boolean
        get() = pauseRequirePhrase || pauseBlocksDifficulty in setOf(
            PAUSE_DIFFICULTY_PHRASE,
            PAUSE_DIFFICULTY_STRICT
        )

    val effectivePauseRequirePasscode: Boolean
        get() = isSettingsPasscodeEnabled && (
            pauseRequirePasscode || pauseBlocksDifficulty == PAUSE_DIFFICULTY_STRICT
        )

    val hasAnyPauseFriction: Boolean
        get() = !isPauseBlocksDisabled && (
            effectivePauseRequireWait || effectivePauseRequirePhrase || effectivePauseRequirePasscode
        )

    companion object {
        const val MINDFUL_PAUSE_STYLE_PULSING_RING = "pulsing_ring"
        const val MINDFUL_PAUSE_STYLE_COUNTDOWN_TIMER = "countdown_timer"
        const val PAUSE_STYLE_PULSING_RING = MINDFUL_PAUSE_STYLE_PULSING_RING
        const val PAUSE_STYLE_COUNTDOWN_TIMER = MINDFUL_PAUSE_STYLE_COUNTDOWN_TIMER

        const val THEME_PRESET_ORGANIC_SAGE = "organic_sage"
        const val THEME_PRESET_FRUTIGER_AERO = "frutiger_aero"
        const val THEME_PRESET_MIDNIGHT_AURORA = "midnight_aurora"
        const val THEME_PRESET_SUNSET_CLAY = "sunset_clay"
        const val THEME_PRESET_DYNAMIC_SYSTEM = "dynamic_system"

        const val THEME_DARK_MODE_SYSTEM = "system"
        const val THEME_DARK_MODE_LIGHT = "light"
        const val THEME_DARK_MODE_DARK = "dark"

        const val ANIMATION_SPEED_OFF = "off"
        const val ANIMATION_SPEED_FAST = "fast"
        const val ANIMATION_SPEED_NORMAL = "normal"
        const val ANIMATION_SPEED_RELAXED = "relaxed"

        const val MIN_ANIMATION_SPEED_MULTIPLIER = 0.25f
        const val MAX_ANIMATION_SPEED_MULTIPLIER = 3.0f
        const val DEFAULT_ANIMATION_SPEED_MULTIPLIER = 1.0f

        const val PAUSE_DIFFICULTY_EASY = "easy"
        const val PAUSE_DIFFICULTY_WAIT = "wait"
        const val PAUSE_DIFFICULTY_PHRASE = "phrase"
        const val PAUSE_DIFFICULTY_STRICT = "strict"
        const val PAUSE_DIFFICULTY_DISABLED = "disabled"

        const val DEFAULT_PAUSE_WAIT_SECONDS = 20
        const val MIN_PAUSE_WAIT_SECONDS = 5
        const val MAX_PAUSE_WAIT_SECONDS = 300

        const val DEFAULT_MINDFUL_SESSION_MINUTES = 10
        const val MIN_MINDFUL_SESSION_MINUTES = 1
        const val MAX_MINDFUL_SESSION_MINUTES = 60

        const val DEFAULT_PRESENCE_CHECK_INTERVAL_SECONDS = 10
        const val MIN_PRESENCE_CHECK_INTERVAL_SECONDS = 5
        const val MAX_PRESENCE_CHECK_INTERVAL_SECONDS = 60

        const val MIN_FLOATING_TIMER_SCALE = 0.75f
        const val MAX_FLOATING_TIMER_SCALE = 1.45f
        const val DEFAULT_FLOATING_TIMER_SCALE = 1.0f

        const val MIN_FLOATING_TIMER_OPACITY = 0.30f
        const val MAX_FLOATING_TIMER_OPACITY = 1.0f
        const val DEFAULT_FLOATING_TIMER_OPACITY = 0.95f
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val SHIELD_MONITORING_ENABLED = booleanPreferencesKey("shield_monitoring_enabled")
        val BLOCKS_PAUSED_STARTED_AT = longPreferencesKey("blocks_paused_started_at")
        val BLOCKS_PAUSED_UNTIL = longPreferencesKey("blocks_paused_until")
        val GRAYSCALE_PAUSED_STARTED_AT = longPreferencesKey("grayscale_paused_started_at")
        val GRAYSCALE_PAUSED_UNTIL = longPreferencesKey("grayscale_paused_until")
        val FLOATING_TIMER_PREFERRED = booleanPreferencesKey("floating_timer_preferred")
        val COMPACT_TIMER_OVERLAY = booleanPreferencesKey("compact_timer_overlay")
        val FLOATING_TIMER_SCALE = floatPreferencesKey("floating_timer_scale")
        val FLOATING_TIMER_OPACITY = floatPreferencesKey("floating_timer_opacity")
        val MINDFUL_PAUSE_GLOBALLY_ENABLED = booleanPreferencesKey("mindful_pause_globally_enabled")
        val MINDFUL_PAUSE_VISUAL_STYLE = stringPreferencesKey("mindful_pause_visual_style")
        val MINDFUL_PAUSE_PRESENCE_CHECK_ENABLED = booleanPreferencesKey("mindful_pause_presence_check_enabled")
        val MINDFUL_PAUSE_PRESENCE_CHECK_INTERVAL_SECONDS = intPreferencesKey("mindful_pause_presence_check_interval_seconds")
        val DEFAULT_MINDFUL_SESSION_MINUTES = intPreferencesKey("default_mindful_session_minutes")
        val MINDFUL_PAUSE_SHOW_OPENS = booleanPreferencesKey("mindful_pause_show_opens")
        val MINDFUL_PAUSE_SHOW_TIME_REMAINING = booleanPreferencesKey("mindful_pause_show_time_remaining")
        val MINDFUL_PAUSE_SHOW_TOTAL_SCREEN_TIME = booleanPreferencesKey("mindful_pause_show_total_screen_time")
        val PAUSED_APPS_UNTIL_ENTRIES = stringSetPreferencesKey("paused_apps_until_entries")
        val PAUSED_GROUPS_UNTIL_ENTRIES = stringSetPreferencesKey("paused_groups_until_entries")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val THEME_DARK_MODE = stringPreferencesKey("theme_dark_mode")
        val CUSTOM_ACCENT_COLOR_ARGB = longPreferencesKey("custom_accent_color_argb")
        val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        val ANIMATION_SPEED_MULTIPLIER = floatPreferencesKey("animation_speed_multiplier")
        val AERO_ANIMATED_BUBBLES = booleanPreferencesKey("aero_animated_bubbles")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val ALL_APPS_EXCEPT_MODE = booleanPreferencesKey("all_apps_except_mode")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
        val AUTO_GUARD_GROUP_ID = longPreferencesKey("auto_guard_group_id")
        val LAST_RESET_DATE = stringPreferencesKey("last_reset_date")
        val SETTINGS_PASSCODE_HASH = stringPreferencesKey("settings_passcode_hash")
        val SETTINGS_PASSCODE_SALT = stringPreferencesKey("settings_passcode_salt")
        val SETTINGS_PASSCODE_LENGTH = intPreferencesKey("settings_passcode_length")
        val PAUSE_BLOCKS_DIFFICULTY = stringPreferencesKey("pause_blocks_difficulty")
        val PAUSE_BLOCKS_DISABLED = booleanPreferencesKey("pause_blocks_disabled")
        val PAUSE_REQUIRE_WAIT = booleanPreferencesKey("pause_require_wait")
        val PAUSE_REQUIRE_PHRASE = booleanPreferencesKey("pause_require_phrase")
        val PAUSE_REQUIRE_PASSCODE = booleanPreferencesKey("pause_require_passcode")
        val PAUSE_WAIT_SECONDS = intPreferencesKey("pause_wait_seconds")
        val PAUSE_CUSTOM_PHRASE = stringPreferencesKey("pause_custom_phrase")
        val IGNORED_OVERVIEW_PACKAGES = stringSetPreferencesKey("ignored_overview_packages")

        val ACTIVE_PKG = stringPreferencesKey("active_session_pkg")
        val ACTIVE_NAME = stringPreferencesKey("active_session_name")
        val ACTIVE_START = longPreferencesKey("active_session_start")
        val ACTIVE_END = longPreferencesKey("active_session_end")
        val ACTIVE_MINUTES = intPreferencesKey("active_session_minutes")
        val ACTIVE_LOG_ID = longPreferencesKey("active_session_log_id")
        val ACTIVE_DOMAIN = stringPreferencesKey("active_session_domain")

        val FOCUS_LABEL = stringPreferencesKey("focus_mode_label")
        val FOCUS_START = longPreferencesKey("focus_mode_start")
        val FOCUS_END = longPreferencesKey("focus_mode_end")
        val FOCUS_DURATION = intPreferencesKey("focus_mode_duration")
        val FOCUS_PACKAGES = stringSetPreferencesKey("focus_mode_packages")
        val FOCUS_DOMAINS = stringSetPreferencesKey("focus_mode_domains")
        val FOCUS_GROUP_IDS = stringSetPreferencesKey("focus_mode_group_ids")
        val FOCUS_TIMER_MODE = stringPreferencesKey("focus_mode_timer_mode")
        val FOCUS_IS_BREAK = booleanPreferencesKey("focus_mode_is_break")
        val FOCUS_CURRENT_CYCLE = intPreferencesKey("focus_mode_current_cycle")
        val FOCUS_TOTAL_CYCLES = intPreferencesKey("focus_mode_total_cycles")
        val FOCUS_POMO_WORK = intPreferencesKey("focus_mode_pomo_work")
        val FOCUS_POMO_BREAK = intPreferencesKey("focus_mode_pomo_break")
        val FOCUS_IS_INDEFINITE = booleanPreferencesKey("focus_mode_is_indefinite")
        val HAS_SEEDED_FOCUS_PRESETS = booleanPreferencesKey("has_seeded_focus_presets")
    }

    val settingsFlow: Flow<StillpointSettings> = context.dataStore.data.map { prefs ->
        val rawGroupId = prefs[Keys.AUTO_GUARD_GROUP_ID] ?: -1L
        val legacySpeed = prefs[Keys.ANIMATION_SPEED] ?: StillpointSettings.ANIMATION_SPEED_NORMAL
        val resolvedMultiplier = (prefs[Keys.ANIMATION_SPEED_MULTIPLIER] ?: when (legacySpeed) {
            StillpointSettings.ANIMATION_SPEED_FAST -> 1.75f
            StillpointSettings.ANIMATION_SPEED_RELAXED -> 0.6f
            StillpointSettings.ANIMATION_SPEED_OFF -> 0.25f
            else -> StillpointSettings.DEFAULT_ANIMATION_SPEED_MULTIPLIER
        }).coerceIn(
            StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
            StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
        )
        val legacyDifficulty = prefs[Keys.PAUSE_BLOCKS_DIFFICULTY] ?: StillpointSettings.PAUSE_DIFFICULTY_EASY
        val resolvedDisabled = prefs[Keys.PAUSE_BLOCKS_DISABLED]
            ?: (legacyDifficulty == StillpointSettings.PAUSE_DIFFICULTY_DISABLED)
        val resolvedRequireWait = prefs[Keys.PAUSE_REQUIRE_WAIT]
            ?: (legacyDifficulty in setOf(
                StillpointSettings.PAUSE_DIFFICULTY_WAIT,
                StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
                StillpointSettings.PAUSE_DIFFICULTY_STRICT
            ))
        val resolvedRequirePhrase = prefs[Keys.PAUSE_REQUIRE_PHRASE]
            ?: (legacyDifficulty in setOf(
                StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
                StillpointSettings.PAUSE_DIFFICULTY_STRICT
            ))
        val resolvedRequirePasscode = prefs[Keys.PAUSE_REQUIRE_PASSCODE]
            ?: (legacyDifficulty == StillpointSettings.PAUSE_DIFFICULTY_STRICT)
        val hasExplicitModularFlags = prefs.contains(Keys.PAUSE_BLOCKS_DISABLED) ||
            prefs.contains(Keys.PAUSE_REQUIRE_WAIT) ||
            prefs.contains(Keys.PAUSE_REQUIRE_PHRASE) ||
            prefs.contains(Keys.PAUSE_REQUIRE_PASSCODE)
        val syncedLegacyDifficulty = if (hasExplicitModularFlags) {
            if (resolvedDisabled) {
                StillpointSettings.PAUSE_DIFFICULTY_DISABLED
            } else {
                StillpointSettings.PAUSE_DIFFICULTY_EASY
            }
        } else {
            legacyDifficulty
        }
        StillpointSettings(
            dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MINUTES] ?: 120,
            shieldMonitoringEnabled = prefs[Keys.SHIELD_MONITORING_ENABLED] ?: true,
            blocksPausedStartedAtMillis = prefs[Keys.BLOCKS_PAUSED_STARTED_AT] ?: 0L,
            blocksPausedUntilMillis = prefs[Keys.BLOCKS_PAUSED_UNTIL] ?: 0L,
            grayscalePausedStartedAtMillis = prefs[Keys.GRAYSCALE_PAUSED_STARTED_AT] ?: 0L,
            grayscalePausedUntilMillis = prefs[Keys.GRAYSCALE_PAUSED_UNTIL] ?: 0L,
            floatingTimerPreferred = prefs[Keys.FLOATING_TIMER_PREFERRED] ?: true,
            compactTimerOverlay = prefs[Keys.COMPACT_TIMER_OVERLAY] ?: false,
            floatingTimerScale = (prefs[Keys.FLOATING_TIMER_SCALE]
                ?: StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE)
                .coerceIn(
                    StillpointSettings.MIN_FLOATING_TIMER_SCALE,
                    StillpointSettings.MAX_FLOATING_TIMER_SCALE
                ),
            floatingTimerOpacity = (prefs[Keys.FLOATING_TIMER_OPACITY]
                ?: StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY)
                .coerceIn(
                    StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
                    StillpointSettings.MAX_FLOATING_TIMER_OPACITY
                ),
            mindfulPauseGloballyEnabled = prefs[Keys.MINDFUL_PAUSE_GLOBALLY_ENABLED] ?: true,
            mindfulPauseVisualStyle = prefs[Keys.MINDFUL_PAUSE_VISUAL_STYLE]
                ?: StillpointSettings.MINDFUL_PAUSE_STYLE_PULSING_RING,
            mindfulPausePresenceCheckEnabled = prefs[Keys.MINDFUL_PAUSE_PRESENCE_CHECK_ENABLED] ?: false,
            mindfulPausePresenceCheckIntervalSeconds = (prefs[Keys.MINDFUL_PAUSE_PRESENCE_CHECK_INTERVAL_SECONDS]
                ?: StillpointSettings.DEFAULT_PRESENCE_CHECK_INTERVAL_SECONDS)
                .coerceIn(
                    StillpointSettings.MIN_PRESENCE_CHECK_INTERVAL_SECONDS,
                    StillpointSettings.MAX_PRESENCE_CHECK_INTERVAL_SECONDS
                ),
            defaultMindfulSessionMinutes = (prefs[Keys.DEFAULT_MINDFUL_SESSION_MINUTES]
                ?: StillpointSettings.DEFAULT_MINDFUL_SESSION_MINUTES)
                .coerceIn(
                    StillpointSettings.MIN_MINDFUL_SESSION_MINUTES,
                    StillpointSettings.MAX_MINDFUL_SESSION_MINUTES
                ),
            mindfulPauseShowOpens = prefs[Keys.MINDFUL_PAUSE_SHOW_OPENS] ?: true,
            mindfulPauseShowTimeRemaining = prefs[Keys.MINDFUL_PAUSE_SHOW_TIME_REMAINING] ?: true,
            mindfulPauseShowTotalScreenTime = prefs[Keys.MINDFUL_PAUSE_SHOW_TOTAL_SCREEN_TIME] ?: true,
            pausedAppsUntilMillis = decodePausedAppsMap(prefs[Keys.PAUSED_APPS_UNTIL_ENTRIES]),
            pausedGroupsUntilMillis = decodePausedGroupsMap(prefs[Keys.PAUSED_GROUPS_UNTIL_ENTRIES]),
            themePreset = prefs[Keys.THEME_PRESET] ?: StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM,
            themeDarkMode = prefs[Keys.THEME_DARK_MODE] ?: StillpointSettings.THEME_DARK_MODE_SYSTEM,
            customAccentColorArgb = prefs[Keys.CUSTOM_ACCENT_COLOR_ARGB] ?: 0L,
            animationSpeed = legacySpeed,
            animationSpeedMultiplier = resolvedMultiplier,
            aeroAnimatedBubbles = prefs[Keys.AERO_ANIMATED_BUBBLES] ?: true,
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
            allAppsExceptMode = prefs[Keys.ALL_APPS_EXCEPT_MODE] ?: false,
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
            autoGuardDefaultGroupId = rawGroupId.takeIf { it > 0L },
            settingsPasscodeHash = prefs[Keys.SETTINGS_PASSCODE_HASH] ?: "",
            settingsPasscodeSalt = prefs[Keys.SETTINGS_PASSCODE_SALT] ?: "",
            settingsPasscodeLength = (prefs[Keys.SETTINGS_PASSCODE_LENGTH] ?: 0).coerceIn(0, 8),
            pauseBlocksDifficulty = syncedLegacyDifficulty,
            pauseBlocksDisabled = resolvedDisabled,
            pauseRequireWait = resolvedRequireWait,
            pauseRequirePhrase = resolvedRequirePhrase,
            pauseRequirePasscode = resolvedRequirePasscode,
            pauseWaitSeconds = (prefs[Keys.PAUSE_WAIT_SECONDS] ?: StillpointSettings.DEFAULT_PAUSE_WAIT_SECONDS)
                .coerceIn(StillpointSettings.MIN_PAUSE_WAIT_SECONDS, StillpointSettings.MAX_PAUSE_WAIT_SECONDS),
            pauseCustomPhrase = prefs[Keys.PAUSE_CUSTOM_PHRASE] ?: "",
            ignoredOverviewPackages = prefs[Keys.IGNORED_OVERVIEW_PACKAGES] ?: emptySet()
        )
    }

    val activeSessionFlow: Flow<ActiveSessionPrefs> = context.dataStore.data.map { prefs ->
        ActiveSessionPrefs(
            packageName = prefs[Keys.ACTIVE_PKG] ?: "",
            appName = prefs[Keys.ACTIVE_NAME] ?: "",
            startedAtMillis = prefs[Keys.ACTIVE_START] ?: 0L,
            endsAtMillis = prefs[Keys.ACTIVE_END] ?: 0L,
            plannedMinutes = prefs[Keys.ACTIVE_MINUTES] ?: 0,
            sessionLogId = prefs[Keys.ACTIVE_LOG_ID] ?: 0L,
            targetDomain = prefs[Keys.ACTIVE_DOMAIN] ?: ""
        )
    }

    val focusModeFlow: Flow<FocusModePrefs> = context.dataStore.data.map { prefs ->
        val isIndefinite = prefs[Keys.FOCUS_IS_INDEFINITE] ?: false
        val rawCycles = prefs[Keys.FOCUS_TOTAL_CYCLES] ?: if (isIndefinite) 0 else 1
        FocusModePrefs(
            label = prefs[Keys.FOCUS_LABEL] ?: "Focus Mode",
            startedAtMillis = prefs[Keys.FOCUS_START] ?: 0L,
            endsAtMillis = prefs[Keys.FOCUS_END] ?: 0L,
            durationMinutes = prefs[Keys.FOCUS_DURATION] ?: 0,
            blockedPackages = prefs[Keys.FOCUS_PACKAGES] ?: emptySet(),
            blockedDomains = prefs[Keys.FOCUS_DOMAINS] ?: emptySet(),
            blockedGroupIds = (prefs[Keys.FOCUS_GROUP_IDS] ?: emptySet())
                .mapNotNull { it.toLongOrNull() }
                .toSet(),
            timerMode = prefs[Keys.FOCUS_TIMER_MODE] ?: FocusPresetEntity.TIMER_MODE_FIXED,
            isBreakPhase = prefs[Keys.FOCUS_IS_BREAK] ?: false,
            currentCycle = (prefs[Keys.FOCUS_CURRENT_CYCLE] ?: 1).coerceAtLeast(1),
            totalCycles = if (isIndefinite) 0 else rawCycles.coerceAtLeast(0),
            pomodoroWorkMinutes = (prefs[Keys.FOCUS_POMO_WORK] ?: 25).coerceAtLeast(1),
            pomodoroBreakMinutes = (prefs[Keys.FOCUS_POMO_BREAK] ?: 5).coerceAtLeast(0),
            isIndefinite = isIndefinite
        )
    }

    suspend fun getActiveSessionOnce(): ActiveSessionPrefs = activeSessionFlow.first()

    suspend fun getFocusModeOnce(): FocusModePrefs = focusModeFlow.first()

    suspend fun getSettingsOnce(): StillpointSettings = settingsFlow.first()

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(15, 600) }
    }

    suspend fun setShieldMonitoringEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHIELD_MONITORING_ENABLED] = enabled }
    }

    suspend fun setBlocksPausedUntil(untilMillis: Long, startedAtMillis: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            if (untilMillis > 0L) {
                prefs[Keys.BLOCKS_PAUSED_STARTED_AT] = startedAtMillis
                prefs[Keys.BLOCKS_PAUSED_UNTIL] = untilMillis
            } else {
                prefs.remove(Keys.BLOCKS_PAUSED_STARTED_AT)
                prefs.remove(Keys.BLOCKS_PAUSED_UNTIL)
            }
            // Ensure shield monitoring remains enabled when pause timer completes or is resumed
            prefs[Keys.SHIELD_MONITORING_ENABLED] = true
        }
    }

    suspend fun setGrayscalePausedUntil(untilMillis: Long, startedAtMillis: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            if (untilMillis > 0L) {
                prefs[Keys.GRAYSCALE_PAUSED_STARTED_AT] = startedAtMillis
                prefs[Keys.GRAYSCALE_PAUSED_UNTIL] = untilMillis
            } else {
                prefs.remove(Keys.GRAYSCALE_PAUSED_STARTED_AT)
                prefs.remove(Keys.GRAYSCALE_PAUSED_UNTIL)
            }
        }
    }

    suspend fun setFloatingTimerPreferred(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FLOATING_TIMER_PREFERRED] = enabled }
    }

    suspend fun setCompactTimerOverlay(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COMPACT_TIMER_OVERLAY] = enabled }
    }

    suspend fun setFloatingTimerScale(scale: Float) {
        val safe = scale.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_SCALE,
            StillpointSettings.MAX_FLOATING_TIMER_SCALE
        )
        context.dataStore.edit { it[Keys.FLOATING_TIMER_SCALE] = safe }
    }

    suspend fun setFloatingTimerOpacity(opacity: Float) {
        val safe = opacity.coerceIn(
            StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
            StillpointSettings.MAX_FLOATING_TIMER_OPACITY
        )
        context.dataStore.edit { it[Keys.FLOATING_TIMER_OPACITY] = safe }
    }

    suspend fun setMindfulPauseGloballyEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_GLOBALLY_ENABLED] = enabled }
    }

    suspend fun setMindfulPauseVisualStyle(style: String) {
        val safe = if (style == StillpointSettings.MINDFUL_PAUSE_STYLE_COUNTDOWN_TIMER) {
            StillpointSettings.MINDFUL_PAUSE_STYLE_COUNTDOWN_TIMER
        } else {
            StillpointSettings.MINDFUL_PAUSE_STYLE_PULSING_RING
        }
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_VISUAL_STYLE] = safe }
    }

    suspend fun setMindfulPausePresenceCheckEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_PRESENCE_CHECK_ENABLED] = enabled }
    }

    suspend fun setDefaultMindfulSessionMinutes(minutes: Int) {
        val safe = minutes.coerceIn(
            StillpointSettings.MIN_MINDFUL_SESSION_MINUTES,
            StillpointSettings.MAX_MINDFUL_SESSION_MINUTES
        )
        context.dataStore.edit { it[Keys.DEFAULT_MINDFUL_SESSION_MINUTES] = safe }
    }

    suspend fun setAppPausedUntil(packageName: String, untilMillis: Long) {
        if (packageName.isBlank()) return
        val now = System.currentTimeMillis()
        context.dataStore.edit { prefs ->
            val current = decodePausedAppsMap(prefs[Keys.PAUSED_APPS_UNTIL_ENTRIES])
                .filterValues { it > now }
                .toMutableMap()
            if (untilMillis > now) {
                current[packageName] = untilMillis
            } else {
                current.remove(packageName)
            }
            if (current.isEmpty()) {
                prefs.remove(Keys.PAUSED_APPS_UNTIL_ENTRIES)
            } else {
                prefs[Keys.PAUSED_APPS_UNTIL_ENTRIES] = encodePausedAppsMap(current)
            }
            prefs[Keys.SHIELD_MONITORING_ENABLED] = true
        }
    }

    suspend fun clearAppPause(packageName: String) {
        setAppPausedUntil(packageName, 0L)
    }

    suspend fun setGroupPausedUntil(groupId: Long, untilMillis: Long) {
        if (groupId <= 0L) return
        val now = System.currentTimeMillis()
        context.dataStore.edit { prefs ->
            val current = decodePausedGroupsMap(prefs[Keys.PAUSED_GROUPS_UNTIL_ENTRIES])
                .filterValues { it > now }
                .toMutableMap()
            if (untilMillis > now) {
                current[groupId] = untilMillis
            } else {
                current.remove(groupId)
            }
            if (current.isEmpty()) {
                prefs.remove(Keys.PAUSED_GROUPS_UNTIL_ENTRIES)
            } else {
                prefs[Keys.PAUSED_GROUPS_UNTIL_ENTRIES] = encodePausedGroupsMap(current)
            }
            prefs[Keys.SHIELD_MONITORING_ENABLED] = true
        }
    }

    suspend fun clearGroupPause(groupId: Long) {
        setGroupPausedUntil(groupId, 0L)
    }

    suspend fun setAppsAndGroupsPausedUntil(
        packages: Set<String>,
        groupIds: Set<Long>,
        untilMillis: Long
    ) {
        val now = System.currentTimeMillis()
        if (untilMillis <= now) return
        context.dataStore.edit { prefs ->
            if (packages.isNotEmpty()) {
                val currentApps = decodePausedAppsMap(prefs[Keys.PAUSED_APPS_UNTIL_ENTRIES])
                    .filterValues { it > now }
                    .toMutableMap()
                packages.filter { it.isNotBlank() }.forEach { pkg ->
                    currentApps[pkg] = untilMillis
                }
                if (currentApps.isEmpty()) {
                    prefs.remove(Keys.PAUSED_APPS_UNTIL_ENTRIES)
                } else {
                    prefs[Keys.PAUSED_APPS_UNTIL_ENTRIES] = encodePausedAppsMap(currentApps)
                }
            }
            if (groupIds.isNotEmpty()) {
                val currentGroups = decodePausedGroupsMap(prefs[Keys.PAUSED_GROUPS_UNTIL_ENTRIES])
                    .filterValues { it > now }
                    .toMutableMap()
                groupIds.filter { it > 0L }.forEach { gid ->
                    currentGroups[gid] = untilMillis
                }
                if (currentGroups.isEmpty()) {
                    prefs.remove(Keys.PAUSED_GROUPS_UNTIL_ENTRIES)
                } else {
                    prefs[Keys.PAUSED_GROUPS_UNTIL_ENTRIES] = encodePausedGroupsMap(currentGroups)
                }
            }
            prefs[Keys.SHIELD_MONITORING_ENABLED] = true
        }
    }

    suspend fun clearAllSelectivePauses() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PAUSED_APPS_UNTIL_ENTRIES)
            prefs.remove(Keys.PAUSED_GROUPS_UNTIL_ENTRIES)
        }
    }

    private fun decodePausedAppsMap(entries: Set<String>?): Map<String, Long> {
        if (entries.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<String, Long>(entries.size)
        for (entry in entries) {
            val sep = entry.lastIndexOf('|')
            if (sep <= 0 || sep >= entry.length - 1) continue
            val pkg = entry.substring(0, sep)
            val until = entry.substring(sep + 1).toLongOrNull() ?: continue
            if (pkg.isNotEmpty() && until > 0L) {
                result[pkg] = until
            }
        }
        return result
    }

    private fun encodePausedAppsMap(map: Map<String, Long>): Set<String> {
        return map.entries.map { (pkg, until) -> "$pkg|$until" }.toSet()
    }

    private fun decodePausedGroupsMap(entries: Set<String>?): Map<Long, Long> {
        if (entries.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<Long, Long>(entries.size)
        for (entry in entries) {
            val sep = entry.lastIndexOf('|')
            if (sep <= 0 || sep >= entry.length - 1) continue
            val gid = entry.substring(0, sep).toLongOrNull() ?: continue
            val until = entry.substring(sep + 1).toLongOrNull() ?: continue
            if (gid > 0L && until > 0L) {
                result[gid] = until
            }
        }
        return result
    }

    private fun encodePausedGroupsMap(map: Map<Long, Long>): Set<String> {
        return map.entries.map { (gid, until) -> "$gid|$until" }.toSet()
    }

    suspend fun setThemePreset(preset: String) {
        context.dataStore.edit { it[Keys.THEME_PRESET] = preset }
    }

    suspend fun setThemeDarkMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_DARK_MODE] = mode }
    }

    suspend fun setCustomAccentColorArgb(argb: Long) {
        context.dataStore.edit { prefs ->
            if (argb == 0L) {
                prefs.remove(Keys.CUSTOM_ACCENT_COLOR_ARGB)
            } else {
                prefs[Keys.CUSTOM_ACCENT_COLOR_ARGB] = argb
            }
        }
    }

    suspend fun setAnimationSpeed(speed: String) {
        val safe = when (speed) {
            StillpointSettings.ANIMATION_SPEED_OFF,
            StillpointSettings.ANIMATION_SPEED_FAST,
            StillpointSettings.ANIMATION_SPEED_NORMAL,
            StillpointSettings.ANIMATION_SPEED_RELAXED -> speed
            else -> StillpointSettings.ANIMATION_SPEED_NORMAL
        }
        val mappedMultiplier = when (safe) {
            StillpointSettings.ANIMATION_SPEED_FAST -> 1.75f
            StillpointSettings.ANIMATION_SPEED_RELAXED -> 0.6f
            StillpointSettings.ANIMATION_SPEED_OFF -> 0.25f
            else -> 1.0f
        }
        context.dataStore.edit {
            it[Keys.ANIMATION_SPEED] = safe
            it[Keys.ANIMATION_SPEED_MULTIPLIER] = mappedMultiplier
        }
    }

    suspend fun setAnimationSpeedMultiplier(multiplier: Float) {
        val safe = multiplier.coerceIn(
            StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
            StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
        )
        context.dataStore.edit { it[Keys.ANIMATION_SPEED_MULTIPLIER] = safe }
    }

    suspend fun setAeroAnimatedBubbles(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AERO_ANIMATED_BUBBLES] = enabled }
    }

    suspend fun setHasCompletedOnboarding(completed: Boolean) {
        context.dataStore.edit { it[Keys.HAS_COMPLETED_ONBOARDING] = completed }
    }

    suspend fun setSettingsPasscodeCredentials(
        hashBase64: String,
        saltBase64: String,
        passcodeLength: Int = 0
    ) {
        context.dataStore.edit { prefs ->
            if (hashBase64.isEmpty() || saltBase64.isEmpty()) {
                prefs.remove(Keys.SETTINGS_PASSCODE_HASH)
                prefs.remove(Keys.SETTINGS_PASSCODE_SALT)
                prefs.remove(Keys.SETTINGS_PASSCODE_LENGTH)
            } else {
                prefs[Keys.SETTINGS_PASSCODE_HASH] = hashBase64
                prefs[Keys.SETTINGS_PASSCODE_SALT] = saltBase64
                if (passcodeLength in 4..8) {
                    prefs[Keys.SETTINGS_PASSCODE_LENGTH] = passcodeLength
                }
            }
        }
    }

    suspend fun clearSettingsPasscode() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SETTINGS_PASSCODE_HASH)
            prefs.remove(Keys.SETTINGS_PASSCODE_SALT)
            prefs.remove(Keys.SETTINGS_PASSCODE_LENGTH)
        }
    }

    suspend fun setPauseBlocksDifficulty(difficulty: String) {
        val safe = when (difficulty) {
            StillpointSettings.PAUSE_DIFFICULTY_EASY,
            StillpointSettings.PAUSE_DIFFICULTY_WAIT,
            StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
            StillpointSettings.PAUSE_DIFFICULTY_STRICT,
            StillpointSettings.PAUSE_DIFFICULTY_DISABLED -> difficulty
            else -> StillpointSettings.PAUSE_DIFFICULTY_EASY
        }
        context.dataStore.edit { prefs ->
            prefs[Keys.PAUSE_BLOCKS_DIFFICULTY] = safe
            prefs[Keys.PAUSE_BLOCKS_DISABLED] = (safe == StillpointSettings.PAUSE_DIFFICULTY_DISABLED)
            prefs[Keys.PAUSE_REQUIRE_WAIT] = safe in setOf(
                StillpointSettings.PAUSE_DIFFICULTY_WAIT,
                StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
                StillpointSettings.PAUSE_DIFFICULTY_STRICT
            )
            prefs[Keys.PAUSE_REQUIRE_PHRASE] = safe in setOf(
                StillpointSettings.PAUSE_DIFFICULTY_PHRASE,
                StillpointSettings.PAUSE_DIFFICULTY_STRICT
            )
            prefs[Keys.PAUSE_REQUIRE_PASSCODE] = (safe == StillpointSettings.PAUSE_DIFFICULTY_STRICT)
        }
    }

    suspend fun setPauseBlocksDisabled(disabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PAUSE_BLOCKS_DISABLED] = disabled
            prefs[Keys.PAUSE_BLOCKS_DIFFICULTY] = if (disabled) {
                StillpointSettings.PAUSE_DIFFICULTY_DISABLED
            } else {
                StillpointSettings.PAUSE_DIFFICULTY_EASY
            }
        }
    }

    suspend fun setPauseRequireWait(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PAUSE_REQUIRE_WAIT] = enabled
            if (!prefs.contains(Keys.PAUSE_BLOCKS_DISABLED)) {
                prefs[Keys.PAUSE_BLOCKS_DISABLED] = false
            }
            prefs[Keys.PAUSE_BLOCKS_DIFFICULTY] = StillpointSettings.PAUSE_DIFFICULTY_EASY
        }
    }

    suspend fun setPauseRequirePhrase(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PAUSE_REQUIRE_PHRASE] = enabled
            if (!prefs.contains(Keys.PAUSE_BLOCKS_DISABLED)) {
                prefs[Keys.PAUSE_BLOCKS_DISABLED] = false
            }
            prefs[Keys.PAUSE_BLOCKS_DIFFICULTY] = StillpointSettings.PAUSE_DIFFICULTY_EASY
        }
    }

    suspend fun setPauseRequirePasscode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PAUSE_REQUIRE_PASSCODE] = enabled
            if (!prefs.contains(Keys.PAUSE_BLOCKS_DISABLED)) {
                prefs[Keys.PAUSE_BLOCKS_DISABLED] = false
            }
            prefs[Keys.PAUSE_BLOCKS_DIFFICULTY] = StillpointSettings.PAUSE_DIFFICULTY_EASY
        }
    }

    suspend fun setPauseWaitSeconds(seconds: Int) {
        val safe = seconds.coerceIn(
            StillpointSettings.MIN_PAUSE_WAIT_SECONDS,
            StillpointSettings.MAX_PAUSE_WAIT_SECONDS
        )
        context.dataStore.edit { it[Keys.PAUSE_WAIT_SECONDS] = safe }
    }

    suspend fun setPauseCustomPhrase(phrase: String) {
        val cleaned = phrase.trim().take(80)
        context.dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.PAUSE_CUSTOM_PHRASE)
            } else {
                prefs[Keys.PAUSE_CUSTOM_PHRASE] = cleaned
            }
        }
    }

    suspend fun setIgnoredOverviewPackages(packages: Set<String>) {
        val cleaned = packages.filter { it.isNotBlank() }.toSet()
        context.dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.IGNORED_OVERVIEW_PACKAGES)
            } else {
                prefs[Keys.IGNORED_OVERVIEW_PACKAGES] = cleaned
            }
        }
    }

    suspend fun setMindfulPauseShowOpens(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_SHOW_OPENS] = enabled }
    }

    suspend fun setMindfulPauseShowTimeRemaining(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_SHOW_TIME_REMAINING] = enabled }
    }

    suspend fun setMindfulPauseShowTotalScreenTime(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_SHOW_TOTAL_SCREEN_TIME] = enabled }
    }

    suspend fun setMindfulPausePresenceCheckIntervalSeconds(seconds: Int) {
        val safe = seconds.coerceIn(
            StillpointSettings.MIN_PRESENCE_CHECK_INTERVAL_SECONDS,
            StillpointSettings.MAX_PRESENCE_CHECK_INTERVAL_SECONDS
        )
        context.dataStore.edit { it[Keys.MINDFUL_PAUSE_PRESENCE_CHECK_INTERVAL_SECONDS] = safe }
    }

    /**
     * Resets all configurable settings back to their defaults without deleting
     * the user's app/website limits, groups, schedules, or onboarding state.
     */
    suspend fun resetAllSettingsToDefaults() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.DAILY_GOAL_MINUTES)
            prefs.remove(Keys.SHIELD_MONITORING_ENABLED)
            prefs.remove(Keys.FLOATING_TIMER_PREFERRED)
            prefs.remove(Keys.COMPACT_TIMER_OVERLAY)
            prefs.remove(Keys.FLOATING_TIMER_SCALE)
            prefs.remove(Keys.FLOATING_TIMER_OPACITY)
            prefs.remove(Keys.MINDFUL_PAUSE_GLOBALLY_ENABLED)
            prefs.remove(Keys.MINDFUL_PAUSE_VISUAL_STYLE)
            prefs.remove(Keys.MINDFUL_PAUSE_PRESENCE_CHECK_ENABLED)
            prefs.remove(Keys.MINDFUL_PAUSE_PRESENCE_CHECK_INTERVAL_SECONDS)
            prefs.remove(Keys.DEFAULT_MINDFUL_SESSION_MINUTES)
            prefs.remove(Keys.MINDFUL_PAUSE_SHOW_OPENS)
            prefs.remove(Keys.MINDFUL_PAUSE_SHOW_TIME_REMAINING)
            prefs.remove(Keys.MINDFUL_PAUSE_SHOW_TOTAL_SCREEN_TIME)
            prefs.remove(Keys.THEME_PRESET)
            prefs.remove(Keys.THEME_DARK_MODE)
            prefs.remove(Keys.CUSTOM_ACCENT_COLOR_ARGB)
            prefs.remove(Keys.ANIMATION_SPEED)
            prefs.remove(Keys.ANIMATION_SPEED_MULTIPLIER)
            prefs.remove(Keys.AERO_ANIMATED_BUBBLES)
            prefs.remove(Keys.PAUSE_BLOCKS_DIFFICULTY)
            prefs.remove(Keys.PAUSE_BLOCKS_DISABLED)
            prefs.remove(Keys.PAUSE_REQUIRE_WAIT)
            prefs.remove(Keys.PAUSE_REQUIRE_PHRASE)
            prefs.remove(Keys.PAUSE_REQUIRE_PASSCODE)
            prefs.remove(Keys.PAUSE_WAIT_SECONDS)
            prefs.remove(Keys.PAUSE_CUSTOM_PHRASE)
            prefs.remove(Keys.IGNORED_OVERVIEW_PACKAGES)
        }
    }

    suspend fun setAppGuardSelectionMode(
        allAppsExceptMode: Boolean,
        excludedPackages: Set<String>,
        autoGuardGroupId: Long? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ALL_APPS_EXCEPT_MODE] = allAppsExceptMode
            prefs[Keys.EXCLUDED_PACKAGES] = excludedPackages
            if (autoGuardGroupId != null && autoGuardGroupId > 0L) {
                prefs[Keys.AUTO_GUARD_GROUP_ID] = autoGuardGroupId
            } else {
                prefs.remove(Keys.AUTO_GUARD_GROUP_ID)
            }
        }
    }

    suspend fun setActiveSession(session: ActiveSessionPrefs) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PKG] = session.packageName
            prefs[Keys.ACTIVE_NAME] = session.appName
            prefs[Keys.ACTIVE_START] = session.startedAtMillis
            prefs[Keys.ACTIVE_END] = session.endsAtMillis
            prefs[Keys.ACTIVE_MINUTES] = session.plannedMinutes
            prefs[Keys.ACTIVE_LOG_ID] = session.sessionLogId
            prefs[Keys.ACTIVE_DOMAIN] = session.targetDomain
        }
    }

    suspend fun clearActiveSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.ACTIVE_PKG)
            prefs.remove(Keys.ACTIVE_NAME)
            prefs.remove(Keys.ACTIVE_START)
            prefs.remove(Keys.ACTIVE_END)
            prefs.remove(Keys.ACTIVE_MINUTES)
            prefs.remove(Keys.ACTIVE_LOG_ID)
            prefs.remove(Keys.ACTIVE_DOMAIN)
        }
    }

    suspend fun setFocusMode(focus: FocusModePrefs) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FOCUS_LABEL] = focus.label
            prefs[Keys.FOCUS_START] = focus.startedAtMillis
            prefs[Keys.FOCUS_END] = focus.endsAtMillis
            prefs[Keys.FOCUS_DURATION] = focus.durationMinutes
            prefs[Keys.FOCUS_PACKAGES] = focus.blockedPackages
            prefs[Keys.FOCUS_DOMAINS] = focus.blockedDomains
            prefs[Keys.FOCUS_GROUP_IDS] = focus.blockedGroupIds.map { it.toString() }.toSet()
            prefs[Keys.FOCUS_TIMER_MODE] = focus.timerMode
            prefs[Keys.FOCUS_IS_BREAK] = focus.isBreakPhase
            prefs[Keys.FOCUS_CURRENT_CYCLE] = focus.currentCycle
            prefs[Keys.FOCUS_TOTAL_CYCLES] = focus.totalCycles
            prefs[Keys.FOCUS_POMO_WORK] = focus.pomodoroWorkMinutes
            prefs[Keys.FOCUS_POMO_BREAK] = focus.pomodoroBreakMinutes
            prefs[Keys.FOCUS_IS_INDEFINITE] = focus.isIndefinite
        }
    }

    suspend fun clearFocusMode() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.FOCUS_LABEL)
            prefs.remove(Keys.FOCUS_START)
            prefs.remove(Keys.FOCUS_END)
            prefs.remove(Keys.FOCUS_DURATION)
            prefs.remove(Keys.FOCUS_PACKAGES)
            prefs.remove(Keys.FOCUS_DOMAINS)
            prefs.remove(Keys.FOCUS_GROUP_IDS)
            prefs.remove(Keys.FOCUS_TIMER_MODE)
            prefs.remove(Keys.FOCUS_IS_BREAK)
            prefs.remove(Keys.FOCUS_CURRENT_CYCLE)
            prefs.remove(Keys.FOCUS_TOTAL_CYCLES)
            prefs.remove(Keys.FOCUS_POMO_WORK)
            prefs.remove(Keys.FOCUS_POMO_BREAK)
            prefs.remove(Keys.FOCUS_IS_INDEFINITE)
        }
    }

    suspend fun hasSeededFocusPresets(): Boolean {
        return context.dataStore.data.first()[Keys.HAS_SEEDED_FOCUS_PRESETS] ?: false
    }

    suspend fun markFocusPresetsSeeded() {
        context.dataStore.edit { it[Keys.HAS_SEEDED_FOCUS_PRESETS] = true }
    }

    suspend fun getLastResetDate(): String {
        return context.dataStore.data.first()[Keys.LAST_RESET_DATE] ?: ""
    }

    suspend fun setLastResetDate(dateKey: String) {
        context.dataStore.edit { it[Keys.LAST_RESET_DATE] = dateKey }
    }
}
