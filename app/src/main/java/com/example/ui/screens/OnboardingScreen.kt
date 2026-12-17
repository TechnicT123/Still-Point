package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.StillpointSettings
import com.example.data.system.DateUtils
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.ui.PermissionSnapshot
import com.example.ui.components.AppIconBadge
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialMetricButton
import com.example.ui.components.DialPickerConfig
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalStillpointColors
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointAppBackdrop
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointFilterChip
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSegmentOption
import com.example.ui.theme.StillpointSegmentedRow
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointSwitch
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.StillpointTonalButton
import com.example.ui.theme.ThemeDarkMode
import com.example.ui.theme.aeroGlossSurface

private data class OnboardingFeatureHighlight(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val demoLine: String,
    val icon: ImageVector
)

private val OnboardingFeatures = listOf(
    OnboardingFeatureHighlight(
        id = "pause",
        title = "Mindful Pauses & Cooldowns",
        badge = "Intentional Opens",
        summary = "Take a calm breath before distracting apps open, pick a session length (or lock a preset length), and require a cooldown before reopening.",
        demoLine = "Breathe 8s • Open for 10m • 15m reopen cooldown",
        icon = Icons.Rounded.SelfImprovement
    ),
    OnboardingFeatureHighlight(
        id = "groups",
        title = "App, Shorts & Website Groups",
        badge = "Shared Budgets",
        summary = "Combine social apps, YouTube Shorts, and browser websites under one shared daily budget—with VPN-free website protection.",
        demoLine = "Social & Feeds • 45m/day across apps & sites",
        icon = Icons.Rounded.Tune
    ),
    OnboardingFeatureHighlight(
        id = "grayscale",
        title = "Focus Mode, Schedules & Grayscale",
        badge = "Deep Focus",
        summary = "Run Pomodoro sessions, schedule quiet hours, and fade distracting apps to true grayscale—with quick color breaks whenever needed.",
        demoLine = "Workday 9am–5pm • Grayscale + Scheduled Blocks",
        icon = Icons.Rounded.FilterBAndW
    ),
    OnboardingFeatureHighlight(
        id = "overlay",
        title = "Customizable Timer & Local Backup",
        badge = "100% Private",
        summary = "Resize and fade the floating session timer to fit your screen, and back up every group, app, site, and schedule locally.",
        demoLine = "Adjustable size & opacity • On-device JSON backup",
        icon = Icons.Rounded.Timer
    )
)

private data class OnboardingAccentOption(
    val name: String,
    val argb: Long
)

private val OnboardingAccentOptions = listOf(
    OnboardingAccentOption("Default", 0L),
    OnboardingAccentOption("Aqua", 0xFF009CE8L),
    OnboardingAccentOption("Forest", 0xFF2E7D5BL),
    OnboardingAccentOption("Violet", 0xFF7B5CE0L),
    OnboardingAccentOption("Coral", 0xFFD9644BL),
    OnboardingAccentOption("Amber", 0xFFD68A18L),
    OnboardingAccentOption("Rose", 0xFFC94A7CL),
    OnboardingAccentOption("Teal", 0xFF008F8CL)
)

private val OnboardingStepTitles = listOf(
    "Features",
    "Theme",
    "First Limit",
    "Daily Goal",
    "Permissions"
)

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
    settings: StillpointSettings = StillpointSettings(dailyGoalMinutes = initialDailyGoalMinutes),
    installedApps: List<InstalledAppInfo> = emptyList(),
    appsProvider: InstalledAppsProvider? = null,
    onSelectThemePreset: (String) -> Unit = {},
    onSelectThemeDarkMode: (String) -> Unit = {},
    onSelectCustomAccentColor: (Long) -> Unit = {},
    onToggleAeroAnimatedBubbles: (Boolean) -> Unit = {},
    onSaveFirstGroup: (
        name: String,
        dailyLimitMinutes: Int,
        fixedSessionMinutes: Int,
        reopenCooldownSeconds: Int,
        selectedApps: List<InstalledAppInfo>,
        onSaved: () -> Unit
    ) -> Unit = { _, _, _, _, _, onSaved -> onSaved() },
    modifier: Modifier = Modifier
) {
    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    val totalSteps = OnboardingStepTitles.size
    var dailyGoal by remember(initialDailyGoalMinutes) { mutableIntStateOf(initialDailyGoalMinutes) }
    var showGoalDial by remember { mutableStateOf(false) }

    // First-limit interactive state preserved across steps
    var firstLimitName by rememberSaveable { mutableStateOf("Social & Feeds") }
    var firstLimitDailyMinutes by rememberSaveable { mutableIntStateOf(45) }
    var firstLimitUsePresetSession by rememberSaveable { mutableStateOf(false) }
    var firstLimitPresetMinutes by rememberSaveable { mutableIntStateOf(10) }
    var firstLimitCooldownSeconds by rememberSaveable { mutableIntStateOf(0) }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var savedFirstLimitSummary by rememberSaveable { mutableStateOf<String?>(null) }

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
                    .padding(horizontal = 22.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Step ${currentStep + 1} of $totalSteps",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = OnboardingStepTitles[currentStep],
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    AnimatedContent(targetState = currentStep, label = "onboarding_step") { step ->
                        when (step) {
                            0 -> OnboardingFeatureTourStep()
                            1 -> OnboardingThemeStep(
                                settings = settings,
                                onSelectThemePreset = onSelectThemePreset,
                                onSelectThemeDarkMode = onSelectThemeDarkMode,
                                onSelectCustomAccentColor = onSelectCustomAccentColor,
                                onToggleAeroAnimatedBubbles = onToggleAeroAnimatedBubbles
                            )
                            2 -> OnboardingFirstLimitStep(
                                installedApps = installedApps,
                                appsProvider = appsProvider,
                                groupName = firstLimitName,
                                onGroupNameChange = {
                                    firstLimitName = it
                                    savedFirstLimitSummary = null
                                },
                                dailyLimitMinutes = firstLimitDailyMinutes,
                                onDailyLimitChange = {
                                    firstLimitDailyMinutes = it
                                    savedFirstLimitSummary = null
                                },
                                usePresetSession = firstLimitUsePresetSession,
                                onUsePresetSessionChange = {
                                    firstLimitUsePresetSession = it
                                    savedFirstLimitSummary = null
                                },
                                presetSessionMinutes = firstLimitPresetMinutes,
                                onPresetSessionMinutesChange = {
                                    firstLimitPresetMinutes = it
                                    savedFirstLimitSummary = null
                                },
                                cooldownSeconds = firstLimitCooldownSeconds,
                                onCooldownSecondsChange = {
                                    firstLimitCooldownSeconds = it
                                    savedFirstLimitSummary = null
                                },
                                selectedPackages = selectedPackages,
                                onTogglePackage = { pkg ->
                                    selectedPackages = if (pkg in selectedPackages) {
                                        selectedPackages - pkg
                                    } else {
                                        selectedPackages + pkg
                                    }
                                    savedFirstLimitSummary = null
                                },
                                savedSummary = savedFirstLimitSummary,
                                onSaveGroup = { chosenApps ->
                                    val cleanName = firstLimitName.trim().ifEmpty { "My First Limit" }
                                    val fixedMins = if (firstLimitUsePresetSession) firstLimitPresetMinutes else 0
                                    onSaveFirstGroup(
                                        cleanName,
                                        firstLimitDailyMinutes,
                                        fixedMins,
                                        firstLimitCooldownSeconds,
                                        chosenApps
                                    ) {
                                        val countLabel = if (chosenApps.size == 1) "1 app" else "${chosenApps.size} apps"
                                        savedFirstLimitSummary = "$cleanName saved ($countLabel • ${DateUtils.formatMinutes(firstLimitDailyMinutes)}/day)"
                                    }
                                }
                            )
                            3 -> OnboardingDailyGoalStep(
                                dailyGoalMinutes = dailyGoal,
                                onSelectQuickGoal = { picked ->
                                    dailyGoal = picked
                                    onUpdateDailyGoal(picked)
                                },
                                onOpenGoalDial = { showGoalDial = true }
                            )
                            else -> OnboardingPermissionsStep(
                                permissions = permissions,
                                accentColor = extended.calmGreen,
                                onRequestAccessibility = onRequestAccessibility,
                                onRequestUsage = onRequestUsageAccess,
                                onRequestBattery = onRequestBackgroundBattery,
                                onRequestOverlay = onRequestOverlayPermission,
                                onRequestNotifications = onRequestNotifications
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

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
                            when (currentStep) {
                                0 -> "Get Started"
                                2 -> if (savedFirstLimitSummary != null) "Continue" else "Continue Without Limit"
                                totalSteps - 1 -> "Enter Still Point"
                                else -> "Continue"
                            }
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
private fun OnboardingFeatureTourStep() {
    var activeFeatureId by rememberSaveable { mutableStateOf(OnboardingFeatures.first().id) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_features"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                        .height(168.dp)
                        .alpha(0.34f)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SelfImprovement,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "Welcome to Still Point",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Reclaim calm, intentional phone time. Here is a quick tour of what Still Point can do before we personalize your setup.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            text = "What Still Point can do",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        OnboardingFeatures.forEach { feature ->
            val expanded = feature.id == activeFeatureId
            StillpointSurfaceCard(
                shape = RoundedCornerShape(20.dp),
                containerColor = if (expanded) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                onClick = { activeFeatureId = feature.id },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_feature_${feature.id}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (expanded) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = feature.icon,
                                contentDescription = null,
                                tint = if (expanded) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = feature.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = feature.badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text(
                        text = feature.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(),
                        exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = feature.demoLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingThemeStep(
    settings: StillpointSettings,
    onSelectThemePreset: (String) -> Unit,
    onSelectThemeDarkMode: (String) -> Unit,
    onSelectCustomAccentColor: (Long) -> Unit,
    onToggleAeroAnimatedBubbles: (Boolean) -> Unit
) {
    val currentPreset = AppThemePreset.fromId(settings.themePreset)
    val currentDarkMode = ThemeDarkMode.fromId(settings.themeDarkMode)
    val isAeroActive = currentPreset == AppThemePreset.FRUTIGER_AERO
    val style = LocalStillpointThemeStyle.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_theme"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Pick Your Style",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Choose a look that feels calm and inviting. The app and mindful pause screens match your theme live.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Theme preset cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppThemePreset.entries.forEach { preset ->
                val selected = preset == currentPreset
                val shape = RoundedCornerShape(22.dp)
                val containerColor = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .then(
                            if (style.isSkeuomorphicAero) {
                                Modifier.aeroGlossSurface(
                                    shape = shape,
                                    containerColor = containerColor,
                                    isTonalOrOutlined = true,
                                    isDark = style.isDark,
                                    enabled = true
                                )
                            } else {
                                Modifier.background(containerColor)
                            }
                        )
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = shape
                        )
                        .clickable(role = Role.RadioButton) { onSelectThemePreset(preset.id) }
                        .padding(14.dp)
                        .testTag("onboarding_theme_preset_${preset.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            preset.previewSurface,
                                            preset.previewPrimary.copy(alpha = 0.45f),
                                            preset.previewSecondary.copy(alpha = 0.40f)
                                        )
                                    )
                                )
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(preset.previewPrimary)
                                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(preset.previewSecondary)
                                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected theme",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .align(Alignment.CenterEnd)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                minLines = 2,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // Light / Dark / Auto
        StillpointSurfaceCard(
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Brightness & Accent",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                StillpointSegmentedRow(
                    options = ThemeDarkMode.entries.map { mode ->
                        StillpointSegmentOption(
                            label = mode.label,
                            testTag = "onboarding_dark_mode_${mode.id}"
                        )
                    },
                    selectedIndex = ThemeDarkMode.entries.indexOf(currentDarkMode),
                    onSelect = { idx -> onSelectThemeDarkMode(ThemeDarkMode.entries[idx].id) },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OnboardingAccentOptions.forEach { swatch ->
                        val selected = settings.customAccentColorArgb == swatch.argb
                        val color = if (swatch.argb == 0L) {
                            currentPreset.previewPrimary
                        } else {
                            Color(swatch.argb.toInt() or (0xFF shl 24))
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.RadioButton) { onSelectCustomAccentColor(swatch.argb) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("onboarding_accent_${swatch.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onBackground else Color.White.copy(alpha = 0.55f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "${swatch.name} selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = swatch.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = isAeroActive) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BubbleChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Floating Aero Bubbles",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Drift soft glass bubbles across backgrounds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StillpointSwitch(
                                checked = settings.aeroAnimatedBubbles,
                                onCheckedChange = onToggleAeroAnimatedBubbles,
                                modifier = Modifier.testTag("onboarding_aero_bubbles_switch")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingFirstLimitStep(
    installedApps: List<InstalledAppInfo>,
    appsProvider: InstalledAppsProvider?,
    groupName: String,
    onGroupNameChange: (String) -> Unit,
    dailyLimitMinutes: Int,
    onDailyLimitChange: (Int) -> Unit,
    usePresetSession: Boolean,
    onUsePresetSessionChange: (Boolean) -> Unit,
    presetSessionMinutes: Int,
    onPresetSessionMinutesChange: (Int) -> Unit,
    cooldownSeconds: Int,
    onCooldownSecondsChange: (Int) -> Unit,
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    savedSummary: String?,
    onSaveGroup: (List<InstalledAppInfo>) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val availableApps = remember(installedApps) {
        val shortsItem = InstalledAppInfo(
            packageName = InstalledAppsProvider.YOUTUBE_SHORTS_VIRTUAL_PACKAGE,
            appName = InstalledAppsProvider.YOUTUBE_SHORTS_DISPLAY_NAME
        )
        val filtered = installedApps.filterNot {
            InstalledAppsProvider.isYouTubeShortsPackage(it.packageName)
        }
        listOf(shortsItem) + filtered
    }

    val displayedApps = remember(availableApps, searchQuery, selectedPackages) {
        val q = searchQuery.trim().lowercase()
        val matching = if (q.isEmpty()) {
            availableApps
        } else {
            availableApps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        matching.sortedWith(
            compareBy<InstalledAppInfo>(
                { it.packageName !in selectedPackages },
                { !InstalledAppsProvider.isYouTubeShortsPackage(it.packageName) },
                { it.appName.lowercase() }
            )
        ).take(30)
    }

    val chosenApps = remember(availableApps, selectedPackages) {
        availableApps.filter { it.packageName in selectedPackages }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_first_limit"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Create Your First Limit",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pick a few apps you want to be more intentional with. You can edit this or add websites and schedules anytime.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (savedSummary != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_first_limit_saved_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = savedSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Starter Group Name + Quick Templates
        StillpointSurfaceCard(
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = onGroupNameChange,
                    label = { Text("Limit Group Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_limit_name_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Social & Feeds", "Short Videos", "Entertainment", "Games").forEach { presetName ->
                        StillpointFilterChip(
                            selected = groupName.equals(presetName, ignoreCase = true),
                            onClick = { onGroupNameChange(presetName) },
                            label = { Text(presetName, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Daily Limit chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Daily Budget: ${DateUtils.formatMinutes(dailyLimitMinutes)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(20, 30, 45, 60, 90, 120).forEach { mins ->
                            StillpointFilterChip(
                                selected = dailyLimitMinutes == mins,
                                onClick = { onDailyLimitChange(mins) },
                                label = { Text(DateUtils.formatMinutes(mins), maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("onboarding_limit_budget_$mins")
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Session Length Mode (Ask vs Preset)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Open Session Length",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    StillpointSegmentedRow(
                        options = listOf(
                            StillpointSegmentOption(label = "Ask Each Time", testTag = "onboarding_session_ask"),
                            StillpointSegmentOption(label = "Preset Length", testTag = "onboarding_session_preset")
                        ),
                        selectedIndex = if (usePresetSession) 1 else 0,
                        onSelect = { idx -> onUsePresetSessionChange(idx == 1) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    AnimatedVisibility(visible = usePresetSession) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(5, 10, 15, 20).forEach { mins ->
                                StillpointFilterChip(
                                    selected = presetSessionMinutes == mins,
                                    onClick = { onPresetSessionMinutesChange(mins) },
                                    label = { Text("${mins}m preset", maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Optional Reopen Cooldown
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Reopen Cooldown",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(0, 15, 30, 60, 300, 900).forEach { sec ->
                            StillpointFilterChip(
                                selected = cooldownSeconds == sec,
                                onClick = { onCooldownSecondsChange(sec) },
                                label = {
                                    Text(
                                        text = if (sec == 0) "Off" else DateUtils.formatCooldownSeconds(sec),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.testTag("onboarding_cooldown_$sec")
                            )
                        }
                    }
                }
            }
        }

        // App Picker Card
        StillpointSurfaceCard(
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Apps (${selectedPackages.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (selectedPackages.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${selectedPackages.size} chosen",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search apps…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_app_search_input")
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    displayedApps.take(12).forEach { app ->
                        val checked = app.packageName in selectedPackages
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (checked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = if (checked) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onTogglePackage(app.packageName) }
                                .testTag("onboarding_app_option_${app.packageName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (appsProvider != null) {
                                    AppIconBadge(
                                        packageName = app.packageName,
                                        appName = app.appName,
                                        appsProvider = appsProvider,
                                        size = 30.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Apps,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { onTogglePackage(app.packageName) }
                                )
                            }
                        }
                    }
                }

                StillpointTonalButton(
                    onClick = { onSaveGroup(chosenApps) },
                    enabled = chosenApps.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("onboarding_save_first_limit_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (savedSummary != null) "Update First Limit" else "Save First Limit"
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingDailyGoalStep(
    dailyGoalMinutes: Int,
    onSelectQuickGoal: (Int) -> Unit,
    onOpenGoalDial: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_goal"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Set Your Daily Goal",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pick a realistic daily screen time target for your Home screen overview. You can even lock specific app groups automatically once you hit it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        DialMetricButton(
            label = "Daily Screen Time Goal",
            valueText = DateUtils.formatMinutes(dailyGoalMinutes),
            supportingText = "Tap to adjust on dial or type exact minutes",
            onClick = onOpenGoalDial,
            modifier = Modifier.testTag("onboarding_goal_dial_button")
        )

        StillpointSurfaceCard(
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(60, 90, 120, 180, 240).forEach { mins ->
                        StillpointFilterChip(
                            selected = dailyGoalMinutes == mins,
                            onClick = { onSelectQuickGoal(mins) },
                            label = { Text(DateUtils.formatMinutes(mins), maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("onboarding_goal_preset_$mins")
                        )
                    }
                }
            }
        }

        StillpointSurfaceCard(
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Tip: In Settings you can choose app groups that automatically lock for the day after reaching your daily goal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun OnboardingPermissionsStep(
    permissions: PermissionSnapshot,
    accentColor: Color,
    onRequestAccessibility: () -> Unit,
    onRequestUsage: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_permissions"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Turn On Protections",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Grant Android permissions so Still Point can show mindful pauses, track usage accurately, and display your floating session timer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        StillpointSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (permissions.corePermissionsReady) Icons.Rounded.CheckCircle else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${permissions.readinessCount} / 5 Permissions Ready",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (permissions.corePermissionsReady) {
                            "Core protections are ready! Tap Enter Still Point below."
                        } else {
                            "Enable the 3 essential permissions below, or finish anytime in Settings."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                    )
                }
            }
        }

        Text(
            text = "Essential",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp)
        )

        PermissionSetupItem(
            icon = Icons.Rounded.Shield,
            title = "Accessibility Service",
            badge = "Essential",
            description = "Detects guarded apps & browser websites for mindful pauses and blocks (no VPN needed).",
            isGranted = permissions.hasAccessibility,
            actionLabel = if (permissions.hasAccessibility) "Enabled" else "Enable",
            onAction = onRequestAccessibility,
            accentColor = accentColor,
            testTag = "onboarding_accessibility_button"
        )
        PermissionSetupItem(
            icon = Icons.Rounded.QueryStats,
            title = "Usage Access",
            badge = "Essential",
            description = "Reads daily app usage totals for your Home overview and group budgets.",
            isGranted = permissions.hasUsageAccess,
            actionLabel = if (permissions.hasUsageAccess) "Granted" else "Grant",
            onAction = onRequestUsage,
            accentColor = accentColor,
            testTag = "onboarding_usage_button"
        )
        PermissionSetupItem(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Allow Running in Background",
            badge = "Essential",
            description = "Prevents Android from sleeping session timers and recurring schedules.",
            isGranted = permissions.hasBackgroundBattery,
            actionLabel = if (permissions.hasBackgroundBattery) "Unrestricted" else "Allow",
            onAction = onRequestBattery,
            accentColor = accentColor,
            testTag = "onboarding_battery_button"
        )

        Text(
            text = "Recommended",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        )

        PermissionSetupItem(
            icon = Icons.Rounded.PictureInPictureAlt,
            title = "Display Over Other Apps",
            badge = "Recommended",
            description = "Shows the customizable floating countdown timer inside limited apps.",
            isGranted = permissions.hasOverlayPermission,
            actionLabel = if (permissions.hasOverlayPermission) "Allowed" else "Allow",
            onAction = onRequestOverlay,
            accentColor = MaterialTheme.colorScheme.primary,
            testTag = "onboarding_overlay_button"
        )
        PermissionSetupItem(
            icon = Icons.Rounded.NotificationsActive,
            title = "Notifications",
            badge = "Recommended",
            description = "Shows active timed sessions and Focus Mode progress in your shade.",
            isGranted = permissions.hasNotifications,
            actionLabel = if (permissions.hasNotifications) "Allowed" else "Allow",
            onAction = onRequestNotifications,
            accentColor = MaterialTheme.colorScheme.primary,
            testTag = "onboarding_notifications_button"
        )
    }
}
