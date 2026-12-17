package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppRuleEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.DayScheduleRuleMode
import com.example.data.system.BlockReason
import com.example.data.system.DateUtils
import com.example.data.system.GroupWithUsage
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.RuleEvaluation
import com.example.data.system.WebsiteEvaluation
import com.example.data.system.WebsitePack
import com.example.ui.StillpointUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.PasscodeUnlockOverlay
import com.example.ui.components.SectionHeader
import com.example.ui.components.WeeklyScheduleVisualizer
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointDropdownMenu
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

private enum class LimitsSectionFilter(val label: String) {
    ALL("All"),
    GROUPS("Groups"),
    INDIVIDUAL("Individual")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LimitsScreen(
    uiState: StillpointUiState,
    appsProvider: InstalledAppsProvider,
    onSaveGroupWithMembers: (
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
    onDeleteGroup: (groupId: Long, deleteSubLimits: Boolean) -> Unit,
    onApplyAppChecklist: (allAppsExcept: Boolean, selectedPackages: Set<String>, targetGroupId: Long?) -> Unit,
    onSaveAppRule: (String, String, Long?, Int, Int, Int, Boolean, Boolean, Boolean, Boolean, Int, Int) -> Unit,
    onToggleManualBlock: (AppRuleEntity) -> Unit,
    onRemoveAppRule: (String) -> Unit,
    onTestAppGate: (String) -> Unit,
    onSaveWebsiteRule: (
        existingId: Long?,
        rawDomain: String,
        groupId: Long?,
        individualLimitMinutes: Int,
        mindfulPauseSeconds: Int,
        maxDailyOpens: Int,
        isManuallyBlocked: Boolean,
        mindfulPauseEnabled: Boolean,
        grayscaleEnabled: Boolean,
        reopenCooldownSeconds: Int
    ) -> Unit,
    onToggleWebsiteManualBlock: (BlockedWebsiteEntity) -> Unit,
    onDeleteWebsite: (Long) -> Unit,
    onAddWebsitePack: (WebsitePack, Long?) -> Unit,
    onTestWebsiteGate: (String) -> Unit,
    onSaveSchedule: (BlockingScheduleEntity) -> Unit,
    onToggleSchedule: (BlockingScheduleEntity) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    onOpenSetup: () -> Unit,
    onRefreshApps: () -> Unit = {},
    isLimitsUnlocked: Boolean = true,
    onVerifyPasscode: (String) -> Boolean = { false },
    onUnlockLimits: () -> Unit = {},
    onLockLimits: () -> Unit = {},
    onPauseAppBlocks: (String, String, Int) -> Unit = { _, _, _ -> },
    onResumeAppBlocks: (String, String) -> Unit = { _, _ -> },
    screenOffResetSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onRefreshApps()
    }

    var activeFilter by remember { mutableStateOf(LimitsSectionFilter.ALL) }

    var showGroupSetupSheet by remember { mutableStateOf(false) }
    var editingGroupWithUsage by remember { mutableStateOf<GroupWithUsage?>(null) }
    var configureMembersGroupId by remember { mutableStateOf<Long?>(null) }
    var newlyCreatedMemberPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var newlyCreatedMemberDomains by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteGroup by remember { mutableStateOf<GroupWithUsage?>(null) }

    var showSingleAppPickerModal by remember { mutableStateOf(false) }
    var showBatchChecklistForGroupId by remember { mutableStateOf<Long?>(null) }
    var showBatchChecklistModal by remember { mutableStateOf(false) }
    var editingRuleEval by remember { mutableStateOf<RuleEvaluation?>(null) }
    var prefillNewApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    var showWebsiteDialog by remember { mutableStateOf(false) }
    var editingWebsite by remember { mutableStateOf<BlockedWebsiteEntity?>(null) }
    var websiteTargetGroupId by remember { mutableStateOf<Long?>(null) }

    var editingSchedule by remember { mutableStateOf<BlockingScheduleEntity?>(null) }
    var editingScheduleTargetLabel by remember { mutableStateOf<String?>(null) }
    var showScheduleEditor by remember { mutableStateOf(false) }
    var websitePacksExpanded by rememberSaveable { mutableStateOf(false) }

    // Passcode lock protects modifying/removing existing limits while still allowing new limits freely.
    val isPasscodeActive = uiState.settings.isSettingsPasscodeEnabled
    val isLocked = isPasscodeActive && !isLimitsUnlocked
    var pendingProtectedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showPasscodeUnlockPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(screenOffResetSignal) {
        if (screenOffResetSignal > 0) {
            showPasscodeUnlockPrompt = false
            pendingProtectedAction = null
        }
    }

    fun runProtectedAction(action: () -> Unit) {
        if (!isLocked) {
            action()
        } else {
            pendingProtectedAction = action
            showPasscodeUnlockPrompt = true
        }
    }

    val ungroupedRules = remember(uiState.allRules) {
        uiState.allRules.filter { it.rule.groupId == null }
    }
    val standaloneWebsiteEvals = remember(uiState.websiteEvaluations) {
        uiState.websiteEvaluations.filter { it.site.groupId == null }
    }

    val showGroups = activeFilter == LimitsSectionFilter.ALL || activeFilter == LimitsSectionFilter.GROUPS
    val showIndividual = activeFilter == LimitsSectionFilter.ALL || activeFilter == LimitsSectionFilter.INDIVIDUAL

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("limits_lazy_column"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Clean Header + Lock Status + Filters + Quick Add
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Limits",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    if (isPasscodeActive) {
                        StillpointFilterChip(
                            selected = !isLocked,
                            onClick = {
                                if (isLocked) {
                                    pendingProtectedAction = null
                                    showPasscodeUnlockPrompt = true
                                } else {
                                    onLockLimits()
                                }
                            },
                            label = {
                                Text(
                                    text = if (isLocked) "Locked" else "Unlocked",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = if (isLocked) "Limits locked" else "Limits unlocked",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("limits_lock_status_chip")
                        )
                    }
                }

                // Material 3 Expressive / Frutiger Aero connected pill segmented filter
                StillpointSegmentedRow(
                    options = LimitsSectionFilter.entries.map { filter ->
                        val count = when (filter) {
                            LimitsSectionFilter.ALL -> null
                            LimitsSectionFilter.GROUPS -> uiState.groups.size
                            LimitsSectionFilter.INDIVIDUAL -> ungroupedRules.size + standaloneWebsiteEvals.size
                        }
                        StillpointSegmentOption(
                            label = if (count != null) "${filter.label} ($count)" else filter.label,
                            testTag = "filter_${filter.name.lowercase()}"
                        )
                    },
                    selectedIndex = LimitsSectionFilter.entries.indexOf(activeFilter),
                    onSelect = { idx -> activeFilter = LimitsSectionFilter.entries[idx] },
                    modifier = Modifier.fillMaxWidth()
                )

                // Clean 3-button Quick Add Strip (Adding new limits is always allowed, even while locked)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickCreatePill(
                        label = "Group",
                        onClick = {
                            onRefreshApps()
                            editingGroupWithUsage = null
                            showGroupSetupSheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_group_button")
                    )
                    QuickCreatePill(
                        label = "App",
                        onClick = {
                            onRefreshApps()
                            showSingleAppPickerModal = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_app_button")
                    )
                    QuickCreatePill(
                        label = "Website",
                        onClick = {
                            editingWebsite = null
                            websiteTargetGroupId = null
                            showWebsiteDialog = true
                        },
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("quick_add_website_button")
                    )
                }
            }
        }

        // Compact Accessibility warning banner if Browser & App Guard is paused
        if (!uiState.permissions.hasAccessibility) {
            item {
                StillpointSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Browser & App Guard Paused",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Enable Accessibility in Setup for instant app & VPN-free web blocking.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        StillpointButton(
                            onClick = onOpenSetup,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("limits_enable_browser_guard_button")
                        ) {
                            Text("Setup")
                        }
                    }
                }
            }
        }

        if (uiState.settings.allAppsExceptMode) {
            item {
                val activeAutoGroup = uiState.settings.autoGuardDefaultGroupId?.let { gid ->
                    uiState.groups.firstOrNull { it.group.id == gid }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            runProtectedAction {
                                if (activeAutoGroup != null) {
                                    editingGroupWithUsage = activeAutoGroup
                                    showGroupSetupSheet = true
                                } else {
                                    showBatchChecklistForGroupId = null
                                    showBatchChecklistModal = true
                                }
                            }
                        }
                        .testTag("auto_guard_mode_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeAutoGroup != null) {
                                    "Auto-Guard • ${activeAutoGroup.group.name}"
                                } else {
                                    "Auto-Guard Active"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "All current & new installs guarded except ${uiState.settings.excludedPackages.size} allowed apps",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Empty State
        if (uiState.groups.isEmpty() && ungroupedRules.isEmpty() && standaloneWebsiteEvals.isEmpty()) {
            item {
                StillpointSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Build your unified limit rules",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Create a Group with checklists or All Except mode, or add single apps and websites.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StillpointButton(
                                onClick = {
                                    onRefreshApps()
                                    editingGroupWithUsage = null
                                    showGroupSetupSheet = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("empty_new_group_button")
                            ) {
                                Text("New Group", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            StillpointOutlinedButton(
                                onClick = {
                                    onRefreshApps()
                                    showSingleAppPickerModal = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("empty_add_app_button")
                            ) {
                                Text("Single App", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 1. App & Website Groups
        if (showGroups && uiState.groups.isNotEmpty()) {
            item {
                SectionHeader(title = "Groups")
            }
            items(uiState.groups, key = { "group_${it.group.id}" }) { groupWithUsage ->
                GroupDetailCard(
                    groupWithUsage = groupWithUsage,
                    appsProvider = appsProvider,
                    isLocked = isLocked,
                    onEditGroup = {
                        runProtectedAction {
                            onRefreshApps()
                            editingGroupWithUsage = groupWithUsage
                            showGroupSetupSheet = true
                        }
                    },
                    onConfigureMembers = {
                        runProtectedAction {
                            newlyCreatedMemberPackages = emptySet()
                            newlyCreatedMemberDomains = emptySet()
                            configureMembersGroupId = groupWithUsage.group.id
                        }
                    },
                    onDeleteGroup = {
                        runProtectedAction {
                            pendingDeleteGroup = groupWithUsage
                        }
                    },
                    onAddAppsToGroup = {
                        runProtectedAction {
                            onRefreshApps()
                            showBatchChecklistForGroupId = groupWithUsage.group.id
                            showBatchChecklistModal = true
                        }
                    },
                    onAddWebsiteToGroup = {
                        runProtectedAction {
                            editingWebsite = null
                            websiteTargetGroupId = groupWithUsage.group.id
                            showWebsiteDialog = true
                        }
                    },
                    onAddScheduleToGroup = {
                        runProtectedAction {
                            editingSchedule = BlockingScheduleEntity(
                                name = "${groupWithUsage.group.name} Schedule",
                                mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                                startMinutesOfDay = 9 * 60,
                                endMinutesOfDay = 17 * 60,
                                daysOfWeekMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                                targetGroupIdsCsv = groupWithUsage.group.id.toString()
                            )
                            editingScheduleTargetLabel = "Group: ${groupWithUsage.group.name}"
                            showScheduleEditor = true
                        }
                    },
                    onEditAppRule = { eval -> runProtectedAction { editingRuleEval = eval } },
                    onToggleManualBlock = { rule -> runProtectedAction { onToggleManualBlock(rule) } },
                    onDeleteAppRule = { rule -> runProtectedAction { onRemoveAppRule(rule.packageName) } },
                    onTestAppGate = onTestAppGate,
                    onEditWebsite = { webEval ->
                        runProtectedAction {
                            editingWebsite = webEval.site
                            websiteTargetGroupId = groupWithUsage.group.id
                            showWebsiteDialog = true
                        }
                    },
                    onToggleWebsiteManualBlock = { site ->
                        runProtectedAction { onToggleWebsiteManualBlock(site) }
                    },
                    onDeleteWebsiteRule = { site ->
                        runProtectedAction { onDeleteWebsite(site.id) }
                    },
                    onTestWebsiteGate = onTestWebsiteGate,
                    onToggleSchedule = { sched ->
                        runProtectedAction { onToggleSchedule(sched) }
                    },
                    onEditSchedule = { sched ->
                        runProtectedAction {
                            editingSchedule = sched.copy(
                                targetGroupIdsCsv = groupWithUsage.group.id.toString(),
                                targetPackagesCsv = "",
                                targetDomainsCsv = ""
                            )
                            editingScheduleTargetLabel = "Group: ${groupWithUsage.group.name}"
                            showScheduleEditor = true
                        }
                    },
                    onDeleteSchedule = { schedId ->
                        runProtectedAction { onDeleteSchedule(schedId) }
                    },
                    pausedAppRemainingSeconds = uiState.pausedAppRemainingSeconds,
                    groupPausedRemainingSeconds = uiState.pausedGroupRemainingSeconds[groupWithUsage.group.id] ?: 0L
                )
            }
        }

        // 2. Individual Apps & Websites
        if (showIndividual) {
            item {
                SectionHeader(
                    title = "Individual Limits",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StillpointTextButton(
                                onClick = {
                                    onRefreshApps()
                                    showSingleAppPickerModal = true
                                },
                                modifier = Modifier.testTag("add_individual_app_button")
                            ) {
                                Text("+ App")
                            }
                            StillpointTextButton(
                                onClick = {
                                    editingWebsite = null
                                    websiteTargetGroupId = null
                                    showWebsiteDialog = true
                                },
                                modifier = Modifier.testTag("add_individual_website_button")
                            ) {
                                Text("+ Site")
                            }
                        }
                    }
                )
            }

            if (ungroupedRules.isEmpty() && standaloneWebsiteEvals.isEmpty()) {
                item {
                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No standalone limits yet. Tap + App or + Site to add one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(ungroupedRules, key = { "app_${it.rule.packageName}" }) { eval ->
                    val pausedRem = uiState.pausedAppRemainingSeconds[eval.rule.packageName] ?: 0L
                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AppRuleRow(
                            evaluation = eval,
                            appsProvider = appsProvider,
                            isLocked = isLocked,
                            pausedRemainingSeconds = pausedRem,
                            onEdit = { runProtectedAction { editingRuleEval = eval } },
                            onToggleBlock = { runProtectedAction { onToggleManualBlock(eval.rule) } },
                            onDelete = { runProtectedAction { onRemoveAppRule(eval.rule.packageName) } },
                            onTestGate = { onTestAppGate(eval.rule.packageName) }
                        )
                    }
                }
                items(standaloneWebsiteEvals, key = { "site_${it.site.id}" }) { webEval ->
                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        WebsiteRuleRow(
                            evaluation = webEval,
                            isLocked = isLocked,
                            onEdit = {
                                runProtectedAction {
                                    editingWebsite = webEval.site
                                    websiteTargetGroupId = webEval.site.groupId
                                    showWebsiteDialog = true
                                }
                            },
                            onToggleBlock = { runProtectedAction { onToggleWebsiteManualBlock(webEval.site) } },
                            onDelete = { runProtectedAction { onDeleteWebsite(webEval.site.id) } },
                            onTestGate = { onTestWebsiteGate(webEval.site.domain) }
                        )
                    }
                }
            }
        }

        // 3. Collapsible Quick-Add Website Packs shade to keep Limits calm and uncluttered
        if (uiState.websitePacks.isNotEmpty()) {
            item {
                val existingDomains = remember(uiState.blockedWebsites) {
                    uiState.blockedWebsites.map { it.domain.lowercase() }.toSet()
                }
                val packsChevronRotation by animateFloatAsState(
                    targetValue = if (websitePacksExpanded) 180f else 0f,
                    animationSpec = StillpointMotion.spatialFast(),
                    label = "websitePacksChevron"
                )
                StillpointSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(StillpointMotion.spatialFast())
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { websitePacksExpanded = !websitePacksExpanded }
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .testTag("limits_website_packs_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Text(
                                    text = "Website Packs",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "One-tap bundles for social, video, forums & shopping",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (websitePacksExpanded) "Collapse website packs" else "Expand website packs",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(packsChevronRotation)
                            )
                        }

                        AnimatedVisibility(
                            visible = websitePacksExpanded,
                            enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                            exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(150))
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                            ) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                uiState.websitePacks.forEach { pack ->
                                    val addedCount = pack.domains.count { it.lowercase() in existingDomains }
                                    val allAdded = addedCount == pack.domains.size
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { onAddWebsitePack(pack, null) }
                                            .testTag("quick_add_pack_${pack.id}"),
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 10.dp)
                                            ) {
                                                Text(
                                                    text = pack.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = pack.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = if (allAdded) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                }
                                            ) {
                                                Text(
                                                    text = if (allAdded) "Added" else "+ Add (${pack.domains.size})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (allAdded) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    },
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
    }

    // Dedicated Full-Screen Setups (zero swipe-dismiss overlays)
    if (showGroupSetupSheet) {
        var stagedSchedulesToCommit by remember(editingGroupWithUsage?.group?.id) {
            mutableStateOf<List<BlockingScheduleEntity>>(emptyList())
        }
        val creatingNewWhileLocked = editingGroupWithUsage == null && isLocked
        val lockedExistingPackages = remember(creatingNewWhileLocked, uiState.allRules) {
            if (creatingNewWhileLocked) uiState.allRules.map { it.rule.packageName }.toSet() else emptySet()
        }
        val lockedExistingWebsiteIds = remember(creatingNewWhileLocked, uiState.blockedWebsites) {
            if (creatingNewWhileLocked) uiState.blockedWebsites.map { it.id }.toSet() else emptySet()
        }
        GroupSetupScreen(
            initialGroupWithUsage = editingGroupWithUsage,
            uiState = uiState,
            appsProvider = appsProvider,
            lockedExistingPackages = lockedExistingPackages,
            lockedExistingWebsiteIds = lockedExistingWebsiteIds,
            isAutoGuardLocked = creatingNewWhileLocked,
            onRequestUnlock = {
                pendingProtectedAction = null
                showPasscodeUnlockPrompt = true
            },
            onSaveSchedule = onSaveSchedule,
            onToggleSchedule = onToggleSchedule,
            onDeleteSchedule = onDeleteSchedule,
            onCommitStagedSchedules = { staged -> stagedSchedulesToCommit = staged },
            onDismiss = {
                showGroupSetupSheet = false
                editingGroupWithUsage = null
            },
            onSaveGroupWithMembers = { id, name, limitMinutes, colorArgb, chosenApps, chosenWebIds, newDomains, allAppsExcept, excludedPackages, grayscaleEnabled, lockAfterDailyGoal, fixedSessionMinutes, reopenCooldownSeconds ->
                val pendingSchedules = stagedSchedulesToCommit
                val safeApps = if (creatingNewWhileLocked) {
                    chosenApps.filterNot { it.packageName in lockedExistingPackages }
                } else {
                    chosenApps
                }
                val safeWebIds = if (creatingNewWhileLocked) {
                    chosenWebIds - lockedExistingWebsiteIds
                } else {
                    chosenWebIds
                }
                val safeAllAppsExcept = if (creatingNewWhileLocked) false else allAppsExcept
                showGroupSetupSheet = false
                editingGroupWithUsage = null
                onSaveGroupWithMembers(
                    id,
                    name,
                    limitMinutes,
                    colorArgb,
                    safeApps,
                    safeWebIds,
                    newDomains,
                    safeAllAppsExcept,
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
                    if (safeAllAppsExcept || safeApps.isNotEmpty() || safeWebIds.isNotEmpty() || newDomains.isNotEmpty()) {
                        newlyCreatedMemberPackages = if (id == 0L) safeApps.map { it.packageName }.toSet() else emptySet()
                        newlyCreatedMemberDomains = if (id == 0L) newDomains.map { it.lowercase() }.toSet() else emptySet()
                        configureMembersGroupId = savedId
                    }
                }
            }
        )
    }

    val activeMemberGroup = configureMembersGroupId?.let { targetId ->
        uiState.groups.firstOrNull { it.group.id == targetId }
    }
    if (activeMemberGroup != null) {
        GroupMemberRulesSetupScreen(
            groupWithUsage = activeMemberGroup,
            appsProvider = appsProvider,
            onEditAppRule = { eval ->
                if (!isLocked || eval.rule.packageName in newlyCreatedMemberPackages) {
                    editingRuleEval = eval
                } else {
                    runProtectedAction { editingRuleEval = eval }
                }
            },
            onToggleAppManualBlock = { rule ->
                if (!isLocked || rule.packageName in newlyCreatedMemberPackages) {
                    onToggleManualBlock(rule)
                } else {
                    runProtectedAction { onToggleManualBlock(rule) }
                }
            },
            onEditWebsiteRule = { webEval ->
                val openSite = {
                    editingWebsite = webEval.site
                    websiteTargetGroupId = webEval.site.groupId
                    showWebsiteDialog = true
                }
                if (!isLocked || webEval.site.domain.lowercase() in newlyCreatedMemberDomains) {
                    openSite()
                } else {
                    runProtectedAction(openSite)
                }
            },
            onToggleWebsiteManualBlock = { site ->
                if (!isLocked || site.domain.lowercase() in newlyCreatedMemberDomains) {
                    onToggleWebsiteManualBlock(site)
                } else {
                    runProtectedAction { onToggleWebsiteManualBlock(site) }
                }
            },
            onFinish = {
                configureMembersGroupId = null
                newlyCreatedMemberPackages = emptySet()
                newlyCreatedMemberDomains = emptySet()
            }
        )
    }

    if (showSingleAppPickerModal) {
        SingleAppPickerScreen(
            installedApps = uiState.installedApps,
            appsProvider = appsProvider,
            existingRulePackages = uiState.allRules.map { it.rule.packageName }.toSet(),
            isLocked = isLocked,
            onDismiss = { showSingleAppPickerModal = false },
            onSelectApp = { appInfo ->
                showSingleAppPickerModal = false
                val existing = uiState.allRules.firstOrNull { it.rule.packageName == appInfo.packageName }
                if (existing != null) {
                    runProtectedAction { editingRuleEval = existing }
                } else {
                    prefillNewApp = appInfo
                }
            }
        )
    }

    if (showBatchChecklistModal) {
        val targetGroupName = showBatchChecklistForGroupId?.let { gid ->
            uiState.groups.firstOrNull { it.group.id == gid }?.group?.name
        }
        val targetGroupId = showBatchChecklistForGroupId
        val isAutoExceptForTarget = if (targetGroupId == null) {
            uiState.settings.allAppsExceptMode
        } else {
            uiState.settings.allAppsExceptMode && uiState.settings.autoGuardDefaultGroupId == targetGroupId
        }
        InstalledAppChecklistSetupScreen(
            installedApps = uiState.installedApps,
            appsProvider = appsProvider,
            allRules = uiState.allRules,
            targetGroupId = targetGroupId,
            targetGroupName = targetGroupName,
            initialAllAppsExceptMode = isAutoExceptForTarget,
            initialExcludedPackages = if (isAutoExceptForTarget) uiState.settings.excludedPackages else emptySet(),
            onDismiss = { showBatchChecklistModal = false },
            onApplyChecklist = { allAppsExcept, selectedPackages ->
                showBatchChecklistModal = false
                onApplyAppChecklist(allAppsExcept, selectedPackages, showBatchChecklistForGroupId)
            },
            onEditSingleApp = { appInfo ->
                showBatchChecklistModal = false
                val existing = uiState.allRules.firstOrNull { it.rule.packageName == appInfo.packageName }
                if (existing != null) {
                    runProtectedAction { editingRuleEval = existing }
                } else {
                    prefillNewApp = appInfo
                }
            }
        )
    }

    val activeEditRule = editingRuleEval
    val newApp = prefillNewApp
    if (activeEditRule != null || newApp != null) {
        val pkg = activeEditRule?.rule?.packageName ?: newApp!!.packageName
        val name = activeEditRule?.rule?.appName ?: newApp!!.appName
        val initialGroupId = activeEditRule?.rule?.groupId
        val initialLimit = activeEditRule?.rule?.individualLimitMinutes
            ?: if (initialGroupId != null) 0 else 25
        val initialPause = activeEditRule?.rule?.mindfulPauseSeconds ?: 10
        val initialMindfulPauseEnabled = activeEditRule?.rule?.mindfulPauseEnabled ?: true
        val initialOpens = activeEditRule?.rule?.maxDailyOpens
            ?: if (initialGroupId != null) 0 else 6
        val initialManualBlock = activeEditRule?.rule?.isManuallyBlocked ?: false
        val initialGrayscale = activeEditRule?.rule?.grayscaleEnabled ?: false
        val initialGrayscaleExempt = activeEditRule?.rule?.grayscaleExemptFromGroup ?: false
        val initialFixedSessionMinutes = activeEditRule?.rule?.fixedSessionMinutes ?: 0
        val initialReopenCooldownSeconds = activeEditRule?.rule?.effectiveReopenCooldownSeconds ?: 0

        val appSchedules = remember(uiState.schedules, pkg) {
            uiState.schedules.filter { pkg in DateUtils.parseStringCsv(it.targetPackagesCsv) }
        }

        AppRuleSetupScreen(
            appName = name,
            packageName = pkg,
            groups = uiState.groups.map { it.group },
            initialGroupId = initialGroupId,
            initialLimitMinutes = initialLimit,
            initialPauseSeconds = initialPause,
            initialMindfulPauseEnabled = initialMindfulPauseEnabled,
            initialMaxOpens = initialOpens,
            initialManuallyBlocked = initialManualBlock,
            initialGrayscaleEnabled = initialGrayscale,
            initialGrayscaleExemptFromGroup = initialGrayscaleExempt,
            initialFixedSessionMinutes = initialFixedSessionMinutes,
            initialReopenCooldownSeconds = initialReopenCooldownSeconds,
            isExisting = activeEditRule != null,
            uiState = uiState,
            appsProvider = appsProvider,
            schedules = appSchedules,
            onAddSchedule = {
                editingSchedule = BlockingScheduleEntity(
                    name = "$name Schedule",
                    mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                    startMinutesOfDay = 9 * 60,
                    endMinutesOfDay = 17 * 60,
                    daysOfWeekMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                    targetPackagesCsv = pkg
                )
                editingScheduleTargetLabel = "App: $name"
                showScheduleEditor = true
            },
            onEditSchedule = { sched ->
                editingSchedule = sched.copy(
                    targetGroupIdsCsv = "",
                    targetPackagesCsv = pkg,
                    targetDomainsCsv = ""
                )
                editingScheduleTargetLabel = "App: $name"
                showScheduleEditor = true
            },
            onSaveSchedule = onSaveSchedule,
            onToggleSchedule = onToggleSchedule,
            onDeleteSchedule = onDeleteSchedule,
            onCommitStagedSchedules = { staged ->
                staged.forEach { sched ->
                    onSaveSchedule(
                        sched.copy(
                            id = 0L,
                            targetPackagesCsv = pkg
                        )
                    )
                }
            },
            onDismiss = {
                editingRuleEval = null
                prefillNewApp = null
            },
            onSave = { grpId, indLimit, pauseSec, maxOpens, completelyBlocked, pauseEnabled, grayscaleEnabled, grayscaleExemptFromGroup, fixedSessionMinutes, reopenCooldownSeconds ->
                onSaveAppRule(
                    pkg,
                    name,
                    grpId,
                    indLimit,
                    pauseSec,
                    maxOpens,
                    completelyBlocked,
                    pauseEnabled,
                    grayscaleEnabled,
                    grayscaleExemptFromGroup,
                    fixedSessionMinutes,
                    reopenCooldownSeconds
                )
                editingRuleEval = null
                prefillNewApp = null
            },
            onRemove = {
                onRemoveAppRule(pkg)
                editingRuleEval = null
                prefillNewApp = null
            }
        )
    }

    if (showWebsiteDialog) {
        val siteSchedules = remember(uiState.schedules, editingWebsite?.domain) {
            val dom = editingWebsite?.domain ?: return@remember emptyList()
            uiState.schedules.filter { dom in DateUtils.parseStringCsv(it.targetDomainsCsv) }
        }
        WebsiteRuleSetupScreen(
            initialSite = editingWebsite,
            initialGroupId = websiteTargetGroupId,
            groups = uiState.groups.map { it.group },
            uiState = uiState,
            appsProvider = appsProvider,
            schedules = siteSchedules,
            onAddSchedule = {
                editingWebsite?.let { site ->
                    editingSchedule = BlockingScheduleEntity(
                        name = "${site.domain} Schedule",
                        mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                        startMinutesOfDay = 9 * 60,
                        endMinutesOfDay = 17 * 60,
                        daysOfWeekMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                        targetDomainsCsv = site.domain
                    )
                    editingScheduleTargetLabel = "Website: ${site.domain}"
                    showScheduleEditor = true
                }
            },
            onEditSchedule = { sched ->
                val dom = editingWebsite?.domain
                editingSchedule = if (dom != null) {
                    sched.copy(
                        targetGroupIdsCsv = "",
                        targetPackagesCsv = "",
                        targetDomainsCsv = dom
                    )
                } else {
                    sched
                }
                editingScheduleTargetLabel = dom?.let { "Website: $it" }
                showScheduleEditor = true
            },
            onSaveSchedule = onSaveSchedule,
            onToggleSchedule = onToggleSchedule,
            onDeleteSchedule = onDeleteSchedule,
            onCommitStagedSchedules = { normalizedDom, staged ->
                staged.forEach { sched ->
                    onSaveSchedule(
                        sched.copy(
                            id = 0L,
                            targetDomainsCsv = normalizedDom
                        )
                    )
                }
            },
            onDismiss = {
                showWebsiteDialog = false
                editingWebsite = null
            },
            onSaveWebsiteRule = { existingId, rawDomain, grpId, indLimit, pauseSec, maxOpens, manualBlock, pauseEnabled, grayscaleEnabled, reopenCooldownSeconds ->
                val normalizedDom = rawDomain.trim()
                    .lowercase()
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .substringBefore("/")
                    .substringBefore("?")
                    .removePrefix("www.")
                val existingDomainMatch = uiState.blockedWebsites.firstOrNull { it.domain.equals(normalizedDom, ignoreCase = true) }
                val saveAction = {
                    onSaveWebsiteRule(
                        existingId,
                        rawDomain,
                        grpId,
                        indLimit,
                        pauseSec,
                        maxOpens,
                        manualBlock,
                        pauseEnabled,
                        grayscaleEnabled,
                        reopenCooldownSeconds
                    )
                }
                if (isLocked && (existingId != null || existingDomainMatch != null)) {
                    runProtectedAction(saveAction)
                } else {
                    saveAction()
                }
            },
            onDeleteWebsite = { id -> runProtectedAction { onDeleteWebsite(id) } }
        )
    }

    if (showScheduleEditor && editingSchedule != null) {
        ScheduleSetupScreen(
            initial = editingSchedule!!,
            uiState = uiState,
            appsProvider = appsProvider,
            lockedTargetLabel = editingScheduleTargetLabel,
            onSave = { saved ->
                onSaveSchedule(saved)
                showScheduleEditor = false
                editingSchedule = null
                editingScheduleTargetLabel = null
            },
            onCancel = {
                showScheduleEditor = false
                editingSchedule = null
                editingScheduleTargetLabel = null
            }
        )
    }

    pendingDeleteGroup?.let { targetGroup ->
        val totalSubLimits = targetGroup.apps.size + targetGroup.websiteEvaluations.size
        StillpointDialog(
            onDismissRequest = { pendingDeleteGroup = null },
            modifier = Modifier.testTag("delete_group_dialog"),
            title = {
                Text("Delete \"${targetGroup.group.name}\"?")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (totalSubLimits > 0) {
                            "This group contains ${targetGroup.apps.size} app${if (targetGroup.apps.size == 1) "" else "s"} and " +
                                "${targetGroup.websiteEvaluations.size} website${if (targetGroup.websiteEvaluations.size == 1) "" else "s"}. " +
                                "Choose whether to keep them as individual limits or delete them too."
                        } else {
                            "Are you sure you want to delete this group?"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (totalSubLimits > 0) {
                        StillpointButton(
                            onClick = {
                                onDeleteGroup(targetGroup.group.id, false)
                                pendingDeleteGroup = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_group_keep_limits_button")
                        ) {
                            Text("Keep as individual limits")
                        }
                        StillpointTonalButton(
                            onClick = {
                                onDeleteGroup(targetGroup.group.id, true)
                                pendingDeleteGroup = null
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_group_all_limits_button")
                        ) {
                            Text("Delete group & all sub-limits")
                        }
                    } else {
                        StillpointButton(
                            onClick = {
                                onDeleteGroup(targetGroup.group.id, true)
                                pendingDeleteGroup = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_group_all_limits_button")
                        ) {
                            Text("Delete group")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StillpointTextButton(
                    onClick = { pendingDeleteGroup = null },
                    modifier = Modifier.testTag("delete_group_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPasscodeUnlockPrompt) {
        PasscodeUnlockOverlay(
            title = "Unlock Limits",
            subtitle = "Enter your passcode to modify or remove existing limits. You can still add new limits while locked.",
            expectedPinLength = uiState.settings.settingsPasscodeLength,
            onVerifyPasscode = onVerifyPasscode,
            onUnlocked = {
                showPasscodeUnlockPrompt = false
                onUnlockLimits()
                val action = pendingProtectedAction
                pendingProtectedAction = null
                action?.invoke()
            },
            onDismiss = {
                showPasscodeUnlockPrompt = false
                pendingProtectedAction = null
            }
        )
    }
}

@Composable
private fun QuickCreatePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StillpointTonalButton(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupDetailCard(
    groupWithUsage: GroupWithUsage,
    appsProvider: InstalledAppsProvider,
    isLocked: Boolean = false,
    onEditGroup: () -> Unit,
    onConfigureMembers: () -> Unit,
    onDeleteGroup: () -> Unit,
    onAddAppsToGroup: () -> Unit,
    onAddWebsiteToGroup: () -> Unit,
    onAddScheduleToGroup: () -> Unit,
    onEditAppRule: (RuleEvaluation) -> Unit,
    onToggleManualBlock: (AppRuleEntity) -> Unit,
    onDeleteAppRule: (AppRuleEntity) -> Unit,
    onTestAppGate: (String) -> Unit,
    onEditWebsite: (WebsiteEvaluation) -> Unit,
    onToggleWebsiteManualBlock: (BlockedWebsiteEntity) -> Unit,
    onDeleteWebsiteRule: (BlockedWebsiteEntity) -> Unit,
    onTestWebsiteGate: (String) -> Unit,
    onToggleSchedule: (BlockingScheduleEntity) -> Unit,
    onEditSchedule: (BlockingScheduleEntity) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    pausedAppRemainingSeconds: Map<String, Long> = emptyMap(),
    groupPausedRemainingSeconds: Long = 0L
) {
    val accent = Color(groupWithUsage.group.colorArgb)
    val isFocusOnlyGroup = groupWithUsage.group.dailyLimitMinutes <= 0
    val limit = groupWithUsage.group.dailyLimitMinutes.coerceAtLeast(1)
    val ratio = if (isFocusOnlyGroup) 0f else (groupWithUsage.totalMinutesToday.toFloat() / limit).coerceIn(0f, 1f)
    var showGroupMenu by remember { mutableStateOf(false) }
    var appsShadeExpanded by rememberSaveable(groupWithUsage.group.id) { mutableStateOf(false) }
    var schedulesShadeExpanded by rememberSaveable(groupWithUsage.group.id) { mutableStateOf(false) }

    val appsChevronRotation by animateFloatAsState(
        targetValue = if (appsShadeExpanded) 180f else 0f,
        animationSpec = StillpointMotion.spatialFast(),
        label = "group_apps_chevron_${groupWithUsage.group.id}"
    )
    val schedulesChevronRotation by animateFloatAsState(
        targetValue = if (schedulesShadeExpanded) 180f else 0f,
        animationSpec = StillpointMotion.spatialFast(),
        label = "group_schedules_chevron_${groupWithUsage.group.id}"
    )

    val hasLimitsActiveSchedules = remember(groupWithUsage.schedules) {
        groupWithUsage.schedules.any {
            it.isEnabled && DateUtils.hasAnyDayWithMode(it, DayScheduleRuleMode.LIMITS_ACTIVE)
        }
    }

    val animatedRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = StillpointMotion.spatialFast(),
        label = "group_progress_${groupWithUsage.group.id}"
    )

    StillpointSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(StillpointMotion.spatialFast())
            .testTag("group_card_${groupWithUsage.group.id}")
            .clip(RoundedCornerShape(28.dp))
            .combinedClickable(
                onClick = onEditGroup,
                onLongClick = { showGroupMenu = true }
            ),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = groupWithUsage.group.name,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (groupWithUsage.group.grayscaleEnabled || groupWithUsage.grayscaleActiveNow) {
                                Icon(
                                    imageVector = Icons.Rounded.FilterBAndW,
                                    contentDescription = "Grayscale enabled",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Passcode protected group",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        val goalLockSuffix = if (groupWithUsage.group.lockAfterDailyGoal) " • Locks at daily goal" else ""
                        Text(
                            text = if (isFocusOnlyGroup) {
                                "No daily time limit • ${groupWithUsage.apps.size} apps • ${groupWithUsage.websiteEvaluations.size} sites$goalLockSuffix"
                            } else {
                                "${DateUtils.formatMinutes(groupWithUsage.totalMinutesToday)} / ${DateUtils.formatMinutes(limit)} • ${groupWithUsage.apps.size} apps • ${groupWithUsage.websiteEvaluations.size} sites$goalLockSuffix"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (groupWithUsage.apps.isNotEmpty() || groupWithUsage.websiteEvaluations.isNotEmpty()) {
                            StillpointIconButton(onClick = onConfigureMembers) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Configure member rules")
                            }
                        }
                        StillpointIconButton(
                            onClick = { showGroupMenu = true },
                            modifier = Modifier.testTag("group_options_button_${groupWithUsage.group.id}")
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Group options")
                        }
                    }
                    StillpointDropdownMenu(
                        expanded = showGroupMenu,
                        onDismissRequest = { showGroupMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit group & checklist") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                showGroupMenu = false
                                onEditGroup()
                            }
                        )
                        if (groupWithUsage.apps.isNotEmpty() || groupWithUsage.websiteEvaluations.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Member limits") },
                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                onClick = {
                                    showGroupMenu = false
                                    onConfigureMembers()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete group", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showGroupMenu = false
                                onDeleteGroup()
                            },
                            modifier = Modifier.testTag("context_delete_group_${groupWithUsage.group.id}")
                        )
                    }
                }
            }

            if (groupPausedRemainingSeconds > 0L || groupWithUsage.activeFullBlockSchedule != null || hasLimitsActiveSchedules) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (groupPausedRemainingSeconds > 0L) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "PAUSED • ${DateUtils.formatCountdown(groupPausedRemainingSeconds)} LEFT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    groupWithUsage.activeFullBlockSchedule?.let { fullSched ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "FULL BLOCK: ${fullSched.name}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (hasLimitsActiveSchedules) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (groupWithUsage.limitsActiveNow) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ) {
                            Text(
                                text = if (groupWithUsage.limitsActiveNow) "LIMITS ACTIVE NOW" else "LIMITS OFF-HOURS",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (groupWithUsage.limitsActiveNow) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (!isFocusOnlyGroup) {
                Spacer(modifier = Modifier.height(12.dp))
                StillpointProgressBar(
                    progress = animatedRatio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Collapsible Pull-Down Drawer 1: Apps & Websites
            val totalMemberCount = groupWithUsage.apps.size + groupWithUsage.websiteEvaluations.size
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (appsShadeExpanded) {
                        accent.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { appsShadeExpanded = !appsShadeExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("group_card_apps_shade_${groupWithUsage.group.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Apps,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Apps & Websites ($totalMemberCount)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (totalMemberCount == 0) {
                                        "No apps or sites added yet"
                                    } else {
                                        "${groupWithUsage.apps.size} apps • ${groupWithUsage.websiteEvaluations.size} sites"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = if (appsShadeExpanded) "Collapse apps and websites" else "Expand apps and websites",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(24.dp)
                                .rotate(appsChevronRotation)
                        )
                    }

                    AnimatedVisibility(
                        visible = appsShadeExpanded,
                        enter = expandVertically(
                            animationSpec = StillpointMotion.expandSpec(),
                            expandFrom = Alignment.Top
                        ) + fadeIn(StillpointMotion.tweenSpec(200)),
                        exit = shrinkVertically(
                            animationSpec = StillpointMotion.expandSpec(),
                            shrinkTowards = Alignment.Top
                        ) + fadeOut(StillpointMotion.tweenSpec(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            if (totalMemberCount == 0) {
                                Text(
                                    text = "No apps or websites assigned yet. Tap + Apps or + Site below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            } else {
                                groupWithUsage.apps.forEachIndexed { idx, eval ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    }
                                    val pausedRem = maxOf(
                                        pausedAppRemainingSeconds[eval.rule.packageName] ?: 0L,
                                        groupPausedRemainingSeconds
                                    )
                                    AppRuleRow(
                                        evaluation = eval,
                                        appsProvider = appsProvider,
                                        isLocked = isLocked,
                                        pausedRemainingSeconds = pausedRem,
                                        onEdit = { onEditAppRule(eval) },
                                        onToggleBlock = { onToggleManualBlock(eval.rule) },
                                        onDelete = { onDeleteAppRule(eval.rule) },
                                        onTestGate = { onTestAppGate(eval.rule.packageName) }
                                    )
                                }

                                if (groupWithUsage.websiteEvaluations.isNotEmpty()) {
                                    if (groupWithUsage.apps.isNotEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    }
                                    groupWithUsage.websiteEvaluations.forEachIndexed { idx, webEval ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                        }
                                        WebsiteRuleRow(
                                            evaluation = webEval,
                                            isLocked = isLocked,
                                            onEdit = { onEditWebsite(webEval) },
                                            onToggleBlock = { onToggleWebsiteManualBlock(webEval.site) },
                                            onDelete = { onDeleteWebsiteRule(webEval.site) },
                                            onTestGate = { onTestWebsiteGate(webEval.site.domain) }
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StillpointTextButton(onClick = onAddAppsToGroup) {
                                    Text("+ Apps", maxLines = 1, softWrap = false)
                                }
                                StillpointTextButton(
                                    onClick = onAddWebsiteToGroup,
                                    modifier = Modifier.testTag("add_website_to_group_${groupWithUsage.group.id}")
                                ) {
                                    Text("+ Site", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Collapsible Pull-Down Drawer 2: Group Schedules
            val enabledScheduleCount = groupWithUsage.schedules.count { it.isEnabled }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (schedulesShadeExpanded) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { schedulesShadeExpanded = !schedulesShadeExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("group_card_schedules_shade_${groupWithUsage.group.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                val firstSchedule = groupWithUsage.schedules.firstOrNull()
                                Text(
                                    text = "Schedule",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        firstSchedule == null -> "No schedule set"
                                        groupWithUsage.schedules.size == 1 -> "${firstSchedule.name} • ${if (firstSchedule.isEnabled) "Active" else "Paused"}"
                                        else -> "$enabledScheduleCount active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = if (schedulesShadeExpanded) "Collapse schedule" else "Expand schedule",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(24.dp)
                                .rotate(schedulesChevronRotation)
                        )
                    }

                    AnimatedVisibility(
                        visible = schedulesShadeExpanded,
                        enter = expandVertically(
                            animationSpec = StillpointMotion.expandSpec(),
                            expandFrom = Alignment.Top
                        ) + fadeIn(StillpointMotion.tweenSpec(200)),
                        exit = shrinkVertically(
                            animationSpec = StillpointMotion.expandSpec(),
                            shrinkTowards = Alignment.Top
                        ) + fadeOut(StillpointMotion.tweenSpec(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                            if (groupWithUsage.schedules.isEmpty()) {
                                Text(
                                    text = "No schedule set for this group yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            } else {
                                groupWithUsage.schedules.forEach { sched ->
                                    var showSchedMenu by remember { mutableStateOf(false) }
                                    val parsedRules = remember(
                                        sched.dayRulesJson,
                                        sched.daysOfWeekMask,
                                        sched.startMinutesOfDay,
                                        sched.endMinutesOfDay,
                                        sched.mode
                                    ) {
                                        DateUtils.parseScheduleRules(sched)
                                    }
                                    Box {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .combinedClickable(
                                                    onClick = { onEditSchedule(sched) },
                                                    onLongClick = { showSchedMenu = true }
                                                )
                                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                                .testTag("group_schedule_row_${sched.id}"),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    val badgeLabel = DateUtils.formatScheduleModeBadge(sched)
                                                    val hasFullBlockDays = DateUtils.hasAnyDayWithMode(sched, DayScheduleRuleMode.FULL_BLOCK)
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = sched.name,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = if (hasFullBlockDays) {
                                                                MaterialTheme.colorScheme.errorContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.secondaryContainer
                                                            }
                                                        ) {
                                                            Text(
                                                                text = badgeLabel.uppercase(),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (hasFullBlockDays) {
                                                                    MaterialTheme.colorScheme.onErrorContainer
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                                },
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = DateUtils.formatScheduleSummary(sched),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                StillpointSwitch(
                                                    checked = sched.isEnabled,
                                                    onCheckedChange = { onToggleSchedule(sched) }
                                                )
                                            }
                                            if (parsedRules.isNotEmpty()) {
                                                WeeklyScheduleVisualizer(
                                                    rules = parsedRules,
                                                    compact = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }

                                        StillpointDropdownMenu(
                                            expanded = showSchedMenu,
                                            onDismissRequest = { showSchedMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Edit schedule") },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                onClick = {
                                                    showSchedMenu = false
                                                    onEditSchedule(sched)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete schedule", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showSchedMenu = false
                                                    onDeleteSchedule(sched.id)
                                                },
                                                modifier = Modifier.testTag("context_delete_schedule_${sched.id}")
                                            )
                                        }
                                    }
                                }
                            }
                            if (groupWithUsage.schedules.isEmpty()) {
                                StillpointTextButton(
                                    onClick = onAddScheduleToGroup,
                                    modifier = Modifier.testTag("add_schedule_to_group_${groupWithUsage.group.id}")
                                ) {
                                    Text("+ Schedule", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRuleRow(
    evaluation: RuleEvaluation,
    appsProvider: InstalledAppsProvider,
    isLocked: Boolean = false,
    pausedRemainingSeconds: Long = 0L,
    onEdit: () -> Unit,
    onToggleBlock: () -> Unit,
    onDelete: () -> Unit,
    onTestGate: () -> Unit
) {
    val rule = evaluation.rule
    var showMenu by remember { mutableStateOf(false) }
    val isAppPaused = pausedRemainingSeconds > 0L

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = { showMenu = true }
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("app_rule_row_${rule.packageName}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconBadge(
                packageName = rule.packageName,
                appName = rule.appName,
                appsProvider = appsProvider,
                size = 42.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = rule.appName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (evaluation.grayscaleConfigured) {
                        Icon(
                            imageVector = Icons.Rounded.FilterBAndW,
                            contentDescription = "Grayscale enabled",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Passcode protected limit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                when {
                    isAppPaused -> {
                        Text(
                            text = "Blocks paused • ${DateUtils.formatCountdown(pausedRemainingSeconds)} left",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    rule.isManuallyBlocked || evaluation.blockReason == BlockReason.MANUALLY_BLOCKED -> {
                        Text(
                            text = "Completely Blocked (24/7)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    evaluation.blockReason == BlockReason.SCHEDULE_BLOCKED -> {
                        Text(
                            text = "Full Block: ${evaluation.activeScheduleName ?: "Active"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    evaluation.blockReason == BlockReason.DAILY_GOAL_REACHED -> {
                        Text(
                            text = "Locked • Daily screen time goal reached",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    evaluation.blockReason == BlockReason.REOPEN_COOLDOWN -> {
                        Text(
                            text = "Cooldown • ${DateUtils.formatCountdown(evaluation.reopenCooldownRemainingSeconds)} left",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    !evaluation.limitsActiveNow -> {
                        Text(
                            text = "Outside active schedule hours • Limits paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> {
                        val isUnconstrained = rule.individualLimitMinutes == 0 &&
                            !rule.mindfulPauseEnabled &&
                            rule.maxDailyOpens == 0 &&
                            (evaluation.group == null || evaluation.group.dailyLimitMinutes <= 0)
                        val summaryText = if (isUnconstrained) {
                            "No daily limit or mindful pause"
                        } else {
                            val limitText = if (rule.individualLimitMinutes > 0) {
                                "${evaluation.effectiveIndividualUsedMinutes}/${rule.individualLimitMinutes}m"
                            } else if (evaluation.group != null && evaluation.group.dailyLimitMinutes > 0) {
                                "Group limit"
                            } else {
                                "No daily limit"
                            }
                            val pauseText = if (rule.mindfulPauseEnabled) {
                                "${rule.mindfulPauseSeconds}s pause"
                            } else {
                                "No pause"
                            }
                            val opensText = if (rule.maxDailyOpens > 0) {
                                "${evaluation.effectiveOpensToday}/${rule.maxDailyOpens} opens"
                            } else {
                                "∞ opens"
                            }
                            "$limitText • $pauseText • $opensText"
                        }
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            StillpointIconButton(
                onClick = onToggleBlock,
                modifier = Modifier.testTag("toggle_complete_block_${rule.packageName}")
            ) {
                Icon(
                    imageVector = if (rule.isManuallyBlocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = if (rule.isManuallyBlocked) "Unblock app" else "Completely block app",
                    tint = if (rule.isManuallyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        StillpointDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Edit limits") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("Test mindful gate") },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onTestGate()
                }
            )
            DropdownMenuItem(
                text = { Text("Delete limit", color = MaterialTheme.colorScheme.error) },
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
                modifier = Modifier.testTag("context_delete_app_${rule.packageName}")
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WebsiteRuleRow(
    evaluation: WebsiteEvaluation,
    isLocked: Boolean = false,
    onEdit: () -> Unit,
    onToggleBlock: () -> Unit,
    onDelete: () -> Unit,
    onTestGate: () -> Unit
) {
    val site = evaluation.site
    var showMenu by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = { showMenu = true }
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("website_rule_row_${site.domain}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (site.isManuallyBlocked) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.secondaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = site.domain,
                    tint = if (site.isManuallyBlocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = site.domain,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (evaluation.grayscaleConfigured) {
                        Icon(
                            imageVector = Icons.Rounded.FilterBAndW,
                            contentDescription = "Grayscale enabled",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Passcode protected website",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                when {
                    site.isManuallyBlocked || evaluation.blockReason == BlockReason.MANUALLY_BLOCKED -> {
                        Text(
                            text = "Completely Blocked (24/7) • ${site.blockedCountToday} blocked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    evaluation.blockReason == BlockReason.SCHEDULE_BLOCKED -> {
                        Text(
                            text = "Full Block: ${evaluation.activeScheduleName ?: "Active"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    evaluation.blockReason == BlockReason.DAILY_GOAL_REACHED -> {
                        Text(
                            text = "Locked • Daily screen time goal reached",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    evaluation.blockReason == BlockReason.REOPEN_COOLDOWN && evaluation.reopenCooldownRemainingSeconds > 0L -> {
                        Text(
                            text = "Cooldown • ${DateUtils.formatCountdown(evaluation.reopenCooldownRemainingSeconds)} left",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    !evaluation.limitsActiveNow -> {
                        Text(
                            text = "Outside active schedule hours • Limits paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> {
                        val limitText = if (site.individualLimitMinutes > 0) {
                            "${site.minutesUsedToday}/${site.individualLimitMinutes}m"
                        } else if (evaluation.group != null) {
                            "Group limit"
                        } else {
                            "No daily limit"
                        }
                        val pauseText = if (site.mindfulPauseEnabled) {
                            "${site.mindfulPauseSeconds}s pause"
                        } else {
                            "No pause"
                        }
                        val opensText = if (site.maxDailyOpens > 0) {
                            "${site.opensToday}/${site.maxDailyOpens} opens"
                        } else {
                            "∞ opens"
                        }
                        Text(
                            text = "$limitText • $pauseText • $opensText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            StillpointIconButton(
                onClick = onToggleBlock,
                modifier = Modifier.testTag("toggle_complete_block_site_${site.domain}")
            ) {
                Icon(
                    imageVector = if (site.isManuallyBlocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = if (site.isManuallyBlocked) "Unblock website" else "Completely block website",
                    tint = if (site.isManuallyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        StillpointDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Edit limits") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("Test website gate") },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onTestGate()
                },
                modifier = Modifier.testTag("test_website_gate_${site.domain}")
            )
            DropdownMenuItem(
                text = { Text("Delete website", color = MaterialTheme.colorScheme.error) },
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
                modifier = Modifier.testTag("context_delete_site_${site.domain}")
            )
        }
    }
}
