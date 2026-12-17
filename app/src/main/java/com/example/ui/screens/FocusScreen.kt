package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.FocusPresetEntity
import com.example.data.system.DateUtils
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.service.LiveFocusModeState
import com.example.ui.StillpointUiState
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialMetricButton
import com.example.ui.components.DialPickerConfig
import com.example.ui.components.FullScreenSetupDialog
import com.example.ui.components.collapsibleAppsShadeSection
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDropdownMenu
import com.example.ui.theme.StillpointFilterChip
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSegmentOption
import com.example.ui.theme.StillpointSegmentedRow
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.StillpointTonalButton
import com.example.ui.theme.StillpointTonalIconButton
import com.example.ui.theme.TimerBadgeStyle
import com.example.ui.theme.aeroGlossSurface
import java.util.Locale

private enum class ActiveFocusDial {
    FIXED_DURATION,
    POMO_WORK,
    POMO_BREAK
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FocusScreen(
    uiState: StillpointUiState,
    appsProvider: InstalledAppsProvider,
    onStartFocusSession: (
        label: String,
        durationMinutes: Int,
        blockedPackages: Set<String>,
        blockedDomains: Set<String>,
        blockedGroupIds: Set<Long>,
        timerMode: String,
        pomodoroWorkMinutes: Int,
        pomodoroBreakMinutes: Int,
        pomodoroCycles: Int
    ) -> Unit,
    onStartPreset: (FocusPresetEntity) -> Unit,
    onSkipBreak: () -> Unit,
    onRequestEndFocusEarly: () -> Unit,
    onSaveFocusPreset: (FocusPresetEntity) -> Unit,
    onDeleteFocusPreset: (Long) -> Unit,
    onSaveFocusGroupWithMembers: (
        id: Long,
        name: String,
        dailyLimitMinutes: Int,
        colorArgb: Long,
        selectedApps: List<InstalledAppInfo>,
        selectedWebsiteIds: Set<Long>,
        newDomains: List<String>,
        allAppsExcept: Boolean,
        excludedPackages: Set<String>,
        grayscaleEnabled: Boolean,
        lockAfterDailyGoal: Boolean,
        fixedSessionMinutes: Int,
        reopenCooldownSeconds: Int,
        onSaved: (Long) -> Unit
    ) -> Unit,
    onSaveSchedule: (BlockingScheduleEntity) -> Unit = {},
    onRefreshApps: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onRefreshApps()
    }

    var setupProfileDraft by remember { mutableStateOf<FocusPresetEntity?>(null) }
    var showProfileSetup by remember { mutableStateOf(false) }

    val openNewProfileBuilder: (Int, String) -> Unit = { durationMins, mode ->
        onRefreshApps()
        setupProfileDraft = FocusPresetEntity(
            id = 0L,
            name = "",
            timerMode = mode,
            durationMinutes = durationMins,
            pomodoroWorkMinutes = 25,
            pomodoroBreakMinutes = 5,
            pomodoroCycles = 4
        )
        showProfileSetup = true
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("focus_screen_lazy"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Clean Screen Header
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Focus",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (uiState.liveFocusMode != null) {
                        "Live Activity tracking active session"
                    } else {
                        "Launch a quick session or pick a saved profile"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Hero Section: Active Live Focus Card OR 1-Tap Quick Focus Launchpad
        if (uiState.liveFocusMode != null) {
            item(key = "focus_live_hero") {
                LiveFocusHeroCard(
                    focusState = uiState.liveFocusMode,
                    onSkipBreak = onSkipBreak,
                    onRequestEndEarly = onRequestEndFocusEarly
                )
            }
        } else {
            item(key = "focus_quick_launch") {
                QuickFocusLaunchCard(
                    uiState = uiState,
                    onStartQuickFocus = { label, durationMins, pkgs, domains, groupIds, mode, workMins, breakMins, cycles ->
                        onStartFocusSession(
                            label,
                            durationMins,
                            pkgs,
                            domains,
                            groupIds,
                            mode,
                            workMins,
                            breakMins,
                            cycles
                        )
                    },
                    onOpenCustomBuilder = openNewProfileBuilder
                )
            }
        }

        // Section Header for User-Created Focus Profiles
        item(key = "focus_profiles_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Your Focus Profiles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (uiState.focusPresets.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${uiState.focusPresets.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                StillpointTextButton(
                    onClick = { openNewProfileBuilder(45, FocusPresetEntity.TIMER_MODE_FIXED) },
                    modifier = Modifier.testTag("create_focus_profile_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // User-Created Focus Profiles ONLY (No pre-seeded fake presets)
        if (uiState.focusPresets.isEmpty()) {
            item(key = "focus_empty_profiles") {
                StillpointSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_empty_profiles_card"),
                    shape = RoundedCornerShape(28.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No Saved Profiles Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Save reusable timed or Pomodoro routines with your chosen app groups and websites.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        StillpointButton(
                            onClick = { openNewProfileBuilder(45, FocusPresetEntity.TIMER_MODE_FIXED) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("empty_create_focus_profile_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create New Session")
                        }
                    }
                }
            }
        } else {
            items(uiState.focusPresets, key = { "profile_${it.id}" }) { profile ->
                FocusProfileCard(
                    profile = profile,
                    uiState = uiState,
                    onStart = {
                        val grpIds = DateUtils.parseLongCsv(profile.targetGroupIdsCsv)
                        val pkgs = DateUtils.parseStringCsv(profile.targetPackagesCsv)
                        val doms = DateUtils.parseStringCsv(profile.targetDomainsCsv)
                        if (grpIds.isEmpty() && pkgs.isEmpty() && doms.isEmpty()) {
                            onRefreshApps()
                            setupProfileDraft = profile
                            showProfileSetup = true
                        } else {
                            onStartPreset(profile)
                        }
                    },
                    onEdit = {
                        onRefreshApps()
                        setupProfileDraft = profile
                        showProfileSetup = true
                    },
                    onDelete = { onDeleteFocusPreset(profile.id) }
                )
            }
        }
    }

    if (showProfileSetup && setupProfileDraft != null) {
        FocusProfileSetupScreen(
            initialProfile = setupProfileDraft!!,
            uiState = uiState,
            appsProvider = appsProvider,
            onRefreshApps = onRefreshApps,
            onSaveProfile = { saved ->
                onSaveFocusPreset(saved)
                showProfileSetup = false
                setupProfileDraft = null
            },
            onStartSession = { label, durationMinutes, pkgs, domains, groupIds, mode, workMins, breakMins, cycles ->
                onStartFocusSession(
                    label,
                    durationMinutes,
                    pkgs,
                    domains,
                    groupIds,
                    mode,
                    workMins,
                    breakMins,
                    cycles
                )
                showProfileSetup = false
                setupProfileDraft = null
            },
            onSaveFocusGroupWithMembers = onSaveFocusGroupWithMembers,
            onSaveSchedule = onSaveSchedule,
            onDismiss = {
                showProfileSetup = false
                setupProfileDraft = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusProfileSetupScreen(
    initialProfile: FocusPresetEntity,
    uiState: StillpointUiState,
    appsProvider: InstalledAppsProvider,
    onRefreshApps: () -> Unit,
    onSaveProfile: (FocusPresetEntity) -> Unit,
    onStartSession: (
        label: String,
        durationMinutes: Int,
        blockedPackages: Set<String>,
        blockedDomains: Set<String>,
        blockedGroupIds: Set<Long>,
        timerMode: String,
        pomodoroWorkMinutes: Int,
        pomodoroBreakMinutes: Int,
        pomodoroCycles: Int
    ) -> Unit,
    onSaveFocusGroupWithMembers: (
        id: Long,
        name: String,
        dailyLimitMinutes: Int,
        colorArgb: Long,
        selectedApps: List<InstalledAppInfo>,
        selectedWebsiteIds: Set<Long>,
        newDomains: List<String>,
        allAppsExcept: Boolean,
        excludedPackages: Set<String>,
        grayscaleEnabled: Boolean,
        lockAfterDailyGoal: Boolean,
        fixedSessionMinutes: Int,
        reopenCooldownSeconds: Int,
        onSaved: (Long) -> Unit
    ) -> Unit,
    onSaveSchedule: (BlockingScheduleEntity) -> Unit = {},
    onDismiss: () -> Unit
) {
    val isEditing = initialProfile.id != 0L
    var profileName by remember(initialProfile.id) { mutableStateOf(initialProfile.name) }
    var timerMode by remember(initialProfile.id) { mutableStateOf(initialProfile.timerMode) }
    var fixedIndefinite by remember(initialProfile.id) {
        mutableStateOf(!initialProfile.isPomodoro && initialProfile.durationMinutes <= 0)
    }
    var fixedDurationMinutes by remember(initialProfile.id) {
        mutableIntStateOf(
            if (initialProfile.durationMinutes <= 0) 45 else initialProfile.durationMinutes.coerceIn(1, 480)
        )
    }
    var pomoWorkMinutes by remember(initialProfile.id) {
        mutableIntStateOf(initialProfile.pomodoroWorkMinutes.coerceIn(1, 180))
    }
    var pomoBreakMinutes by remember(initialProfile.id) {
        mutableIntStateOf(initialProfile.pomodoroBreakMinutes.coerceIn(0, 60))
    }
    var pomoIndefinite by remember(initialProfile.id) {
        mutableStateOf(initialProfile.isPomodoro && initialProfile.pomodoroCycles <= 0)
    }
    var pomoCycles by remember(initialProfile.id) {
        mutableIntStateOf(
            if (initialProfile.pomodoroCycles <= 0) 4 else initialProfile.pomodoroCycles.coerceIn(1, 12)
        )
    }

    var selectedGroupIds by remember(initialProfile.id) {
        mutableStateOf(DateUtils.parseLongCsv(initialProfile.targetGroupIdsCsv))
    }
    var selectedPackages by remember(initialProfile.id) {
        mutableStateOf(DateUtils.parseStringCsv(initialProfile.targetPackagesCsv))
    }
    var selectedDomains by remember(initialProfile.id) {
        mutableStateOf(DateUtils.parseStringCsv(initialProfile.targetDomainsCsv))
    }

    var appsShadeExpanded by remember { mutableStateOf(false) }
    var websitesShadeExpanded by remember { mutableStateOf(false) }
    var customDomainInput by remember { mutableStateOf("") }
    var appSearch by remember { mutableStateOf("") }
    var activeDial by remember { mutableStateOf<ActiveFocusDial?>(null) }
    var showNewFocusGroupSetup by remember { mutableStateOf(false) }

    val initialSortPackages = remember(initialProfile.id) {
        DateUtils.parseStringCsv(initialProfile.targetPackagesCsv)
    }
    val filteredApps = remember(uiState.installedApps, appSearch, initialSortPackages) {
        val base = if (appSearch.isBlank()) {
            uiState.installedApps
        } else {
            uiState.installedApps.filter {
                it.appName.contains(appSearch, ignoreCase = true) ||
                    it.packageName.contains(appSearch, ignoreCase = true)
            }
        }
        if (appSearch.isBlank()) {
            base.sortedByDescending { it.packageName in initialSortPackages }
        } else {
            base
        }
    }

    val selectedGroupsPackages = remember(uiState.groups, selectedGroupIds) {
        uiState.groups
            .filter { it.group.id in selectedGroupIds }
            .flatMap { grp -> grp.apps.map { it.rule.packageName } }
            .toSet()
    }
    val selectedGroupsDomains = remember(uiState.groups, selectedGroupIds) {
        uiState.groups
            .filter { it.group.id in selectedGroupIds }
            .flatMap { grp -> grp.websites.map { it.domain.lowercase() } }
            .toSet()
    }
    val totalTargetAppCount = (selectedPackages + selectedGroupsPackages).size
    val totalTargetDomainCount = (selectedDomains + selectedGroupsDomains).size
    val hasAnyTargets = selectedGroupIds.isNotEmpty() || selectedPackages.isNotEmpty() || selectedDomains.isNotEmpty()
    val effectiveLabel = profileName.trim().ifEmpty { "Deep Work" }

    FullScreenSetupDialog(
        title = if (isEditing) "Edit Focus Profile" else "New Focus Session",
        subtitle = "Set timer, groups, apps & websites",
        onDismiss = onDismiss,
        closeButtonTestTag = "focus_setup_close_button",
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StillpointOutlinedButton(
                    onClick = {
                        val effectiveFixedDuration = if (fixedIndefinite) 0 else fixedDurationMinutes
                        val effectivePomoCycles = if (pomoIndefinite) 0 else pomoCycles
                        onSaveProfile(
                            FocusPresetEntity(
                                id = initialProfile.id,
                                name = effectiveLabel,
                                timerMode = timerMode,
                                durationMinutes = effectiveFixedDuration,
                                pomodoroWorkMinutes = pomoWorkMinutes,
                                pomodoroBreakMinutes = pomoBreakMinutes,
                                pomodoroCycles = effectivePomoCycles,
                                targetGroupIdsCsv = selectedGroupIds.joinToString(","),
                                targetPackagesCsv = selectedPackages.joinToString(","),
                                targetDomainsCsv = selectedDomains.joinToString(","),
                                createdAt = if (isEditing) initialProfile.createdAt else System.currentTimeMillis()
                            )
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("focus_save_profile_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isEditing) "Save" else "Save Profile",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StillpointButton(
                    onClick = {
                        val effectiveFixedDuration = if (fixedIndefinite) 0 else fixedDurationMinutes
                        val effectivePomoCycles = if (pomoIndefinite) 0 else pomoCycles
                        onStartSession(
                            effectiveLabel,
                            effectiveFixedDuration,
                            selectedPackages,
                            selectedDomains,
                            selectedGroupIds,
                            timerMode,
                            pomoWorkMinutes,
                            pomoBreakMinutes,
                            effectivePomoCycles
                        )
                    },
                    enabled = hasAnyTargets,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 50.dp)
                        .testTag("focus_start_button")
                ) {
                    Icon(
                        imageVector = if ((timerMode == FocusPresetEntity.TIMER_MODE_FIXED && fixedIndefinite) ||
                            (timerMode == FocusPresetEntity.TIMER_MODE_POMODORO && pomoIndefinite)
                        ) {
                            Icons.Rounded.AllInclusive
                        } else {
                            Icons.Rounded.LockClock
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            timerMode == FocusPresetEntity.TIMER_MODE_POMODORO && pomoIndefinite ->
                                "Start Pomo ∞ ($totalTargetAppCount)"
                            timerMode == FocusPresetEntity.TIMER_MODE_POMODORO ->
                                "Start Pomodoro ($totalTargetAppCount)"
                            fixedIndefinite ->
                                "Enable Focus ($totalTargetAppCount)"
                            else ->
                                "Start ${DateUtils.formatMinutes(fixedDurationMinutes)} ($totalTargetAppCount)"
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) { innerPadding ->
        val setupListState = rememberLazyListState()
        LazyColumn(
            state = setupListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("focus_profile_setup_lazy"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Profile Name & Mode Card
            item {
                StillpointSurfaceCard(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .animateContentSize(StillpointMotion.spatialFast())
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = profileName,
                            onValueChange = { profileName = it },
                            label = { Text("Profile name") },
                            placeholder = { Text("e.g. Deep Work, Study Sprint") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("focus_builder_label_input")
                        )

                        StillpointSegmentedRow(
                            options = listOf(
                                StillpointSegmentOption("Timed", "focus_mode_tab_fixed"),
                                StillpointSegmentOption("Pomodoro", "focus_mode_tab_pomodoro")
                            ),
                            selectedIndex = if (timerMode == FocusPresetEntity.TIMER_MODE_POMODORO) 1 else 0,
                            onSelect = { idx ->
                                timerMode = if (idx == 0) {
                                    FocusPresetEntity.TIMER_MODE_FIXED
                                } else {
                                    FocusPresetEntity.TIMER_MODE_POMODORO
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (timerMode == FocusPresetEntity.TIMER_MODE_FIXED) {
                            StillpointSegmentedRow(
                                options = listOf(
                                    StillpointSegmentOption("Preset Time", "focus_fixed_timed_option"),
                                    StillpointSegmentOption("Until Disabled", "focus_fixed_indefinite_option")
                                ),
                                selectedIndex = if (fixedIndefinite) 1 else 0,
                                onSelect = { idx -> fixedIndefinite = (idx == 1) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (fixedIndefinite) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AllInclusive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "Indefinite Focus Session",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = "Stays enabled continuously until you manually disable it.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            } else {
                                DialMetricButton(
                                    label = "Focus Length",
                                    valueText = DateUtils.formatMinutes(fixedDurationMinutes),
                                    supportingText = "Tap to dial exact duration",
                                    onClick = { activeDial = ActiveFocusDial.FIXED_DURATION },
                                    modifier = Modifier.testTag("focus_builder_duration_dial")
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { activeDial = ActiveFocusDial.POMO_WORK }
                                        .testTag("pomo_work_dial_button")
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "Work",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = DateUtils.formatMinutes(pomoWorkMinutes),
                                            style = MaterialTheme.typography.headlineSmall
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { activeDial = ActiveFocusDial.POMO_BREAK }
                                        .testTag("pomo_break_dial_button")
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "Break",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (pomoBreakMinutes == 0) "None" else DateUtils.formatMinutes(pomoBreakMinutes),
                                            style = MaterialTheme.typography.headlineSmall
                                        )
                                    }
                                }
                            }

                            StillpointSegmentedRow(
                                options = listOf(
                                    StillpointSegmentOption("Preset Rounds", "focus_pomo_preset_option"),
                                    StillpointSegmentOption("Run Indefinitely", "focus_pomo_indefinite_option")
                                ),
                                selectedIndex = if (pomoIndefinite) 1 else 0,
                                onSelect = { idx -> pomoIndefinite = (idx == 1) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (pomoIndefinite) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AllInclusive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "Continuous Pomodoro Loop",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = if (pomoBreakMinutes > 0) {
                                                    "Repeats ${DateUtils.formatMinutes(pomoWorkMinutes)} work → ${DateUtils.formatMinutes(pomoBreakMinutes)} break until disabled."
                                                } else {
                                                    "Repeats ${DateUtils.formatMinutes(pomoWorkMinutes)} work intervals until disabled."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            } else {
                                val totalPomoMins = (pomoCycles * pomoWorkMinutes) +
                                    ((pomoCycles - 1).coerceAtLeast(0) * pomoBreakMinutes)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Rounds", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "Total ${DateUtils.formatMinutes(totalPomoMins)} • Unlocks during breaks",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            StillpointTonalIconButton(
                                                onClick = { if (pomoCycles > 1) pomoCycles -= 1 },
                                                modifier = Modifier.testTag("pomo_cycles_minus")
                                            ) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease rounds")
                                            }
                                            Text(
                                                text = "$pomoCycles",
                                                style = MaterialTheme.typography.titleLarge,
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            )
                                            StillpointTonalIconButton(
                                                onClick = { if (pomoCycles < 12) pomoCycles += 1 },
                                                modifier = Modifier.testTag("pomo_cycles_plus")
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Increase rounds")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // App Groups Card
            item {
                StillpointSurfaceCard(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "App Groups (${selectedGroupIds.size} selected)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Use existing groups or create a focus-only group",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StillpointTextButton(
                                onClick = {
                                    onRefreshApps()
                                    showNewFocusGroupSetup = true
                                },
                                modifier = Modifier.testTag("create_focus_group_button")
                            ) {
                                Text("+ Focus Group")
                            }
                        }

                        if (uiState.groups.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onRefreshApps()
                                        showNewFocusGroupSetup = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "No groups yet. Tap + Focus Group to create one.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                uiState.groups.forEach { grp ->
                                    val selected = grp.group.id in selectedGroupIds
                                    val memberCount = grp.apps.size + grp.websites.size
                                    StillpointFilterChip(
                                        selected = selected,
                                        onClick = {
                                            selectedGroupIds = if (selected) {
                                                selectedGroupIds - grp.group.id
                                            } else {
                                                selectedGroupIds + grp.group.id
                                            }
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(grp.group.colorArgb))
                                            )
                                        },
                                        label = {
                                            Text("${grp.group.name} ($memberCount)", maxLines = 1, softWrap = false)
                                        },
                                        modifier = Modifier.testTag("focus_group_chip_${grp.group.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible Apps Shade (keeps setup clean until opened)
            collapsibleAppsShadeSection(
                keyPrefix = "focus_setup",
                title = "Select Individual Apps",
                summaryText = when {
                    selectedPackages.isEmpty() && selectedGroupsPackages.isEmpty() ->
                        "Tap to choose from ${uiState.installedApps.size} installed apps"
                    selectedPackages.isEmpty() ->
                        "${selectedGroupsPackages.size} covered via groups • Tap to add more"
                    else ->
                        "${selectedPackages.size} apps selected (${uiState.installedApps.size} available)"
                },
                isExpanded = appsShadeExpanded,
                onToggleExpanded = { appsShadeExpanded = !appsShadeExpanded },
                shadeToggleTestTag = "focus_apps_shade_toggle",
                installedApps = uiState.installedApps,
                filteredApps = filteredApps,
                appsProvider = appsProvider,
                searchQuery = appSearch,
                onSearchQueryChange = { appSearch = it },
                searchTestTag = "focus_app_search_input",
                checkedPackages = selectedPackages,
                onToggleApp = { app, isChecked ->
                    selectedPackages = if (isChecked) {
                        selectedPackages + app.packageName
                    } else {
                        selectedPackages - app.packageName
                    }
                },
                onSelectAllVisible = {
                    selectedPackages = selectedPackages + filteredApps.map { it.packageName }
                },
                onClearSelection = { selectedPackages = emptySet() },
                rowTestTagPrefix = "focus_app_row_",
                checkboxTestTagPrefix = "focus_app_checkbox_",
                badgeProvider = { app, checked ->
                    when {
                        checked -> "Selected" to true
                        app.packageName in selectedGroupsPackages -> "In Group" to false
                        else -> null
                    }
                },
                bottomSpacing = 14.dp
            )

            // Collapsible Websites Pull-Down Drawer Card
            item {
                val webChevronRotation by animateFloatAsState(
                    targetValue = if (websitesShadeExpanded) 180f else 0f,
                    animationSpec = StillpointMotion.spatialFast(),
                    label = "focusWebShadeChevron"
                )
                StillpointSurfaceCard(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = if (websitesShadeExpanded) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(StillpointMotion.spatialFast())
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { websitesShadeExpanded = !websitesShadeExpanded }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("focus_websites_shade_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Select Websites", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (totalTargetDomainCount == 0) {
                                        "Add distracting websites or packs"
                                    } else {
                                        "$totalTargetDomainCount websites included"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (websitesShadeExpanded) "Collapse websites" else "Expand websites",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(webChevronRotation)
                            )
                        }

                        AnimatedVisibility(
                            visible = websitesShadeExpanded,
                            enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(180)),
                            exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(130))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = customDomainInput,
                                        onValueChange = { customDomainInput = it },
                                        placeholder = { Text("Add domain (e.g. youtube.com)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("focus_builder_domain_input")
                                    )
                                    StillpointButton(
                                        onClick = {
                                            val cleaned = customDomainInput.trim()
                                                .lowercase()
                                                .removePrefix("https://")
                                                .removePrefix("http://")
                                                .substringBefore("/")
                                                .removePrefix("www.")
                                            if (cleaned.contains(".")) {
                                                selectedDomains = selectedDomains + cleaned
                                                customDomainInput = ""
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.height(52.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Add domain")
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    uiState.websitePacks.forEach { pack ->
                                        val allPackSelected = pack.domains.all { it in selectedDomains }
                                        StillpointFilterChip(
                                            selected = allPackSelected,
                                            onClick = {
                                                selectedDomains = if (allPackSelected) {
                                                    selectedDomains - pack.domains.toSet()
                                                } else {
                                                    selectedDomains + pack.domains
                                                }
                                            },
                                            label = { Text(pack.title, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }

                                val allDomains = (uiState.blockedWebsites.map { it.domain } + selectedDomains).distinct().sorted()
                                if (allDomains.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        allDomains.forEach { domain ->
                                            val isSelected = domain in selectedDomains
                                            StillpointFilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedDomains = if (isSelected) {
                                                        selectedDomains - domain
                                                    } else {
                                                        selectedDomains + domain
                                                    }
                                                },
                                                leadingIcon = if (isSelected) {
                                                    { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                } else null,
                                                label = { Text(domain, maxLines = 1, softWrap = false) }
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
    }

    // Dial Dialogs
    when (activeDial) {
        ActiveFocusDial.FIXED_DURATION -> {
            CircularDialPickerDialog(
                config = DialPickerConfig(
                    title = "Focus Duration",
                    subtitle = "Drag dial per minute or tap numbers to type",
                    initialValue = fixedDurationMinutes,
                    minValue = 1,
                    maxValue = 360,
                    step = 1,
                    dialCycleUnits = 60,
                    unitSuffix = "min",
                    quickPresets = emptyList(),
                    valueFormatter = { DateUtils.formatMinutes(it) }
                ),
                onDismiss = { activeDial = null },
                onConfirm = { picked ->
                    fixedDurationMinutes = picked
                    activeDial = null
                }
            )
        }
        ActiveFocusDial.POMO_WORK -> {
            CircularDialPickerDialog(
                config = DialPickerConfig(
                    title = "Pomodoro Work Length",
                    subtitle = "Distractions stay locked during each work interval",
                    initialValue = pomoWorkMinutes,
                    minValue = 1,
                    maxValue = 120,
                    step = 1,
                    dialCycleUnits = 60,
                    unitSuffix = "min",
                    quickPresets = emptyList(),
                    valueFormatter = { DateUtils.formatMinutes(it) }
                ),
                onDismiss = { activeDial = null },
                onConfirm = { picked ->
                    pomoWorkMinutes = picked
                    activeDial = null
                }
            )
        }
        ActiveFocusDial.POMO_BREAK -> {
            CircularDialPickerDialog(
                config = DialPickerConfig(
                    title = "Pomodoro Break Length",
                    subtitle = "Guarded apps unlock during break rounds (0 = no break)",
                    initialValue = pomoBreakMinutes,
                    minValue = 0,
                    maxValue = 45,
                    step = 1,
                    dialCycleUnits = 30,
                    unitSuffix = "min",
                    zeroLabel = "No Break",
                    quickPresets = emptyList(),
                    valueFormatter = { if (it == 0) "No Break" else DateUtils.formatMinutes(it) }
                ),
                onDismiss = { activeDial = null },
                onConfirm = { picked ->
                    pomoBreakMinutes = picked
                    activeDial = null
                }
            )
        }
        null -> Unit
    }

    if (showNewFocusGroupSetup) {
        var stagedGroupSchedules by remember { mutableStateOf<List<BlockingScheduleEntity>>(emptyList()) }
        GroupSetupScreen(
            initialGroupWithUsage = null,
            uiState = uiState,
            appsProvider = appsProvider,
            defaultNoTimeLimit = true,
            onSaveSchedule = onSaveSchedule,
            onCommitStagedSchedules = { staged -> stagedGroupSchedules = staged },
            onDismiss = { showNewFocusGroupSetup = false },
            onSaveGroupWithMembers = { id, name, limitMinutes, colorArgb, chosenApps, chosenWebIds, newDomains, allAppsExcept, excludedPackages, grayscaleEnabled, lockAfterDailyGoal, fixedSessionMinutes, reopenCooldownSeconds ->
                val pendingSchedules = stagedGroupSchedules
                showNewFocusGroupSetup = false
                onSaveFocusGroupWithMembers(
                    id,
                    name,
                    limitMinutes,
                    colorArgb,
                    chosenApps,
                    chosenWebIds,
                    newDomains,
                    allAppsExcept,
                    excludedPackages,
                    grayscaleEnabled,
                    lockAfterDailyGoal,
                    fixedSessionMinutes,
                    reopenCooldownSeconds
                ) { savedId ->
                    pendingSchedules.forEach { sched ->
                        onSaveSchedule(
                            sched.copy(
                                id = 0L,
                                targetGroupIdsCsv = savedId.toString()
                            )
                        )
                    }
                    selectedGroupIds = selectedGroupIds + savedId
                }
            }
        )
    }
}

@Composable
private fun LiveFocusHeroCard(
    focusState: LiveFocusModeState,
    onSkipBreak: () -> Unit,
    onRequestEndEarly: () -> Unit
) {
    val isIndefiniteFixed = focusState.isIndefinite && !focusState.isPomodoro
    val displaySeconds = if (isIndefiniteFixed) focusState.elapsedSeconds else focusState.remainingSeconds
    val countdownText = remember(displaySeconds) {
        val hrs = displaySeconds / 3600L
        val mins = (displaySeconds % 3600L) / 60L
        val secs = displaySeconds % 60L
        if (hrs > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
    val isBreak = focusState.isBreakPhase
    val bgColors = if (isBreak) {
        listOf(Color(0xFF423117), Color(0xFF6B4C22))
    } else {
        listOf(Color(0xFF103F34), Color(0xFF1D5E4E))
    }
    val accent = if (isBreak) Color(0xFFFFB591) else Color(0xFF7BE0C2)

    val themeStyle = LocalStillpointThemeStyle.current
    val heroShape = RoundedCornerShape(26.dp)
    val aeroHeroBase = if (isBreak) Color(0xFF8C5314) else Color(0xFF0E685C)

    Surface(
        shape = heroShape,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("focus_live_hero_card")
    ) {
        Box(
            modifier = if (themeStyle.isSkeuomorphicAero) {
                Modifier
                    .clip(heroShape)
                    .aeroGlossSurface(
                        shape = heroShape,
                        containerColor = aeroHeroBase,
                        isTonalOrOutlined = false,
                        isDark = themeStyle.isDark,
                        enabled = true
                    )
                    .padding(20.dp)
            } else {
                Modifier
                    .background(Brush.horizontalGradient(bgColors), heroShape)
                    .padding(20.dp)
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = when {
                                isBreak -> Icons.Rounded.Coffee
                                isIndefiniteFixed -> Icons.Rounded.AllInclusive
                                else -> Icons.Rounded.Timer
                            },
                            contentDescription = null,
                            tint = accent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                focusState.isPomodoro && focusState.isIndefinite && isBreak ->
                                    "BREAK STEP • ROUND ${focusState.currentCycle} (∞)"
                                focusState.isPomodoro && focusState.isIndefinite ->
                                    "FOCUS WORK • ROUND ${focusState.currentCycle} (∞)"
                                focusState.isPomodoro && isBreak ->
                                    "BREAK STEP • ROUND ${focusState.currentCycle} OF ${focusState.totalCycles}"
                                focusState.isPomodoro ->
                                    "FOCUS WORK • ROUND ${focusState.currentCycle} OF ${focusState.totalCycles}"
                                isIndefiniteFixed -> "ACTIVE UNTIL DISABLED"
                                else -> "TIMED FOCUS"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = Color(0x28FFFFFF)
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = focusState.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Clear Visual Pomodoro Step Indicator
                if (focusState.isPomodoro) {
                    PomodoroStepIndicator(
                        focusState = focusState,
                        accent = accent
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = countdownText,
                        style = TimerBadgeStyle,
                        color = Color.White
                    )
                    Text(
                        text = when {
                            isIndefiniteFixed -> "elapsed"
                            isBreak -> "break left"
                            else -> "left in step"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                Text(
                    text = when {
                        isBreak -> "Your guarded apps & websites are unlocked during this break."
                        isIndefiniteFixed -> "${focusState.blockedPackagesCount} apps & ${focusState.blockedDomainsCount} sites blocked until you disable Focus."
                        else -> "${focusState.blockedPackagesCount} apps & ${focusState.blockedDomainsCount} sites actively blocked"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )

                if (!isIndefiniteFixed) {
                    val smoothProgress by animateFloatAsState(
                        targetValue = focusState.progress.coerceIn(0f, 1f),
                        animationSpec = StillpointMotion.spatialFast(),
                        label = "live_focus_hero_progress"
                    )
                    StillpointProgressBar(
                        progress = smoothProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = accent,
                        trackColor = Color(0x33FFFFFF)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isBreak) {
                        StillpointButton(
                            onClick = onSkipBreak,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF1A1A1A)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hero_skip_break_button")
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Skip Break")
                        }
                    }
                    StillpointOutlinedButton(
                        onClick = onRequestEndEarly,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xAAFFB591)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFB591)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hero_end_focus_button")
                    ) {
                        Text(if (focusState.isIndefinite) "Disable Focus" else "End Early")
                    }
                }
            }
        }
    }
}

@Composable
private fun PomodoroStepIndicator(
    focusState: LiveFocusModeState,
    accent: Color
) {
    val hasBreak = focusState.pomodoroBreakMinutes > 0
    val isIndefinite = focusState.isIndefinite || focusState.totalCycles <= 0
    val currentRound = focusState.currentCycle.coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0x24FFFFFF),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pomodoro_step_indicator")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isIndefinite) {
                val upNext = when {
                    focusState.isBreakPhase ->
                        "Up next: Round ${currentRound + 1} Focus (${DateUtils.formatMinutes(focusState.pomodoroWorkMinutes)})"
                    hasBreak ->
                        "Up next: Break (${DateUtils.formatMinutes(focusState.pomodoroBreakMinutes)})"
                    else ->
                        "Up next: Round ${currentRound + 1} Focus (${DateUtils.formatMinutes(focusState.pomodoroWorkMinutes)})"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PomodoroPhaseChip(
                        text = "1. Focus (${focusState.pomodoroWorkMinutes}m)",
                        isActive = !focusState.isBreakPhase,
                        accent = accent,
                        modifier = Modifier.weight(1f)
                    )
                    if (hasBreak) {
                        PomodoroPhaseChip(
                            text = "2. Break (${focusState.pomodoroBreakMinutes}m)",
                            isActive = focusState.isBreakPhase,
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text(
                    text = "Round $currentRound (Indefinite) • $upNext",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
            } else {
                val totalCycles = focusState.totalCycles.coerceAtLeast(1)
                val totalSteps = if (hasBreak) (totalCycles * 2) - 1 else totalCycles
                val currentStepIndex = if (hasBreak) {
                    val base = (currentRound - 1) * 2
                    if (focusState.isBreakPhase) base + 1 else base
                } else {
                    currentRound - 1
                }.coerceIn(0, (totalSteps - 1).coerceAtLeast(0))

                val stepTitle = if (focusState.isBreakPhase) {
                    "Step ${currentStepIndex + 1} of $totalSteps • Break (after Round $currentRound)"
                } else {
                    "Step ${currentStepIndex + 1} of $totalSteps • Focus Work (Round $currentRound of $totalCycles)"
                }
                val upNext = when {
                    focusState.isBreakPhase ->
                        "Up next: Round ${currentRound + 1} Focus (${focusState.pomodoroWorkMinutes}m)"
                    currentRound >= totalCycles ->
                        "Final step • Session completes after this round"
                    hasBreak ->
                        "Up next: Break (${focusState.pomodoroBreakMinutes}m)"
                    else ->
                        "Up next: Round ${currentRound + 1} Focus (${focusState.pomodoroWorkMinutes}m)"
                }

                Text(
                    text = stepTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )

                // Visual horizontal segmented step bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (step in 0 until totalSteps) {
                        val isWorkStep = !hasBreak || step % 2 == 0
                        val barColor = when {
                            step < currentStepIndex -> accent.copy(alpha = 0.85f)
                            step == currentStepIndex -> Color.White
                            else -> Color(0x38FFFFFF)
                        }
                        Box(
                            modifier = Modifier
                                .weight(if (isWorkStep) 2f else 1f)
                                .height(if (step == currentStepIndex) 8.dp else 6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(barColor)
                                .align(Alignment.CenterVertically)
                        )
                    }
                }

                Text(
                    text = upNext,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.84f)
                )
            }
        }
    }
}

@Composable
private fun PomodoroPhaseChip(
    text: String,
    isActive: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isActive) accent else Color(0x22FFFFFF),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = if (isActive) Color(0xFF10241E) else Color.White.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun QuickFocusLaunchCard(
    uiState: StillpointUiState,
    onStartQuickFocus: (
        label: String,
        durationMinutes: Int,
        blockedPackages: Set<String>,
        blockedDomains: Set<String>,
        blockedGroupIds: Set<Long>,
        timerMode: String,
        pomodoroWorkMinutes: Int,
        pomodoroBreakMinutes: Int,
        pomodoroCycles: Int
    ) -> Unit,
    onOpenCustomBuilder: (Int, String) -> Unit
) {
    var quickMode by remember { mutableStateOf(FocusPresetEntity.TIMER_MODE_FIXED) }
    var selectedDurationMinutes by remember { mutableIntStateOf(25) }
    var selectedPomoPresetIndex by remember { mutableIntStateOf(0) }

    val pomoPresets = remember {
        listOf(
            Triple(25, 5, 4),
            Triple(45, 10, 3),
            Triple(50, 10, 2)
        )
    }

    val allGuardedPackages = remember(uiState.allRules) {
        uiState.allRules.map { it.rule.packageName }.toSet()
    }
    val allGuardedDomains = remember(uiState.blockedWebsites) {
        uiState.blockedWebsites.map { it.domain.lowercase() }.toSet()
    }
    val hasAnyGuardedTargets = uiState.groups.isNotEmpty() ||
        allGuardedPackages.isNotEmpty() ||
        allGuardedDomains.isNotEmpty()

    var selectedGroupIds by remember(uiState.groups) {
        mutableStateOf(
            uiState.groups.firstOrNull()?.let { setOf(it.group.id) } ?: emptySet()
        )
    }
    var useAllGuarded by remember(uiState.groups, allGuardedPackages, allGuardedDomains) {
        mutableStateOf(
            uiState.groups.isEmpty() && (allGuardedPackages.isNotEmpty() || allGuardedDomains.isNotEmpty())
        )
    }

    val resolvedGroupPackages = remember(uiState.groups, selectedGroupIds) {
        uiState.groups
            .filter { it.group.id in selectedGroupIds }
            .flatMap { grp -> grp.apps.map { it.rule.packageName } }
            .toSet()
    }
    val resolvedGroupDomains = remember(uiState.groups, selectedGroupIds) {
        uiState.groups
            .filter { it.group.id in selectedGroupIds }
            .flatMap { grp -> grp.websites.map { it.domain.lowercase() } }
            .toSet()
    }
    val effectivePackages = if (useAllGuarded) allGuardedPackages else emptySet()
    val effectiveDomains = if (useAllGuarded) allGuardedDomains else emptySet()
    val effectiveGroupIds = if (useAllGuarded) emptySet() else selectedGroupIds
    val totalAppsCount = if (useAllGuarded) allGuardedPackages.size else resolvedGroupPackages.size
    val totalSitesCount = if (useAllGuarded) allGuardedDomains.size else resolvedGroupDomains.size
    val canInstantStart = useAllGuarded && (allGuardedPackages.isNotEmpty() || allGuardedDomains.isNotEmpty()) ||
        (!useAllGuarded && selectedGroupIds.isNotEmpty())

    StillpointSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("focus_quick_launch_card"),
        shape = RoundedCornerShape(26.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Quick Focus",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Start a distraction-free sprint in one tap",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Mode switcher: Timed vs Pomodoro
            StillpointSegmentedRow(
                options = listOf(
                    StillpointSegmentOption("Timed", "focus_quick_mode_fixed"),
                    StillpointSegmentOption("Pomodoro", "focus_quick_mode_pomodoro")
                ),
                selectedIndex = if (quickMode == FocusPresetEntity.TIMER_MODE_POMODORO) 1 else 0,
                onSelect = { idx ->
                    quickMode = if (idx == 1) {
                        FocusPresetEntity.TIMER_MODE_POMODORO
                    } else {
                        FocusPresetEntity.TIMER_MODE_FIXED
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Duration / Cadence Chips
            if (quickMode == FocusPresetEntity.TIMER_MODE_FIXED) {
                val quickDurations = listOf(15, 25, 45, 60, 0)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    quickDurations.forEach { mins ->
                        val label = if (mins == 0) "∞ Open" else DateUtils.formatMinutes(mins)
                        StillpointFilterChip(
                            selected = selectedDurationMinutes == mins,
                            onClick = { selectedDurationMinutes = mins },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("focus_quick_dur_${mins}m")
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pomoPresets.forEachIndexed { idx, (work, brk, cycles) ->
                        StillpointFilterChip(
                            selected = selectedPomoPresetIndex == idx,
                            onClick = { selectedPomoPresetIndex = idx },
                            label = { Text("${work}m/${brk}m × $cycles", maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("focus_quick_pomo_$idx")
                        )
                    }
                }
            }

            // Real Blocking Targets Selector
            if (hasAnyGuardedTargets) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Block during session",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (allGuardedPackages.isNotEmpty() || allGuardedDomains.isNotEmpty()) {
                            StillpointFilterChip(
                                selected = useAllGuarded,
                                onClick = {
                                    useAllGuarded = !useAllGuarded
                                    if (useAllGuarded) selectedGroupIds = emptySet()
                                },
                                label = {
                                    val count = allGuardedPackages.size + allGuardedDomains.size
                                    Text("All Guarded ($count)", maxLines = 1, softWrap = false)
                                },
                                modifier = Modifier.testTag("focus_quick_all_guarded")
                            )
                        }
                        uiState.groups.forEach { grp ->
                            val selected = !useAllGuarded && grp.group.id in selectedGroupIds
                            StillpointFilterChip(
                                selected = selected,
                                onClick = {
                                    useAllGuarded = false
                                    selectedGroupIds = if (selected) {
                                        selectedGroupIds - grp.group.id
                                    } else {
                                        selectedGroupIds + grp.group.id
                                    }
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Color(grp.group.colorArgb))
                                    )
                                },
                                label = { Text(grp.group.name, maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("focus_quick_group_${grp.group.id}")
                            )
                        }
                    }
                }
            }

            // Primary Action CTA
            StillpointButton(
                onClick = {
                    if (canInstantStart) {
                        if (quickMode == FocusPresetEntity.TIMER_MODE_POMODORO) {
                            val (work, brk, cycles) = pomoPresets[selectedPomoPresetIndex]
                            onStartQuickFocus(
                                "Quick Pomodoro",
                                work * cycles,
                                effectivePackages,
                                effectiveDomains,
                                effectiveGroupIds,
                                FocusPresetEntity.TIMER_MODE_POMODORO,
                                work,
                                brk,
                                cycles
                            )
                        } else {
                            val title = if (selectedDurationMinutes == 0) {
                                "Open Focus"
                            } else {
                                "Quick Focus (${DateUtils.formatMinutes(selectedDurationMinutes)})"
                            }
                            onStartQuickFocus(
                                title,
                                selectedDurationMinutes,
                                effectivePackages,
                                effectiveDomains,
                                effectiveGroupIds,
                                FocusPresetEntity.TIMER_MODE_FIXED,
                                25,
                                5,
                                4
                            )
                        }
                    } else {
                        onOpenCustomBuilder(
                            if (selectedDurationMinutes <= 0) 25 else selectedDurationMinutes,
                            quickMode
                        )
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("focus_quick_start_button")
            ) {
                Icon(
                    imageVector = if (canInstantStart) Icons.Rounded.PlayArrow else Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                val ctaLabel = when {
                    !canInstantStart -> "Pick Apps & Start Focus"
                    quickMode == FocusPresetEntity.TIMER_MODE_POMODORO -> {
                        val (work, brk, _) = pomoPresets[selectedPomoPresetIndex]
                        "Start ${work}m/${brk}m Pomodoro"
                    }
                    selectedDurationMinutes == 0 -> {
                        val targetCount = totalAppsCount + totalSitesCount
                        if (targetCount > 0) "Start Open Focus • $targetCount blocked" else "Start Open Focus"
                    }
                    else -> {
                        val targetCount = totalAppsCount + totalSitesCount
                        if (targetCount > 0) {
                            "Start ${DateUtils.formatMinutes(selectedDurationMinutes)} Focus • $targetCount blocked"
                        } else {
                            "Start ${DateUtils.formatMinutes(selectedDurationMinutes)} Focus"
                        }
                    }
                }
                Text(ctaLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocusProfileCard(
    profile: FocusPresetEntity,
    uiState: StillpointUiState,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val groupIds = remember(profile.targetGroupIdsCsv) { DateUtils.parseLongCsv(profile.targetGroupIdsCsv) }
    val pkgs = remember(profile.targetPackagesCsv) { DateUtils.parseStringCsv(profile.targetPackagesCsv) }
    val domains = remember(profile.targetDomainsCsv) { DateUtils.parseStringCsv(profile.targetDomainsCsv) }
    val hasTargets = groupIds.isNotEmpty() || pkgs.isNotEmpty() || domains.isNotEmpty()

    val resolvedTargetLabels = remember(groupIds, pkgs, domains, uiState.groups, uiState.allRules, uiState.installedApps) {
        buildList {
            groupIds.forEach { gid ->
                val name = uiState.groups.firstOrNull { it.group.id == gid }?.group?.name
                if (name != null) add(name)
            }
            pkgs.forEach { pkg ->
                val name = uiState.allRules.firstOrNull { it.rule.packageName == pkg }?.rule?.appName
                    ?: uiState.installedApps.firstOrNull { it.packageName == pkg }?.appName
                    ?: pkg.substringAfterLast('.')
                add(name)
            }
            domains.forEach { dom -> add(dom) }
        }
    }

    val modeBadgeText = when {
        profile.isPomodoro && profile.isIndefinite -> "Pomodoro ∞"
        profile.isPomodoro -> "${profile.pomodoroWorkMinutes}/${profile.pomodoroBreakMinutes}m × ${profile.pomodoroCycles}"
        profile.isIndefinite -> "Indefinite"
        else -> DateUtils.formatMinutes(profile.durationMinutes)
    }

    val timingSubtitle = when {
        profile.isPomodoro && profile.isIndefinite ->
            "Repeats ${profile.pomodoroWorkMinutes}m focus & ${profile.pomodoroBreakMinutes}m break"
        profile.isPomodoro -> {
            val totalMins = (profile.pomodoroCycles * profile.pomodoroWorkMinutes) +
                ((profile.pomodoroCycles - 1).coerceAtLeast(0) * profile.pomodoroBreakMinutes)
            "Total ${DateUtils.formatMinutes(totalMins)} • Unlocks during breaks"
        }
        profile.isIndefinite -> "Stays active until manually disabled"
        else -> "Continuous timed focus with Live Activity"
    }

    val modeIcon = when {
        profile.isPomodoro -> Icons.Rounded.Coffee
        profile.isIndefinite -> Icons.Rounded.AllInclusive
        else -> Icons.Rounded.Timer
    }

    Box {
        StillpointSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("focus_profile_card_${profile.id}")
                .clip(RoundedCornerShape(24.dp))
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = { showMenu = true }
                ),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = modeBadgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = timingSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StillpointIconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.testTag("more_focus_profile_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options for ${profile.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Target Tags Row
                if (resolvedTargetLabels.isNotEmpty()) {
                    val visibleTargets = resolvedTargetLabels.take(4)
                    val remainingCount = (resolvedTargetLabels.size - visibleTargets.size).coerceAtLeast(0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        visibleTargets.forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (remainingCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "+$remainingCount more",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No apps or websites assigned yet — tap Edit to select targets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Clean Action Footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StillpointTonalButton(
                        onClick = onStart,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_focus_profile_${profile.id}")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasTargets) "Start Focus" else "Set Up Targets",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StillpointOutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("edit_focus_profile_${profile.id}")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${profile.name}", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        StillpointDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Edit profile") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("Delete profile", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    showMenu = false
                    onDelete()
                },
                modifier = Modifier.testTag("context_delete_profile_${profile.id}")
            )
        }
    }
}
