package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StillpointDao {

    // --- App Groups ---
    @Query("SELECT * FROM app_groups ORDER BY createdAt ASC")
    fun observeGroups(): Flow<List<AppGroupEntity>>

    @Query("SELECT * FROM app_groups ORDER BY createdAt ASC")
    suspend fun getGroupsOnce(): List<AppGroupEntity>

    @Query("SELECT * FROM app_groups WHERE id = :id")
    suspend fun getGroupById(id: Long): AppGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: AppGroupEntity): Long

    @Update
    suspend fun updateGroup(group: AppGroupEntity)

    @Query("DELETE FROM app_groups WHERE id = :id")
    suspend fun deleteGroupById(id: Long)

    @Query("UPDATE app_groups SET lockAfterDailyGoal = :locked WHERE id = :groupId")
    suspend fun setGroupLockAfterDailyGoal(groupId: Long, locked: Boolean)

    @Query("DELETE FROM app_groups")
    suspend fun clearAllGroups()

    // --- App Rules ---
    @Query("SELECT * FROM app_rules ORDER BY appName ASC")
    fun observeAppRules(): Flow<List<AppRuleEntity>>

    @Query("SELECT * FROM app_rules ORDER BY appName ASC")
    suspend fun getAppRulesOnce(): List<AppRuleEntity>

    @Query("SELECT * FROM app_rules WHERE packageName = :packageName")
    suspend fun getAppRule(packageName: String): AppRuleEntity?

    @Query("SELECT * FROM app_rules WHERE groupId = :groupId")
    suspend fun getAppRulesInGroup(groupId: Long): List<AppRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppRule(rule: AppRuleEntity)

    @Query("DELETE FROM app_rules WHERE packageName = :packageName")
    suspend fun deleteAppRule(packageName: String)

    @Query("UPDATE app_rules SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroupFromRules(groupId: Long)

    @Query("DELETE FROM app_rules WHERE groupId = :groupId")
    suspend fun deleteAppRulesInGroup(groupId: Long)

    @Query("DELETE FROM app_rules")
    suspend fun clearAllAppRules()

    @Query(
        "UPDATE app_rules SET opensToday = 0, minutesUsedToday = 0, " +
            "pausesCompletedToday = 0, pausesResistedToday = 0, reopenCooldownUntilMillis = 0, lastResetDate = :dateKey " +
            "WHERE lastResetDate != :dateKey"
    )
    suspend fun resetDailyCountersForRules(dateKey: String)

    @Query("UPDATE app_rules SET reopenCooldownUntilMillis = :untilMillis WHERE packageName = :packageName")
    suspend fun setReopenCooldownUntil(packageName: String, untilMillis: Long)

    @Query(
        "UPDATE app_rules SET " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE opensToday + 1 END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE pausesCompletedToday + 1 END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE packageName = :packageName"
    )
    suspend fun recordAppOpenAndPauseCompleted(packageName: String, dateKey: String)

    @Query(
        "UPDATE app_rules SET " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE opensToday + 1 END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE packageName = :packageName"
    )
    suspend fun recordPassiveAppOpen(packageName: String, dateKey: String)

    @Query(
        "UPDATE app_rules SET " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE opensToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE pausesResistedToday + 1 END, " +
            "lastResetDate = :dateKey " +
            "WHERE packageName = :packageName"
    )
    suspend fun recordPauseResistedForApp(packageName: String, dateKey: String)

    @Query(
        "UPDATE app_rules SET " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE opensToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN :deltaMinutes ELSE minutesUsedToday + :deltaMinutes END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE packageName = :packageName"
    )
    suspend fun addMinutesToAppRule(packageName: String, deltaMinutes: Int, dateKey: String)

    // --- Blocked Websites ---
    @Query("SELECT * FROM blocked_websites ORDER BY category ASC, domain ASC")
    fun observeBlockedWebsites(): Flow<List<BlockedWebsiteEntity>>

    @Query("SELECT * FROM blocked_websites WHERE isEnabled = 1")
    fun observeEnabledBlockedWebsites(): Flow<List<BlockedWebsiteEntity>>

    @Query("SELECT * FROM blocked_websites ORDER BY category ASC, domain ASC")
    suspend fun getAllBlockedWebsitesOnce(): List<BlockedWebsiteEntity>

    @Query("SELECT * FROM blocked_websites WHERE isEnabled = 1")
    suspend fun getEnabledBlockedWebsitesOnce(): List<BlockedWebsiteEntity>

    @Query("SELECT * FROM blocked_websites WHERE domain = :domain LIMIT 1")
    suspend fun getBlockedWebsiteByDomain(domain: String): BlockedWebsiteEntity?

    @Query("SELECT * FROM blocked_websites WHERE groupId = :groupId")
    suspend fun getWebsitesInGroup(groupId: Long): List<BlockedWebsiteEntity>

    @Query("UPDATE blocked_websites SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroupFromWebsites(groupId: Long)

    @Query("DELETE FROM blocked_websites WHERE groupId = :groupId")
    suspend fun deleteWebsitesInGroup(groupId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBlockedWebsite(site: BlockedWebsiteEntity): Long

    @Update
    suspend fun updateBlockedWebsite(site: BlockedWebsiteEntity)

    @Query("DELETE FROM blocked_websites WHERE id = :id")
    suspend fun deleteBlockedWebsite(id: Long)

    @Query("DELETE FROM blocked_websites WHERE domain = :domain")
    suspend fun deleteBlockedWebsiteByDomain(domain: String)

    @Query("DELETE FROM blocked_websites")
    suspend fun clearAllBlockedWebsites()

    @Query(
        "UPDATE blocked_websites SET blockedCountToday = 0, minutesUsedToday = 0, " +
            "opensToday = 0, pausesCompletedToday = 0, pausesResistedToday = 0, reopenCooldownUntilMillis = 0, lastResetDate = :dateKey " +
            "WHERE lastResetDate != :dateKey"
    )
    suspend fun resetDailyWebsiteCounts(dateKey: String)

    @Query("UPDATE blocked_websites SET reopenCooldownUntilMillis = :untilMillis WHERE domain = :domain")
    suspend fun setWebsiteReopenCooldownUntil(domain: String, untilMillis: Long)

    @Query(
        "UPDATE blocked_websites SET " +
            "blockedCountToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE blockedCountToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN :deltaMinutes ELSE minutesUsedToday + :deltaMinutes END, " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE opensToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE id = :websiteId"
    )
    suspend fun addMinutesToWebsite(websiteId: Long, deltaMinutes: Int, dateKey: String)

    @Query(
        "UPDATE blocked_websites SET " +
            "blockedCountToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE blockedCountToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN :deltaMinutes ELSE minutesUsedToday + :deltaMinutes END, " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE opensToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE domain = :domain"
    )
    suspend fun addMinutesToWebsiteByDomain(domain: String, deltaMinutes: Int, dateKey: String)

    @Query(
        "UPDATE blocked_websites SET " +
            "blockedCountToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE blockedCountToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE opensToday + 1 END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE pausesCompletedToday + 1 END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE domain = :domain"
    )
    suspend fun recordWebsiteOpenAndPauseCompleted(domain: String, dateKey: String)

    @Query(
        "UPDATE blocked_websites SET " +
            "blockedCountToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE blockedCountToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE opensToday + 1 END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "lastResetDate = :dateKey " +
            "WHERE domain = :domain"
    )
    suspend fun recordPassiveWebsiteOpen(domain: String, dateKey: String)

    @Query(
        "UPDATE blocked_websites SET " +
            "blockedCountToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE blockedCountToday END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE opensToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE pausesResistedToday + 1 END, " +
            "lastResetDate = :dateKey " +
            "WHERE domain = :domain"
    )
    suspend fun recordPauseResistedForWebsite(domain: String, dateKey: String)

    @Query(
        "UPDATE blocked_websites SET " +
            "blockedCountToday = CASE WHEN lastResetDate != :dateKey THEN 1 ELSE blockedCountToday + 1 END, " +
            "minutesUsedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE minutesUsedToday END, " +
            "opensToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE opensToday END, " +
            "pausesCompletedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesCompletedToday END, " +
            "pausesResistedToday = CASE WHEN lastResetDate != :dateKey THEN 0 ELSE pausesResistedToday END, " +
            "blockedCountTotal = blockedCountTotal + 1, lastResetDate = :dateKey " +
            "WHERE domain = :domain"
    )
    suspend fun incrementWebsiteBlockedCount(domain: String, dateKey: String)

    // --- Daily Stats ---
    @Query("SELECT * FROM daily_stats WHERE dateKey >= :fromDateKey ORDER BY dateKey ASC")
    fun observeDailyStatsSince(fromDateKey: String): Flow<List<DailyStatEntity>>

    @Query("SELECT * FROM daily_stats WHERE dateKey >= :fromDateKey ORDER BY dateKey ASC")
    suspend fun getDailyStatsSinceOnce(fromDateKey: String): List<DailyStatEntity>

    @Query("SELECT * FROM daily_stats WHERE dateKey = :dateKey")
    suspend fun getDailyStat(dateKey: String): DailyStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyStat(stat: DailyStatEntity)

    // --- App Daily Stats ---
    @Query("SELECT * FROM app_daily_stats WHERE dateKey >= :fromDateKey ORDER BY minutesUsed DESC")
    fun observeAppDailyStatsSince(fromDateKey: String): Flow<List<AppDailyStatEntity>>

    @Query("SELECT * FROM app_daily_stats WHERE dateKey = :dateKey AND packageName = :packageName")
    suspend fun getAppDailyStat(dateKey: String, packageName: String): AppDailyStatEntity?

    @Query("SELECT * FROM app_daily_stats WHERE dateKey = :dateKey")
    suspend fun getAppDailyStatsForDateOnce(dateKey: String): List<AppDailyStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppDailyStat(stat: AppDailyStatEntity)

    @Query("DELETE FROM app_daily_stats WHERE dateKey = :dateKey")
    suspend fun deleteAppDailyStatsForDate(dateKey: String)

    // --- Session Logs ---
    @Query("SELECT * FROM session_logs ORDER BY startedAt DESC LIMIT 25")
    fun observeRecentSessions(): Flow<List<SessionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionLog(log: SessionLogEntity): Long

    @Query("UPDATE session_logs SET actualSeconds = :actualSeconds, completed = :completed WHERE id = :id")
    suspend fun updateSessionLog(id: Long, actualSeconds: Int, completed: Boolean)

    // --- Blocking Schedules ---
    @Query("SELECT * FROM blocking_schedules ORDER BY startMinutesOfDay ASC, createdAt ASC")
    fun observeSchedules(): Flow<List<BlockingScheduleEntity>>

    @Query("SELECT * FROM blocking_schedules ORDER BY startMinutesOfDay ASC, createdAt ASC")
    suspend fun getSchedulesOnce(): List<BlockingScheduleEntity>

    @Query("SELECT * FROM blocking_schedules WHERE isEnabled = 1")
    suspend fun getEnabledSchedulesOnce(): List<BlockingScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: BlockingScheduleEntity): Long

    @Query("DELETE FROM blocking_schedules WHERE id = :id")
    suspend fun deleteScheduleById(id: Long)

    @Query("DELETE FROM blocking_schedules")
    suspend fun clearAllSchedules()

    // --- Focus Presets ---
    @Query("SELECT * FROM focus_presets ORDER BY createdAt ASC")
    fun observeFocusPresets(): Flow<List<FocusPresetEntity>>

    @Query("SELECT * FROM focus_presets ORDER BY createdAt ASC")
    suspend fun getFocusPresetsOnce(): List<FocusPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFocusPreset(preset: FocusPresetEntity): Long

    @Query("DELETE FROM focus_presets WHERE id = :id")
    suspend fun deleteFocusPresetById(id: Long)

    @Query("DELETE FROM focus_presets")
    suspend fun clearAllFocusPresets()
}
