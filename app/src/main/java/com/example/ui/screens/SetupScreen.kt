package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.system.GrayscaleController
import com.example.ui.PermissionSnapshot
import com.example.ui.theme.LocalStillpointColors
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTonalButton
import kotlinx.coroutines.delay

@Composable
fun SetupScreen(
    permissions: PermissionSnapshot,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBackgroundBattery: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestLiveUpdates: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extended = LocalStillpointColors.current
    val readyCount = permissions.readinessCount
    val progress = (readyCount / 5f).coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    StillpointIconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("setup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Permissions & Setup",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Enable permissions so blocking stays active reliably",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StillpointIconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("setup_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
                }
            }
        }

        // Readiness Progress Card
        item {
            StillpointSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shield Readiness",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "$readyCount / 5 Active",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    StillpointProgressBar(
                        progress = progress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (permissions.corePermissionsReady) {
                            "Core protection is active. Accessibility guards both apps & browser URLs without taking over your VPN."
                        } else {
                            "Enable Accessibility, Run in Background, and Usage Access below for stable VPN-free blocking."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        item {
            PermissionSetupItem(
                icon = Icons.Rounded.Shield,
                title = "1. Accessibility Service (App & Web Guard)",
                badge = "Essential",
                description = "Detects guarded apps, enforces schedules & limits, and blocks restricted websites directly in browsers—no VPN needed, so your own VPN stays active.",
                isGranted = permissions.hasAccessibility,
                actionLabel = if (permissions.hasAccessibility) "Enabled" else "Enable",
                onAction = onRequestAccessibility,
                accentColor = extended.calmGreen,
                testTag = "setup_accessibility_button"
            )
        }

        item {
            PermissionSetupItem(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "2. Allow Running in Background",
                badge = "Essential",
                description = "Disables aggressive battery optimization so Android keeps Still Point's accessibility guard, schedules, and countdown timers alive.",
                isGranted = permissions.hasBackgroundBattery,
                actionLabel = if (permissions.hasBackgroundBattery) "Unrestricted" else "Allow",
                onAction = onRequestBackgroundBattery,
                accentColor = extended.calmGreen,
                testTag = "setup_battery_button"
            )
        }

        item {
            PermissionSetupItem(
                icon = Icons.Rounded.QueryStats,
                title = "3. Usage Access",
                badge = "Essential",
                description = "Reads accurate per-app daily screen time and open counts for individual/group limits and weekly progress reports.",
                isGranted = permissions.hasUsageAccess,
                actionLabel = if (permissions.hasUsageAccess) "Granted" else "Grant",
                onAction = onRequestUsageAccess,
                accentColor = extended.calmGreen,
                testTag = "setup_usage_button"
            )
        }

        item {
            PermissionSetupItem(
                icon = Icons.Rounded.NotificationsActive,
                title = "4. Notifications",
                badge = "Recommended",
                description = "Keeps your active session countdown timer, Focus Mode status, and session-ended alerts visible.",
                isGranted = permissions.hasNotifications,
                actionLabel = if (permissions.hasNotifications) "Allowed" else "Allow",
                onAction = onRequestNotifications,
                accentColor = MaterialTheme.colorScheme.primary,
                testTag = "setup_notifications_button"
            )
        }

        item {
            PermissionSetupItem(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "5. Display Over Other Apps",
                badge = "Recommended",
                description = "Shows the live draggable countdown timer pill on screen while using an opened app after your mindful pause.",
                isGranted = permissions.hasOverlayPermission,
                actionLabel = if (permissions.hasOverlayPermission) "Allowed" else "Allow",
                onAction = onRequestOverlayPermission,
                accentColor = MaterialTheme.colorScheme.primary,
                testTag = "setup_overlay_button"
            )
        }

        if (permissions.supportsLiveUpdates) {
            item {
                PermissionSetupItem(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "6. Live Updates (Live Activities)",
                    badge = "Optional",
                    description = "Displays live Focus session and Block Pause progress chips in your status bar and on your lock screen (Android 16+).",
                    isGranted = permissions.hasPromotedNotifications,
                    actionLabel = if (permissions.hasPromotedNotifications) "Allowed" else "Allow",
                    onAction = onRequestLiveUpdates,
                    accentColor = MaterialTheme.colorScheme.primary,
                    testTag = "setup_live_updates_button"
                )
            }
        }

        item {
            GrayscaleAdbSetupCard(
                isGranted = permissions.hasWriteSecureSettings,
                stepNumber = if (permissions.supportsLiveUpdates) 7 else 6,
                accentColor = extended.calmGreen,
                onRefreshStatus = onRefresh
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            StillpointButton(
                onClick = onBack,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("setup_done_button")
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun GrayscaleAdbSetupCard(
    isGranted: Boolean,
    stepNumber: Int,
    accentColor: androidx.compose.ui.graphics.Color,
    onRefreshStatus: () -> Unit
) {
    val context = LocalContext.current
    val adbCommand = remember(context.packageName) { GrayscaleController.adbGrantCommand(context) }
    var copiedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(2200L)
            copiedRecently = false
        }
    }

    StillpointSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("setup_grayscale_adb_card"),
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isGranted) accentColor.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.FilterBAndW,
                        contentDescription = null,
                        tint = if (isGranted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$stepNumber. True Grayscale (ADB)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isGranted) accentColor.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (isGranted) "Active" else "ADB Optional",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isGranted) accentColor else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (isGranted) {
                    "WRITE_SECURE_SETTINGS is granted. Still Point can switch your display to true monochrome for grayscale groups, apps, websites, and scheduled windows."
                } else {
                    "Enables true system monochrome mode on selected groups, apps, websites, and scheduled grayscale windows. Connect your device to a computer with USB debugging enabled and run:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = adbCommand,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StillpointTonalButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Still Point ADB Grayscale", adbCommand))
                        copiedRecently = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("setup_copy_adb_command_button")
                ) {
                    Icon(
                        imageVector = if (copiedRecently) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (copiedRecently) "Copied!" else "Copy ADB")
                }
                StillpointOutlinedButton(
                    onClick = onRefreshStatus,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("setup_check_grayscale_status_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Check")
                }
            }
        }
    }
}

@Composable
internal fun PermissionSetupItem(
    icon: ImageVector,
    title: String,
    badge: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String
) {
    StillpointSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (isGranted) accentColor.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isGranted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isGranted) accentColor.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = if (isGranted) "Active" else badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isGranted) accentColor else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            StillpointTonalButton(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel)
            }
        }
    }
}
