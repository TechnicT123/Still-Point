package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.example.data.local.StillpointSettings
import com.example.data.system.DateUtils
import com.example.data.system.GroupWithUsage
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.RuleEvaluation
import com.example.ui.StillpointUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DEFAULT_PAUSE_PHRASE
import com.example.ui.components.DEFAULT_STRICT_PAUSE_PHRASE
import com.example.ui.components.DialPickerConfig
import com.example.ui.components.ManagePasscodeMode
import com.example.ui.components.PasscodeSetupScreen
import com.example.ui.components.PasscodeUnlockOverlay
import com.example.ui.components.PauseBlocksFrictionDialog
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.LocalStillpointColors
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointFilterChip
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointSegmentOption
import com.example.ui.theme.StillpointSegmentedRow
import com.example.ui.theme.StillpointSlider
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointSwitch
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.StillpointTonalButton
import com.example.ui.theme.ThemeDarkMode
import com.example.ui.theme.aeroGlossSurface
import java.util.Locale
import kotlin.math.roundToInt

private data class AccentSwatchOption(
    val name: String,
    val argb: Long
)

private val AccentSwatchOptions = listOf(
    AccentSwatchOption("Default", 0L),
    AccentSwatchOption("Aqua", 0xFF009CE8L),
    AccentSwatchOption("Forest", 0xFF2E7D5BL),
    AccentSwatchOption("Violet", 0xFF7B5CE0L),
    AccentSwatchOption("Coral", 0xFFD9644BL),
    AccentSwatchOption("Amber", 0xFFD68A18L),
    AccentSwatchOption("Rose", 0xFFC94A7CL),
    AccentSwatchOption("Teal", 0xFF008F8CL)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: StillpointUiState,
    onOpenPermissionsSetup: () -> Unit,
    onPauseAllBlocks: (minutes: Int) -> Unit,
    onResumeAllBlocks: () -> Unit,
    onToggleFloatingTimer: (Boolean) -> Unit,
    onToggleCompactTimer: (Boolean) -> Unit = {},
    onToggleGlobalMindfulPause: (Boolean) -> Unit = {},
    onSelectMindfulPauseStyle: (String) -> Unit = {},
    onToggleMindfulPausePresenceCheck: (Boolean) -> Unit = {},
    onSelectThemePreset: (String) -> Unit = {},
    onSelectThemeDarkMode: (String) -> Unit = {},
    onSelectCustomAccentColor: (Long) -> Unit = {},
    onSelectAnimationSpeed: (String) -> Unit = {},
    onSelectAnimationSpeedMultiplier: (Float) -> Unit = {},
    onToggleAeroAnimatedBubbles: (Boolean) -> Unit = {},
    onUpdateDailyGoal: (Int) -> Unit,
    onReplayOnboarding: () -> Unit,
    isSettingsUnlocked: Boolean = true,
    onUnlockSettings: () -> Unit = {},
    onLockSettings: () -> Unit = {},
    onSetSettingsPasscode: (String) -> Unit = {},
    onClearSettingsPasscode: () -> Unit = {},
    onVerifySettingsPasscode: (String) -> Boolean = { false },
    onSelectPauseBlocksDifficulty: (String) -> Unit = {},
    onTogglePauseBlocksDisabled: (Boolean) -> Unit = {},
    onTogglePauseRequireWait: (Boolean) -> Unit = {},
    onTogglePauseRequirePhrase: (Boolean) -> Unit = {},
    onTogglePauseRequirePasscode: (Boolean) -> Unit = {},
    onUpdatePauseWaitSeconds: (Int) -> Unit = {},
    onUpdatePauseCustomPhrase: (String) -> Unit = {},
    appsProvider: InstalledAppsProvider? = null,
    onPauseSelectedLimits: (packages: Set<String>, groupIds: Set<Long>, minutes: Int) -> Unit = { _, _, _ -> },
    onResumePausedApp: (packageName: String, appName: String) -> Unit = { _, _ -> },
    onResumePausedGroup: (groupId: Long, groupName: String) -> Unit = { _, _ -> },
    onResumeAllSelectivePauses: () -> Unit = {},
    onUpdateIgnoredOverviewPackages: (Set<String>) -> Unit = {},
    onUpdateDefaultMindfulSessionMinutes: (Int) -> Unit = {},
    onUpdateDailyGoalLockedGroups: (Set<Long>) -> Unit = {},
    onToggleMindfulPauseShowOpens: (Boolean) -> Unit = {},
    onToggleMindfulPauseShowTimeRemaining: (Boolean) -> Unit = {},
    onToggleMindfulPauseShowTotalScreenTime: (Boolean) -> Unit = {},
    screenOffResetSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    val extended = LocalStillpointColors.current
    val settings = uiState.settings

    // Pull-down collapsible shade states
    var appearanceExpanded by rememberSaveable { mutableStateOf(false) }
    var timersExpanded by rememberSaveable { mutableStateOf(false) }
    var securityExpanded by rememberSaveable { mutableStateOf(false) }
    var aboutExpanded by rememberSaveable { mutableStateOf(false) }

    var showGoalDialog by remember { mutableStateOf(false) }
    var showDefaultSessionDurationDialog by remember { mutableStateOf(false) }
    var showDailyGoalLockedGroupsDialog by remember { mutableStateOf(false) }
    var showIgnoredOverviewAppsDialog by remember { mutableStateOf(false) }
    var showPauseDurationDialog by remember { mutableStateOf(false) }
    var showPauseFrictionDialog by remember { mutableStateOf(false) }
    var showSelectivePausePicker by remember { mutableStateOf(false) }
    var pendingSelectivePackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingSelectiveGroupIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showSelectivePauseFriction by remember { mutableStateOf(false) }
    var showSelectivePauseDuration by remember { mutableStateOf(false) }
    var showCustomWaitDial by remember { mutableStateOf(false) }
    var showCustomColorDialog by remember { mutableStateOf(false) }
    var passcodeSetupMode by remember { mutableStateOf<ManagePasscodeMode?>(null) }
    var showUnlockPauseProtection by remember { mutableStateOf(false) }

    LaunchedEffect(screenOffResetSignal) {
        if (screenOffResetSignal > 0) {
            showDefaultSessionDurationDialog = false
            showDailyGoalLockedGroupsDialog = false
            showPauseFrictionDialog = false
            showPauseDurationDialog = false
            showSelectivePausePicker = false
            showSelectivePauseFriction = false
            showSelectivePauseDuration = false
            pendingSelectivePackages = emptySet()
            pendingSelectiveGroupIds = emptySet()
            showUnlockPauseProtection = false
            passcodeSetupMode = null
        }
    }

    val isPaused = uiState.blocksPausedRemainingSeconds > 0L
    val isPauseDisabled = settings.isPauseBlocksDisabled
    val requireWait = settings.effectivePauseRequireWait
    val requirePhrase = settings.effectivePauseRequirePhrase
    val requirePasscode = settings.effectivePauseRequirePasscode
    val hasPauseFriction = settings.hasAnyPauseFriction
    val isPauseDifficultyLocked = settings.isSettingsPasscodeEnabled && !isSettingsUnlocked

    val currentPreset = AppThemePreset.fromId(settings.themePreset)
    val currentDarkMode = ThemeDarkMode.fromId(settings.themeDarkMode)
    val isAeroActive = currentPreset == AppThemePreset.FRUTIGER_AERO
    val speedMultiplier = settings.animationSpeedMultiplier.coerceIn(
        StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
        StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
    )
    val formattedSpeed = formatSpeedMultiplier(speedMultiplier)

    val activeProtectionSummary = remember(
        isPauseDisabled,
        requireWait,
        requirePhrase,
        requirePasscode,
        settings.pauseWaitSeconds
    ) {
        if (isPauseDisabled) {
            "Pause disabled"
        } else {
            val parts = buildList {
                if (requireWait) add("${formatWaitDuration(settings.pauseWaitSeconds)} wait")
                if (requirePhrase) add("Passphrase")
                if (requirePasscode) add("Passcode")
            }
            if (parts.isEmpty()) "Instant pause" else parts.joinToString(" • ")
        }
    }

    var phraseDraft by remember(settings.pauseCustomPhrase) {
        mutableStateOf(settings.pauseCustomPhrase)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_lazy_column"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Pause All Blocks Quick Controls Card
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Customize themes, mindful pauses, and block safeguards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Top Quick Action: Pause All Blocks
                StillpointSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_pause_blocks_card"),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = when {
                        isPaused -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.88f)
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when {
                                        isPaused -> MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.14f)
                                        isPauseDisabled -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isPauseDisabled -> Icons.Rounded.Block
                                    isPaused -> Icons.Rounded.PauseCircle
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = null,
                                tint = when {
                                    isPaused -> MaterialTheme.colorScheme.onTertiaryContainer
                                    isPauseDisabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = when {
                                    isPauseDisabled -> "Pause All Blocks Disabled"
                                    isPaused -> "Blocks Paused (${DateUtils.formatCountdown(uiState.blocksPausedRemainingSeconds)})"
                                    else -> "Pause All Blocks"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    lineHeight = 24.sp
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPaused) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = when {
                                    isPauseDisabled -> "Disabled in Passcode & Pause Protection below."
                                    isPaused -> "Auto-resumes when timer ends • Live Activity active"
                                    hasPauseFriction -> "Temporarily suspend limits & schedules ($activeProtectionSummary)."
                                    else -> "Temporarily suspend all limits, schedules, and focus rules."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isPaused) {
                                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    if (isPauseDisabled) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Pause All Blocks is locked off.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("settings_pause_blocks_disabled_notice")
                            )
                        }
                    } else if (isPaused) {
                        StillpointButton(
                            onClick = onResumeAllBlocks,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_resume_blocks_button")
                        ) {
                            Text("Resume Blocks Now")
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StillpointTonalButton(
                                onClick = {
                                    if (hasPauseFriction) {
                                        showPauseFrictionDialog = true
                                    } else {
                                        showPauseDurationDialog = true
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_pause_blocks_button")
                            ) {
                                Text("Pause All Blocks…")
                            }
                            StillpointOutlinedButton(
                                onClick = { showSelectivePausePicker = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_pause_selective_button")
                            ) {
                                Text("Pause Specific Apps or Groups…")
                            }
                        }
                    }

                    val activePausedGroups = uiState.pausedGroupRemainingSeconds
                    val activePausedApps = uiState.pausedAppRemainingSeconds
                    val totalSelectivePaused = activePausedGroups.size + activePausedApps.size
                    if (!isPaused && totalSelectivePaused > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("settings_selective_paused_list")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Temporarily Paused ($totalSelectivePaused)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (totalSelectivePaused > 1) {
                                    StillpointTextButton(
                                        onClick = onResumeAllSelectivePauses,
                                        modifier = Modifier.testTag("settings_resume_all_selective_button")
                                    ) {
                                        Text("Resume All")
                                    }
                                }
                            }
                            activePausedGroups.entries.forEach { (groupId, remSec) ->
                                val groupInfo = uiState.groups.firstOrNull { it.group.id == groupId }
                                val groupName = groupInfo?.group?.name ?: "Group #$groupId"
                                val dotColor = groupInfo?.let { Color(it.group.colorArgb) }
                                    ?: MaterialTheme.colorScheme.primary
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = groupName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Group paused • ${DateUtils.formatCountdown(remSec)} left",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                        StillpointTextButton(
                                            onClick = { onResumePausedGroup(groupId, groupName) },
                                            modifier = Modifier.testTag("settings_resume_paused_group_$groupId")
                                        ) {
                                            Text("Resume")
                                        }
                                    }
                                }
                            }
                            activePausedApps.entries.forEach { (pkg, remSec) ->
                                val appName = uiState.allRules.firstOrNull { it.rule.packageName == pkg }?.rule?.appName
                                    ?: uiState.installedApps.firstOrNull { it.packageName == pkg }?.appName
                                    ?: if (InstalledAppsProvider.isYouTubeShortsPackage(pkg)) {
                                        InstalledAppsProvider.YOUTUBE_SHORTS_DISPLAY_NAME
                                    } else {
                                        pkg
                                    }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (appsProvider != null) {
                                            AppIconBadge(
                                                packageName = pkg,
                                                appName = appName,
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = appName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "App paused • ${DateUtils.formatCountdown(remSec)} left",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                        StillpointTextButton(
                                            onClick = { onResumePausedApp(pkg, appName) },
                                            modifier = Modifier.testTag("settings_resume_paused_app_$pkg")
                                        ) {
                                            Text("Resume")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // SHADE 1: Appearance & Motion
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SettingsSectionEyebrow(title = "CUSTOMIZE & EXPERIENCE")
                SettingsShadeCard(
                    title = "Appearance & Motion",
                    summary = "${currentPreset.displayName} • ${currentDarkMode.label} • $formattedSpeed",
                    icon = Icons.Rounded.Palette,
                    expanded = appearanceExpanded,
                    onToggle = { appearanceExpanded = !appearanceExpanded },
                    headerTestTag = "settings_shade_appearance"
                ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Sub-group 1: Theme & Colors
                    SettingsSubGroupCard(
                        title = "Theme & Colors",
                        icon = Icons.Rounded.ColorLens
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppThemePreset.entries.forEach { preset ->
                                    val selected = preset == currentPreset
                                    ThemePresetPreviewCard(
                                        preset = preset,
                                        selected = selected,
                                        onClick = { onSelectThemePreset(preset.id) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .testTag("settings_theme_preset_${preset.id}")
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = isAeroActive,
                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(140))
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HorizontalDivider(color = extended.subtleDivider)
                                    SettingsToggleRow(
                                        title = "Floating Aero Bubbles",
                                        subtitle = "Gently drift glass bubbles across the backdrop",
                                        checked = settings.aeroAnimatedBubbles,
                                        onCheckedChange = onToggleAeroAnimatedBubbles,
                                        testTag = "settings_aero_bubbles_switch",
                                        leadingIcon = Icons.Rounded.BubbleChart
                                    )
                                }
                            }

                            HorizontalDivider(color = extended.subtleDivider)

                            // Light / Dark / Auto
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Brightness",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StillpointSegmentedRow(
                                    options = ThemeDarkMode.entries.map { mode ->
                                        StillpointSegmentOption(
                                            label = mode.label,
                                            testTag = "settings_dark_mode_${mode.id}"
                                        )
                                    },
                                    selectedIndex = ThemeDarkMode.entries.indexOf(currentDarkMode),
                                    onSelect = { idx -> onSelectThemeDarkMode(ThemeDarkMode.entries[idx].id) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            HorizontalDivider(color = extended.subtleDivider)

                            // Accent Color Swatches + Custom Color Picker
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Accent Color",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    StillpointTextButton(
                                        onClick = { showCustomColorDialog = true },
                                        modifier = Modifier.testTag("settings_custom_accent_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ColorLens,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Custom")
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AccentSwatchOptions.forEach { swatch ->
                                        val isSelected = settings.customAccentColorArgb == swatch.argb
                                        AccentSwatchDot(
                                            label = swatch.name,
                                            color = if (swatch.argb == 0L) {
                                                currentPreset.previewPrimary
                                            } else {
                                                Color(swatch.argb.toInt() or (0xFF shl 24))
                                            },
                                            isDefault = swatch.argb == 0L,
                                            selected = isSelected,
                                            onClick = { onSelectCustomAccentColor(swatch.argb) },
                                            modifier = Modifier.testTag("settings_accent_${swatch.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sub-group 2: Motion
                    var sliderValue by remember { mutableFloatStateOf(speedMultiplier) }
                    var isDraggingSlider by remember { mutableStateOf(false) }
                    LaunchedEffect(speedMultiplier, isDraggingSlider) {
                        if (!isDraggingSlider) {
                            sliderValue = speedMultiplier
                        }
                    }
                    val liveSnappedSpeed = ((sliderValue / 0.05f).roundToInt() * 0.05f).coerceIn(
                        StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
                        StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
                    )

                    SettingsSubGroupCard(
                        title = "Animation Speed",
                        icon = Icons.Rounded.Speed,
                        trailing = {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = formatSpeedMultiplier(liveSnappedSpeed),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                        .testTag("settings_animation_speed_value")
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_animation_speed_selector")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StillpointSlider(
                                value = sliderValue,
                                onValueChange = { raw ->
                                    isDraggingSlider = true
                                    sliderValue = raw.coerceIn(
                                        StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
                                        StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
                                    )
                                },
                                onValueChangeFinished = {
                                    val snapped = ((sliderValue / 0.05f).roundToInt() * 0.05f)
                                        .coerceIn(
                                            StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
                                            StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
                                        )
                                    sliderValue = snapped
                                    isDraggingSlider = false
                                    onSelectAnimationSpeedMultiplier(snapped)
                                },
                                valueRange = StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER..StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_animation_speed_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "0.25x Slow",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "1.0x Normal",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "3.0x Turbo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val speedPresets = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f)
                            val selectedPresetIndex = speedPresets.indexOfFirst {
                                kotlin.math.abs(liveSnappedSpeed - it) < 0.03f
                            }
                            StillpointSegmentedRow(
                                options = speedPresets.map { presetVal ->
                                    StillpointSegmentOption(
                                        label = formatSpeedMultiplier(presetVal),
                                        testTag = "settings_anim_speed_${(presetVal * 100).roundToInt()}"
                                    )
                                },
                                selectedIndex = selectedPresetIndex,
                                onSelect = { idx ->
                                    val presetVal = speedPresets[idx]
                                    isDraggingSlider = false
                                    sliderValue = presetVal
                                    onSelectAnimationSpeedMultiplier(presetVal)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            }
        }

        // SHADE 2: Mindful Gate & Timers
        item {
            val timersSummary = buildString {
                append(if (settings.mindfulPauseGloballyEnabled) "Mindful Pause On" else "Mindful Pause Off")
                append(" • Goal ${DateUtils.formatMinutes(settings.dailyGoalMinutes)}")
            }
            SettingsShadeCard(
                title = "Mindful Gate & Timers",
                summary = timersSummary,
                icon = Icons.Rounded.Timer,
                expanded = timersExpanded,
                onToggle = { timersExpanded = !timersExpanded },
                headerTestTag = "settings_shade_timers"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Sub-group 1: Mindful Pause Screen
                    SettingsSubGroupCard(
                        title = "Mindful Pause Screen",
                        icon = Icons.Rounded.SelfImprovement
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsToggleRow(
                                title = "Mindful Pause Popups",
                                subtitle = "Show a breathing pause before opening limited apps",
                                checked = settings.mindfulPauseGloballyEnabled,
                                onCheckedChange = onToggleGlobalMindfulPause,
                                testTag = "settings_global_mindful_pause_switch"
                            )

                            AnimatedVisibility(
                                visible = settings.mindfulPauseGloballyEnabled,
                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(140))
                            ) {
                                val isCountdown = settings.mindfulPauseVisualStyle == StillpointSettings.MINDFUL_PAUSE_STYLE_COUNTDOWN_TIMER
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    HorizontalDivider(color = extended.subtleDivider)

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Pause Screen Style",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        StillpointSegmentedRow(
                                            options = listOf(
                                                StillpointSegmentOption(
                                                    label = "Pulsing Ring",
                                                    testTag = "settings_pause_style_ring"
                                                ),
                                                StillpointSegmentOption(
                                                    label = "Countdown",
                                                    testTag = "settings_pause_style_timer"
                                                )
                                            ),
                                            selectedIndex = if (isCountdown) 1 else 0,
                                            onSelect = { idx ->
                                                onSelectMindfulPauseStyle(
                                                    if (idx == 1) {
                                                        StillpointSettings.MINDFUL_PAUSE_STYLE_COUNTDOWN_TIMER
                                                    } else {
                                                        StillpointSettings.MINDFUL_PAUSE_STYLE_PULSING_RING
                                                    }
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    HorizontalDivider(color = extended.subtleDivider)

                                    SettingsToggleRow(
                                        title = "10s Presence Check",
                                        subtitle = "Every 10s, tap within 3s or the app auto-closes (pauses over 10s)",
                                        checked = settings.mindfulPausePresenceCheckEnabled,
                                        onCheckedChange = onToggleMindfulPausePresenceCheck,
                                        testTag = "settings_mindful_presence_check_switch"
                                    )

                                    HorizontalDivider(color = extended.subtleDivider)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { showDefaultSessionDurationDialog = true }
                                            .padding(vertical = 4.dp)
                                            .testTag("settings_default_session_duration_row"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.HourglassTop,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Default App Open Time",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 16.sp,
                                                    lineHeight = 22.sp
                                                ),
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Pre-selected duration after finishing a mindful pause",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = DateUtils.formatMinutes(settings.defaultMindfulSessionMinutes),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = extended.subtleDivider)

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_mindful_metrics_section"),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = "Visible Pause Metrics",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Choose which stats appear on the mindful pause screen",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        SettingsToggleRow(
                                            title = "Opens Today",
                                            subtitle = "Times you opened this app or site today",
                                            checked = settings.mindfulPauseShowOpens,
                                            onCheckedChange = onToggleMindfulPauseShowOpens,
                                            testTag = "settings_metric_show_opens_switch"
                                        )
                                        SettingsToggleRow(
                                            title = "App Time & Remaining",
                                            subtitle = "Time used and time left under the active limit",
                                            checked = settings.mindfulPauseShowTimeRemaining,
                                            onCheckedChange = onToggleMindfulPauseShowTimeRemaining,
                                            testTag = "settings_metric_show_time_switch"
                                        )
                                        SettingsToggleRow(
                                            title = "Today's Overall Screen Time",
                                            subtitle = "Total device screen time for the day",
                                            checked = settings.mindfulPauseShowTotalScreenTime,
                                            onCheckedChange = onToggleMindfulPauseShowTotalScreenTime,
                                            testTag = "settings_metric_show_total_screen_time_switch"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sub-group 2: Floating Session Timer with nested Mini Circular Clock
                    SettingsSubGroupCard(
                        title = "Session Overlay",
                        icon = Icons.Rounded.Timer,
                        modifier = Modifier.testTag("settings_floating_timer_group")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingsToggleRow(
                                title = "Floating Session Timer",
                                subtitle = "Shows a live bubble inside a timed app (double-tap hides 10s)",
                                checked = settings.floatingTimerPreferred,
                                onCheckedChange = onToggleFloatingTimer,
                                testTag = "settings_floating_timer_switch"
                            )

                            AnimatedVisibility(
                                visible = settings.floatingTimerPreferred,
                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(140))
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HorizontalDivider(color = extended.subtleDivider)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 4.dp)
                                            .testTag("settings_compact_timer_suboption"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.SubdirectoryArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "Mini Circular Clock",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 16.sp,
                                                    lineHeight = 22.sp
                                                ),
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Compact round dial instead of the wide floating pill",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StillpointSwitch(
                                            checked = settings.compactTimerOverlay,
                                            onCheckedChange = onToggleCompactTimer,
                                            modifier = Modifier.testTag("settings_compact_timer_switch")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sub-group 3: Overview & Daily Goal
                    SettingsSubGroupCard(
                        title = "Overview & Goals",
                        icon = Icons.Rounded.Tune
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Daily Screen Time Goal
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showGoalDialog = true }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_daily_goal_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Daily Screen Time Goal",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.sp,
                                            lineHeight = 22.sp
                                        ),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Target benchmark on Home overview",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = DateUtils.formatMinutes(settings.dailyGoalMinutes),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = extended.subtleDivider)

                            // Lock App Groups After Daily Goal
                            val lockedDailyGoalCount = uiState.groups.count { it.group.lockAfterDailyGoal }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showDailyGoalLockedGroupsDialog = true }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_daily_goal_locked_groups_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Lock Groups at Daily Goal",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.sp,
                                            lineHeight = 22.sp
                                        ),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Lock selected app groups after hitting ${DateUtils.formatMinutes(settings.dailyGoalMinutes)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (lockedDailyGoalCount > 0) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                ) {
                                    Text(
                                        text = when (lockedDailyGoalCount) {
                                            0 -> "None"
                                            1 -> "1 group"
                                            else -> "$lockedDailyGoalCount groups"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (lockedDailyGoalCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = extended.subtleDivider)

                            // Ignored Apps in Weekly Overview
                            val ignoredOverviewCount = settings.ignoredOverviewPackages.size
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showIgnoredOverviewAppsDialog = true }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_ignored_overview_apps_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Ignored Apps in Weekly Overview",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.sp,
                                            lineHeight = 22.sp
                                        ),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Hide chosen apps from daily & weekly totals",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (ignoredOverviewCount > 0) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                ) {
                                    Text(
                                        text = if (ignoredOverviewCount == 0) "None" else "$ignoredOverviewCount ignored",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ignoredOverviewCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // SHADE 3: Passcode & Pause Protection (all settings fully contained inside the pull-down)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionEyebrow(title = "PROTECTION & PRIVACY")
                val securitySummary = buildString {
                    append(if (settings.isSettingsPasscodeEnabled) "Passcode On" else "No Passcode")
                    append(" • $activeProtectionSummary")
                }
                SettingsShadeCard(
                    title = "Passcode & Pause Protection",
                    summary = securitySummary,
                    icon = Icons.Rounded.Lock,
                    expanded = securityExpanded,
                    onToggle = { securityExpanded = !securityExpanded },
                    headerTestTag = "settings_shade_security"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Sub-group 1: Limits Passcode Lock
                        SettingsSubGroupCard(
                            title = "Limits Passcode Lock",
                            icon = Icons.Rounded.Key,
                            trailing = {
                                Surface(
                                    shape = CircleShape,
                                    color = if (settings.isSettingsPasscodeEnabled) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                ) {
                                    Text(
                                        text = if (settings.isSettingsPasscodeEnabled) "On" else "Off",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (settings.isSettingsPasscodeEnabled) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Locks editing limits and customizing pause safeguards behind a PIN.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (settings.isSettingsPasscodeEnabled) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StillpointTonalButton(
                                            onClick = { passcodeSetupMode = ManagePasscodeMode.CHANGE },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("settings_change_passcode_button")
                                        ) {
                                            Text("Change Passcode")
                                        }
                                        StillpointOutlinedButton(
                                            onClick = { passcodeSetupMode = ManagePasscodeMode.REMOVE },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("settings_remove_passcode_button")
                                        ) {
                                            Text("Remove")
                                        }
                                    }
                                } else {
                                    StillpointButton(
                                        onClick = { passcodeSetupMode = ManagePasscodeMode.SET_NEW },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_set_passcode_button")
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Set Up Passcode")
                                    }
                                }
                            }
                        }

                        // Sub-group 2: Pause Blocks Safeguards (contained inside the Passcode & Pause Protection pull-down)
                        SettingsSubGroupCard(
                            title = "Pause Blocks Safeguards",
                            icon = if (isPauseDifficultyLocked) Icons.Rounded.Lock else Icons.Rounded.Shield,
                            trailing = if (settings.isSettingsPasscodeEnabled && !isPauseDifficultyLocked) {
                                {
                                    StillpointTextButton(
                                        onClick = onLockSettings,
                                        modifier = Modifier.testTag("settings_lock_security_button")
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Lock")
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("settings_pause_difficulty_section")
                        ) {
                            if (isPauseDifficultyLocked) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.testTag("settings_pause_difficulty_locked_card")
                                ) {
                                    Text(
                                        text = "Protected by your passcode. Unlock to customize wait time, confirmation passphrase, or disable pause blocks.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    StillpointTonalButton(
                                        onClick = { showUnlockPauseProtection = true },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_unlock_pause_difficulty_button")
                                    ) {
                                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Unlock Pause Protection")
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    // 1. Completely Disable Block Pause
                                    val disableRowModifier = if (isPauseDisabled) {
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.52f))
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    } else {
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                    }
                                    Row(
                                        modifier = disableRowModifier,
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Block,
                                            contentDescription = null,
                                            tint = if (isPauseDisabled) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Disable Block Pause",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 16.sp,
                                                    lineHeight = 22.sp
                                                ),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Lock off Pause All Blocks completely",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StillpointSwitch(
                                            checked = isPauseDisabled,
                                            onCheckedChange = { disabled ->
                                                onTogglePauseBlocksDisabled(disabled)
                                                if (disabled) {
                                                    onSelectPauseBlocksDifficulty(StillpointSettings.PAUSE_DIFFICULTY_DISABLED)
                                                }
                                            },
                                            modifier = Modifier.testTag("settings_pause_difficulty_disabled")
                                        )
                                    }

                                    if (!isPauseDisabled) {
                                        HorizontalDivider(color = extended.subtleDivider)

                                        // 2. Wait Timer
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.HourglassTop,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "Wait Timer",
                                                        style = MaterialTheme.typography.titleMedium.copy(
                                                            fontSize = 16.sp,
                                                            lineHeight = 22.sp
                                                        ),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = if (requireWait) {
                                                            "Wait ${formatWaitDuration(settings.pauseWaitSeconds)} before pausing blocks"
                                                        } else {
                                                            "Add a cooldown wait before pausing blocks"
                                                        },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                StillpointSwitch(
                                                    checked = requireWait,
                                                    onCheckedChange = onTogglePauseRequireWait,
                                                    modifier = Modifier.testTag("settings_pause_toggle_wait")
                                                )
                                            }

                                            AnimatedVisibility(
                                                visible = requireWait,
                                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(180)),
                                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(130))
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "Wait Duration",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        StillpointTextButton(
                                                            onClick = { showCustomWaitDial = true },
                                                            modifier = Modifier.testTag("settings_pause_wait_custom_button")
                                                        ) {
                                                            Text("${formatWaitDuration(settings.pauseWaitSeconds)} • Edit")
                                                        }
                                                    }
                                                    val waitPresets = listOf(10, 20, 45, 60, 120)
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        waitPresets.forEach { sec ->
                                                            StillpointFilterChip(
                                                                selected = settings.pauseWaitSeconds == sec,
                                                                onClick = { onUpdatePauseWaitSeconds(sec) },
                                                                label = { Text(formatWaitDuration(sec)) },
                                                                modifier = Modifier.testTag("settings_pause_wait_${sec}s")
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = extended.subtleDivider)

                                        // 3. Confirmation Passphrase
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.TextFields,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "Confirmation Passphrase",
                                                        style = MaterialTheme.typography.titleMedium.copy(
                                                            fontSize = 16.sp,
                                                            lineHeight = 22.sp
                                                        ),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "Type a mindful phrase before pausing",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                StillpointSwitch(
                                                    checked = requirePhrase,
                                                    onCheckedChange = onTogglePauseRequirePhrase,
                                                    modifier = Modifier.testTag("settings_pause_toggle_phrase")
                                                )
                                            }

                                            AnimatedVisibility(
                                                visible = requirePhrase,
                                                enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(180)),
                                                exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(130))
                                            ) {
                                                val fallbackPhrase = if (requirePasscode) {
                                                    DEFAULT_STRICT_PAUSE_PHRASE
                                                } else {
                                                    DEFAULT_PAUSE_PHRASE
                                                }
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "Custom Passphrase",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        if (settings.pauseCustomPhrase.isNotBlank()) {
                                                            StillpointTextButton(
                                                                onClick = {
                                                                    phraseDraft = ""
                                                                    onUpdatePauseCustomPhrase("")
                                                                },
                                                                modifier = Modifier.testTag("settings_pause_custom_phrase_reset")
                                                            ) {
                                                                Text("Use Default")
                                                            }
                                                        }
                                                    }
                                                    OutlinedTextField(
                                                        value = phraseDraft,
                                                        onValueChange = { phraseDraft = it.take(80) },
                                                        placeholder = {
                                                            Text(
                                                                text = fallbackPhrase,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(14.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("settings_pause_custom_phrase_input")
                                                    )
                                                    val isDirty = phraseDraft.trim() != settings.pauseCustomPhrase.trim()
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.End
                                                    ) {
                                                        StillpointTonalButton(
                                                            onClick = { onUpdatePauseCustomPhrase(phraseDraft) },
                                                            enabled = isDirty,
                                                            shape = RoundedCornerShape(12.dp),
                                                            modifier = Modifier.testTag("settings_pause_custom_phrase_save")
                                                        ) {
                                                            Text(if (isDirty) "Save Phrase" else "Saved")
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = extended.subtleDivider)

                                        // 4. Require Passcode
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Key,
                                                contentDescription = null,
                                                tint = if (settings.isSettingsPasscodeEnabled) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "Require Passcode",
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontSize = 16.sp,
                                                        lineHeight = 22.sp
                                                    ),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = if (settings.isSettingsPasscodeEnabled) {
                                                        "Ask for your Limits passcode before pausing"
                                                    } else {
                                                        "Set up a passcode above to require it here"
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StillpointSwitch(
                                                checked = requirePasscode,
                                                onCheckedChange = onTogglePauseRequirePasscode,
                                                enabled = settings.isSettingsPasscodeEnabled,
                                                modifier = Modifier.testTag("settings_pause_toggle_passcode")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SHADE 4: About & Guide
        item {
            SettingsShadeCard(
                title = "About & Guide",
                summary = "On-device privacy & intro walkthrough",
                icon = Icons.Rounded.Info,
                expanded = aboutExpanded,
                onToggle = { aboutExpanded = !aboutExpanded },
                headerTestTag = "settings_shade_about"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Still Point stays 100% on your device with no accounts, no tracking, and no cloud uploads.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    StillpointOutlinedButton(
                        onClick = onReplayOnboarding,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_replay_onboarding_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Replay Intro Guide")
                    }
                }
            }
        }

        // Protections Ready / Permissions & Setup (placed under About & Guide)
        item {
            val allReady = uiState.permissions.corePermissionsReady && uiState.permissions.readinessCount >= 5
            StillpointSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_permissions_card"),
                shape = RoundedCornerShape(24.dp),
                containerColor = if (allReady) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer
                },
                onClick = onOpenPermissionsSetup
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (allReady) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.12f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (allReady) Icons.Rounded.VerifiedUser else Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (allReady) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (allReady) "Protections Ready" else "Permissions & Setup",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                lineHeight = 23.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = if (allReady) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                        Text(
                            text = "${uiState.permissions.readinessCount} of 5 permissions active",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (allReady) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            }
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (allReady) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = "${uiState.permissions.readinessCount}/5",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (allReady) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open Permissions Setup",
                        tint = if (allReady) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        }
                    )
                }
            }
        }
    }

    // Dialogs & Full-Screen Flows
    if (showGoalDialog) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Daily Screen Time Goal",
                subtitle = "Drag the dial to set your daily screen time benchmark.",
                initialValue = settings.dailyGoalMinutes,
                minValue = 15,
                maxValue = 480,
                step = 15,
                unitSuffix = "min",
                valueFormatter = { DateUtils.formatMinutes(it) }
            ),
            onDismiss = { showGoalDialog = false },
            onConfirm = { newGoal ->
                showGoalDialog = false
                onUpdateDailyGoal(newGoal)
            }
        )
    }

    if (showDefaultSessionDurationDialog) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Default App Open Time",
                subtitle = "Choose the pre-selected session duration after a mindful pause.",
                initialValue = settings.defaultMindfulSessionMinutes,
                minValue = StillpointSettings.MIN_MINDFUL_SESSION_MINUTES,
                maxValue = StillpointSettings.MAX_MINDFUL_SESSION_MINUTES,
                step = 1,
                dialCycleUnits = 30,
                unitSuffix = "min",
                quickPresets = listOf(2, 5, 10, 15, 20, 30, 45, 60),
                valueFormatter = { mins -> "$mins min" }
            ),
            onDismiss = { showDefaultSessionDurationDialog = false },
            onConfirm = { newMinutes ->
                showDefaultSessionDurationDialog = false
                onUpdateDefaultMindfulSessionMinutes(newMinutes)
            }
        )
    }

    if (showDailyGoalLockedGroupsDialog) {
        DailyGoalLockedGroupsDialog(
            groups = uiState.groups,
            dailyGoalMinutes = settings.dailyGoalMinutes,
            onDismiss = { showDailyGoalLockedGroupsDialog = false },
            onConfirm = { selectedIds ->
                showDailyGoalLockedGroupsDialog = false
                onUpdateDailyGoalLockedGroups(selectedIds)
            }
        )
    }

    if (showIgnoredOverviewAppsDialog) {
        val selectableApps = remember(
            uiState.installedApps,
            uiState.weeklyReport,
            uiState.allRules,
            settings.ignoredOverviewPackages
        ) {
            val map = LinkedHashMap<String, InstalledAppInfo>()
            uiState.installedApps
                .filterNot { InstalledAppsProvider.isVirtualPackage(it.packageName) }
                .forEach { map[it.packageName] = it }
            uiState.weeklyReport?.appsByDate?.values?.flatten()?.forEach { stat ->
                if (!InstalledAppsProvider.isVirtualPackage(stat.packageName) && stat.packageName !in map) {
                    map[stat.packageName] = InstalledAppInfo(stat.packageName, stat.appName)
                }
            }
            uiState.weeklyReport?.topApps?.forEach { stat ->
                if (!InstalledAppsProvider.isVirtualPackage(stat.packageName) && stat.packageName !in map) {
                    map[stat.packageName] = InstalledAppInfo(stat.packageName, stat.appName)
                }
            }
            uiState.allRules.forEach { eval ->
                val pkg = eval.rule.packageName
                if (!InstalledAppsProvider.isVirtualPackage(pkg) && pkg !in map) {
                    map[pkg] = InstalledAppInfo(pkg, eval.rule.appName)
                }
            }
            settings.ignoredOverviewPackages.forEach { pkg ->
                if (pkg !in map && !InstalledAppsProvider.isVirtualPackage(pkg)) {
                    val label = appsProvider?.resolveAppLabel(pkg)
                        ?: InstalledAppsProvider.formatFallbackAppLabel(pkg)
                    map[pkg] = InstalledAppInfo(pkg, label)
                }
            }
            map.values.sortedWith(
                compareBy<InstalledAppInfo>(
                    { it.packageName !in settings.ignoredOverviewPackages },
                    { it.appName.lowercase() }
                )
            )
        }
        IgnoredOverviewAppsDialog(
            apps = selectableApps,
            initialIgnored = settings.ignoredOverviewPackages,
            appsProvider = appsProvider,
            onDismiss = { showIgnoredOverviewAppsDialog = false },
            onConfirm = { updated ->
                showIgnoredOverviewAppsDialog = false
                onUpdateIgnoredOverviewPackages(updated)
            }
        )
    }

    if (showCustomWaitDial) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Custom Pause Wait",
                subtitle = "Choose how long you must wait before pausing all blocks.",
                initialValue = settings.pauseWaitSeconds,
                minValue = StillpointSettings.MIN_PAUSE_WAIT_SECONDS,
                maxValue = StillpointSettings.MAX_PAUSE_WAIT_SECONDS,
                step = 5,
                dialCycleUnits = 60,
                unitSuffix = "sec",
                valueFormatter = { formatWaitDuration(it) }
            ),
            onDismiss = { showCustomWaitDial = false },
            onConfirm = { seconds ->
                showCustomWaitDial = false
                onUpdatePauseWaitSeconds(seconds)
            }
        )
    }

    if (showPauseFrictionDialog) {
        PauseBlocksFrictionDialog(
            difficulty = settings.pauseBlocksDifficulty,
            isPasscodeRequired = settings.isSettingsPasscodeEnabled,
            onVerifyPasscode = onVerifySettingsPasscode,
            customWaitSeconds = settings.pauseWaitSeconds,
            customPhrase = settings.pauseCustomPhrase,
            requireWait = requireWait,
            requirePhrase = requirePhrase,
            requirePasscode = requirePasscode,
            onPassed = {
                showPauseFrictionDialog = false
                showPauseDurationDialog = true
            },
            onDismiss = { showPauseFrictionDialog = false }
        )
    }

    if (showPauseDurationDialog) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Pause All Blocks",
                subtitle = "Blocks resume automatically once this timer finishes.",
                initialValue = 15,
                minValue = 5,
                maxValue = 180,
                step = 5,
                unitSuffix = "min",
                valueFormatter = { DateUtils.formatMinutes(it) }
            ),
            onDismiss = { showPauseDurationDialog = false },
            onConfirm = { mins ->
                showPauseDurationDialog = false
                onPauseAllBlocks(mins)
            }
        )
    }

    if (showSelectivePausePicker) {
        SelectivePausePickerDialog(
            groups = uiState.groups,
            rules = uiState.allRules,
            appsProvider = appsProvider,
            onDismiss = { showSelectivePausePicker = false },
            onConfirmSelection = { selectedPkgs, selectedGroupIds ->
                showSelectivePausePicker = false
                pendingSelectivePackages = selectedPkgs
                pendingSelectiveGroupIds = selectedGroupIds
                if (hasPauseFriction) {
                    showSelectivePauseFriction = true
                } else {
                    showSelectivePauseDuration = true
                }
            }
        )
    }

    if (showSelectivePauseFriction && (pendingSelectivePackages.isNotEmpty() || pendingSelectiveGroupIds.isNotEmpty())) {
        val totalSelected = pendingSelectivePackages.size + pendingSelectiveGroupIds.size
        val subject = if (totalSelected == 1) {
            if (pendingSelectiveGroupIds.size == 1) {
                uiState.groups.firstOrNull { it.group.id == pendingSelectiveGroupIds.first() }?.group?.name ?: "selected group"
            } else {
                val pkg = pendingSelectivePackages.first()
                uiState.allRules.firstOrNull { it.rule.packageName == pkg }?.rule?.appName ?: "selected app"
            }
        } else {
            "$totalSelected selected limits"
        }
        PauseBlocksFrictionDialog(
            difficulty = settings.pauseBlocksDifficulty,
            isPasscodeRequired = settings.isSettingsPasscodeEnabled,
            onVerifyPasscode = onVerifySettingsPasscode,
            customWaitSeconds = settings.pauseWaitSeconds,
            customPhrase = settings.pauseCustomPhrase,
            requireWait = requireWait,
            requirePhrase = requirePhrase,
            requirePasscode = requirePasscode,
            subjectLabel = subject,
            onPassed = {
                showSelectivePauseFriction = false
                showSelectivePauseDuration = true
            },
            onDismiss = {
                showSelectivePauseFriction = false
                pendingSelectivePackages = emptySet()
                pendingSelectiveGroupIds = emptySet()
            }
        )
    }

    if (showSelectivePauseDuration && (pendingSelectivePackages.isNotEmpty() || pendingSelectiveGroupIds.isNotEmpty())) {
        val totalSelected = pendingSelectivePackages.size + pendingSelectiveGroupIds.size
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Pause Selected Limits",
                subtitle = "Temporarily pause $totalSelected selected ${if (totalSelected == 1) "limit" else "limits"}",
                initialValue = 15,
                minValue = 5,
                maxValue = 180,
                step = 5,
                dialCycleUnits = 60,
                unitSuffix = "min",
                quickPresets = listOf(5, 10, 15, 30, 60),
                valueFormatter = { DateUtils.formatMinutes(it) }
            ),
            onDismiss = {
                showSelectivePauseDuration = false
                pendingSelectivePackages = emptySet()
                pendingSelectiveGroupIds = emptySet()
            },
            onConfirm = { mins ->
                val pkgs = pendingSelectivePackages
                val gids = pendingSelectiveGroupIds
                showSelectivePauseDuration = false
                pendingSelectivePackages = emptySet()
                pendingSelectiveGroupIds = emptySet()
                onPauseSelectedLimits(pkgs, gids, mins)
            }
        )
    }

    if (showCustomColorDialog) {
        CustomAccentColorDialog(
            initialArgb = settings.customAccentColorArgb,
            onDismiss = { showCustomColorDialog = false },
            onResetDefault = {
                showCustomColorDialog = false
                onSelectCustomAccentColor(0L)
            },
            onConfirm = { argb ->
                showCustomColorDialog = false
                onSelectCustomAccentColor(argb)
            }
        )
    }

    passcodeSetupMode?.let { mode ->
        PasscodeSetupScreen(
            mode = mode,
            currentPasscodeLength = settings.settingsPasscodeLength,
            onVerifyCurrent = onVerifySettingsPasscode,
            onSavePasscode = { newPin ->
                onSetSettingsPasscode(newPin)
                passcodeSetupMode = null
            },
            onRemovePasscode = {
                onClearSettingsPasscode()
                passcodeSetupMode = null
            },
            onDismiss = { passcodeSetupMode = null }
        )
    }

    if (showUnlockPauseProtection) {
        PasscodeUnlockOverlay(
            title = "Unlock Pause Protection",
            subtitle = "Enter your passcode to adjust Pause Blocks Difficulty, wait time, or passphrase.",
            expectedPinLength = settings.settingsPasscodeLength,
            onVerifyPasscode = onVerifySettingsPasscode,
            onUnlocked = {
                showUnlockPauseProtection = false
                onUnlockSettings()
            },
            onDismiss = { showUnlockPauseProtection = false }
        )
    }
}

@Composable
private fun IgnoredOverviewAppsDialog(
    apps: List<InstalledAppInfo>,
    initialIgnored: Set<String>,
    appsProvider: InstalledAppsProvider?,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    var selectedIgnored by remember(initialIgnored) { mutableStateOf(initialIgnored) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredApps = remember(apps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            apps
        } else {
            apps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }

    StillpointDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ignored_overview_apps_dialog"),
        title = { Text("Ignored Apps in Overview") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Selected apps are excluded from Weekly Overview charts, top apps, and daily screen time totals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search apps…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ignored_overview_apps_search")
                )
                if (selectedIgnored.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${selectedIgnored.size} ignored",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        StillpointTextButton(
                            onClick = { selectedIgnored = emptySet() },
                            modifier = Modifier.testTag("ignored_overview_apps_clear_all")
                        ) {
                            Text("Clear All")
                        }
                    }
                }
                if (filteredApps.isEmpty()) {
                    Text(
                        text = if (apps.isEmpty()) "No apps found yet." else "No apps match \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filteredApps.forEach { app ->
                            val isIgnored = app.packageName in selectedIgnored
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isIgnored) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedIgnored = if (isIgnored) {
                                            selectedIgnored - app.packageName
                                        } else {
                                            selectedIgnored + app.packageName
                                        }
                                    }
                                    .testTag("ignored_overview_app_${app.packageName}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (appsProvider != null) {
                                        AppIconBadge(
                                            packageName = app.packageName,
                                            appName = app.appName,
                                            appsProvider = appsProvider,
                                            size = 32.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Apps,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isIgnored) "Ignored in overview" else "Included in overview",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isIgnored) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Checkbox(
                                        checked = isIgnored,
                                        onCheckedChange = { checked ->
                                            selectedIgnored = if (checked) {
                                                selectedIgnored + app.packageName
                                            } else {
                                                selectedIgnored - app.packageName
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = { onConfirm(selectedIgnored) },
                modifier = Modifier.testTag("save_ignored_overview_apps_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            StillpointTextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_ignored_overview_apps_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SelectivePausePickerDialog(
    groups: List<GroupWithUsage>,
    rules: List<RuleEvaluation>,
    appsProvider: InstalledAppsProvider?,
    onDismiss: () -> Unit,
    onConfirmSelection: (selectedPackages: Set<String>, selectedGroupIds: Set<Long>) -> Unit
) {
    var selectedGroupIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

    val sortedRules = remember(rules) {
        rules.sortedWith(
            compareBy<RuleEvaluation>(
                { !InstalledAppsProvider.isYouTubeShortsPackage(it.rule.packageName) },
                { it.rule.appName.lowercase() }
            )
        )
    }
    val totalSelected = selectedGroupIds.size + selectedPackages.size

    StillpointDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("selective_pause_picker_dialog"),
        title = { Text("Pause Apps or Groups") },
        text = {
            if (groups.isEmpty() && sortedRules.isEmpty()) {
                Text(
                    text = "No limited apps or app groups yet. Add limits first to temporarily pause them here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Select apps or app groups to temporarily disable their limits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (groups.isNotEmpty()) {
                        Text(
                            text = "App Groups",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        groups.forEach { grp ->
                            val checked = grp.group.id in selectedGroupIds
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (checked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedGroupIds = if (checked) {
                                            selectedGroupIds - grp.group.id
                                        } else {
                                            selectedGroupIds + grp.group.id
                                        }
                                    }
                                    .testTag("selective_pause_group_${grp.group.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(grp.group.colorArgb))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = grp.group.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${grp.apps.size} apps • ${grp.websiteEvaluations.size} sites",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedGroupIds = if (isChecked) {
                                                selectedGroupIds + grp.group.id
                                            } else {
                                                selectedGroupIds - grp.group.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (sortedRules.isNotEmpty()) {
                        Text(
                            text = "Apps",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        sortedRules.forEach { eval ->
                            val pkg = eval.rule.packageName
                            val checked = pkg in selectedPackages
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (checked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedPackages = if (checked) {
                                            selectedPackages - pkg
                                        } else {
                                            selectedPackages + pkg
                                        }
                                    }
                                    .testTag("selective_pause_app_$pkg")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (appsProvider != null) {
                                        AppIconBadge(
                                            packageName = pkg,
                                            appName = eval.rule.appName,
                                            appsProvider = appsProvider,
                                            size = 32.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Apps,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = eval.rule.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        eval.group?.let { grp ->
                                            Text(
                                                text = "In ${grp.name}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedPackages = if (isChecked) {
                                                selectedPackages + pkg
                                            } else {
                                                selectedPackages - pkg
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = { onConfirmSelection(selectedPackages, selectedGroupIds) },
                enabled = totalSelected > 0,
                modifier = Modifier.testTag("selective_pause_continue_button")
            ) {
                Text(if (totalSelected > 0) "Next ($totalSelected)" else "Next")
            }
        },
        dismissButton = {
            StillpointTextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("selective_pause_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

private fun formatSpeedMultiplier(multiplier: Float): String {
    val rounded = (multiplier * 100f).roundToInt() / 100f
    return if (rounded % 1f == 0f) {
        String.format(Locale.US, "%.1fx", rounded)
    } else if ((rounded * 10f) % 1f == 0f) {
        String.format(Locale.US, "%.1fx", rounded)
    } else {
        String.format(Locale.US, "%.2fx", rounded)
    }
}

private fun formatWaitDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(1)
    return if (safe < 60) {
        "${safe}s"
    } else {
        val mins = safe / 60
        val rem = safe % 60
        if (rem == 0) "${mins}m" else "${mins}m ${rem}s"
    }
}

@Composable
private fun SettingsSectionEyebrow(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 1.0.sp,
            fontWeight = FontWeight.Bold
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsSubGroupCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val themeStyle = LocalStillpointThemeStyle.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (themeStyle.isDark) 0.78f else 0.86f
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (themeStyle.isDark) 0.40f else 0.55f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (trailing != null) {
                    trailing()
                }
            }
            content()
        }
    }
}

/**
 * Pull-down collapsible Settings shade card with rotating downward chevron, concise summary,
 * and smooth spring-scaled expand/collapse motion.
 */
@Composable
private fun SettingsShadeCard(
    title: String,
    summary: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    headerTestTag: String,
    content: @Composable () -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = StillpointMotion.spatialFast(),
        label = "settingsShadeChevron_$headerTestTag"
    )

    StillpointSurfaceCard(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (expanded) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(24.dp)
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Pull-down shade header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 68.dp)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag(headerTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (expanded) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (expanded) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(23.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (expanded) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                        tint = if (expanded) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(chevronRotation)
                    )
                }
            }

            // Smooth pull-down shade drawer
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = StillpointMotion.expandSpec(),
                    expandFrom = Alignment.Top
                ) + fadeIn(StillpointMotion.tweenSpec(210)),
                exit = shrinkVertically(
                    animationSpec = StillpointMotion.expandSpec(),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(StillpointMotion.tweenSpec(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    leadingIcon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    lineHeight = 22.sp
                ),
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StillpointSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ThemePresetPreviewCard(
    preset: AppThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalStillpointThemeStyle.current
    val shape = RoundedCornerShape(20.dp)
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Box(
        modifier = modifier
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
                color = borderColor,
                shape = shape
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                preset.previewSurface,
                                preset.previewPrimary.copy(alpha = 0.42f),
                                preset.previewSecondary.copy(alpha = 0.36f)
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
                            .size(18.dp)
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

@Composable
private fun AccentSwatchDot(
    label: String,
    color: Color,
    isDefault: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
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
                    contentDescription = "$label selected",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            } else if (isDefault) {
                Text(
                    text = "A",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun CustomAccentColorDialog(
    initialArgb: Long,
    onDismiss: () -> Unit,
    onResetDefault: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initialHsl = remember(initialArgb) {
        val hsl = FloatArray(3)
        val seedInt = if (initialArgb != 0L) initialArgb.toInt() or (0xFF shl 24) else 0xFF009CE8.toInt()
        ColorUtils.colorToHSL(seedInt, hsl)
        hsl
    }
    var hue by remember { mutableFloatStateOf(initialHsl[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsl[1].coerceIn(0.30f, 0.95f)) }

    val previewColorInt = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, 0.48f))
    val previewColor = Color(previewColorInt)

    StillpointDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Accent Color") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_accent_dialog")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(previewColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format(Locale.US, "#%06X", previewColorInt and 0xFFFFFF),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Hue (${hue.roundToInt()}°)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StillpointSlider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Vibrancy (${(saturation * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StillpointSlider(
                        value = saturation,
                        onValueChange = { saturation = it },
                        valueRange = 0.30f..0.95f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = { onConfirm(previewColor.toArgb().toLong() and 0xFFFFFFFFL) },
                modifier = Modifier.testTag("custom_accent_apply_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StillpointTextButton(onClick = onResetDefault) {
                    Text("Reset")
                }
                StillpointTextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun DailyGoalLockedGroupsDialog(
    groups: List<GroupWithUsage>,
    dailyGoalMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit
) {
    var selectedGroupIds by remember(groups) {
        mutableStateOf(
            groups.filter { it.group.lockAfterDailyGoal }.map { it.group.id }.toSet()
        )
    }

    StillpointDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("daily_goal_locked_groups_dialog"),
        title = {
            Text(
                text = "Lock Groups at Daily Goal",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Selected app groups will automatically lock for the rest of the day once your screen time reaches ${DateUtils.formatMinutes(dailyGoalMinutes)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (groups.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No app groups yet. Create an app group in Limits to lock it after your daily goal.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groups.forEach { groupWithUsage ->
                            val grp = groupWithUsage.group
                            val checked = grp.id in selectedGroupIds
                            val memberCount = groupWithUsage.apps.size + groupWithUsage.websites.size
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (checked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedGroupIds = if (checked) {
                                            selectedGroupIds - grp.id
                                        } else {
                                            selectedGroupIds + grp.id
                                        }
                                    }
                                    .testTag("daily_goal_lock_group_row_${grp.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(grp.colorArgb))
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = grp.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$memberCount item${if (memberCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedGroupIds = if (isChecked) {
                                                selectedGroupIds + grp.id
                                            } else {
                                                selectedGroupIds - grp.id
                                            }
                                        },
                                        modifier = Modifier.testTag("daily_goal_lock_group_checkbox_${grp.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = { onConfirm(selectedGroupIds) },
                modifier = Modifier.testTag("daily_goal_lock_groups_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            StillpointTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
