package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "app_groups")
data class AppGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dailyLimitMinutes: Int,
    val colorArgb: Long,
    val isEnabled: Boolean = true,
    val grayscaleEnabled: Boolean = false,
    val lockAfterDailyGoal: Boolean = false,
    val fixedSessionMinutes: Int = 0,      // 0 = ask duration on mindful pause; >0 = locked preset length
    val reopenCooldownMinutes: Int = 0,    // legacy minutes mirror for compatibility
    val reopenCooldownSeconds: Int = 0,    // 0 = off; >0 = wait seconds after closing app/site before reopening
    val createdAt: Long = System.currentTimeMillis()
) {
    val effectiveReopenCooldownSeconds: Int
        get() = when {
            reopenCooldownSeconds > 0 -> reopenCooldownSeconds
            reopenCooldownMinutes > 0 -> reopenCooldownMinutes * 60
            else -> 0
        }
}

@Entity(
    tableName = "app_rules",
    foreignKeys = [
        ForeignKey(
            entity = AppGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["groupId"])]
)
data class AppRuleEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val groupId: Long? = null,
    val individualLimitMinutes: Int = 30, // 0 = no individual cap (group or unlimited)
    val mindfulPauseSeconds: Int = 10,    // 0..60s countdown before opening
    val mindfulPauseEnabled: Boolean = true, // false = skip mindful pause popup while keeping all other limits
    val maxDailyOpens: Int = 6,           // 0 = unlimited opens per day
    val isEnabled: Boolean = true,
    val isManuallyBlocked: Boolean = false,
    val grayscaleEnabled: Boolean = false,
    val grayscaleExemptFromGroup: Boolean = false,
    val fixedSessionMinutes: Int = 0,      // 0 = inherit group or ask each time; >0 = locked preset length
    val reopenCooldownMinutes: Int = 0,    // legacy minutes mirror for compatibility
    val reopenCooldownSeconds: Int = 0,    // 0 = inherit group or off; >0 = wait seconds before reopening
    val reopenCooldownUntilMillis: Long = 0L,
    val opensToday: Int = 0,
    val minutesUsedToday: Int = 0,
    val pausesCompletedToday: Int = 0,
    val pausesResistedToday: Int = 0,
    val lastResetDate: String = ""
) {
    val effectiveReopenCooldownSeconds: Int
        get() = when {
            reopenCooldownSeconds > 0 -> reopenCooldownSeconds
            reopenCooldownMinutes > 0 -> reopenCooldownMinutes * 60
            else -> 0
        }
}

@Entity(
    tableName = "blocked_websites",
    indices = [
        Index(value = ["domain"], unique = true),
        Index(value = ["groupId"])
    ]
)
data class BlockedWebsiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val category: String = "Custom",
    val groupId: Long? = null,
    val individualLimitMinutes: Int = 0, // 0 = no individual cap (group or unlimited)
    val mindfulPauseSeconds: Int = 10,   // 0..120s breathing pause before visiting
    val mindfulPauseEnabled: Boolean = true, // false = skip mindful pause popup while keeping all other limits
    val maxDailyOpens: Int = 0,          // 0 = unlimited visits per day
    val isEnabled: Boolean = true,
    val isManuallyBlocked: Boolean = false,
    val grayscaleEnabled: Boolean = false,
    val reopenCooldownSeconds: Int = 0,  // 0 = inherit group or off; >0 = wait seconds before reopening
    val reopenCooldownUntilMillis: Long = 0L,
    val opensToday: Int = 0,
    val minutesUsedToday: Int = 0,
    val pausesCompletedToday: Int = 0,
    val pausesResistedToday: Int = 0,
    val blockedCountToday: Int = 0,
    val blockedCountTotal: Int = 0,
    val lastResetDate: String = ""
)

@Entity(tableName = "daily_stats")
data class DailyStatEntity(
    @PrimaryKey val dateKey: String, // YYYY-MM-DD
    val totalMinutes: Int = 0,
    val pausesResisted: Int = 0,
    val pausesCompleted: Int = 0,
    val websitesBlocked: Int = 0,
    val goalMinutes: Int = 120
)

@Entity(
    tableName = "app_daily_stats",
    indices = [Index(value = ["dateKey", "packageName"], unique = true)]
)
data class AppDailyStatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val packageName: String,
    val appName: String,
    val minutesUsed: Int = 0,
    val opensCount: Int = 0
)

@Entity(tableName = "session_logs")
data class SessionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val dateKey: String,
    val startedAt: Long,
    val plannedMinutes: Int,
    val actualSeconds: Int = 0,
    val completed: Boolean = false
)

enum class DayScheduleRuleMode(val storageKey: String, val shortLabel: String) {
    OFF("OFF", "Off"),
    LIMITS_ACTIVE("LIMITS_ACTIVE", "Limits"),
    FULL_BLOCK("FULL_BLOCK", "Block");

    companion object {
        fun fromKey(key: String?): DayScheduleRuleMode {
            return entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: OFF
        }
    }
}

enum class ScheduleRuleMode(val id: String, val label: String, val shortLabel: String) {
    LIMITS_ACTIVE("LIMITS_ACTIVE", "Limits Active", "Limits"),
    LIMITS_DISABLED("LIMITS_DISABLED", "Limits Disabled", "Disabled"),
    FULL_BLOCK("FULL_BLOCK", "Full Block", "Block"),
    GRAYSCALE("GRAYSCALE", "Grayscale", "Gray");

    companion object {
        fun fromId(raw: String?): ScheduleRuleMode {
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LIMITS_ACTIVE
        }
    }
}

data class ScheduleTimeRule(
    val id: String = java.util.UUID.randomUUID().toString(),
    val mode: ScheduleRuleMode = ScheduleRuleMode.LIMITS_ACTIVE,
    val daysMask: Int = BlockingScheduleEntity.WEEKDAYS_MASK, // bit 0=Mon .. bit 6=Sun
    val startMinutesOfDay: Int = 9 * 60, // 0..1439
    val endMinutesOfDay: Int = 17 * 60   // 0..1439; == start means 24h all-day; < start spans midnight
) {
    val isAllDay: Boolean
        get() = startMinutesOfDay == endMinutesOfDay

    val isOvernight: Boolean
        get() = startMinutesOfDay > endMinutesOfDay
}

data class DayScheduleWindow(
    val dayBit: Int, // 0=Mon .. 6=Sun
    val mode: DayScheduleRuleMode = DayScheduleRuleMode.OFF,
    val startMinutesOfDay: Int = 22 * 60 + 30,
    val endMinutesOfDay: Int = 7 * 60
)

@Entity(tableName = "blocking_schedules")
data class BlockingScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startMinutesOfDay: Int, // 0..1439 (e.g. 22*60+30 = 22:30)
    val endMinutesOfDay: Int,   // 0..1439 (if < start, spans midnight!)
    val daysOfWeekMask: Int = ALL_DAYS_MASK, // bit 0=Mon .. bit 6=Sun
    val mode: String = MODE_FULL_BLOCK, // MODE_FULL_BLOCK or MODE_LIMITS_ACTIVE
    val dayRulesJson: String = "", // Ruleset rules: "v2|MODE:mask:start:end;..." or legacy per-day rules
    val targetPackagesCsv: String = "",
    val targetGroupIdsCsv: String = "",
    val targetDomainsCsv: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isFullBlockMode: Boolean
        get() = mode != MODE_LIMITS_ACTIVE

    companion object {
        const val MODE_FULL_BLOCK = "FULL_BLOCK"
        const val MODE_LIMITS_ACTIVE = "LIMITS_ACTIVE"
        const val ALL_DAYS_MASK = 0b1111111
        const val WEEKDAYS_MASK = 0b0011111
        const val WEEKENDS_MASK = 0b1100000
        const val WEEKEND_MASK = WEEKENDS_MASK
    }
}

@Entity(tableName = "focus_presets")
data class FocusPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val timerMode: String = TIMER_MODE_FIXED,
    val durationMinutes: Int = 45,
    val pomodoroWorkMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
    val pomodoroCycles: Int = 4,
    val targetGroupIdsCsv: String = "",
    val targetPackagesCsv: String = "",
    val targetDomainsCsv: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val isPomodoro: Boolean
        get() = timerMode == FocusPresetEntity.TIMER_MODE_POMODORO

    val isIndefinite: Boolean
        get() = if (isPomodoro) pomodoroCycles <= 0 else durationMinutes <= 0

    companion object {
        const val TIMER_MODE_FIXED = "FIXED"
        const val TIMER_MODE_POMODORO = "POMODORO"
    }
}
