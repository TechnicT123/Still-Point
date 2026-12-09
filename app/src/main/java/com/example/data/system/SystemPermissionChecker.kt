package com.example.data.system

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.service.SessionTimerService
import com.example.service.StillpointAccessibilityService
import com.example.ui.PermissionSnapshot

class SystemPermissionChecker(
    private val context: Context,
    private val usageStatsReader: UsageStatsReader
) {
    fun readSnapshot(): PermissionSnapshot {
        val supportsLiveUpdates = Build.VERSION.SDK_INT >= 36
        return PermissionSnapshot(
            hasUsageAccess = usageStatsReader.hasUsageStatsPermission(),
            hasAccessibility = StillpointAccessibilityService.isServiceEnabled(context),
            hasOverlayPermission = SessionTimerService.canDrawOverlays(context),
            hasBackgroundBattery = isIgnoringBatteryOptimizations(),
            hasNotifications = hasNotificationsGranted(),
            supportsLiveUpdates = supportsLiveUpdates,
            hasPromotedNotifications = hasPromotedNotificationsGranted(),
            hasWriteSecureSettings = GrayscaleController.hasWriteSecureSettingsPermission(context)
        )
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    private fun hasNotificationsGranted(): Boolean {
        val systemEnabled = try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (_: Exception) {
            true
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            systemEnabled && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            systemEnabled
        }
    }

    private fun hasPromotedNotificationsGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return hasNotificationsGranted()
        return try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.canPostPromotedNotifications() ?: false
        } catch (_: Exception) {
            false
        }
    }
}
