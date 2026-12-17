package com.example.data.system

import com.example.data.local.AppGroupEntity
import com.example.data.local.AppRuleEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.FocusPresetEntity
import com.example.data.local.StillpointSettings
import org.json.JSONArray
import org.json.JSONObject

data class LimitsBackupSummary(
    val groupCount: Int,
    val appRuleCount: Int,
    val websiteCount: Int,
    val scheduleCount: Int,
    val focusPresetCount: Int,
    val exportedAtMillis: Long = 0L,
    val groupedAppRuleCount: Int = 0,
    val individualAppRuleCount: Int = appRuleCount - groupedAppRuleCount
) {
    val totalItems: Int
        get() = groupCount + appRuleCount + websiteCount + scheduleCount + focusPresetCount

    fun formatCountsLine(): String {
        val parts = buildList {
            if (groupCount > 0) {
                val base = "$groupCount ${if (groupCount == 1) "group" else "groups"}"
                if (groupedAppRuleCount > 0) {
                    add("$base ($groupedAppRuleCount ${if (groupedAppRuleCount == 1) "app" else "apps"})")
                } else {
                    add(base)
                }
            }
            if (individualAppRuleCount > 0) {
                add(
                    "$individualAppRuleCount individual ${if (individualAppRuleCount == 1) "app" else "apps"}"
                )
            } else if (groupCount == 0 && appRuleCount > 0) {
                add("$appRuleCount ${if (appRuleCount == 1) "app" else "apps"}")
            }
            if (websiteCount > 0) add("$websiteCount ${if (websiteCount == 1) "website" else "websites"}")
            if (scheduleCount > 0) add("$scheduleCount ${if (scheduleCount == 1) "schedule" else "schedules"}")
            if (focusPresetCount > 0) add("$focusPresetCount ${if (focusPresetCount == 1) "focus profile" else "focus profiles"}")
        }
        return if (parts.isEmpty()) "0 limits" else parts.joinToString(" • ")
    }
}

data class LimitsBackupSettings(
    val dailyGoalMinutes: Int = 120,
    val defaultMindfulSessionMinutes: Int = StillpointSettings.DEFAULT_MINDFUL_SESSION_MINUTES,
    val mindfulPauseGloballyEnabled: Boolean = true,
    val mindfulPausePresenceCheckEnabled: Boolean = false,
    val ignoredOverviewPackages: Set<String> = emptySet(),
    val appGuardAllExceptMode: Boolean = false,
    val appGuardExcludedPackages: Set<String> = emptySet(),
    val appGuardAllExceptGroupId: Long? = null,
    val floatingTimerScale: Float = StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE,
    val floatingTimerOpacity: Float = StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY
)

data class LimitsBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val groups: List<AppGroupEntity>,
    val appRules: List<AppRuleEntity>,
    val blockedWebsites: List<BlockedWebsiteEntity>,
    val schedules: List<BlockingScheduleEntity>,
    val focusPresets: List<FocusPresetEntity>,
    val limitSettings: LimitsBackupSettings? = null
) {
    val groupedAppRules: List<AppRuleEntity>
        get() = appRules.filter { it.groupId != null }

    val individualAppRules: List<AppRuleEntity>
        get() = appRules.filter { it.groupId == null }

    fun toSummary(): LimitsBackupSummary {
        val groupedCount = appRules.count { it.groupId != null }
        val individualCount = appRules.size - groupedCount
        return LimitsBackupSummary(
            groupCount = groups.size,
            appRuleCount = appRules.size,
            websiteCount = blockedWebsites.size,
            scheduleCount = schedules.size,
            focusPresetCount = focusPresets.size,
            exportedAtMillis = exportedAtMillis,
            groupedAppRuleCount = groupedCount,
            individualAppRuleCount = individualCount
        )
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

/**
 * Serializes and deserializes all Still Point limits, groups (with their member apps & websites
 * nested directly inside each group), individual standalone app & website limits, schedules,
 * focus profiles, and limit preferences into a self-contained, human-readable JSON backup file.
 */
object LimitsBackupManager {
    private const val APP_IDENTIFIER = "Still Point"

    fun suggestedBackupFileName(dateKey: String = DateUtils.todayKey()): String {
        return "stillpoint-limits-backup-$dateKey.json"
    }

    fun encodeToJson(payload: LimitsBackupPayload): String {
        val groupNameById = payload.groups.associate { it.id to it.name }
        val rulesByGroupId = payload.appRules.filter { it.groupId != null }.groupBy { it.groupId!! }
        val websitesByGroupId = payload.blockedWebsites.filter { it.groupId != null }.groupBy { it.groupId!! }
        val individualRules = payload.appRules.filter { it.groupId == null }
        val individualWebsites = payload.blockedWebsites.filter { it.groupId == null }

        val root = JSONObject().apply {
            put("app", APP_IDENTIFIER)
            put("schemaVersion", payload.schemaVersion)
            put("exportedAtMillis", payload.exportedAtMillis)

            // Groups include nested appRules & blockedWebsites so group memberships are crystal-clear
            put(
                "groups",
                JSONArray().apply {
                    payload.groups.forEach { g ->
                        val memberRules = rulesByGroupId[g.id].orEmpty()
                        val memberSites = websitesByGroupId[g.id].orEmpty()
                        put(
                            JSONObject().apply {
                                put("id", g.id)
                                put("name", g.name)
                                put("dailyLimitMinutes", g.dailyLimitMinutes)
                                put("colorArgb", g.colorArgb)
                                put("isEnabled", g.isEnabled)
                                put("grayscaleEnabled", g.grayscaleEnabled)
                                put("lockAfterDailyGoal", g.lockAfterDailyGoal)
                                put("fixedSessionMinutes", g.fixedSessionMinutes)
                                val cooldownSec = g.effectiveReopenCooldownSeconds
                                put("reopenCooldownMinutes", cooldownSec / 60)
                                put("reopenCooldownSeconds", cooldownSec)
                                put("createdAt", g.createdAt)
                                put(
                                    "appRules",
                                    JSONArray().apply {
                                        memberRules.forEach { r ->
                                            put(encodeAppRule(r, groupName = g.name))
                                        }
                                    }
                                )
                                put(
                                    "blockedWebsites",
                                    JSONArray().apply {
                                        memberSites.forEach { w ->
                                            put(encodeWebsite(w, groupName = g.name))
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )

            // Explicit standalone/individual app limits (not in any group)
            put(
                "individualAppRules",
                JSONArray().apply {
                    individualRules.forEach { r ->
                        put(encodeAppRule(r, groupName = null))
                    }
                }
            )

            // Explicit standalone/individual website limits (not in any group)
            put(
                "individualWebsites",
                JSONArray().apply {
                    individualWebsites.forEach { w ->
                        put(encodeWebsite(w, groupName = null))
                    }
                }
            )

            // Full flat list of ALL app rules (both grouped and individual) for full backward compatibility
            put(
                "appRules",
                JSONArray().apply {
                    payload.appRules.forEach { r ->
                        put(encodeAppRule(r, groupName = r.groupId?.let { groupNameById[it] }))
                    }
                }
            )

            // Full flat list of ALL blocked websites (both grouped and individual)
            put(
                "blockedWebsites",
                JSONArray().apply {
                    payload.blockedWebsites.forEach { w ->
                        put(encodeWebsite(w, groupName = w.groupId?.let { groupNameById[it] }))
                    }
                }
            )

            put(
                "schedules",
                JSONArray().apply {
                    payload.schedules.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("name", s.name)
                                put("startMinutesOfDay", s.startMinutesOfDay)
                                put("endMinutesOfDay", s.endMinutesOfDay)
                                put("daysOfWeekMask", s.daysOfWeekMask)
                                put("mode", s.mode)
                                put("dayRulesJson", s.dayRulesJson)
                                put("targetPackagesCsv", s.targetPackagesCsv)
                                put("targetGroupIdsCsv", s.targetGroupIdsCsv)
                                put("targetDomainsCsv", s.targetDomainsCsv)
                                put("isEnabled", s.isEnabled)
                                put("createdAt", s.createdAt)
                            }
                        )
                    }
                }
            )

            put(
                "focusPresets",
                JSONArray().apply {
                    payload.focusPresets.forEach { p ->
                        put(
                            JSONObject().apply {
                                put("name", p.name)
                                put("timerMode", p.timerMode)
                                put("durationMinutes", p.durationMinutes)
                                put("pomodoroWorkMinutes", p.pomodoroWorkMinutes)
                                put("pomodoroBreakMinutes", p.pomodoroBreakMinutes)
                                put("pomodoroCycles", p.pomodoroCycles)
                                put("targetGroupIdsCsv", p.targetGroupIdsCsv)
                                put("targetPackagesCsv", p.targetPackagesCsv)
                                put("targetDomainsCsv", p.targetDomainsCsv)
                                put("createdAt", p.createdAt)
                            }
                        )
                    }
                }
            )

            payload.limitSettings?.let { ls ->
                put(
                    "limitSettings",
                    JSONObject().apply {
                        put("dailyGoalMinutes", ls.dailyGoalMinutes)
                        put("defaultMindfulSessionMinutes", ls.defaultMindfulSessionMinutes)
                        put("mindfulPauseGloballyEnabled", ls.mindfulPauseGloballyEnabled)
                        put("mindfulPausePresenceCheckEnabled", ls.mindfulPausePresenceCheckEnabled)
                        put("ignoredOverviewPackages", JSONArray(ls.ignoredOverviewPackages.sorted()))
                        put("appGuardAllExceptMode", ls.appGuardAllExceptMode)
                        put("appGuardExcludedPackages", JSONArray(ls.appGuardExcludedPackages.sorted()))
                        if (ls.appGuardAllExceptGroupId != null) {
                            put("appGuardAllExceptGroupId", ls.appGuardAllExceptGroupId)
                        } else {
                            put("appGuardAllExceptGroupId", JSONObject.NULL)
                        }
                        put("floatingTimerScale", ls.floatingTimerScale.toDouble())
                        put("floatingTimerOpacity", ls.floatingTimerOpacity.toDouble())
                    }
                )
            }
        }
        return root.toString(2)
    }

    private fun encodeAppRule(r: AppRuleEntity, groupName: String?): JSONObject {
        return JSONObject().apply {
            put("packageName", r.packageName)
            put("appName", r.appName)
            if (r.groupId != null) put("groupId", r.groupId) else put("groupId", JSONObject.NULL)
            if (!groupName.isNullOrBlank()) put("groupName", groupName) else put("groupName", JSONObject.NULL)
            put("individualLimitMinutes", r.individualLimitMinutes)
            put("mindfulPauseSeconds", r.mindfulPauseSeconds)
            put("mindfulPauseEnabled", r.mindfulPauseEnabled)
            put("maxDailyOpens", r.maxDailyOpens)
            put("isEnabled", r.isEnabled)
            put("isManuallyBlocked", r.isManuallyBlocked)
            put("grayscaleEnabled", r.grayscaleEnabled)
            put("grayscaleExemptFromGroup", r.grayscaleExemptFromGroup)
            put("fixedSessionMinutes", r.fixedSessionMinutes)
            val cooldownSec = r.effectiveReopenCooldownSeconds
            put("reopenCooldownMinutes", cooldownSec / 60)
            put("reopenCooldownSeconds", cooldownSec)
        }
    }

    private fun encodeWebsite(w: BlockedWebsiteEntity, groupName: String?): JSONObject {
        return JSONObject().apply {
            put("domain", w.domain)
            put("category", w.category)
            if (w.groupId != null) put("groupId", w.groupId) else put("groupId", JSONObject.NULL)
            if (!groupName.isNullOrBlank()) put("groupName", groupName) else put("groupName", JSONObject.NULL)
            put("individualLimitMinutes", w.individualLimitMinutes)
            put("mindfulPauseSeconds", w.mindfulPauseSeconds)
            put("mindfulPauseEnabled", w.mindfulPauseEnabled)
            put("maxDailyOpens", w.maxDailyOpens)
            put("isEnabled", w.isEnabled)
            put("isManuallyBlocked", w.isManuallyBlocked)
            put("grayscaleEnabled", w.grayscaleEnabled)
            put("reopenCooldownSeconds", w.reopenCooldownSeconds)
        }
    }

    fun decodeFromJson(rawJson: String): LimitsBackupPayload {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Backup file is empty.")
        }
        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalArgumentException("This file is not a valid Still Point JSON backup.", e)
        }

        val hasAnyLimitsSection = root.has("groups") ||
            root.has("appRules") ||
            root.has("individualAppRules") ||
            root.has("blockedWebsites") ||
            root.has("individualWebsites") ||
            root.has("schedules") ||
            root.has("focusPresets")
        if (!hasAnyLimitsSection) {
            throw IllegalArgumentException("Backup file does not contain Still Point limits data.")
        }

        val schemaVersion = root.optInt("schemaVersion", LimitsBackupPayload.CURRENT_SCHEMA_VERSION)
        if (schemaVersion <= 0) {
            throw IllegalArgumentException("Unsupported backup schema version.")
        }
        val exportedAtMillis = root.optLong("exportedAtMillis", 0L)

        val groups = mutableListOf<AppGroupEntity>()
        val groupIdByLowerName = LinkedHashMap<String, Long>()
        val validGroupIds = HashSet<Long>()
        val rulesByPackage = LinkedHashMap<String, AppRuleEntity>()
        val sitesByDomain = LinkedHashMap<String, BlockedWebsiteEntity>()

        var nextSyntheticGroupId = 1_000_000L
        root.optJSONArray("groups")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val rawId = obj.optNullableLong("id")
                val effectiveId = rawId ?: nextSyntheticGroupId++
                validGroupIds.add(effectiveId)
                groupIdByLowerName.putIfAbsent(name.lowercase(), effectiveId)
                groups.add(
                    AppGroupEntity(
                        id = effectiveId,
                        name = name,
                        dailyLimitMinutes = obj.optInt("dailyLimitMinutes", 0).coerceIn(0, 600),
                        colorArgb = obj.optLong("colorArgb", 0xFF1E6F5CL),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        grayscaleEnabled = obj.optBoolean("grayscaleEnabled", false),
                        lockAfterDailyGoal = obj.optBoolean("lockAfterDailyGoal", false),
                        fixedSessionMinutes = obj.optInt("fixedSessionMinutes", 0).coerceIn(0, 240),
                        reopenCooldownMinutes = run {
                            val sec = if (obj.has("reopenCooldownSeconds")) {
                                obj.optInt("reopenCooldownSeconds", 0).coerceIn(0, 14_400)
                            } else {
                                (obj.optInt("reopenCooldownMinutes", 0).coerceIn(0, 240)) * 60
                            }
                            sec / 60
                        },
                        reopenCooldownSeconds = if (obj.has("reopenCooldownSeconds")) {
                            obj.optInt("reopenCooldownSeconds", 0).coerceIn(0, 14_400)
                        } else {
                            (obj.optInt("reopenCooldownMinutes", 0).coerceIn(0, 240)) * 60
                        },
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )

                // Decode any app rules nested directly inside this group object
                val nestedApps = obj.optJSONArray("appRules") ?: obj.optJSONArray("apps")
                nestedApps?.let { appsArr ->
                    for (j in 0 until appsArr.length()) {
                        val ruleObj = appsArr.optJSONObject(j) ?: continue
                        val parsed = decodeAppRule(
                            obj = ruleObj,
                            forcedGroupId = effectiveId,
                            validGroupIds = validGroupIds,
                            groupIdByLowerName = groupIdByLowerName
                        ) ?: continue
                        rulesByPackage[parsed.packageName] = parsed
                    }
                }

                // Decode any websites nested directly inside this group object
                val nestedSites = obj.optJSONArray("blockedWebsites") ?: obj.optJSONArray("websites")
                nestedSites?.let { sitesArr ->
                    for (j in 0 until sitesArr.length()) {
                        val siteObj = sitesArr.optJSONObject(j) ?: continue
                        val parsed = decodeWebsite(
                            obj = siteObj,
                            forcedGroupId = effectiveId,
                            validGroupIds = validGroupIds,
                            groupIdByLowerName = groupIdByLowerName
                        ) ?: continue
                        sitesByDomain[parsed.domain] = parsed
                    }
                }
            }
        }

        // Decode flat top-level appRules (merges v1 backups and any rules not already decoded via groups)
        root.optJSONArray("appRules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = decodeAppRule(
                    obj = obj,
                    forcedGroupId = null,
                    validGroupIds = validGroupIds,
                    groupIdByLowerName = groupIdByLowerName
                ) ?: continue
                val existing = rulesByPackage[parsed.packageName]
                // Prefer grouped version if already decoded under a group
                if (existing == null || (existing.groupId == null && parsed.groupId != null)) {
                    rulesByPackage[parsed.packageName] = parsed
                }
            }
        }

        // Decode explicit standalone individualAppRules (always ungrouped unless already grouped)
        root.optJSONArray("individualAppRules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = decodeAppRule(
                    obj = obj,
                    forcedGroupId = null,
                    validGroupIds = validGroupIds,
                    groupIdByLowerName = groupIdByLowerName
                )?.copy(groupId = null, grayscaleExemptFromGroup = false) ?: continue
                if (parsed.packageName !in rulesByPackage) {
                    rulesByPackage[parsed.packageName] = parsed
                }
            }
        }

        // Decode flat top-level blockedWebsites
        root.optJSONArray("blockedWebsites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = decodeWebsite(
                    obj = obj,
                    forcedGroupId = null,
                    validGroupIds = validGroupIds,
                    groupIdByLowerName = groupIdByLowerName
                ) ?: continue
                val existing = sitesByDomain[parsed.domain]
                if (existing == null || (existing.groupId == null && parsed.groupId != null)) {
                    sitesByDomain[parsed.domain] = parsed
                }
            }
        }

        // Decode explicit standalone individualWebsites
        root.optJSONArray("individualWebsites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = decodeWebsite(
                    obj = obj,
                    forcedGroupId = null,
                    validGroupIds = validGroupIds,
                    groupIdByLowerName = groupIdByLowerName
                )?.copy(groupId = null) ?: continue
                if (parsed.domain !in sitesByDomain) {
                    sitesByDomain[parsed.domain] = parsed
                }
            }
        }

        val schedules = mutableListOf<BlockingScheduleEntity>()
        root.optJSONArray("schedules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                schedules.add(
                    BlockingScheduleEntity(
                        name = name,
                        startMinutesOfDay = obj.optInt("startMinutesOfDay", 22 * 60).coerceIn(0, 1439),
                        endMinutesOfDay = obj.optInt("endMinutesOfDay", 7 * 60).coerceIn(0, 1439),
                        daysOfWeekMask = obj.optInt("daysOfWeekMask", BlockingScheduleEntity.ALL_DAYS_MASK),
                        mode = obj.optString("mode", BlockingScheduleEntity.MODE_FULL_BLOCK),
                        dayRulesJson = obj.optString("dayRulesJson", ""),
                        targetPackagesCsv = obj.optString("targetPackagesCsv", ""),
                        targetGroupIdsCsv = obj.optString("targetGroupIdsCsv", ""),
                        targetDomainsCsv = obj.optString("targetDomainsCsv", ""),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val focusPresets = mutableListOf<FocusPresetEntity>()
        root.optJSONArray("focusPresets")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                focusPresets.add(
                    FocusPresetEntity(
                        name = name,
                        timerMode = obj.optString("timerMode", FocusPresetEntity.TIMER_MODE_FIXED),
                        durationMinutes = obj.optInt("durationMinutes", 45).coerceIn(0, 480),
                        pomodoroWorkMinutes = obj.optInt("pomodoroWorkMinutes", 25).coerceIn(5, 180),
                        pomodoroBreakMinutes = obj.optInt("pomodoroBreakMinutes", 5).coerceIn(0, 60),
                        pomodoroCycles = obj.optInt("pomodoroCycles", 4).coerceIn(0, 20),
                        targetGroupIdsCsv = obj.optString("targetGroupIdsCsv", ""),
                        targetPackagesCsv = obj.optString("targetPackagesCsv", ""),
                        targetDomainsCsv = obj.optString("targetDomainsCsv", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val limitSettings = root.optJSONObject("limitSettings")?.let { obj ->
            val rawScale = obj.optDouble(
                "floatingTimerScale",
                StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE.toDouble()
            ).toFloat()
            val rawOpacity = obj.optDouble(
                "floatingTimerOpacity",
                StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY.toDouble()
            ).toFloat()
            LimitsBackupSettings(
                dailyGoalMinutes = obj.optInt("dailyGoalMinutes", 120).coerceIn(15, 600),
                defaultMindfulSessionMinutes = obj.optInt(
                    "defaultMindfulSessionMinutes",
                    StillpointSettings.DEFAULT_MINDFUL_SESSION_MINUTES
                ).coerceIn(
                    StillpointSettings.MIN_MINDFUL_SESSION_MINUTES,
                    StillpointSettings.MAX_MINDFUL_SESSION_MINUTES
                ),
                mindfulPauseGloballyEnabled = obj.optBoolean("mindfulPauseGloballyEnabled", true),
                mindfulPausePresenceCheckEnabled = obj.optBoolean("mindfulPausePresenceCheckEnabled", false),
                ignoredOverviewPackages = obj.optStringSet("ignoredOverviewPackages"),
                appGuardAllExceptMode = obj.optBoolean("appGuardAllExceptMode", false),
                appGuardExcludedPackages = obj.optStringSet("appGuardExcludedPackages"),
                appGuardAllExceptGroupId = obj.optNullableLong("appGuardAllExceptGroupId"),
                floatingTimerScale = if (rawScale.isNaN()) {
                    StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE
                } else {
                    rawScale.coerceIn(
                        StillpointSettings.MIN_FLOATING_TIMER_SCALE,
                        StillpointSettings.MAX_FLOATING_TIMER_SCALE
                    )
                },
                floatingTimerOpacity = if (rawOpacity.isNaN()) {
                    StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY
                } else {
                    rawOpacity.coerceIn(
                        StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
                        StillpointSettings.MAX_FLOATING_TIMER_OPACITY
                    )
                }
            )
        }

        return LimitsBackupPayload(
            schemaVersion = schemaVersion,
            exportedAtMillis = exportedAtMillis,
            groups = groups,
            appRules = rulesByPackage.values.toList(),
            blockedWebsites = sitesByDomain.values.toList(),
            schedules = schedules,
            focusPresets = focusPresets,
            limitSettings = limitSettings
        )
    }

    private fun decodeAppRule(
        obj: JSONObject,
        forcedGroupId: Long?,
        validGroupIds: Set<Long>,
        groupIdByLowerName: Map<String, Long>
    ): AppRuleEntity? {
        val pkg = obj.optString("packageName", "").trim()
        if (pkg.isEmpty()) return null
        val appName = obj.optString("appName", pkg).trim().ifEmpty { pkg }
        val resolvedGroupId = forcedGroupId ?: run {
            val rawId = obj.optNullableLong("groupId")
            when {
                rawId != null && rawId in validGroupIds -> rawId
                else -> {
                    val gName = obj.optNullableString("groupName")?.lowercase()
                    gName?.let { groupIdByLowerName[it] } ?: rawId
                }
            }
        }
        val grayscaleEnabled = obj.optBoolean("grayscaleEnabled", false)
        val exempt = obj.optBoolean("grayscaleExemptFromGroup", false) &&
            resolvedGroupId != null &&
            !grayscaleEnabled
        val defaultLimit = if (resolvedGroupId != null) 0 else 30
        val defaultOpens = if (resolvedGroupId != null) 0 else 6
        return AppRuleEntity(
            packageName = pkg,
            appName = appName,
            groupId = resolvedGroupId,
            individualLimitMinutes = obj.optInt("individualLimitMinutes", defaultLimit).coerceIn(0, 600),
            mindfulPauseSeconds = obj.optInt("mindfulPauseSeconds", 10).coerceIn(0, 120),
            mindfulPauseEnabled = obj.optBoolean("mindfulPauseEnabled", true),
            maxDailyOpens = obj.optInt("maxDailyOpens", defaultOpens).coerceIn(0, 100),
            isEnabled = obj.optBoolean("isEnabled", true),
            isManuallyBlocked = obj.optBoolean("isManuallyBlocked", false),
            grayscaleEnabled = grayscaleEnabled,
            grayscaleExemptFromGroup = exempt,
            fixedSessionMinutes = obj.optInt("fixedSessionMinutes", 0).coerceIn(0, 240),
            reopenCooldownMinutes = run {
                val sec = if (obj.has("reopenCooldownSeconds")) {
                    obj.optInt("reopenCooldownSeconds", 0).coerceIn(0, 14_400)
                } else {
                    (obj.optInt("reopenCooldownMinutes", 0).coerceIn(0, 240)) * 60
                }
                sec / 60
            },
            reopenCooldownSeconds = if (obj.has("reopenCooldownSeconds")) {
                obj.optInt("reopenCooldownSeconds", 0).coerceIn(0, 14_400)
            } else {
                (obj.optInt("reopenCooldownMinutes", 0).coerceIn(0, 240)) * 60
            }
        )
    }

    private fun decodeWebsite(
        obj: JSONObject,
        forcedGroupId: Long?,
        validGroupIds: Set<Long>,
        groupIdByLowerName: Map<String, Long>
    ): BlockedWebsiteEntity? {
        val rawDomain = obj.optString("domain", "").trim().lowercase()
        if (rawDomain.isEmpty()) return null
        val resolvedGroupId = forcedGroupId ?: run {
            val rawId = obj.optNullableLong("groupId")
            when {
                rawId != null && rawId in validGroupIds -> rawId
                else -> {
                    val gName = obj.optNullableString("groupName")?.lowercase()
                    gName?.let { groupIdByLowerName[it] } ?: rawId
                }
            }
        }
        return BlockedWebsiteEntity(
            domain = rawDomain,
            category = obj.optString("category", "Custom").trim().ifEmpty { "Custom" },
            groupId = resolvedGroupId,
            individualLimitMinutes = obj.optInt("individualLimitMinutes", 0).coerceIn(0, 600),
            mindfulPauseSeconds = obj.optInt("mindfulPauseSeconds", 10).coerceIn(0, 120),
            mindfulPauseEnabled = obj.optBoolean("mindfulPauseEnabled", true),
            maxDailyOpens = obj.optInt("maxDailyOpens", 0).coerceIn(0, 100),
            isEnabled = obj.optBoolean("isEnabled", true),
            isManuallyBlocked = obj.optBoolean("isManuallyBlocked", false),
            grayscaleEnabled = obj.optBoolean("grayscaleEnabled", false),
            reopenCooldownSeconds = if (obj.has("reopenCooldownSeconds")) {
                obj.optInt("reopenCooldownSeconds", 0).coerceIn(0, 14_400)
            } else {
                (obj.optInt("reopenCooldownMinutes", 0).coerceIn(0, 240)) * 60
            }
        )
    }

    fun remapGroupIdsCsv(csv: String, groupIdMap: Map<Long, Long>): String {
        val remapped = DateUtils.parseLongCsv(csv).mapNotNull { oldId -> groupIdMap[oldId] }.distinct()
        return remapped.joinToString(",")
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        val raw = opt(key) ?: return null
        val parsed = when (raw) {
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull()
            else -> null
        }
        return parsed?.takeIf { it > 0L }
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optStringSet(key: String): Set<String> {
        val arr = optJSONArray(key) ?: return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }
}
