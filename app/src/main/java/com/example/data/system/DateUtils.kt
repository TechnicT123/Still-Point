package com.example.data.system

import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.DayScheduleRuleMode
import com.example.data.local.DayScheduleWindow
import com.example.data.local.ScheduleRuleMode
import com.example.data.local.ScheduleTimeRule
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private fun dateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun shortDayFormat(): SimpleDateFormat =
        SimpleDateFormat("EEE", Locale.getDefault())

    private fun shortDateFormat(): SimpleDateFormat =
        SimpleDateFormat("MMM d", Locale.getDefault())

    fun todayKey(): String = dateFormat().format(Date())

    fun dateKeyDaysAgo(daysAgo: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return dateFormat().format(cal.time)
    }

    fun startOfDayMillis(daysAgo: Int = 0): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDayMillis(daysAgo: Int = 0): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun dayLabel(dateKey: String): String {
        return try {
            val date = dateFormat().parse(dateKey) ?: return dateKey
            shortDayFormat().format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun friendlyDateLabel(dateKey: String): String {
        if (dateKey == todayKey()) return "Today"
        if (dateKey == dateKeyDaysAgo(1)) return "Yesterday"
        return try {
            val date = dateFormat().parse(dateKey) ?: return dateKey
            shortDateFormat().format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun formatMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    fun formatCooldownSeconds(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        if (safe == 0) return "Off"
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            mins > 0 && secs > 0 -> "${mins}m ${secs}s"
            mins > 0 -> "${mins}m"
            else -> "${secs}s"
        }
    }

    fun formatCountdown(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(0L)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatTimeOfDay(minutesOfDay: Int): String {
        val safe = ((minutesOfDay % 1440) + 1440) % 1440
        val hour24 = safe / 60
        val minute = safe % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }

    /**
     * Converts Calendar.DAY_OF_WEEK (Sun=1, Mon=2 .. Sat=7) into 0-indexed bit (Mon=0 .. Sun=6).
     */
    fun dayBitForCalendar(cal: Calendar): Int {
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
    }

    val SHORT_DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    const val SCHEDULE_RULESET_PREFIX = "v2|"

    /**
     * Parses a [BlockingScheduleEntity] into an ordered list of [ScheduleTimeRule] entries.
     * Supports:
     * 1. Modern ruleset format: "v2|LIMITS_ACTIVE:31:540:1020;FULL_BLOCK:127:1350:420"
     * 2. Legacy per-day format: "0:FULL_BLOCK:1350:420;1:LIMITS_ACTIVE:540:1020;..."
     * 3. Legacy single-window fields (startMinutesOfDay / endMinutesOfDay / daysOfWeekMask / mode)
     */
    fun parseScheduleRules(schedule: BlockingScheduleEntity): List<ScheduleTimeRule> {
        val raw = schedule.dayRulesJson.trim()
        if (raw.startsWith(SCHEDULE_RULESET_PREFIX)) {
            val body = raw.removePrefix(SCHEDULE_RULESET_PREFIX).trim()
            if (body.isEmpty()) return emptyList()
            val rules = mutableListOf<ScheduleTimeRule>()
            body.split(';').forEachIndexed { idx, token ->
                val parts = token.trim().split(':')
                if (parts.size == 4) {
                    val mode = ScheduleRuleMode.fromId(parts[0])
                    val mask = (parts[1].toIntOrNull() ?: 0) and BlockingScheduleEntity.ALL_DAYS_MASK
                    val start = parts[2].toIntOrNull()
                    val end = parts[3].toIntOrNull()
                    if (mask != 0 && start != null && end != null) {
                        rules += ScheduleTimeRule(
                            id = "r_${schedule.id}_$idx",
                            mode = mode,
                            daysMask = mask,
                            startMinutesOfDay = ((start % 1440) + 1440) % 1440,
                            endMinutesOfDay = ((end % 1440) + 1440) % 1440
                        )
                    }
                }
            }
            return rules
        }

        // Convert legacy per-day windows (or legacy single window) into grouped ruleset items
        val windows = parseDayScheduleWindows(schedule).filter { it.mode != DayScheduleRuleMode.OFF }
        if (windows.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<Triple<ScheduleRuleMode, Int, Int>, Int>()
        windows.forEach { win ->
            val mappedMode = when (win.mode) {
                DayScheduleRuleMode.FULL_BLOCK -> ScheduleRuleMode.FULL_BLOCK
                DayScheduleRuleMode.LIMITS_ACTIVE -> ScheduleRuleMode.LIMITS_ACTIVE
                DayScheduleRuleMode.OFF -> return@forEach
            }
            val key = Triple(mappedMode, win.startMinutesOfDay, win.endMinutesOfDay)
            val prevMask = grouped[key] ?: 0
            grouped[key] = prevMask or (1 shl win.dayBit)
        }
        return grouped.entries.mapIndexed { idx, (key, mask) ->
            ScheduleTimeRule(
                id = "legacy_${schedule.id}_$idx",
                mode = key.first,
                daysMask = mask,
                startMinutesOfDay = key.second,
                endMinutesOfDay = key.third
            )
        }
    }

    fun encodeScheduleRules(rules: List<ScheduleTimeRule>): String {
        val valid = rules.filter { (it.daysMask and BlockingScheduleEntity.ALL_DAYS_MASK) != 0 }
        if (valid.isEmpty()) return SCHEDULE_RULESET_PREFIX
        return SCHEDULE_RULESET_PREFIX + valid.joinToString(";") { rule ->
            val safeMask = rule.daysMask and BlockingScheduleEntity.ALL_DAYS_MASK
            val safeStart = ((rule.startMinutesOfDay % 1440) + 1440) % 1440
            val safeEnd = ((rule.endMinutesOfDay % 1440) + 1440) % 1440
            "${rule.mode.id}:$safeMask:$safeStart:$safeEnd"
        }
    }

    fun isRuleActiveAt(rule: ScheduleTimeRule, cal: Calendar = Calendar.getInstance()): Boolean {
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val todayBit = dayBitForCalendar(cal)
        val yesterdayBit = (todayBit + 6) % 7

        val todayEnabled = (rule.daysMask and (1 shl todayBit)) != 0
        val start = ((rule.startMinutesOfDay % 1440) + 1440) % 1440
        val end = ((rule.endMinutesOfDay % 1440) + 1440) % 1440

        if (todayEnabled) {
            val activeToday = when {
                start == end -> true // All day (24h)
                start < end -> nowMinutes in start until end
                else -> nowMinutes >= start // Overnight rule starting tonight
            }
            if (activeToday) return true
        }

        val yesterdayEnabled = (rule.daysMask and (1 shl yesterdayBit)) != 0
        if (yesterdayEnabled && start > end && nowMinutes < end) {
            return true
        }
        return false
    }

    fun hasAnyRuleWithMode(schedule: BlockingScheduleEntity, targetMode: ScheduleRuleMode): Boolean {
        return parseScheduleRules(schedule).any { it.mode == targetMode }
    }

    fun activeRuleForModeAt(
        schedule: BlockingScheduleEntity,
        targetMode: ScheduleRuleMode,
        cal: Calendar = Calendar.getInstance()
    ): ScheduleTimeRule? {
        if (!schedule.isEnabled) return null
        return parseScheduleRules(schedule)
            .filter { it.mode == targetMode }
            .firstOrNull { isRuleActiveAt(it, cal) }
    }

    /**
     * Resolves the winning mode for a schedule at [cal] with strict precedence:
     * FULL_BLOCK > LIMITS_DISABLED > LIMITS_ACTIVE > GRAYSCALE > null.
     */
    fun evaluateEffectiveScheduleModeAt(
        schedule: BlockingScheduleEntity,
        cal: Calendar = Calendar.getInstance()
    ): ScheduleRuleMode? {
        if (!schedule.isEnabled) return null
        if (activeRuleForModeAt(schedule, ScheduleRuleMode.FULL_BLOCK, cal) != null) {
            return ScheduleRuleMode.FULL_BLOCK
        }
        if (activeRuleForModeAt(schedule, ScheduleRuleMode.LIMITS_DISABLED, cal) != null) {
            return ScheduleRuleMode.LIMITS_DISABLED
        }
        if (activeRuleForModeAt(schedule, ScheduleRuleMode.LIMITS_ACTIVE, cal) != null) {
            return ScheduleRuleMode.LIMITS_ACTIVE
        }
        if (activeRuleForModeAt(schedule, ScheduleRuleMode.GRAYSCALE, cal) != null) {
            return ScheduleRuleMode.GRAYSCALE
        }
        return null
    }

    data class WeeklyScheduleSlotState(
        val primaryMode: ScheduleRuleMode? = null,
        val hasGrayscale: Boolean = false,
        val hasFullBlock: Boolean = false
    ) {
        val isGrayscaleAndFullBlock: Boolean
            get() = hasGrayscale && hasFullBlock
    }

    /**
     * Builds a 7 (Mon=0..Sun=6) x 96 (15-minute slots across 24 hours) visualization grid
     * preserving both primary precedence (FULL_BLOCK > LIMITS_DISABLED > GRAYSCALE > LIMITS_ACTIVE)
     * and simultaneous Grayscale + Full Block overlap so the schedule visualizer can render split bars.
     */
    fun buildWeeklyScheduleSlotGrid(rules: List<ScheduleTimeRule>): Array<Array<WeeklyScheduleSlotState>> {
        val grid = Array(7) { Array(96) { WeeklyScheduleSlotState() } }

        fun priority(mode: ScheduleRuleMode?): Int = when (mode) {
            ScheduleRuleMode.FULL_BLOCK -> 4
            ScheduleRuleMode.LIMITS_DISABLED -> 3
            ScheduleRuleMode.GRAYSCALE -> 2
            ScheduleRuleMode.LIMITS_ACTIVE -> 1
            null -> 0
        }

        fun paintSlot(day: Int, slot: Int, mode: ScheduleRuleMode) {
            val d = ((day % 7) + 7) % 7
            val s = slot.coerceIn(0, 95)
            val current = grid[d][s]
            val nextPrimary = if (priority(mode) >= priority(current.primaryMode)) mode else current.primaryMode
            grid[d][s] = current.copy(
                primaryMode = nextPrimary,
                hasGrayscale = current.hasGrayscale || mode == ScheduleRuleMode.GRAYSCALE,
                hasFullBlock = current.hasFullBlock || mode == ScheduleRuleMode.FULL_BLOCK
            )
        }

        rules.forEach { rule ->
            val start = ((rule.startMinutesOfDay % 1440) + 1440) % 1440
            val end = ((rule.endMinutesOfDay % 1440) + 1440) % 1440
            for (day in 0..6) {
                if ((rule.daysMask and (1 shl day)) == 0) continue
                when {
                    start == end -> {
                        for (slot in 0 until 96) paintSlot(day, slot, rule.mode)
                    }
                    start < end -> {
                        val startSlot = (start / 15).coerceIn(0, 95)
                        val endSlot = ((end + 14) / 15).coerceIn(startSlot + 1, 96)
                        for (slot in startSlot until endSlot) paintSlot(day, slot, rule.mode)
                    }
                    else -> {
                        val startSlot = (start / 15).coerceIn(0, 95)
                        for (slot in startSlot until 96) paintSlot(day, slot, rule.mode)
                        val nextDay = (day + 1) % 7
                        val nextEndSlot = ((end + 14) / 15).coerceIn(0, 96)
                        for (slot in 0 until nextEndSlot) paintSlot(nextDay, slot, rule.mode)
                    }
                }
            }
        }
        return grid
    }

    /**
     * Builds a 7 (Mon=0..Sun=6) x 96 (15-minute slots across 24 hours) visualization grid
     * applying overnight wrap-around and precedence (FULL_BLOCK > LIMITS_DISABLED > GRAYSCALE > LIMITS_ACTIVE).
     */
    fun buildWeeklyScheduleGrid(rules: List<ScheduleTimeRule>): Array<Array<ScheduleRuleMode?>> {
        val slotGrid = buildWeeklyScheduleSlotGrid(rules)
        return Array(7) { day ->
            Array(96) { slot -> slotGrid[day][slot].primaryMode }
        }
    }

    /**
     * Parses a BlockingScheduleEntity into 7 ordered DayScheduleWindow entries (Mon=0..Sun=6).
     * Backward compatible with schedules that only populated startMinutesOfDay/endMinutesOfDay/daysOfWeekMask/mode.
     */
    fun parseDayScheduleWindows(schedule: BlockingScheduleEntity): List<DayScheduleWindow> {
        val fallbackMode = if (schedule.isFullBlockMode) {
            DayScheduleRuleMode.FULL_BLOCK
        } else {
            DayScheduleRuleMode.LIMITS_ACTIVE
        }
        val defaults = (0..6).map { dayBit ->
            val enabled = (schedule.daysOfWeekMask and (1 shl dayBit)) != 0
            DayScheduleWindow(
                dayBit = dayBit,
                mode = if (enabled) fallbackMode else DayScheduleRuleMode.OFF,
                startMinutesOfDay = schedule.startMinutesOfDay,
                endMinutesOfDay = schedule.endMinutesOfDay
            )
        }
        val raw = schedule.dayRulesJson.trim()
        if (raw.isEmpty() || raw.startsWith(SCHEDULE_RULESET_PREFIX)) return defaults

        val parsed = defaults.toMutableList()
        var validEntries = 0
        raw.split(';').forEach { token ->
            val parts = token.trim().split(':')
            if (parts.size == 4) {
                val dayBit = parts[0].toIntOrNull()
                val mode = DayScheduleRuleMode.fromKey(parts[1])
                val start = parts[2].toIntOrNull()
                val end = parts[3].toIntOrNull()
                if (dayBit != null && dayBit in 0..6 && start != null && end != null) {
                    parsed[dayBit] = DayScheduleWindow(
                        dayBit = dayBit,
                        mode = mode,
                        startMinutesOfDay = ((start % 1440) + 1440) % 1440,
                        endMinutesOfDay = ((end % 1440) + 1440) % 1440
                    )
                    validEntries++
                }
            }
        }
        return if (validEntries > 0) parsed else defaults
    }

    fun encodeDayScheduleWindows(windows: List<DayScheduleWindow>): String {
        val byDay = windows.associateBy { it.dayBit }
        return (0..6).joinToString(";") { dayBit ->
            val w = byDay[dayBit] ?: DayScheduleWindow(dayBit = dayBit)
            "$dayBit:${w.mode.storageKey}:${w.startMinutesOfDay.coerceIn(0, 1439)}:${w.endMinutesOfDay.coerceIn(0, 1439)}"
        }
    }

    fun hasAnyDayWithMode(schedule: BlockingScheduleEntity, targetMode: DayScheduleRuleMode): Boolean {
        val mapped = when (targetMode) {
            DayScheduleRuleMode.FULL_BLOCK -> ScheduleRuleMode.FULL_BLOCK
            DayScheduleRuleMode.LIMITS_ACTIVE -> ScheduleRuleMode.LIMITS_ACTIVE
            DayScheduleRuleMode.OFF -> return false
        }
        return hasAnyRuleWithMode(schedule, mapped)
    }

    fun activeWindowForModeAt(
        schedule: BlockingScheduleEntity,
        targetMode: DayScheduleRuleMode,
        cal: Calendar = Calendar.getInstance()
    ): DayScheduleWindow? {
        val mapped = when (targetMode) {
            DayScheduleRuleMode.FULL_BLOCK -> ScheduleRuleMode.FULL_BLOCK
            DayScheduleRuleMode.LIMITS_ACTIVE -> ScheduleRuleMode.LIMITS_ACTIVE
            DayScheduleRuleMode.OFF -> return null
        }
        val activeRule = activeRuleForModeAt(schedule, mapped, cal) ?: return null
        return DayScheduleWindow(
            dayBit = dayBitForCalendar(cal),
            mode = targetMode,
            startMinutesOfDay = activeRule.startMinutesOfDay,
            endMinutesOfDay = activeRule.endMinutesOfDay
        )
    }

    fun activeScheduleEndTimeFormatted(
        schedule: BlockingScheduleEntity,
        targetMode: DayScheduleRuleMode = DayScheduleRuleMode.FULL_BLOCK,
        cal: Calendar = Calendar.getInstance()
    ): String {
        val win = activeWindowForModeAt(schedule, targetMode, cal)
        val endMinutes = win?.endMinutesOfDay ?: schedule.endMinutesOfDay
        return formatTimeOfDay(endMinutes)
    }

    fun isScheduleActiveAt(
        schedule: BlockingScheduleEntity,
        cal: Calendar = Calendar.getInstance()
    ): Boolean {
        return evaluateEffectiveScheduleModeAt(schedule, cal) != null
    }

    fun formatScheduleModeBadge(schedule: BlockingScheduleEntity): String {
        val rules = parseScheduleRules(schedule)
        val modes = rules.map { it.mode }.toSet()
        return when {
            modes.size > 1 -> "RULESET (${rules.size})"
            ScheduleRuleMode.FULL_BLOCK in modes -> "FULL BLOCK"
            ScheduleRuleMode.LIMITS_DISABLED in modes -> "LIMITS OFF"
            ScheduleRuleMode.GRAYSCALE in modes -> "GRAYSCALE"
            ScheduleRuleMode.LIMITS_ACTIVE in modes -> "ACTIVE HRS"
            else -> "NO RULES"
        }
    }

    fun formatScheduleSummary(schedule: BlockingScheduleEntity): String {
        val rules = parseScheduleRules(schedule)
        if (rules.isEmpty()) return "No active rules"

        if (rules.size == 1) {
            val r = rules.first()
            val timeRange = if (r.startMinutesOfDay == r.endMinutesOfDay) {
                "All day"
            } else {
                "${formatTimeOfDay(r.startMinutesOfDay)}–${formatTimeOfDay(r.endMinutesOfDay)}"
            }
            return "${r.mode.shortLabel} • $timeRange • ${formatDaysMask(r.daysMask)}"
        }

        val preview = rules.take(2).joinToString(" • ") { r ->
            val time = if (r.startMinutesOfDay == r.endMinutesOfDay) {
                "24h"
            } else {
                "${formatTimeOfDay(r.startMinutesOfDay)}–${formatTimeOfDay(r.endMinutesOfDay)}"
            }
            "${r.mode.shortLabel} $time (${formatDaysMask(r.daysMask)})"
        }
        return if (rules.size > 2) "$preview (+${rules.size - 2} rules)" else preview
    }

    fun formatDaysMask(mask: Int): String {
        if (mask == BlockingScheduleEntity.ALL_DAYS_MASK) return "Every day"
        if (mask == BlockingScheduleEntity.WEEKDAYS_MASK) return "Weekdays"
        if (mask == BlockingScheduleEntity.WEEKENDS_MASK) return "Weekends"
        val selected = SHORT_DAY_NAMES.filterIndexed { idx, _ -> (mask and (1 shl idx)) != 0 }
        return if (selected.isEmpty()) "No days" else selected.joinToString(", ")
    }

    fun parseStringCsv(csv: String): Set<String> {
        if (csv.isBlank()) return emptySet()
        return csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun parseLongCsv(csv: String): Set<Long> {
        if (csv.isBlank()) return emptySet()
        return csv.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
    }
}
