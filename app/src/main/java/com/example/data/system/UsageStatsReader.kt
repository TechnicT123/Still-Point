package com.example.data.system

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceAppUsage(
    val packageName: String,
    val minutes: Int,
    val opensCount: Int
)

data class RawUsageEvent(
    val packageName: String,
    val className: String?,
    val eventType: Int,
    val timestamp: Long
)

class UsageStatsReader(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
        } catch (_: Exception) {
            AppOpsManager.MODE_IGNORED
        }
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT -> {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.PACKAGE_USAGE_STATS
                ) == PackageManager.PERMISSION_GRANTED
            }
            else -> false
        }
    }

    fun openUsageAccessIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getIgnoredSystemAndLauncherPackages(): Set<String> {
        val ignored = HashSet<String>(TRANSIENT_OVERLAY_PACKAGES)
        ignored.add(context.packageName)
        ignored.addAll(KNOWN_LAUNCHER_PACKAGES)
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            for (info in resolved) {
                info.activityInfo?.packageName?.let { ignored.add(it) }
            }
        } catch (_: Exception) {
            // Fallback to known launcher list only
        }
        try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { imi ->
                imi.packageName?.takeIf { it.isNotEmpty() }?.let { ignored.add(it) }
            }
        } catch (_: Exception) {
        }
        return ignored
    }

    suspend fun getDailyUsageForDay(daysAgo: Int): Map<String, DeviceAppUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission()) return@withContext emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext emptyMap()

        val start = DateUtils.startOfDayMillis(daysAgo)
        val end = if (daysAgo == 0) System.currentTimeMillis() else DateUtils.endOfDayMillis(daysAgo)
        if (end <= start) return@withContext emptyMap()

        val events = try {
            usm.queryEvents(start, end)
        } catch (_: Exception) {
            null
        } ?: return@withContext emptyMap()

        val rawEvents = ArrayList<RawUsageEvent>(256)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp
            if (ts < start || ts > end) continue
            rawEvents.add(
                RawUsageEvent(
                    packageName = pkg,
                    className = event.className,
                    eventType = event.eventType,
                    timestamp = ts
                )
            )
        }

        val isScreenInteractive = if (daysAgo == 0) {
            try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isInteractive ?: true
            } catch (_: Exception) {
                true
            }
        } else {
            false
        }

        computeDailyUsageFromEvents(
            events = rawEvents,
            dayStartMs = start,
            dayEndMs = end,
            ignoredPackages = getIgnoredSystemAndLauncherPackages(),
            selfPackage = context.packageName,
            includeOngoingSessionAtEnd = daysAgo == 0 && isScreenInteractive
        )
    }

    fun getCurrentForegroundPackage(windowMs: Long = 10_000L): String? {
        if (!hasUsageStatsPermission()) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = try {
            usm.queryEvents(now - windowMs, now)
        } catch (_: Exception) {
            null
        } ?: return null
        val event = UsageEvents.Event()
        val rawEvents = ArrayList<RawUsageEvent>(32)
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            rawEvents.add(
                RawUsageEvent(
                    packageName = pkg,
                    className = event.className,
                    eventType = event.eventType,
                    timestamp = event.timeStamp
                )
            )
        }
        return resolveCurrentForegroundPackage(rawEvents)
    }

    private data class ForegroundSegment(
        val packageName: String,
        val startMs: Long,
        val endMs: Long,
        val nextPackageName: String?,
        val endedByScreenOff: Boolean
    )

    companion object {
        const val EVENT_ACTIVITY_RESUMED = 1 // UsageEvents.Event.MOVE_TO_FOREGROUND (API 21+) / ACTIVITY_RESUMED (API 29+)
        const val EVENT_ACTIVITY_PAUSED = 2 // UsageEvents.Event.MOVE_TO_BACKGROUND (API 21+) / ACTIVITY_PAUSED (API 29+)
        const val EVENT_SCREEN_NON_INTERACTIVE = 16 // UsageEvents.Event.SCREEN_NON_INTERACTIVE
        const val EVENT_KEYGUARD_SHOWN = 17 // UsageEvents.Event.KEYGUARD_SHOWN
        const val EVENT_ACTIVITY_STOPPED = 23 // UsageEvents.Event.ACTIVITY_STOPPED
        const val EVENT_DEVICE_SHUTDOWN = 26 // UsageEvents.Event.DEVICE_SHUTDOWN

        private const val PRE_GATE_FLASH_THRESHOLD_MS = 2_500L

        val TRANSIENT_OVERLAY_PACKAGES: Set<String> = setOf(
            "android",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )

        private val KNOWN_LAUNCHER_PACKAGES: Set<String> = setOf(
            "com.android.launcher",
            "com.android.launcher2",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.oneplus.launcher",
            "com.oppo.launcher",
            "com.huawei.android.launcher"
        )

        /**
         * Resolves the currently active foreground package from recent usage events,
         * clearing the foreground package if a subsequent PAUSED/STOPPED/screen-off event
         * closed that activity without another app resuming.
         */
        fun resolveCurrentForegroundPackage(events: List<RawUsageEvent>): String? {
            if (events.isEmpty()) return null
            var activePkg: String? = null
            var activeClass: String? = null
            val sorted = events.sortedBy { it.timestamp }
            for (ev in sorted) {
                when (ev.eventType) {
                    EVENT_ACTIVITY_RESUMED -> {
                        val pkg = ev.packageName
                        if (pkg.isEmpty()) continue
                        if (pkg == com.example.service.StillpointAccessibilityService.GOOGLE_APP_PACKAGE &&
                            com.example.service.StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(ev.className)
                        ) {
                            continue
                        }
                        activePkg = pkg
                        activeClass = ev.className
                    }
                    EVENT_ACTIVITY_PAUSED,
                    EVENT_ACTIVITY_STOPPED -> {
                        if (ev.packageName == activePkg) {
                            val classMatches = ev.className.isNullOrEmpty() ||
                                activeClass.isNullOrEmpty() ||
                                ev.className == activeClass
                            if (classMatches) {
                                activePkg = null
                                activeClass = null
                            }
                        }
                    }
                    EVENT_SCREEN_NON_INTERACTIVE,
                    EVENT_KEYGUARD_SHOWN,
                    EVENT_DEVICE_SHUTDOWN -> {
                        activePkg = null
                        activeClass = null
                    }
                }
            }
            return activePkg
        }

        /**
         * Accurately computes per-app foreground time (whole minutes) and real user open counts
         * strictly within [dayStartMs, dayEndMs].
         *
         * Key guarantees:
         * - Rejects any event outside [dayStartMs, dayEndMs] so previous-day activity never leaks in.
         * - Tracks a single active foreground app (prevents phantom multi-app time accumulation).
         * - Keeps the session continuous across intra-app activity transitions (no inflated opens,
         *   and no premature stop when the previous activity's delayed PAUSED/STOPPED arrives).
         * - Stops counting foreground time on screen-off, lock screen, or device shutdown.
         * - Ignores brief (<2.5s) pre-gate flashes immediately intercepted by Still Point so
         *   Mindful Pause intercepts/resists do not double-count or falsely inflate opens.
         */
        fun computeDailyUsageFromEvents(
            events: List<RawUsageEvent>,
            dayStartMs: Long,
            dayEndMs: Long,
            ignoredPackages: Set<String> = emptySet(),
            selfPackage: String = "",
            includeOngoingSessionAtEnd: Boolean = false
        ): Map<String, DeviceAppUsage> {
            if (dayEndMs <= dayStartMs || events.isEmpty()) return emptyMap()

            val dayEvents = events
                .asSequence()
                .filter {
                    it.timestamp in dayStartMs..dayEndMs &&
                        it.packageName.isNotEmpty() &&
                        !(it.packageName == com.example.service.StillpointAccessibilityService.GOOGLE_APP_PACKAGE &&
                            com.example.service.StillpointAccessibilityService.isGoogleAssistantOrGeminiClassName(it.className))
                }
                .sortedBy { it.timestamp }
                .toList()

            if (dayEvents.isEmpty()) return emptyMap()

            val segments = ArrayList<ForegroundSegment>(dayEvents.size / 2 + 4)
            var currentPkg: String? = null
            var currentClass: String? = null
            var sessionStartMs = 0L

            for (ev in dayEvents) {
                when (ev.eventType) {
                    EVENT_ACTIVITY_RESUMED -> {
                        if (ev.packageName == currentPkg) {
                            // Intra-app activity transition: keep foreground session running
                            if (!ev.className.isNullOrEmpty()) {
                                currentClass = ev.className
                            }
                        } else {
                            val prevPkg = currentPkg
                            if (prevPkg != null && ev.timestamp >= sessionStartMs) {
                                segments.add(
                                    ForegroundSegment(
                                        packageName = prevPkg,
                                        startMs = sessionStartMs,
                                        endMs = ev.timestamp,
                                        nextPackageName = ev.packageName,
                                        endedByScreenOff = false
                                    )
                                )
                            }
                            currentPkg = ev.packageName
                            currentClass = ev.className
                            sessionStartMs = ev.timestamp
                        }
                    }

                    EVENT_ACTIVITY_PAUSED,
                    EVENT_ACTIVITY_STOPPED -> {
                        if (ev.packageName == currentPkg) {
                            val classMatches = ev.className.isNullOrEmpty() ||
                                currentClass.isNullOrEmpty() ||
                                ev.className == currentClass
                            if (classMatches && ev.timestamp >= sessionStartMs) {
                                segments.add(
                                    ForegroundSegment(
                                        packageName = ev.packageName,
                                        startMs = sessionStartMs,
                                        endMs = ev.timestamp,
                                        nextPackageName = null,
                                        endedByScreenOff = false
                                    )
                                )
                                currentPkg = null
                                currentClass = null
                                sessionStartMs = 0L
                            }
                        }
                    }

                    EVENT_SCREEN_NON_INTERACTIVE,
                    EVENT_KEYGUARD_SHOWN,
                    EVENT_DEVICE_SHUTDOWN -> {
                        val prevPkg = currentPkg
                        if (prevPkg != null && ev.timestamp >= sessionStartMs) {
                            segments.add(
                                ForegroundSegment(
                                    packageName = prevPkg,
                                    startMs = sessionStartMs,
                                    endMs = ev.timestamp,
                                    nextPackageName = null,
                                    endedByScreenOff = true
                                )
                            )
                        }
                        currentPkg = null
                        currentClass = null
                        sessionStartMs = 0L
                    }
                }
            }

            val trailingPkg = currentPkg
            if (trailingPkg != null && includeOngoingSessionAtEnd && dayEndMs >= sessionStartMs) {
                segments.add(
                    ForegroundSegment(
                        packageName = trailingPkg,
                        startMs = sessionStartMs,
                        endMs = dayEndMs,
                        nextPackageName = null,
                        endedByScreenOff = false
                    )
                )
            }

            val durationsMs = HashMap<String, Long>()
            val openCounts = HashMap<String, Int>()
            var lastCountedUserPkg: String? = null
            var brokeUserSession = true

            for (seg in segments) {
                val pkg = seg.packageName
                val durationMs = (seg.endMs - seg.startMs).coerceAtLeast(0L)

                if (pkg in TRANSIENT_OVERLAY_PACKAGES) {
                    if (seg.endedByScreenOff) {
                        brokeUserSession = true
                        lastCountedUserPkg = null
                    }
                    continue
                }

                if (pkg in ignoredPackages) {
                    // Leaving to home launcher (or screen-off) starts a fresh open next time
                    if (pkg != selfPackage || seg.endedByScreenOff) {
                        brokeUserSession = true
                        lastCountedUserPkg = null
                    }
                    continue
                }

                // Ignore brief pre-gate flash immediately intercepted by Still Point's Mindful Gate
                val isInterceptedPreGateFlash = selfPackage.isNotEmpty() &&
                    pkg != selfPackage &&
                    seg.nextPackageName == selfPackage &&
                    durationMs < PRE_GATE_FLASH_THRESHOLD_MS
                if (isInterceptedPreGateFlash) {
                    continue
                }

                durationsMs[pkg] = (durationsMs[pkg] ?: 0L) + durationMs
                if (brokeUserSession || pkg != lastCountedUserPkg) {
                    openCounts[pkg] = (openCounts[pkg] ?: 0) + 1
                }
                lastCountedUserPkg = pkg
                brokeUserSession = seg.endedByScreenOff
            }

            val result = HashMap<String, DeviceAppUsage>()
            val allPackages = durationsMs.keys + openCounts.keys
            for (pkg in allPackages) {
                val mins = ((durationsMs[pkg] ?: 0L) / 60_000L).toInt()
                val opens = openCounts[pkg] ?: 0
                if (mins > 0 || opens > 0) {
                    result[pkg] = DeviceAppUsage(pkg, mins, opens)
                }
            }
            return result
        }
    }
}
