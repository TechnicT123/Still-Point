package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.system.DateUtils
import com.example.ui.PermissionSnapshot
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialMetricButton
import com.example.ui.components.DialPickerConfig
import com.example.ui.theme.LocalStillpointColors
import com.example.ui.theme.StillpointAppBackdrop
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTextButton

@Composable
fun OnboardingScreen(
    permissions: PermissionSnapshot,
    initialDailyGoalMinutes: Int,
    onRefreshPermissions: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBackgroundBattery: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onCompleteOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentStep by remember { mutableIntStateOf(0) }
    val totalSteps = 5
    var dailyGoal by remember(initialDailyGoalMinutes) { mutableIntStateOf(initialDailyGoalMinutes) }
    var showGoalDial by remember { mutableStateOf(false) }
    val extended = LocalStillpointColors.current

    BackHandler(enabled = currentStep > 0) {
        currentStep = (currentStep - 1).coerceAtLeast(0)
    }

    StillpointAppBackdrop(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step ${currentStep + 1} of $totalSteps",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StillpointIconButton(
                            onClick = onRefreshPermissions,
                            modifier = Modifier.testTag("onboarding_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh permission status"
                            )
                        }
                        if (currentStep < totalSteps - 1) {
                            StillpointTextButton(
                                onClick = {
                                    onUpdateDailyGoal(dailyGoal)
                                    onCompleteOnboarding()
                                },
                                modifier = Modifier.testTag("onboarding_skip_button")
                            ) {
                                Text("Skip setup")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                StillpointProgressBar(
                    progress = (currentStep + 1f) / totalSteps.toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    AnimatedContent(targetState = currentStep, label = "onboarding_step") { step ->
                        when (step) {
                            0 -> OnboardingWelcomeStep()
                            1 -> OnboardingAccessibilityStep(
                                isGranted = permissions.hasAccessibility,
                                accentColor = extended.calmGreen,
                                onRequestAccessibility = onRequestAccessibility
                            )
                            2 -> OnboardingBackgroundAndUsageStep(
                                hasBattery = permissions.hasBackgroundBattery,
                                hasUsage = permissions.hasUsageAccess,
                                accentColor = extended.calmGreen,
                                onRequestBattery = onRequestBackgroundBattery,
                                onRequestUsage = onRequestUsageAccess
                            )
                            3 -> OnboardingOverlayAndNotificationsStep(
                                hasNotifications = permissions.hasNotifications,
                                hasOverlay = permissions.hasOverlayPermission,
                                onRequestNotifications = onRequestNotifications,
                                onRequestOverlay = onRequestOverlayPermission
                            )
                            else -> OnboardingGoalAndSummaryStep(
                                permissions = permissions,
                                dailyGoalMinutes = dailyGoal,
                                onOpenGoalDial = { showGoalDial = true }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentStep > 0) {
                        StillpointOutlinedButton(
                            onClick = { currentStep-- },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("onboarding_back_button")
                        ) {
                            Text("Back")
                        }
                    }
                    StillpointButton(
                        onClick = {
                            if (currentStep < totalSteps - 1) {
                                currentStep++
                            } else {
                                onUpdateDailyGoal(dailyGoal)
                                onCompleteOnboarding()
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1.6f)
                            .height(54.dp)
                            .testTag(
                                if (currentStep < totalSteps - 1) {
                                    "onboarding_next_button"
                                } else {
                                    "onboarding_finish_button"
                                }
                            )
                    ) {
                        Text(
                            if (currentStep < totalSteps - 1) "Continue" else "Enter Still Point"
                        )
                    }
                }
            }
        }
    }

    if (showGoalDial) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Daily Screen Time Goal",
                subtitle = "Drag dial per minute or tap numbers to type",
                initialValue = dailyGoal,
                minValue = 15,
                maxValue = 360,
                step = 1,
                dialCycleUnits = 60,
                unitSuffix = "min",
                quickPresets = listOf(60, 90, 120, 180, 240),
                valueFormatter = { DateUtils.formatMinutes(it) }
            ),
            onDismiss = { showGoalDial = false },
            onConfirm = { picked ->
                dailyGoal = picked.coerceAtLeast(15)
                onUpdateDailyGoal(dailyGoal)
                showGoalDial = false
            }
        )
    }
}

@Composable
private fun OnboardingWelcomeStep() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StillpointSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(id = R.drawable.img_focus_hero),
                    contentDescription = "Calm balanced stones",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .alpha(0.35f)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SelfImprovement,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Text(
                        text = "Welcome to Still Point",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Take back intentional focus with grouped app & website budgets, mindful breathing pauses, and recurring schedules.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        OnboardingBulletCard(
            title = "VPN-Free Website Guard",
            description = "Blocks distracting domains directly inside supported browsers so you can keep your personal VPN running."
        )
        OnboardingBulletCard(
            title = "Unified App & Site Groups",
            description = "Group social apps and websites under one shared daily budget or guard all new installs except essentials."
        )
        OnboardingBulletCard(
            title = "4 Quick Setup Steps",
            description = "Let's grant the core Android permissions so limits, timers, and schedules run reliably in the background."
        )
    }
}

@Composable
private fun OnboardingBulletCard(title: String, description: String) {
    StillpointSurfaceCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnboardingAccessibilityStep(
    isGranted: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    onRequestAccessibility: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Enable App & Browser Guard",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Still Point uses Android Accessibility to detect when a guarded app or distracting website opens—without intercepting your network via a VPN.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PermissionSetupItem(
            icon = Icons.Rounded.Shield,
            title = "Accessibility Service",
            badge = "Essential",
            description = "Required for automatic mindful pauses, schedule locks, and in-browser website blocking.",
            isGranted = isGranted,
            actionLabel = if (isGranted) "Enabled" else "Enable Now",
            onAction = onRequestAccessibility,
            accentColor = accentColor,
            testTag = "onboarding_accessibility_button"
        )
        if (isGranted) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accentColor)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Accessibility Service is active! Tap Continue below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = accentColor,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingBackgroundAndUsageStep(
    hasBattery: Boolean,
    hasUsage: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    onRequestBattery: () -> Unit,
    onRequestUsage: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Background Reliability & Screen Time",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Keep Still Point awake for timed sessions and pull accurate daily screen time for your overview graph.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PermissionSetupItem(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Allow Running in Background",
            badge = "Essential",
            description = "Prevents Android from sleeping Still Point's session countdowns and active schedules.",
            isGranted = hasBattery,
            actionLabel = if (hasBattery) "Unrestricted" else "Allow",
            onAction = onRequestBattery,
            accentColor = accentColor,
            testTag = "onboarding_battery_button"
        )
        PermissionSetupItem(
            icon = Icons.Rounded.QueryStats,
            title = "Usage Access",
            badge = "Essential",
            description = "Reads daily app usage totals so your Home graph, group limits, and reports stay accurate.",
            isGranted = hasUsage,
            actionLabel = if (hasUsage) "Granted" else "Grant",
            onAction = onRequestUsage,
            accentColor = accentColor,
            testTag = "onboarding_usage_button"
        )
    }
}

@Composable
private fun OnboardingOverlayAndNotificationsStep(
    hasNotifications: Boolean,
    hasOverlay: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestOverlay: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Floating Timer & Notifications",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Display a gentle floating countdown pill when you open an app intentionally, and show session status alerts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PermissionSetupItem(
            icon = Icons.Rounded.NotificationsActive,
            title = "Notifications",
            badge = "Recommended",
            description = "Shows active timed session remaining time and Focus Mode controls in the shade.",
            isGranted = hasNotifications,
            actionLabel = if (hasNotifications) "Allowed" else "Allow",
            onAction = onRequestNotifications,
            accentColor = MaterialTheme.colorScheme.primary,
            testTag = "onboarding_notifications_button"
        )
        PermissionSetupItem(
            icon = Icons.Rounded.PictureInPictureAlt,
            title = "Display Over Other Apps",
            badge = "Recommended",
            description = "Shows the draggable countdown timer overlay inside limited apps.",
            isGranted = hasOverlay,
            actionLabel = if (hasOverlay) "Allowed" else "Allow",
            onAction = onRequestOverlay,
            accentColor = MaterialTheme.colorScheme.primary,
            testTag = "onboarding_overlay_button"
        )
    }
}

@Composable
private fun OnboardingGoalAndSummaryStep(
    permissions: PermissionSnapshot,
    dailyGoalMinutes: Int,
    onOpenGoalDial: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Set Your Daily Goal",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Choose a healthy daily screen time goal for your Home screen overview graph. You can adjust this anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        DialMetricButton(
            label = "Daily Screen Time Goal",
            valueText = DateUtils.formatMinutes(dailyGoalMinutes),
            supportingText = "Tap to adjust on dial or type exact minutes",
            onClick = onOpenGoalDial,
            modifier = Modifier.testTag("onboarding_goal_dial_button")
        )

        StillpointSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${permissions.readinessCount} / 5 Permissions Ready",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (permissions.corePermissionsReady) {
                            "You're all set! Start organizing your apps, websites, and groups."
                        } else {
                            "You can enable any remaining permissions anytime from the Settings tab."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                    )
                }
            }
        }
    }
}
