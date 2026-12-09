package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.PreferencesRepository
import com.example.data.local.StillpointDatabase
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.StillpointRepository
import com.example.data.system.SystemPermissionChecker
import com.example.data.system.UsageStatsReader

class AppContainer(application: Application) {
    val database = StillpointDatabase.getInstance(application)
    val prefs = PreferencesRepository(application)
    val installedAppsProvider = InstalledAppsProvider(application)
    val usageStatsReader = UsageStatsReader(application)
    val permissionChecker = SystemPermissionChecker(application, usageStatsReader)
    val repository = StillpointRepository(
        dao = database.stillpointDao(),
        prefs = prefs,
        installedAppsProvider = installedAppsProvider,
        usageStatsReader = usageStatsReader,
        permissionChecker = permissionChecker
    )
}

class StillpointApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val sessionChannel = NotificationChannel(
                CHANNEL_SESSION_TIMER,
                "Active Session Timer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows your live countdown timer while using a guarded app"
                setShowBadge(false)
            }
            val focusChannel = NotificationChannel(
                CHANNEL_FOCUS_MODE,
                "Focus Sessions (Live Activity)",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows your active focus or Pomodoro session as a Live Update with quick controls"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val pauseChannel = NotificationChannel(
                CHANNEL_BLOCKS_PAUSED,
                "Paused Blocks (Live Activity)",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows remaining pause time as a Live Update with one-tap resume when blocks are paused"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val alertChannel = NotificationChannel(
                CHANNEL_SESSION_ALERTS,
                "Session Boundary Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when your selected app session time ends"
            }
            nm.createNotificationChannels(listOf(sessionChannel, focusChannel, pauseChannel, alertChannel))
        }
    }

    companion object {
        const val CHANNEL_SESSION_TIMER = "stillpoint_session_timer"
        const val CHANNEL_FOCUS_MODE = "stillpoint_focus_mode"
        const val CHANNEL_BLOCKS_PAUSED = "stillpoint_blocks_paused"
        const val CHANNEL_SESSION_ALERTS = "stillpoint_session_alerts"
    }
}
