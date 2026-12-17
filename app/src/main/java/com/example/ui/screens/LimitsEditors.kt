package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.delay
import com.example.data.local.AppGroupEntity
import com.example.data.local.AppRuleEntity
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.BlockingScheduleEntity
import com.example.data.local.ScheduleRuleMode
import com.example.data.local.ScheduleTimeRule
import com.example.data.system.DateUtils
import com.example.data.system.GrayscaleController
import com.example.data.system.GroupWithUsage
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.RuleEvaluation
import com.example.data.system.WebsiteEvaluation
import com.example.ui.StillpointUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialMetricButton
import com.example.ui.components.DialPickerConfig
import com.example.ui.components.FullScreenSetupDialog
import com.example.ui.components.WeeklyScheduleVisualizer
import com.example.ui.components.collapsibleAppsShadeSection
import com.example.ui.theme.GroupColorPresets
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointFilterChip
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointSegmentOption
import com.example.ui.theme.StillpointSegmentedRow
import com.example.ui.theme.StillpointSlider
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointSwitch
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.StillpointTonalButton

private enum class ActiveRuleDial {
    INDIVIDUAL_LIMIT,
    MINDFUL_PAUSE,
    DAILY_OPENS
}

@Composable
internal fun SingleAppPickerScreen(
    installedApps: List<InstalledAppInfo>,
    appsProvider: InstalledAppsProvider,
    existingRulePackages: Set<String>,
    isLocked: Boolean = false,
    onDismiss: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(installedApps, query) {
        val base = if (query.isBlank()) installedApps
        else installedApps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
        InstalledAppsProvider.sortWithYouTubeShortsFirst(base)
    }

    FullScreenSetupDialog(
        title = "Add App Limit",
        subtitle = "Choose one app to configure",
        onDismiss = onDismiss,
        closeButtonTestTag = "single_picker_close_button"
    ) { innerPadding ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("single_picker_lazy"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "single_picker_search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search ${installedApps.size} installed apps...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .testTag("single_picker_search_input")
                )
            }
            if (filtered.isEmpty()) {
                item(key = "single_picker_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No matching launchable apps found", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                items(filtered, key = { it.packageName }) { app ->
                    val alreadyAdded = app.packageName in existingRulePackages
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectApp(app) }
                            .testTag("single_picker_app_${app.packageName}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconBadge(
                                packageName = app.packageName,
                                appName = app.appName,
                                appsProvider = appsProvider,
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (alreadyAdded) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isLocked) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isLocked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = "Passcode protected",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isLocked) "Locked" else "Guarded",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isLocked) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InstalledAppChecklistSetupScreen(
    installedApps: List<InstalledAppInfo>,
    appsProvider: InstalledAppsProvider,
    allRules: List<RuleEvaluation>,
    targetGroupId: Long?,
    targetGroupName: String?,
    initialAllAppsExceptMode: Boolean,
    initialExcludedPackages: Set<String>,
    onDismiss: () -> Unit,
    onApplyChecklist: (allAppsExcept: Boolean, selectedPackages: Set<String>) -> Unit,
    onEditSingleApp: (InstalledAppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var allAppsExcept by remember { mutableStateOf(initialAllAppsExceptMode) }

    val initialSelectedForMode = remember(allRules, targetGroupId) {
        if (targetGroupId != null) {
            allRules.filter { it.rule.groupId == targetGroupId }.map { it.rule.packageName }.toSet()
        } else {
            allRules.filter { it.rule.groupId == null }.map { it.rule.packageName }.toSet()
        }
    }
    var selectedGuardPackages by remember(initialSelectedForMode) {
        mutableStateOf(initialSelectedForMode)
    }
    var excludedPackages by remember(initialExcludedPackages) {
        mutableStateOf(initialExcludedPackages)
    }

    val ruleByPkg = remember(allRules) { allRules.associateBy { it.rule.packageName } }
    val activeCheckedSet = if (allAppsExcept) excludedPackages else selectedGuardPackages

    val initialSortPackages = remember(targetGroupId, allAppsExcept) {
        if (allAppsExcept) excludedPackages else selectedGuardPackages
    }
    val filtered = remember(installedApps, query, initialSortPackages) {
        val base = if (query.isBlank()) {
            installedApps
        } else {
            installedApps.filter {
                it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        }
        if (query.isBlank()) {
            InstalledAppsProvider.sortWithYouTubeShortsFirst(base, initialSortPackages)
        } else {
            InstalledAppsProvider.sortWithYouTubeShortsFirst(base)
        }
    }

    FullScreenSetupDialog(
        title = if (targetGroupName != null) "Apps for $targetGroupName" else "App Checklist",
        subtitle = if (allAppsExcept) "Guarding all new installs except checked" else "Check multiple apps to guard",
        onDismiss = onDismiss,
        closeButtonTestTag = "checklist_setup_close_button",
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StillpointOutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                StillpointButton(
                    onClick = {
                        val chosen = if (allAppsExcept) excludedPackages else selectedGuardPackages
                        onApplyChecklist(allAppsExcept, chosen)
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .heightIn(min = 50.dp)
                        .testTag("apply_app_checklist_button")
                ) {
                    Text(
                        text = if (allAppsExcept) {
                            "Guard All Except (${excludedPackages.size})"
                        } else {
                            "Save Checklist (${selectedGuardPackages.size})"
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) { innerPadding ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("checklist_picker_lazy"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "checklist_header_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StillpointSegmentedRow(
                        options = listOf(
                            StillpointSegmentOption(label = "Only Selected", testTag = "picker_mode_selected"),
                            StillpointSegmentOption(label = "All Except...", testTag = "picker_mode_except")
                        ),
                        selectedIndex = if (allAppsExcept) 1 else 0,
                        onSelect = { idx -> allAppsExcept = idx == 1 },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (allAppsExcept) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (allAppsExcept) {
                                "Auto-Guard On: All current & new apps are guarded. Check apps below to exempt."
                            } else {
                                "Check apps to guard in a batch, or tap the tune icon to customize individually."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (allAppsExcept) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search ${installedApps.size} installed apps...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_search_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (allAppsExcept) {
                                "${excludedPackages.size} allowed • ${(installedApps.size - excludedPackages.size).coerceAtLeast(0)} guarded"
                            } else {
                                "${selectedGuardPackages.size} checked"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StillpointTextButton(
                                onClick = {
                                    val visiblePkgs = filtered.map { it.packageName }.toSet()
                                    if (allAppsExcept) {
                                        excludedPackages = excludedPackages + visiblePkgs
                                    } else {
                                        selectedGuardPackages = selectedGuardPackages + visiblePkgs
                                    }
                                }
                            ) {
                                Text("Select all")
                            }
                            StillpointTextButton(
                                onClick = {
                                    if (allAppsExcept) {
                                        excludedPackages = emptySet()
                                    } else {
                                        selectedGuardPackages = emptySet()
                                    }
                                }
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "checklist_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No matching launchable apps found", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                items(filtered, key = { it.packageName }) { app ->
                    val checked = app.packageName in activeCheckedSet
                    val existingRule = ruleByPkg[app.packageName]?.rule
                    val toggleApp: (Boolean) -> Unit = { newChecked ->
                        if (allAppsExcept) {
                            excludedPackages = if (newChecked) {
                                excludedPackages + app.packageName
                            } else {
                                excludedPackages - app.packageName
                            }
                        } else {
                            selectedGuardPackages = if (newChecked) {
                                selectedGuardPackages + app.packageName
                            } else {
                                selectedGuardPackages - app.packageName
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { toggleApp(!checked) }
                            .testTag("picker_app_row_${app.packageName}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = toggleApp,
                                modifier = Modifier.testTag("picker_app_checkbox_${app.packageName}")
                            )
                            AppIconBadge(
                                packageName = app.packageName,
                                appName = app.appName,
                                appsProvider = appsProvider,
                                size = 36.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val statusBadgeText = when {
                                allAppsExcept && checked -> "Allowed"
                                allAppsExcept -> "Auto-Guarded"
                                existingRule?.groupId != null && existingRule.groupId != targetGroupId -> "In Group"
                                checked -> "Guarded"
                                else -> null
                            }
                            if (statusBadgeText != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = when {
                                        allAppsExcept && checked -> MaterialTheme.colorScheme.primaryContainer
                                        allAppsExcept -> MaterialTheme.colorScheme.tertiaryContainer
                                        checked -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ) {
                                    Text(
                                        text = statusBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            allAppsExcept && checked -> MaterialTheme.colorScheme.onPrimaryContainer
                                            allAppsExcept -> MaterialTheme.colorScheme.onTertiaryContainer
                                            checked -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            StillpointIconButton(onClick = { onEditSingleApp(app) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Configure ${app.appName}",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupSetupScreen(
    initialGroupWithUsage: GroupWithUsage?,
    uiState: StillpointUiState,
    appsProvider: InstalledAppsProvider,
    defaultNoTimeLimit: Boolean = false,
    lockedExistingPackages: Set<String> = emptySet(),
    lockedExistingWebsiteIds: Set<Long> = emptySet(),
    isAutoGuardLocked: Boolean = false,
    onRequestUnlock: () -> Unit = {},
    onSaveSchedule: (BlockingScheduleEntity) -> Unit = {},
    onToggleSchedule: (BlockingScheduleEntity) -> Unit = {},
    onDeleteSchedule: (Long) -> Unit = {},
    onCommitStagedSchedules: (List<BlockingScheduleEntity>) -> Unit = {},
    onDismiss: () -> Unit,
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
        reopenCooldownSeconds: Int
    ) -> Unit
) {
    val initial = initialGroupWithUsage?.group
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var limitMinutes by remember(initial?.id, defaultNoTimeLimit) {
        mutableIntStateOf(initial?.dailyLimitMinutes ?: if (defaultNoTimeLimit) 0 else 60)
    }
    var selectedColor by remember { mutableLongStateOf(initial?.colorArgb ?: GroupColorPresets.first()) }
    var grayscaleEnabled by remember(initial?.id) { mutableStateOf(initial?.grayscaleEnabled ?: false) }
    var lockAfterDailyGoal by remember(initial?.id) { mutableStateOf(initial?.lockAfterDailyGoal ?: false) }
    var fixedSessionMinutes by remember(initial?.id) { mutableIntStateOf(initial?.fixedSessionMinutes ?: 0) }
    var reopenCooldownSeconds by remember(initial?.id) { mutableIntStateOf(initial?.effectiveReopenCooldownSeconds ?: 0) }
    var showLimitDial by remember { mutableStateOf(false) }
    var showCustomColorPicker by remember { mutableStateOf(false) }

    val existingGroupSchedules = remember(uiState.schedules, initial?.id) {
        val gid = initial?.id ?: return@remember emptyList()
        uiState.schedules.filter { gid in DateUtils.parseLongCsv(it.targetGroupIdsCsv) }
    }
    var stagedSchedules by remember(initial?.id) { mutableStateOf<List<BlockingScheduleEntity>>(emptyList()) }
    var nextTempScheduleId by remember(initial?.id) { mutableLongStateOf(-1L) }
    var editingInlineSchedule by remember { mutableStateOf<BlockingScheduleEntity?>(null) }
    val displayedSchedules = if (initial != null) existingGroupSchedules else stagedSchedules

    val initialIsAutoExcept = initial != null &&
        uiState.settings.allAppsExceptMode &&
        uiState.settings.autoGuardDefaultGroupId == initial.id

    var allAppsExcept by remember(initial?.id) { mutableStateOf(initialIsAutoExcept) }
    var selectedPackages by remember(initial?.id) {
        mutableStateOf(
            initialGroupWithUsage?.apps?.map { it.rule.packageName }?.toSet() ?: emptySet()
        )
    }
    var excludedPackages by remember(initial?.id) {
        mutableStateOf(
            if (initialIsAutoExcept) uiState.settings.excludedPackages else emptySet()
        )
    }
    var selectedWebsiteIds by remember(initial?.id) {
        mutableStateOf(
            initialGroupWithUsage?.websites?.map { it.id }?.toSet() ?: emptySet()
        )
    }
    var stagedNewDomains by remember { mutableStateOf<List<String>>(emptyList()) }
    var newDomainInput by remember { mutableStateOf("") }
    var appQuery by remember { mutableStateOf("") }

    var appsShadeExpanded by remember { mutableStateOf(false) }
    var websitesShadeExpanded by remember { mutableStateOf(false) }

    val activeCheckedSet = if (allAppsExcept) excludedPackages else selectedPackages

    val initialSortPackages = remember(initial?.id, allAppsExcept) {
        if (allAppsExcept) excludedPackages else selectedPackages
    }
    val filteredApps = remember(uiState.installedApps, appQuery, initialSortPackages) {
        val base = if (appQuery.isBlank()) {
            uiState.installedApps
        } else {
            uiState.installedApps.filter {
                it.appName.contains(appQuery, ignoreCase = true) ||
                    it.packageName.contains(appQuery, ignoreCase = true)
            }
        }
        if (appQuery.isBlank()) {
            InstalledAppsProvider.sortWithYouTubeShortsFirst(base, initialSortPackages)
        } else {
            InstalledAppsProvider.sortWithYouTubeShortsFirst(base)
        }
    }

    val hasMembers = allAppsExcept || selectedPackages.isNotEmpty() || selectedWebsiteIds.isNotEmpty() || stagedNewDomains.isNotEmpty()

    FullScreenSetupDialog(
        title = if (initial == null) "New Group" else "Edit ${initial.name}",
        subtitle = "Shared budget, apps & websites",
        onDismiss = onDismiss,
        closeButtonTestTag = "group_setup_close_button",
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StillpointOutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                StillpointButton(
                    onClick = {
                        val chosenApps = if (allAppsExcept) {
                            uiState.installedApps.filter { it.packageName !in excludedPackages }
                        } else {
                            selectedPackages.map { pkg ->
                                uiState.installedApps.firstOrNull { it.packageName == pkg }
                                    ?: uiState.allRules.firstOrNull { it.rule.packageName == pkg }?.let {
                                        InstalledAppInfo(it.rule.packageName, it.rule.appName)
                                    }
                                    ?: InstalledAppInfo(pkg, pkg)
                            }
                        }
                        if (initial == null && stagedSchedules.isNotEmpty()) {
                            onCommitStagedSchedules(stagedSchedules)
                        }
                        onSaveGroupWithMembers(
                            initial?.id ?: 0L,
                            name.trim().ifEmpty { "Focus Group" },
                            limitMinutes.coerceAtLeast(0),
                            selectedColor,
                            chosenApps,
                            selectedWebsiteIds,
                            stagedNewDomains,
                            allAppsExcept,
                            excludedPackages,
                            grayscaleEnabled,
                            lockAfterDailyGoal,
                            fixedSessionMinutes,
                            reopenCooldownSeconds
                        )
                    },
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .heightIn(min = 50.dp)
                        .testTag("save_group_button")
                ) {
                    Text(
                        text = when {
                            hasMembers && !defaultNoTimeLimit -> "Next: Limits"
                            else -> "Save Group"
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) { innerPadding ->
        val groupListState = rememberLazyListState()
        LazyColumn(
            state = groupListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("group_setup_lazy_column"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Identity & Budget Card
            item {
                StillpointSurfaceCard(
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Group name (e.g. Social Media, Video)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("group_name_input")
                        )

                        DialMetricButton(
                            label = "Combined Daily Limit",
                            valueText = if (limitMinutes <= 0) "No Time Limit" else DateUtils.formatMinutes(limitMinutes),
                            supportingText = if (limitMinutes <= 0) {
                                "No shared daily limit • Optional member rules & schedules"
                            } else {
                                "Shared budget across apps & sites in this group"
                            },
                            onClick = { showLimitDial = true },
                            modifier = Modifier.testTag("group_limit_dial_button")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = formatArgbHex(selectedColor),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GroupColorPresets.forEach { argb ->
                                    val isSelected = selectedColor == argb
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable { selectedColor = argb }
                                    )
                                }
                                val isCustomSelected = selectedColor !in GroupColorPresets
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCustomSelected) {
                                                Color(selectedColor)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            }
                                        )
                                        .border(
                                            width = if (isCustomSelected) 3.dp else 1.5.dp,
                                            color = if (isCustomSelected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape
                                        )
                                        .clickable { showCustomColorPicker = true }
                                        .testTag("group_custom_color_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = "Choose custom accent color",
                                        tint = if (isCustomSelected) {
                                            if (Color(selectedColor).luminance() > 0.5f) Color.Black else Color.White
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // True Grayscale toggle for the entire group
            item(key = "group_grayscale_card") {
                GrayscaleToggleCard(
                    checked = grayscaleEnabled,
                    onCheckedChange = { grayscaleEnabled = it },
                    subtitle = "Switch display to true monochrome for all apps & websites in this group",
                    hasWriteSecureSettings = uiState.permissions.hasWriteSecureSettings,
                    switchTestTag = "group_setup_grayscale_switch",
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            // Lock group once today's overall daily screen time goal is reached
            item(key = "group_lock_after_daily_goal_card") {
                StillpointSurfaceCard(
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { lockAfterDailyGoal = !lockAfterDailyGoal }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Lock After Daily Goal",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Lock this group once today's screen time reaches ${DateUtils.formatMinutes(uiState.settings.dailyGoalMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StillpointSwitch(
                            checked = lockAfterDailyGoal,
                            onCheckedChange = { lockAfterDailyGoal = it },
                            modifier = Modifier.testTag("group_setup_lock_after_daily_goal_switch")
                        )
                    }
                }
            }

            // Session Length Mode (Ask Each Time vs Preset Session Length)
            item(key = "group_session_length_mode_card") {
                SessionLengthModeCard(
                    fixedSessionMinutes = fixedSessionMinutes,
                    defaultPresetMinutes = uiState.settings.defaultMindfulSessionMinutes,
                    onFixedSessionMinutesChange = { fixedSessionMinutes = it },
                    askTestTag = "group_session_mode_ask",
                    presetTestTag = "group_session_mode_preset",
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            // Reopen Cooldown (mandatory wait after closing an app or website before reopening)
            item(key = "group_reopen_cooldown_card") {
                ReopenCooldownCard(
                    cooldownSeconds = reopenCooldownSeconds,
                    onCooldownSecondsChange = { reopenCooldownSeconds = it },
                    sectionTestTag = "group_cooldown_section",
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            // Collapsible Apps Pull-Down Drawer (supports Only Selected & All Except...)
            collapsibleAppsShadeSection(
                keyPrefix = "group_setup",
                title = "Select Group Apps",
                summaryText = when {
                    allAppsExcept -> "All except ${excludedPackages.size} allowed (${uiState.installedApps.size} total)"
                    selectedPackages.isEmpty() -> "Choose from ${uiState.installedApps.size} installed apps"
                    else -> "${selectedPackages.size} apps selected"
                },
                isExpanded = appsShadeExpanded,
                onToggleExpanded = { appsShadeExpanded = !appsShadeExpanded },
                shadeToggleTestTag = "group_apps_shade_toggle",
                installedApps = uiState.installedApps,
                filteredApps = filteredApps,
                appsProvider = appsProvider,
                searchQuery = appQuery,
                onSearchQueryChange = { appQuery = it },
                searchTestTag = "group_app_search_input",
                checkedPackages = activeCheckedSet,
                onToggleApp = { app, isChecked ->
                    if (app.packageName in lockedExistingPackages) {
                        onRequestUnlock()
                        return@collapsibleAppsShadeSection
                    }
                    if (allAppsExcept) {
                        excludedPackages = if (isChecked) {
                            excludedPackages + app.packageName
                        } else {
                            excludedPackages - app.packageName
                        }
                    } else {
                        selectedPackages = if (isChecked) {
                            selectedPackages + app.packageName
                        } else {
                            selectedPackages - app.packageName
                        }
                    }
                },
                onSelectAllVisible = {
                    val visiblePkgs = filteredApps
                        .map { it.packageName }
                        .filterNot { it in lockedExistingPackages }
                        .toSet()
                    if (allAppsExcept) {
                        excludedPackages = excludedPackages + visiblePkgs
                    } else {
                        selectedPackages = selectedPackages + visiblePkgs
                    }
                },
                onClearSelection = {
                    if (allAppsExcept) excludedPackages = emptySet() else selectedPackages = emptySet()
                },
                rowTestTagPrefix = "group_app_row_",
                checkboxTestTagPrefix = "group_app_checkbox_",
                showExceptModeSwitch = true,
                allAppsExcept = allAppsExcept,
                onExceptModeChange = { allAppsExcept = it },
                modeSelectedTestTag = "group_picker_mode_selected",
                modeExceptTestTag = "group_picker_mode_except",
                badgeProvider = { _, checked ->
                    when {
                        allAppsExcept && checked -> "Allowed" to true
                        allAppsExcept -> "In Group" to false
                        checked -> "Selected" to true
                        else -> null
                    }
                },
                lockedPackages = lockedExistingPackages,
                isExceptModeLocked = isAutoGuardLocked,
                onLockedItemClick = onRequestUnlock,
                bottomSpacing = 14.dp
            )

            // Collapsible Websites Pull-Down Shade Card
            item {
                val websitesChevronRotation by animateFloatAsState(
                    targetValue = if (websitesShadeExpanded) 180f else 0f,
                    animationSpec = StillpointMotion.spatialFast(),
                    label = "group_websites_shade_chevron"
                )
                StillpointSurfaceCard(
                    shape = RoundedCornerShape(22.dp),
                    containerColor = if (websitesShadeExpanded) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { websitesShadeExpanded = !websitesShadeExpanded }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("group_websites_shade_toggle"),
                            verticalAlignment = Alignment.CenterVertically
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
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Select Websites", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (selectedWebsiteIds.isEmpty() && stagedNewDomains.isEmpty()) {
                                        "Include websites in this group"
                                    } else {
                                        "${selectedWebsiteIds.size + stagedNewDomains.size} websites selected"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (websitesShadeExpanded) "Collapse Select Websites" else "Expand Select Websites",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(websitesChevronRotation)
                            )
                        }

                        AnimatedVisibility(
                            visible = websitesShadeExpanded,
                            enter = expandVertically(StillpointMotion.expandSpec()) + fadeIn(StillpointMotion.tweenSpec(200)),
                            exit = shrinkVertically(StillpointMotion.expandSpec()) + fadeOut(StillpointMotion.tweenSpec(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newDomainInput,
                                        onValueChange = { newDomainInput = it },
                                        placeholder = { Text("Add domain (e.g. youtube.com)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("group_new_domain_input")
                                    )
                                    StillpointButton(
                                        onClick = {
                                            val cleaned = newDomainInput.trim()
                                                .lowercase()
                                                .removePrefix("https://")
                                                .removePrefix("http://")
                                                .substringBefore("/")
                                                .removePrefix("www.")
                                            if (cleaned.contains(".") && cleaned.isNotEmpty()) {
                                                val existingMatch = uiState.blockedWebsites.firstOrNull { it.domain == cleaned }
                                                if (existingMatch != null) {
                                                    if (existingMatch.id in lockedExistingWebsiteIds) {
                                                        onRequestUnlock()
                                                    } else {
                                                        selectedWebsiteIds = selectedWebsiteIds + existingMatch.id
                                                        newDomainInput = ""
                                                    }
                                                } else {
                                                    if (cleaned !in stagedNewDomains) {
                                                        stagedNewDomains = stagedNewDomains + cleaned
                                                    }
                                                    newDomainInput = ""
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("group_add_domain_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Add website to group")
                                    }
                                }

                                if (uiState.blockedWebsites.isNotEmpty() || stagedNewDomains.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        uiState.blockedWebsites.forEach { site ->
                                            val isSiteLocked = site.id in lockedExistingWebsiteIds
                                            val selected = site.id in selectedWebsiteIds
                                            StillpointFilterChip(
                                                selected = selected && !isSiteLocked,
                                                onClick = {
                                                    if (isSiteLocked) {
                                                        onRequestUnlock()
                                                    } else {
                                                        selectedWebsiteIds = if (selected) {
                                                            selectedWebsiteIds - site.id
                                                        } else {
                                                            selectedWebsiteIds + site.id
                                                        }
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (isSiteLocked) Icons.Rounded.Lock else Icons.Rounded.Language,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(site.domain, maxLines = 1, softWrap = false) }
                                            )
                                        }
                                        stagedNewDomains.forEach { domain ->
                                            StillpointFilterChip(
                                                selected = true,
                                                onClick = { stagedNewDomains = stagedNewDomains - domain },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text("$domain ×", maxLines = 1, softWrap = false) }
                                            )
                                        }
                                    }
                                }

                                if (uiState.websitePacks.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        uiState.websitePacks.forEach { pack ->
                                            StillpointFilterChip(
                                                selected = false,
                                                onClick = {
                                                    val existingByDom = uiState.blockedWebsites.associateBy { it.domain }
                                                    pack.domains.forEach { dom ->
                                                        val existing = existingByDom[dom]
                                                        if (existing != null) {
                                                            if (existing.id !in lockedExistingWebsiteIds) {
                                                                selectedWebsiteIds = selectedWebsiteIds + existing.id
                                                            }
                                                        } else if (dom !in stagedNewDomains) {
                                                            stagedNewDomains = stagedNewDomains + dom
                                                        }
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                },
                                                label = { Text("${pack.title} Pack", maxLines = 1, softWrap = false) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Group Schedules Section (works for both new and existing groups)
            item {
                TargetSchedulesSection(
                    schedules = displayedSchedules,
                    subtitle = "Set per-day active hours or full block windows for this group",
                    addButtonTestTag = "group_setup_add_schedule_button",
                    onAddSchedule = {
                        val groupLabel = name.trim().ifEmpty { initial?.name ?: "Group" }
                        editingInlineSchedule = BlockingScheduleEntity(
                            id = 0L,
                            name = "$groupLabel Schedule",
                            mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                            startMinutesOfDay = 9 * 60,
                            endMinutesOfDay = 17 * 60,
                            daysOfWeekMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                            targetGroupIdsCsv = initial?.id?.toString().orEmpty()
                        )
                    },
                    onEditSchedule = { sched ->
                        editingInlineSchedule = sched
                    },
                    onToggleSchedule = { sched ->
                        if (initial != null && sched.id > 0L) {
                            onToggleSchedule(sched)
                        } else {
                            stagedSchedules = stagedSchedules.map {
                                if (it.id == sched.id) it.copy(isEnabled = !it.isEnabled) else it
                            }
                        }
                    },
                    onDeleteSchedule = { sched ->
                        if (initial != null && sched.id > 0L) {
                            onDeleteSchedule(sched.id)
                        } else {
                            stagedSchedules = stagedSchedules.filterNot { it.id == sched.id }
                        }
                    }
                )
            }
        }
    }

    if (showLimitDial) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Group Daily Limit",
                subtitle = "Drag dial per minute or tap numbers to type (0 = no time limit)",
                initialValue = limitMinutes,
                minValue = 0,
                maxValue = 360,
                step = 1,
                dialCycleUnits = 60,
                unitSuffix = "min",
                zeroLabel = "No Time Limit",
                valueFormatter = { if (it == 0) "No Time Limit" else DateUtils.formatMinutes(it) }
            ),
            onDismiss = { showLimitDial = false },
            onConfirm = { picked ->
                limitMinutes = picked.coerceAtLeast(0)
                showLimitDial = false
            }
        )
    }

    if (showCustomColorPicker) {
        CustomColorPickerDialog(
            initialColorArgb = selectedColor,
            onDismiss = { showCustomColorPicker = false },
            onConfirm = { pickedArgb ->
                selectedColor = pickedArgb
                showCustomColorPicker = false
            }
        )
    }

    editingInlineSchedule?.let { activeSched ->
        val label = name.trim().ifEmpty { initial?.name ?: "This Group" }
        ScheduleSetupScreen(
            initial = activeSched,
            uiState = uiState,
            appsProvider = appsProvider,
            lockedTargetLabel = label,
            onSave = { saved ->
                if (initial != null) {
                    val existingGroupIds = DateUtils.parseLongCsv(saved.targetGroupIdsCsv) + initial.id
                    onSaveSchedule(
                        saved.copy(
                            id = if (saved.id < 0L) 0L else saved.id,
                            targetGroupIdsCsv = existingGroupIds.joinToString(",")
                        )
                    )
                } else {
                    if (saved.id < 0L) {
                        stagedSchedules = stagedSchedules.map { if (it.id == saved.id) saved else it }
                    } else {
                        val tempId = nextTempScheduleId
                        nextTempScheduleId -= 1L
                        stagedSchedules = stagedSchedules + saved.copy(id = tempId)
                    }
                }
                editingInlineSchedule = null
            },
            onCancel = { editingInlineSchedule = null }
        )
    }
}

private fun formatArgbHex(argb: Long): String {
    val rgb = (argb and 0xFFFFFFL).toInt()
    return String.format(Locale.US, "#%06X", rgb)
}

internal fun parseHexToArgbOrNull(input: String): Long? {
    val cleaned = input.trim().removePrefix("#")
    if (cleaned.length != 6) return null
    val rgb = cleaned.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}

@Composable
private fun CustomColorPickerDialog(
    initialColorArgb: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initialHsv = remember(initialColorArgb) {
        FloatArray(3).also { hsv ->
            android.graphics.Color.colorToHSV(initialColorArgb.toInt(), hsv)
        }
    }
    var hue by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[1].coerceIn(0.05f, 1f)) }
    var brightness by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[2].coerceIn(0.15f, 1f)) }

    val currentColorInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    val currentArgb = (currentColorInt.toLong() and 0xFFFFFFFFL) or 0xFF000000L
    val currentColor = Color(currentArgb)
    val onPreviewColor = if (currentColor.luminance() > 0.5f) Color(0xFF141816) else Color.White

    var hexInput by remember(initialColorArgb) { mutableStateOf(formatArgbHex(initialColorArgb)) }
    var hexError by remember { mutableStateOf(false) }

    val rainbowColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }

    StillpointDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Accent Color") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = currentColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatArgbHex(currentArgb),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = onPreviewColor
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Hue", style = MaterialTheme.typography.labelMedium)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Brush.horizontalGradient(rainbowColors))
                    )
                    StillpointSlider(
                        value = hue,
                        onValueChange = { newHue ->
                            hue = newHue
                            val argb = (android.graphics.Color.HSVToColor(floatArrayOf(newHue, saturation, brightness)).toLong() and 0xFFFFFFFFL) or 0xFF000000L
                            hexInput = formatArgbHex(argb)
                            hexError = false
                        },
                        valueRange = 0f..360f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Saturation (${(saturation * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                    StillpointSlider(
                        value = saturation,
                        onValueChange = { newSat ->
                            saturation = newSat
                            val argb = (android.graphics.Color.HSVToColor(floatArrayOf(hue, newSat, brightness)).toLong() and 0xFFFFFFFFL) or 0xFF000000L
                            hexInput = formatArgbHex(argb)
                            hexError = false
                        },
                        valueRange = 0f..1f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Brightness (${(brightness * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                    StillpointSlider(
                        value = brightness,
                        onValueChange = { newVal ->
                            brightness = newVal
                            val argb = (android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, newVal)).toLong() and 0xFFFFFFFFL) or 0xFF000000L
                            hexInput = formatArgbHex(argb)
                            hexError = false
                        },
                        valueRange = 0.12f..1f
                    )
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { typed ->
                        val sanitized = typed.uppercase(Locale.US).take(7)
                        hexInput = sanitized
                        val parsed = parseHexToArgbOrNull(sanitized)
                        if (parsed != null) {
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(parsed.toInt(), hsv)
                            hue = hsv[0]
                            saturation = hsv[1]
                            brightness = hsv[2]
                            hexError = false
                        } else {
                            hexError = sanitized.isNotEmpty()
                        }
                    },
                    label = { Text("Hex Color (#RRGGBB)") },
                    isError = hexError,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_color_hex_input")
                )
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = { onConfirm(currentArgb) },
                enabled = !hexError,
                modifier = Modifier.testTag("custom_color_apply_button")
            ) {
                Text("Apply Color")
            }
        },
        dismissButton = {
            StillpointTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun GroupMemberRulesSetupScreen(
    groupWithUsage: GroupWithUsage,
    appsProvider: InstalledAppsProvider,
    onEditAppRule: (RuleEvaluation) -> Unit,
    onToggleAppManualBlock: (AppRuleEntity) -> Unit,
    onEditWebsiteRule: (WebsiteEvaluation) -> Unit,
    onToggleWebsiteManualBlock: (BlockedWebsiteEntity) -> Unit,
    onFinish: () -> Unit
) {
    FullScreenSetupDialog(
        title = "Member Limits",
        subtitle = groupWithUsage.group.name,
        onDismiss = onFinish,
        closeButtonTestTag = "member_rules_close_button",
        bottomBar = {
            StillpointButton(
                onClick = onFinish,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("finish_member_rules_button")
            ) {
                Text("Done", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (groupWithUsage.group.dailyLimitMinutes <= 0) {
                    "No shared daily time limit. Tap any member to set individual caps, opens, pause, or 24/7 lock."
                } else {
                    "Shared group budget: ${DateUtils.formatMinutes(groupWithUsage.group.dailyLimitMinutes)}/day. Tap any member to set individual caps, opens, pause, or 24/7 lock."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (groupWithUsage.apps.isEmpty() && groupWithUsage.websiteEvaluations.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No apps or websites selected yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        groupWithUsage.apps.forEachIndexed { idx, eval ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            val rule = eval.rule
                            val ruleSummary = when {
                                rule.isManuallyBlocked -> "Full Block (24/7)"
                                else -> {
                                    val t = if (rule.individualLimitMinutes > 0) "${rule.individualLimitMinutes}m cap" else "Group cap"
                                    val p = if (rule.mindfulPauseEnabled) "${rule.mindfulPauseSeconds}s pause" else "No pause"
                                    val o = if (rule.maxDailyOpens > 0) "${rule.maxDailyOpens} opens" else "∞ opens"
                                    "$t • $p • $o"
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditAppRule(eval) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("member_config_app_${rule.packageName}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconBadge(rule.packageName, rule.appName, appsProvider, size = 38.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rule.appName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = ruleSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (rule.isManuallyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StillpointIconButton(onClick = { onToggleAppManualBlock(rule) }) {
                                    Icon(
                                        imageVector = if (rule.isManuallyBlocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = "Toggle 24/7 lock",
                                        tint = if (rule.isManuallyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StillpointIconButton(onClick = { onEditAppRule(eval) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Configure ${rule.appName}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        groupWithUsage.websiteEvaluations.forEachIndexed { idx, webEval ->
                            if (idx > 0 || groupWithUsage.apps.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            val site = webEval.site
                            val siteSummary = when {
                                site.isManuallyBlocked -> "Full Block (24/7)"
                                else -> {
                                    val t = if (site.individualLimitMinutes > 0) "${site.individualLimitMinutes}m cap" else "Group cap"
                                    val p = if (site.mindfulPauseEnabled) "${site.mindfulPauseSeconds}s pause" else "No pause"
                                    val o = if (site.maxDailyOpens > 0) "${site.maxDailyOpens} opens" else "∞ opens"
                                    "$t • $p • $o"
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditWebsiteRule(webEval) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("member_config_site_${site.domain}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(site.domain, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = siteSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (site.isManuallyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StillpointIconButton(onClick = { onToggleWebsiteManualBlock(site) }) {
                                    Icon(
                                        imageVector = if (site.isManuallyBlocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = "Toggle 24/7 lock",
                                        tint = if (site.isManuallyBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StillpointIconButton(onClick = { onEditWebsiteRule(webEval) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Configure ${site.domain}",
                                        tint = MaterialTheme.colorScheme.primary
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

@Composable
internal fun AppRuleSetupScreen(
    appName: String,
    packageName: String = "",
    groups: List<AppGroupEntity>,
    initialGroupId: Long?,
    initialLimitMinutes: Int,
    initialPauseSeconds: Int,
    initialMindfulPauseEnabled: Boolean = true,
    initialMaxOpens: Int,
    initialManuallyBlocked: Boolean,
    initialGrayscaleEnabled: Boolean = false,
    initialGrayscaleExemptFromGroup: Boolean = false,
    initialFixedSessionMinutes: Int = 0,
    initialReopenCooldownSeconds: Int = 0,
    isExisting: Boolean,
    uiState: StillpointUiState? = null,
    appsProvider: InstalledAppsProvider? = null,
    schedules: List<BlockingScheduleEntity> = emptyList(),
    onAddSchedule: () -> Unit = {},
    onEditSchedule: (BlockingScheduleEntity) -> Unit = {},
    onSaveSchedule: (BlockingScheduleEntity) -> Unit = {},
    onToggleSchedule: (BlockingScheduleEntity) -> Unit = {},
    onDeleteSchedule: (Long) -> Unit = {},
    onCommitStagedSchedules: (List<BlockingScheduleEntity>) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (Long?, Int, Int, Int, Boolean, Boolean, Boolean, Boolean, Int, Int) -> Unit,
    onRemove: () -> Unit
) {
    var selectedGroupId by remember { mutableStateOf(initialGroupId) }
    var individualLimit by remember { mutableIntStateOf(initialLimitMinutes) }
    var pauseSeconds by remember { mutableIntStateOf(initialPauseSeconds) }
    var mindfulPauseEnabled by remember { mutableStateOf(initialMindfulPauseEnabled) }
    var maxOpens by remember { mutableIntStateOf(initialMaxOpens) }
    var completelyBlocked by remember { mutableStateOf(initialManuallyBlocked) }
    var grayscaleEnabled by remember { mutableStateOf(initialGrayscaleEnabled) }
    var grayscaleExemptFromGroup by remember { mutableStateOf(initialGrayscaleExemptFromGroup) }
    var fixedSessionMinutes by remember { mutableIntStateOf(initialFixedSessionMinutes) }
    var reopenCooldownSeconds by remember { mutableIntStateOf(initialReopenCooldownSeconds) }
    var activeDial by remember { mutableStateOf<ActiveRuleDial?>(null) }

    var stagedSchedules by remember(packageName, isExisting) {
        mutableStateOf<List<BlockingScheduleEntity>>(emptyList())
    }
    var nextTempScheduleId by remember(packageName, isExisting) { mutableLongStateOf(-1L) }
    var editingInlineSchedule by remember { mutableStateOf<BlockingScheduleEntity?>(null) }

    val canEditSchedulesInline = uiState != null && appsProvider != null
    val displayedSchedules = if (isExisting) schedules else (schedules + stagedSchedules)

    FullScreenSetupDialog(
        title = appName,
        subtitle = "App limit & mindful pause setup",
        onDismiss = onDismiss,
        closeButtonTestTag = "app_rule_setup_close_button",
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StillpointOutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                StillpointButton(
                    onClick = {
                        if (!isExisting && stagedSchedules.isNotEmpty()) {
                            onCommitStagedSchedules(stagedSchedules)
                        }
                        onSave(
                            selectedGroupId,
                            individualLimit,
                            pauseSeconds,
                            maxOpens,
                            completelyBlocked,
                            mindfulPauseEnabled,
                            grayscaleEnabled,
                            selectedGroupId != null && grayscaleExemptFromGroup && !grayscaleEnabled,
                            fixedSessionMinutes,
                            reopenCooldownSeconds
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .heightIn(min = 50.dp)
                        .testTag("save_app_rule_button")
                ) {
                    Text(
                        text = if (completelyBlocked) "Save Full Block" else "Save Limit",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (completelyBlocked) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { completelyBlocked = !completelyBlocked }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Full Block (24/7)",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (completelyBlocked) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = "Lock completely with no mindful pause bypass",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (completelyBlocked) {
                                MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StillpointSwitch(
                        checked = completelyBlocked,
                        onCheckedChange = { completelyBlocked = it },
                        modifier = Modifier.testTag("completely_block_app_switch")
                    )
                }
            }

            AnimatedVisibility(visible = !completelyBlocked) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (groups.isNotEmpty()) {
                        StillpointSurfaceCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Group Assignment", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StillpointFilterChip(
                                        selected = selectedGroupId == null,
                                        onClick = { selectedGroupId = null },
                                        label = { Text("Individual", maxLines = 1, softWrap = false) }
                                    )
                                    groups.forEach { grp ->
                                        StillpointFilterChip(
                                            selected = selectedGroupId == grp.id,
                                            onClick = { selectedGroupId = grp.id },
                                            label = { Text(grp.name, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DialMetricButton(
                        label = "Daily Time Limit",
                        valueText = if (individualLimit == 0) {
                            if (selectedGroupId != null) "Group" else "Unlimited"
                        } else {
                            "${DateUtils.formatMinutes(individualLimit)}/day"
                        },
                        supportingText = "Tap to set daily screen limit",
                        onClick = { activeDial = ActiveRuleDial.INDIVIDUAL_LIMIT },
                        modifier = Modifier.testTag("dial_button_individual_limit")
                    )

                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(20.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { mindfulPauseEnabled = !mindfulPauseEnabled }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mindful Pause",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (mindfulPauseEnabled) {
                                        "Show pause & session picker before opening"
                                    } else {
                                        "Off — daily limits, opens & schedules stay active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StillpointSwitch(
                                checked = mindfulPauseEnabled,
                                onCheckedChange = { mindfulPauseEnabled = it },
                                modifier = Modifier.testTag("app_mindful_pause_switch")
                            )
                        }
                    }

                    AnimatedVisibility(visible = mindfulPauseEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DialMetricButton(
                                label = "Mindful Pause Timer",
                                valueText = if (pauseSeconds == 0) "0s (Pick duration)" else "${pauseSeconds}s",
                                supportingText = "Breathing wait before entering the app",
                                onClick = { activeDial = ActiveRuleDial.MINDFUL_PAUSE },
                                modifier = Modifier.testTag("dial_button_mindful_pause")
                            )

                            val groupForSession = groups.firstOrNull { it.id == selectedGroupId }
                            SessionLengthModeCard(
                                fixedSessionMinutes = fixedSessionMinutes,
                                defaultPresetMinutes = uiState?.settings?.defaultMindfulSessionMinutes ?: 10,
                                inheritedFromGroupName = if (groupForSession != null && groupForSession.fixedSessionMinutes > 0) {
                                    groupForSession.name
                                } else {
                                    null
                                },
                                inheritedMinutes = groupForSession?.fixedSessionMinutes ?: 0,
                                onFixedSessionMinutesChange = { fixedSessionMinutes = it },
                                askTestTag = "app_session_mode_ask",
                                presetTestTag = "app_session_mode_preset"
                            )
                        }
                    }

                    val groupForCooldown = groups.firstOrNull { it.id == selectedGroupId }
                    val inheritedCooldownSec = groupForCooldown?.effectiveReopenCooldownSeconds ?: 0
                    ReopenCooldownCard(
                        cooldownSeconds = reopenCooldownSeconds,
                        inheritedFromGroupName = if (groupForCooldown != null && inheritedCooldownSec > 0) {
                            groupForCooldown.name
                        } else {
                            null
                        },
                        inheritedSeconds = inheritedCooldownSec,
                        onCooldownSecondsChange = { reopenCooldownSeconds = it },
                        sectionTestTag = "app_cooldown_section"
                    )

                    DialMetricButton(
                        label = "Daily Opens Limit",
                        valueText = if (maxOpens == 0) "Unlimited" else "$maxOpens opens",
                        supportingText = "Maximum unlocks allowed per day",
                        onClick = { activeDial = ActiveRuleDial.DAILY_OPENS },
                        modifier = Modifier.testTag("dial_button_daily_opens")
                    )

                    val selectedGroup = groups.firstOrNull { it.id == selectedGroupId }
                    val groupHasGrayscaleSchedule = selectedGroupId != null && uiState?.schedules.orEmpty().any { sched ->
                        sched.isEnabled &&
                            selectedGroupId in DateUtils.parseLongCsv(sched.targetGroupIdsCsv) &&
                            DateUtils.hasAnyRuleWithMode(sched, ScheduleRuleMode.GRAYSCALE)
                    }
                    val groupHasGrayscale = selectedGroup != null &&
                        (selectedGroup.grayscaleEnabled || groupHasGrayscaleSchedule)

                    if (groupHasGrayscale) {
                        StillpointSurfaceCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = if (grayscaleExemptFromGroup) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.62f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_disable_group_grayscale_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val next = !grayscaleExemptFromGroup
                                        grayscaleExemptFromGroup = next
                                        if (next) grayscaleEnabled = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Disable Group Grayscale",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Keep $appName in full color even though \"${selectedGroup.name}\" uses grayscale",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StillpointSwitch(
                                    checked = grayscaleExemptFromGroup,
                                    onCheckedChange = { exempt ->
                                        grayscaleExemptFromGroup = exempt
                                        if (exempt) grayscaleEnabled = false
                                    },
                                    modifier = Modifier.testTag("app_disable_group_grayscale_switch")
                                )
                            }
                        }
                    }

                    if (!groupHasGrayscale) {
                        GrayscaleToggleCard(
                            checked = grayscaleEnabled,
                            onCheckedChange = { enabled ->
                                grayscaleEnabled = enabled
                                if (enabled) grayscaleExemptFromGroup = false
                            },
                            subtitle = "Switch display to true monochrome while using $appName",
                            hasWriteSecureSettings = uiState?.permissions?.hasWriteSecureSettings ?: false,
                            switchTestTag = "app_setup_grayscale_switch"
                        )
                    }
                }
            }

            TargetSchedulesSection(
                schedules = displayedSchedules,
                subtitle = "Set active hours, full blocks, or grayscale windows for $appName",
                onAddSchedule = {
                    if (canEditSchedulesInline) {
                        editingInlineSchedule = BlockingScheduleEntity(
                            id = 0L,
                            name = "$appName Schedule",
                            mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                            startMinutesOfDay = 9 * 60,
                            endMinutesOfDay = 17 * 60,
                            daysOfWeekMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                            targetPackagesCsv = packageName
                        )
                    } else {
                        onAddSchedule()
                    }
                },
                onEditSchedule = { sched ->
                    if (canEditSchedulesInline) {
                        editingInlineSchedule = sched
                    } else {
                        onEditSchedule(sched)
                    }
                },
                onToggleSchedule = { sched ->
                    if (sched.id > 0L) {
                        onToggleSchedule(sched)
                    } else {
                        stagedSchedules = stagedSchedules.map {
                            if (it.id == sched.id) it.copy(isEnabled = !it.isEnabled) else it
                        }
                    }
                },
                onDeleteSchedule = { sched ->
                    if (sched.id > 0L) {
                        onDeleteSchedule(sched.id)
                    } else {
                        stagedSchedules = stagedSchedules.filterNot { it.id == sched.id }
                    }
                }
            )

            if (isExisting) {
                StillpointOutlinedButton(
                    onClick = onRemove,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove Limit", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    RuleDialPickers(
        activeDial = activeDial,
        hasGroup = selectedGroupId != null,
        individualLimit = individualLimit,
        pauseSeconds = pauseSeconds,
        maxOpens = maxOpens,
        onDismiss = { activeDial = null },
        onConfirmLimit = {
            individualLimit = it
            activeDial = null
        },
        onConfirmPause = {
            pauseSeconds = it
            activeDial = null
        },
        onConfirmOpens = {
            maxOpens = it
            activeDial = null
        }
    )

    if (canEditSchedulesInline && editingInlineSchedule != null) {
        ScheduleSetupScreen(
            initial = editingInlineSchedule!!,
            uiState = uiState,
            appsProvider = appsProvider,
            lockedTargetLabel = appName,
            onSave = { saved ->
                val withTarget = if (packageName.isNotEmpty()) {
                    val pkgs = DateUtils.parseStringCsv(saved.targetPackagesCsv) + packageName
                    saved.copy(targetPackagesCsv = pkgs.joinToString(","))
                } else {
                    saved
                }
                if (isExisting || saved.id > 0L) {
                    onSaveSchedule(withTarget.copy(id = if (withTarget.id < 0L) 0L else withTarget.id))
                } else {
                    if (withTarget.id < 0L) {
                        stagedSchedules = stagedSchedules.map { if (it.id == withTarget.id) withTarget else it }
                    } else {
                        val tempId = nextTempScheduleId
                        nextTempScheduleId -= 1L
                        stagedSchedules = stagedSchedules + withTarget.copy(id = tempId)
                    }
                }
                editingInlineSchedule = null
            },
            onCancel = { editingInlineSchedule = null }
        )
    }
}

@Composable
internal fun WebsiteRuleSetupScreen(
    initialSite: BlockedWebsiteEntity?,
    initialGroupId: Long?,
    groups: List<AppGroupEntity>,
    uiState: StillpointUiState? = null,
    appsProvider: InstalledAppsProvider? = null,
    schedules: List<BlockingScheduleEntity> = emptyList(),
    onAddSchedule: () -> Unit = {},
    onEditSchedule: (BlockingScheduleEntity) -> Unit = {},
    onSaveSchedule: (BlockingScheduleEntity) -> Unit = {},
    onToggleSchedule: (BlockingScheduleEntity) -> Unit = {},
    onDeleteSchedule: (Long) -> Unit = {},
    onCommitStagedSchedules: (normalizedDomain: String, schedules: List<BlockingScheduleEntity>) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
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
    onDeleteWebsite: (Long) -> Unit
) {
    var domainText by remember { mutableStateOf(initialSite?.domain ?: "") }
    var selectedGroupId by remember { mutableStateOf(initialSite?.groupId ?: initialGroupId) }
    var individualLimit by remember {
        mutableIntStateOf(initialSite?.individualLimitMinutes ?: if ((initialSite?.groupId ?: initialGroupId) != null) 0 else 25)
    }
    var pauseSeconds by remember { mutableIntStateOf(initialSite?.mindfulPauseSeconds ?: 10) }
    var mindfulPauseEnabled by remember { mutableStateOf(initialSite?.mindfulPauseEnabled ?: true) }
    var maxOpens by remember { mutableIntStateOf(initialSite?.maxDailyOpens ?: 6) }
    var completelyBlocked by remember { mutableStateOf(initialSite?.isManuallyBlocked ?: false) }
    var grayscaleEnabled by remember { mutableStateOf(initialSite?.grayscaleEnabled ?: false) }
    var reopenCooldownSeconds by remember { mutableIntStateOf(initialSite?.reopenCooldownSeconds ?: 0) }
    var activeDial by remember { mutableStateOf<ActiveRuleDial?>(null) }

    var stagedSchedules by remember(initialSite?.id) {
        mutableStateOf<List<BlockingScheduleEntity>>(emptyList())
    }
    var nextTempScheduleId by remember(initialSite?.id) { mutableLongStateOf(-1L) }
    var editingInlineSchedule by remember { mutableStateOf<BlockingScheduleEntity?>(null) }

    val canEditSchedulesInline = uiState != null && appsProvider != null
    val displayedSchedules = if (initialSite != null) schedules else stagedSchedules

    FullScreenSetupDialog(
        title = if (initialSite == null) "Add Website Limit" else initialSite.domain,
        subtitle = "Website blocking & mindful pause setup",
        onDismiss = onDismiss,
        closeButtonTestTag = "website_rule_setup_close_button",
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StillpointOutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                StillpointButton(
                    onClick = {
                        val rawDom = initialSite?.domain ?: domainText
                        val normalizedDom = rawDom.trim()
                            .lowercase()
                            .removePrefix("https://")
                            .removePrefix("http://")
                            .substringBefore("/")
                            .substringBefore("?")
                            .removePrefix("www.")
                        onSaveWebsiteRule(
                            initialSite?.id,
                            rawDom,
                            selectedGroupId,
                            individualLimit,
                            pauseSeconds,
                            maxOpens,
                            completelyBlocked,
                            mindfulPauseEnabled,
                            grayscaleEnabled,
                            reopenCooldownSeconds
                        )
                        if (initialSite == null && stagedSchedules.isNotEmpty() && normalizedDom.isNotEmpty()) {
                            onCommitStagedSchedules(normalizedDom, stagedSchedules)
                        }
                        onDismiss()
                    },
                    enabled = initialSite != null || domainText.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .heightIn(min = 50.dp)
                        .testTag("save_website_dialog_button")
                ) {
                    Text(
                        text = if (initialSite == null) "Save Website" else "Update Website",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (initialSite == null) {
                OutlinedTextField(
                    value = domainText,
                    onValueChange = { domainText = it },
                    label = { Text("Domain (e.g. youtube.com)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("website_dialog_domain_input")
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (completelyBlocked) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { completelyBlocked = !completelyBlocked }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Full Block Website (24/7)",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (completelyBlocked) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = "Block permanently with no mindful pause bypass",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (completelyBlocked) {
                                MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StillpointSwitch(
                        checked = completelyBlocked,
                        onCheckedChange = { completelyBlocked = it },
                        modifier = Modifier.testTag("completely_block_website_switch")
                    )
                }
            }

            AnimatedVisibility(visible = !completelyBlocked) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (groups.isNotEmpty()) {
                        StillpointSurfaceCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Group Assignment", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StillpointFilterChip(
                                        selected = selectedGroupId == null,
                                        onClick = { selectedGroupId = null },
                                        label = { Text("Individual", maxLines = 1, softWrap = false) }
                                    )
                                    groups.forEach { grp ->
                                        StillpointFilterChip(
                                            selected = selectedGroupId == grp.id,
                                            onClick = { selectedGroupId = grp.id },
                                            label = { Text(grp.name, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DialMetricButton(
                        label = "Daily Time Limit",
                        valueText = if (individualLimit == 0) {
                            if (selectedGroupId != null) "Group" else "Unlimited"
                        } else {
                            "${DateUtils.formatMinutes(individualLimit)}/day"
                        },
                        supportingText = "Tap to set daily browsing limit",
                        onClick = { activeDial = ActiveRuleDial.INDIVIDUAL_LIMIT },
                        modifier = Modifier.testTag("website_dial_button_limit")
                    )

                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(20.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { mindfulPauseEnabled = !mindfulPauseEnabled }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mindful Pause",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (mindfulPauseEnabled) {
                                        "Show pause & session picker before opening site"
                                    } else {
                                        "Off — daily limits, opens & schedules stay active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StillpointSwitch(
                                checked = mindfulPauseEnabled,
                                onCheckedChange = { mindfulPauseEnabled = it },
                                modifier = Modifier.testTag("website_mindful_pause_switch")
                            )
                        }
                    }

                    AnimatedVisibility(visible = mindfulPauseEnabled) {
                        DialMetricButton(
                            label = "Mindful Pause Timer",
                            valueText = if (pauseSeconds == 0) "0s (Pick duration)" else "${pauseSeconds}s",
                            supportingText = "Breathing wait before choosing session length",
                            onClick = { activeDial = ActiveRuleDial.MINDFUL_PAUSE },
                            modifier = Modifier.testTag("website_dial_button_pause")
                        )
                    }

                    DialMetricButton(
                        label = "Daily Opens Limit",
                        valueText = if (maxOpens == 0) "Unlimited" else "$maxOpens opens",
                        supportingText = "Maximum site visits allowed per day",
                        onClick = { activeDial = ActiveRuleDial.DAILY_OPENS },
                        modifier = Modifier.testTag("website_dial_button_opens")
                    )

                    val websiteGroupForCooldown = groups.firstOrNull { it.id == selectedGroupId }
                    val inheritedWebCooldownSec = websiteGroupForCooldown?.effectiveReopenCooldownSeconds ?: 0
                    ReopenCooldownCard(
                        cooldownSeconds = reopenCooldownSeconds,
                        inheritedFromGroupName = if (websiteGroupForCooldown != null && inheritedWebCooldownSec > 0) {
                            websiteGroupForCooldown.name
                        } else {
                            null
                        },
                        inheritedSeconds = inheritedWebCooldownSec,
                        onCooldownSecondsChange = { reopenCooldownSeconds = it },
                        sectionTestTag = "website_cooldown_section"
                    )

                    val selectedWebsiteGroup = groups.firstOrNull { it.id == selectedGroupId }
                    val websiteGroupHasGrayscaleSchedule = selectedGroupId != null && uiState?.schedules.orEmpty().any { sched ->
                        sched.isEnabled &&
                            selectedGroupId in DateUtils.parseLongCsv(sched.targetGroupIdsCsv) &&
                            DateUtils.hasAnyRuleWithMode(sched, ScheduleRuleMode.GRAYSCALE)
                    }
                    val websiteGroupHasGrayscale = selectedWebsiteGroup != null &&
                        (selectedWebsiteGroup.grayscaleEnabled || websiteGroupHasGrayscaleSchedule)
                    if (!websiteGroupHasGrayscale) {
                        GrayscaleToggleCard(
                            checked = grayscaleEnabled,
                            onCheckedChange = { grayscaleEnabled = it },
                            subtitle = "Switch display to true monochrome while browsing this website",
                            hasWriteSecureSettings = uiState?.permissions?.hasWriteSecureSettings ?: false,
                            switchTestTag = "website_setup_grayscale_switch"
                        )
                    }
                }
            }

            TargetSchedulesSection(
                schedules = displayedSchedules,
                subtitle = "Set active hours, full blocks, or grayscale windows for this website",
                onAddSchedule = {
                    if (canEditSchedulesInline) {
                        val label = initialSite?.domain ?: domainText.trim().ifEmpty { "Website" }
                        editingInlineSchedule = BlockingScheduleEntity(
                            id = 0L,
                            name = "$label Schedule",
                            mode = BlockingScheduleEntity.MODE_LIMITS_ACTIVE,
                            startMinutesOfDay = 9 * 60,
                            endMinutesOfDay = 17 * 60,
                            daysOfWeekMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                            targetDomainsCsv = initialSite?.domain.orEmpty()
                        )
                    } else {
                        onAddSchedule()
                    }
                },
                onEditSchedule = { sched ->
                    if (canEditSchedulesInline) {
                        editingInlineSchedule = sched
                    } else {
                        onEditSchedule(sched)
                    }
                },
                onToggleSchedule = { sched ->
                    if (sched.id > 0L) {
                        onToggleSchedule(sched)
                    } else {
                        stagedSchedules = stagedSchedules.map {
                            if (it.id == sched.id) it.copy(isEnabled = !it.isEnabled) else it
                        }
                    }
                },
                onDeleteSchedule = { sched ->
                    if (sched.id > 0L) {
                        onDeleteSchedule(sched.id)
                    } else {
                        stagedSchedules = stagedSchedules.filterNot { it.id == sched.id }
                    }
                }
            )

            if (initialSite != null) {
                StillpointOutlinedButton(
                    onClick = {
                        onDeleteWebsite(initialSite.id)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove Website", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    RuleDialPickers(
        activeDial = activeDial,
        hasGroup = selectedGroupId != null,
        individualLimit = individualLimit,
        pauseSeconds = pauseSeconds,
        maxOpens = maxOpens,
        onDismiss = { activeDial = null },
        onConfirmLimit = {
            individualLimit = it
            activeDial = null
        },
        onConfirmPause = {
            pauseSeconds = it
            activeDial = null
        },
        onConfirmOpens = {
            maxOpens = it
            activeDial = null
        }
    )

    if (canEditSchedulesInline && editingInlineSchedule != null) {
        val label = initialSite?.domain ?: domainText.trim().ifEmpty { "This Website" }
        ScheduleSetupScreen(
            initial = editingInlineSchedule!!,
            uiState = uiState,
            appsProvider = appsProvider,
            lockedTargetLabel = label,
            onSave = { saved ->
                if (initialSite != null) {
                    val domains = DateUtils.parseStringCsv(saved.targetDomainsCsv) + initialSite.domain
                    onSaveSchedule(
                        saved.copy(
                            id = if (saved.id < 0L) 0L else saved.id,
                            targetDomainsCsv = domains.joinToString(",")
                        )
                    )
                } else {
                    if (saved.id < 0L) {
                        stagedSchedules = stagedSchedules.map { if (it.id == saved.id) saved else it }
                    } else {
                        val tempId = nextTempScheduleId
                        nextTempScheduleId -= 1L
                        stagedSchedules = stagedSchedules + saved.copy(id = tempId)
                    }
                }
                editingInlineSchedule = null
            },
            onCancel = { editingInlineSchedule = null }
        )
    }
}

@Composable
private fun RuleDialPickers(
    activeDial: ActiveRuleDial?,
    hasGroup: Boolean,
    individualLimit: Int,
    pauseSeconds: Int,
    maxOpens: Int,
    onDismiss: () -> Unit,
    onConfirmLimit: (Int) -> Unit,
    onConfirmPause: (Int) -> Unit,
    onConfirmOpens: (Int) -> Unit
) {
    when (activeDial) {
        ActiveRuleDial.INDIVIDUAL_LIMIT -> {
            CircularDialPickerDialog(
                config = DialPickerConfig(
                    title = "Individual Time Limit",
                    subtitle = "Drag dial per minute or tap numbers to type",
                    initialValue = individualLimit,
                    minValue = 0,
                    maxValue = 240,
                    step = 1,
                    dialCycleUnits = 60,
                    unitSuffix = "min",
                    zeroLabel = if (hasGroup) "Group Limit Only" else "Unlimited",
                    quickPresets = listOf(10, 20, 30, 45, 60),
                    valueFormatter = { "${DateUtils.formatMinutes(it)} / day" }
                ),
                onDismiss = onDismiss,
                onConfirm = onConfirmLimit
            )
        }
        ActiveRuleDial.MINDFUL_PAUSE -> {
            CircularDialPickerDialog(
                config = DialPickerConfig(
                    title = "Mindful Pause Timer",
                    subtitle = "Drag dial per second or tap numbers to type",
                    initialValue = pauseSeconds,
                    minValue = 0,
                    maxValue = 120,
                    step = 1,
                    dialCycleUnits = 60,
                    unitSuffix = "sec",
                    zeroLabel = "No Pause (0s)",
                    quickPresets = listOf(5, 10, 15, 30, 45),
                    valueFormatter = { "${it}s pause" }
                ),
                onDismiss = onDismiss,
                onConfirm = onConfirmPause
            )
        }
        ActiveRuleDial.DAILY_OPENS -> {
            CircularDialPickerDialog(
                config = DialPickerConfig(
                    title = "Daily Opens Limit",
                    subtitle = "Drag dial or tap numbers to enter exact unlocks",
                    initialValue = maxOpens,
                    minValue = 0,
                    maxValue = 48,
                    step = 1,
                    dialCycleUnits = 12,
                    unitSuffix = "opens",
                    zeroLabel = "Unlimited Opens",
                    quickPresets = listOf(3, 5, 8, 12, 20),
                    valueFormatter = { "$it opens / day" }
                ),
                onDismiss = onDismiss,
                onConfirm = onConfirmOpens
            )
        }
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleSetupScreen(
    initial: BlockingScheduleEntity,
    uiState: StillpointUiState,
    appsProvider: InstalledAppsProvider,
    lockedTargetLabel: String? = null,
    onSave: (BlockingScheduleEntity) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var rules by remember(
        initial.id,
        initial.dayRulesJson,
        initial.daysOfWeekMask,
        initial.mode,
        initial.startMinutesOfDay,
        initial.endMinutesOfDay
    ) {
        val parsed = DateUtils.parseScheduleRules(initial)
        mutableStateOf(
            parsed.ifEmpty {
                listOf(
                    ScheduleTimeRule(
                        mode = ScheduleRuleMode.LIMITS_ACTIVE,
                        daysMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                        startMinutesOfDay = 9 * 60,
                        endMinutesOfDay = 17 * 60
                    )
                )
            }
        )
    }

    val resolvedTargetLabel = remember(lockedTargetLabel, initial, uiState.groups, uiState.allRules, uiState.installedApps) {
        if (!lockedTargetLabel.isNullOrBlank()) {
            lockedTargetLabel
        } else {
            val grpId = DateUtils.parseLongCsv(initial.targetGroupIdsCsv).firstOrNull()
            val pkg = DateUtils.parseStringCsv(initial.targetPackagesCsv).firstOrNull()
            val dom = DateUtils.parseStringCsv(initial.targetDomainsCsv).firstOrNull()
            when {
                grpId != null -> {
                    val grpName = uiState.groups.firstOrNull { it.group.id == grpId }?.group?.name
                    if (grpName != null) "Group: $grpName" else "App Group"
                }
                pkg != null -> {
                    val appName = uiState.allRules.firstOrNull { it.rule.packageName == pkg }?.rule?.appName
                        ?: uiState.installedApps.firstOrNull { it.packageName == pkg }?.appName
                        ?: pkg
                    "App: $appName"
                }
                dom != null -> "Website: $dom"
                else -> "This Limit"
            }
        }
    }

    var editingRuleIndex by remember { mutableStateOf<Int?>(null) }
    var isAddingNewRule by remember { mutableStateOf(false) }

    val screenTitle = if (initial.id != 0L) "Edit Schedule" else "New Schedule"

    FullScreenSetupDialog(
        title = screenTitle,
        subtitle = "Set active, disabled, full block, or grayscale hours for $resolvedTargetLabel",
        onDismiss = onCancel,
        closeButtonTestTag = "schedule_setup_close_button",
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StillpointOutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                StillpointButton(
                    onClick = {
                        val firstRule = rules.first()
                        val summaryMask = rules.fold(0) { acc, r -> acc or r.daysMask }
                        val summaryMode = if (rules.all { it.mode == ScheduleRuleMode.FULL_BLOCK }) {
                            BlockingScheduleEntity.MODE_FULL_BLOCK
                        } else {
                            BlockingScheduleEntity.MODE_LIMITS_ACTIVE
                        }
                        onSave(
                            initial.copy(
                                name = name.trim(),
                                mode = summaryMode,
                                startMinutesOfDay = firstRule.startMinutesOfDay,
                                endMinutesOfDay = firstRule.endMinutesOfDay,
                                daysOfWeekMask = summaryMask,
                                dayRulesJson = DateUtils.encodeScheduleRules(rules),
                                targetPackagesCsv = initial.targetPackagesCsv,
                                targetGroupIdsCsv = initial.targetGroupIdsCsv,
                                targetDomainsCsv = initial.targetDomainsCsv
                            )
                        )
                    },
                    enabled = name.isNotBlank() && rules.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .heightIn(min = 50.dp)
                        .testTag("save_schedule_button")
                ) {
                    Text(
                        text = "Save Schedule",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) { innerPadding ->
        val scheduleListState = rememberLazyListState()
        LazyColumn(
            state = scheduleListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("schedule_setup_lazy"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Schedule Name, Target Banner & Starter Presets
            item(key = "schedule_name_card") {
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
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Schedule name (e.g. Work Week or Bedtime)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_name_input")
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_target_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Applies to: $resolvedTargetLabel",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Starter Rulesets",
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
                                StillpointFilterChip(
                                    selected = false,
                                    onClick = {
                                        rules = listOf(
                                            ScheduleTimeRule(
                                                mode = ScheduleRuleMode.LIMITS_ACTIVE,
                                                daysMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                                                startMinutesOfDay = 9 * 60,
                                                endMinutesOfDay = 17 * 60
                                            ),
                                            ScheduleTimeRule(
                                                mode = ScheduleRuleMode.FULL_BLOCK,
                                                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                                                startMinutesOfDay = 22 * 60 + 30,
                                                endMinutesOfDay = 7 * 60
                                            )
                                        )
                                    },
                                    label = { Text("Work + Bedtime") },
                                    modifier = Modifier.testTag("schedule_preset_work_bedtime")
                                )
                                StillpointFilterChip(
                                    selected = false,
                                    onClick = {
                                        rules = listOf(
                                            ScheduleTimeRule(
                                                mode = ScheduleRuleMode.FULL_BLOCK,
                                                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                                                startMinutesOfDay = 22 * 60 + 30,
                                                endMinutesOfDay = 7 * 60
                                            )
                                        )
                                    },
                                    label = { Text("Bedtime Lock") },
                                    modifier = Modifier.testTag("schedule_preset_bedtime")
                                )
                                StillpointFilterChip(
                                    selected = false,
                                    onClick = {
                                        rules = listOf(
                                            ScheduleTimeRule(
                                                mode = ScheduleRuleMode.LIMITS_ACTIVE,
                                                daysMask = BlockingScheduleEntity.WEEKDAYS_MASK,
                                                startMinutesOfDay = 0,
                                                endMinutesOfDay = 0
                                            ),
                                            ScheduleTimeRule(
                                                mode = ScheduleRuleMode.LIMITS_DISABLED,
                                                daysMask = BlockingScheduleEntity.WEEKEND_MASK,
                                                startMinutesOfDay = 0,
                                                endMinutesOfDay = 0
                                            )
                                        )
                                    },
                                    label = { Text("Weekend Break") },
                                    modifier = Modifier.testTag("schedule_preset_weekend_break")
                                )
                                StillpointFilterChip(
                                    selected = false,
                                    onClick = {
                                        rules = listOf(
                                            ScheduleTimeRule(
                                                mode = ScheduleRuleMode.GRAYSCALE,
                                                daysMask = BlockingScheduleEntity.ALL_DAYS_MASK,
                                                startMinutesOfDay = 20 * 60,
                                                endMinutesOfDay = 7 * 60
                                            )
                                        )
                                    },
                                    label = { Text("Evening Grayscale") },
                                    modifier = Modifier.testTag("schedule_preset_evening_grayscale")
                                )
                            }
                        }
                    }
                }
            }

            // Live 7-Day Schedule Visualizer
            item(key = "schedule_weekly_visualizer") {
                WeeklyScheduleVisualizer(
                    rules = rules,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Ruleset Header + Add Rule button
            item(key = "schedule_ruleset_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Schedule Rules (${rules.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Full Block overrides Limits Disabled, which overrides Limits Active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StillpointTonalButton(
                        onClick = {
                            isAddingNewRule = true
                            editingRuleIndex = null
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("schedule_add_rule_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Rule", maxLines = 1, softWrap = false)
                    }
                }
            }

            if (rules.isEmpty()) {
                item(key = "schedule_rules_empty") {
                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No rules yet. Tap \"Add Rule\" to choose times and days when limits are active, disabled, or full block.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(rules.size, key = { idx -> "schedule_rule_${rules[idx].id}_$idx" }) { index ->
                    val rule = rules[index]
                    val modeContainer = when (rule.mode) {
                        ScheduleRuleMode.LIMITS_ACTIVE -> MaterialTheme.colorScheme.primaryContainer
                        ScheduleRuleMode.LIMITS_DISABLED -> MaterialTheme.colorScheme.tertiaryContainer
                        ScheduleRuleMode.FULL_BLOCK -> MaterialTheme.colorScheme.errorContainer
                        ScheduleRuleMode.GRAYSCALE -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    val modeOnContainer = when (rule.mode) {
                        ScheduleRuleMode.LIMITS_ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
                        ScheduleRuleMode.LIMITS_DISABLED -> MaterialTheme.colorScheme.onTertiaryContainer
                        ScheduleRuleMode.FULL_BLOCK -> MaterialTheme.colorScheme.onErrorContainer
                        ScheduleRuleMode.GRAYSCALE -> MaterialTheme.colorScheme.onSurface
                    }
                    val timeLabel = when {
                        rule.isAllDay -> "All day (24h)"
                        rule.isOvernight ->
                            "${DateUtils.formatTimeOfDay(rule.startMinutesOfDay)}–${DateUtils.formatTimeOfDay(rule.endMinutesOfDay)} • overnight"
                        else ->
                            "${DateUtils.formatTimeOfDay(rule.startMinutesOfDay)}–${DateUtils.formatTimeOfDay(rule.endMinutesOfDay)}"
                    }

                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = {
                            isAddingNewRule = false
                            editingRuleIndex = index
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_rule_card_$index")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = modeContainer
                                    ) {
                                        Text(
                                            text = rule.mode.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = modeOnContainer,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = DateUtils.formatDaysMask(rule.daysMask),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            StillpointIconButton(
                                onClick = {
                                    isAddingNewRule = false
                                    editingRuleIndex = index
                                },
                                modifier = Modifier.testTag("schedule_rule_edit_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit rule",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            StillpointIconButton(
                                onClick = {
                                    rules = rules.filterIndexed { i, _ -> i != index }
                                },
                                modifier = Modifier.testTag("schedule_rule_delete_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete rule",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val activeEditingRule = when {
        isAddingNewRule -> ScheduleTimeRule(
            mode = ScheduleRuleMode.LIMITS_ACTIVE,
            daysMask = BlockingScheduleEntity.WEEKDAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 17 * 60
        )
        editingRuleIndex != null -> rules.getOrNull(editingRuleIndex!!)
        else -> null
    }

    if (activeEditingRule != null) {
        ScheduleRuleEditorDialog(
            initialRule = activeEditingRule,
            isNew = isAddingNewRule,
            hasWriteSecureSettings = uiState.permissions.hasWriteSecureSettings,
            onDismiss = {
                isAddingNewRule = false
                editingRuleIndex = null
            },
            onSave = { updatedRule ->
                rules = if (isAddingNewRule) {
                    rules + updatedRule
                } else {
                    val idx = editingRuleIndex
                    if (idx != null && idx in rules.indices) {
                        rules.mapIndexed { i, existing -> if (i == idx) updatedRule else existing }
                    } else {
                        rules
                    }
                }
                isAddingNewRule = false
                editingRuleIndex = null
            }
        )
    }
}

@Composable
internal fun ScheduleRuleEditorDialog(
    initialRule: ScheduleTimeRule,
    isNew: Boolean,
    hasWriteSecureSettings: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (ScheduleTimeRule) -> Unit
) {
    var mode by remember(initialRule.id) { mutableStateOf(initialRule.mode) }
    var daysMask by remember(initialRule.id) { mutableIntStateOf(initialRule.daysMask) }
    var isAllDay by remember(initialRule.id) { mutableStateOf(initialRule.isAllDay) }
    var startMinutes by remember(initialRule.id) {
        mutableIntStateOf(if (initialRule.isAllDay) 9 * 60 else initialRule.startMinutesOfDay)
    }
    var endMinutes by remember(initialRule.id) {
        mutableIntStateOf(if (initialRule.isAllDay) 17 * 60 else initialRule.endMinutesOfDay)
    }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    val modeHelper = when (mode) {
        ScheduleRuleMode.LIMITS_ACTIVE -> "Daily time limits, opens, and mindful pauses apply during these hours."
        ScheduleRuleMode.LIMITS_DISABLED -> "App and website limits pause during these hours so you can browse freely."
        ScheduleRuleMode.FULL_BLOCK -> "Completely locks target apps and sites during these hours."
        ScheduleRuleMode.GRAYSCALE -> "Turns the display monochrome (requires ADB WRITE_SECURE_SETTINGS) during these hours."
    }

    StillpointDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Schedule Rule" else "Edit Schedule Rule") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("schedule_rule_editor_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Rule Behavior", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScheduleRuleMode.entries.chunked(2).forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowModes.forEach { entry ->
                                val isSelected = mode == entry
                                StillpointFilterChip(
                                    selected = isSelected,
                                    onClick = { mode = entry },
                                    label = {
                                        Text(
                                            text = entry.label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("rule_mode_${entry.name}")
                                )
                            }
                        }
                    }
                }
                Text(
                    text = modeHelper,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedVisibility(visible = mode == ScheduleRuleMode.GRAYSCALE && !hasWriteSecureSettings) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Grant WRITE_SECURE_SETTINGS via ADB in Permissions & Setup so true grayscale activates automatically.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Days of Week", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rule_days_row"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DateUtils.SHORT_DAY_NAMES.forEachIndexed { dayBit, label ->
                            val bit = 1 shl dayBit
                            val selected = (daysMask and bit) != 0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        daysMask = if (selected) daysMask and bit.inv() else daysMask or bit
                                    }
                                    .testTag("rule_day_$dayBit")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StillpointTextButton(
                            onClick = { daysMask = BlockingScheduleEntity.WEEKDAYS_MASK },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Weekdays", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        StillpointTextButton(
                            onClick = { daysMask = BlockingScheduleEntity.WEEKEND_MASK },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Weekends", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        StillpointTextButton(
                            onClick = { daysMask = BlockingScheduleEntity.ALL_DAYS_MASK },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Every day", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { isAllDay = !isAllDay }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("All Day (24h)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Apply for the full 24 hours on selected days",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StillpointSwitch(
                        checked = isAllDay,
                        onCheckedChange = { isAllDay = it },
                        modifier = Modifier.testTag("rule_all_day_switch")
                    )
                }

                AnimatedVisibility(visible = !isAllDay) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Active Hours",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tap a time to change",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StillpointTonalButton(
                                onClick = { pickingStart = true },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .testTag("rule_start_time_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.Start,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Starts",
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = DateUtils.formatTimeOfDay(startMinutes),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit start time",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            StillpointTonalButton(
                                onClick = { pickingStart = false },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .testTag("rule_end_time_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.Start,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Ends",
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = DateUtils.formatTimeOfDay(endMinutes),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit end time",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        if (startMinutes > endMinutes) {
                            Text(
                                text = "Overnight rule: continues until ${DateUtils.formatTimeOfDay(endMinutes)} the next morning.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (mode == ScheduleRuleMode.FULL_BLOCK) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        } else if (startMinutes == endMinutes) {
                            Text(
                                text = "Same start and end time applies for all 24 hours.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = {
                    val savedStart = if (isAllDay) 0 else startMinutes
                    val savedEnd = if (isAllDay) 0 else endMinutes
                    onSave(
                        initialRule.copy(
                            mode = mode,
                            daysMask = daysMask,
                            startMinutesOfDay = savedStart,
                            endMinutesOfDay = savedEnd
                        )
                    )
                },
                enabled = daysMask != 0,
                modifier = Modifier.testTag("schedule_rule_save_button")
            ) {
                Text(if (isNew) "Add Rule" else "Save Rule")
            }
        },
        dismissButton = {
            StillpointTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    pickingStart?.let { isStart ->
        TimePickerDialogWrapper(
            initialMinutes = if (isStart) startMinutes else endMinutes,
            title = if (isStart) "Rule Start Time" else "Rule End Time",
            onDismiss = { pickingStart = null },
            onConfirm = { mins ->
                if (isStart) startMinutes = mins else endMinutes = mins
                pickingStart = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialogWrapper(
    initialMinutes: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinutes / 60).coerceIn(0, 23),
        initialMinute = (initialMinutes % 60).coerceIn(0, 59),
        is24Hour = false
    )
    StillpointDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            StillpointButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text("Set Time")
            }
        },
        dismissButton = {
            StillpointTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun TargetSchedulesSection(
    schedules: List<BlockingScheduleEntity>,
    subtitle: String = "Set active, disabled, or full block hours",
    addButtonTestTag: String = "rule_add_schedule_button",
    onAddSchedule: () -> Unit,
    onEditSchedule: (BlockingScheduleEntity) -> Unit,
    onToggleSchedule: (BlockingScheduleEntity) -> Unit,
    onDeleteSchedule: ((BlockingScheduleEntity) -> Unit)? = null
) {
    StillpointSurfaceCard(
        shape = RoundedCornerShape(20.dp),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Schedule", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (schedules.isEmpty()) {
                    StillpointTextButton(
                        onClick = onAddSchedule,
                        modifier = Modifier.testTag(addButtonTestTag)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Schedule")
                    }
                }
            }

            if (schedules.isNotEmpty()) {
                schedules.forEach { sched ->
                    val badge = DateUtils.formatScheduleModeBadge(sched)
                    val summary = DateUtils.formatScheduleSummary(sched)
                    val parsedRules = remember(
                        sched.dayRulesJson,
                        sched.daysOfWeekMask,
                        sched.startMinutesOfDay,
                        sched.endMinutesOfDay,
                        sched.mode
                    ) {
                        DateUtils.parseScheduleRules(sched)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onEditSchedule(sched) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${sched.name} • $badge",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (onDeleteSchedule != null) {
                                    StillpointIconButton(
                                        onClick = { onDeleteSchedule(sched) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete schedule",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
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
                    }
                }
            }
        }
    }
}

@Composable
private fun GrayscaleToggleCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String,
    hasWriteSecureSettings: Boolean,
    switchTestTag: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val adbCommand = remember(context.packageName) { GrayscaleController.adbGrantCommand(context) }
    var copiedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(2000L)
            copiedRecently = false
        }
    }

    StillpointSurfaceCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCheckedChange(!checked) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (checked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterBAndW,
                        contentDescription = null,
                        tint = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "True Grayscale",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StillpointSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.testTag(switchTestTag)
                )
            }

            AnimatedVisibility(visible = checked && !hasWriteSecureSettings) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "One-time ADB permission required (WRITE_SECURE_SETTINGS):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = adbCommand,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    StillpointTonalButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Still Point ADB Grayscale", adbCommand))
                            copiedRecently = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("${switchTestTag}_copy_adb")
                    ) {
                        Icon(
                            imageVector = if (copiedRecently) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copiedRecently) "Copied ADB Command!" else "Copy ADB Command")
                    }
                }
            }
        }
    }
}

@Composable
internal fun SessionLengthModeCard(
    fixedSessionMinutes: Int,
    defaultPresetMinutes: Int,
    inheritedFromGroupName: String? = null,
    inheritedMinutes: Int = 0,
    onFixedSessionMinutesChange: (Int) -> Unit,
    askTestTag: String,
    presetTestTag: String,
    modifier: Modifier = Modifier
) {
    val isPreset = fixedSessionMinutes > 0
    var showCustomDial by remember { mutableStateOf(false) }
    val presetChoices = remember { listOf(5, 10, 15, 20, 30) }

    StillpointSurfaceCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Session Length at Pause Gate",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = when {
                            isPreset ->
                                "Locked to ${DateUtils.formatMinutes(fixedSessionMinutes)} per open — no picker shown"
                            inheritedFromGroupName != null && inheritedMinutes > 0 ->
                                "Inherits \"$inheritedFromGroupName\" preset (${DateUtils.formatMinutes(inheritedMinutes)})"
                            else ->
                                "Let me choose how long to open during Mindful Pause"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            StillpointSegmentedRow(
                options = listOf(
                    StillpointSegmentOption(
                        label = if (inheritedFromGroupName != null && inheritedMinutes > 0) "Group / Ask" else "Ask Each Time",
                        testTag = askTestTag
                    ),
                    StillpointSegmentOption(
                        label = "Preset Length",
                        testTag = presetTestTag
                    )
                ),
                selectedIndex = if (isPreset) 1 else 0,
                onSelect = { idx ->
                    if (idx == 0) {
                        onFixedSessionMinutesChange(0)
                    } else if (!isPreset) {
                        onFixedSessionMinutesChange(defaultPresetMinutes.coerceIn(1, 60))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            AnimatedVisibility(visible = isPreset) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    presetChoices.forEach { mins ->
                        StillpointFilterChip(
                            selected = fixedSessionMinutes == mins,
                            onClick = { onFixedSessionMinutesChange(mins) },
                            label = { Text("${mins}m", maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("${presetTestTag}_${mins}m")
                        )
                    }
                    val isCustom = fixedSessionMinutes > 0 && fixedSessionMinutes !in presetChoices
                    StillpointFilterChip(
                        selected = isCustom,
                        onClick = { showCustomDial = true },
                        label = {
                            Text(
                                text = if (isCustom) DateUtils.formatMinutes(fixedSessionMinutes) else "Custom",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("${presetTestTag}_custom")
                    )
                }
            }
        }
    }

    if (showCustomDial) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Preset Session Length",
                subtitle = "Exact time granted each time you pass the Mindful Pause",
                initialValue = fixedSessionMinutes.coerceIn(1, 240),
                minValue = 1,
                maxValue = 180,
                step = 1,
                dialCycleUnits = 60,
                unitSuffix = "min",
                valueFormatter = { DateUtils.formatMinutes(it) }
            ),
            onDismiss = { showCustomDial = false },
            onConfirm = { picked ->
                onFixedSessionMinutesChange(picked.coerceIn(1, 240))
                showCustomDial = false
            }
        )
    }
}

@Composable
internal fun ReopenCooldownCard(
    cooldownSeconds: Int,
    inheritedFromGroupName: String? = null,
    inheritedSeconds: Int = 0,
    onCooldownSecondsChange: (Int) -> Unit,
    sectionTestTag: String,
    modifier: Modifier = Modifier
) {
    var showCustomDial by remember { mutableStateOf(false) }
    var customUseSeconds by remember(cooldownSeconds) {
        mutableStateOf(cooldownSeconds in 1 until 60 || (cooldownSeconds > 0 && cooldownSeconds % 60 != 0))
    }
    val presets = remember { listOf(0, 15, 30, 60, 300, 900, 1800) }

    StillpointSurfaceCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .testTag(sectionTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reopen Cooldown",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = when {
                            cooldownSeconds > 0 ->
                                "Wait ${DateUtils.formatCooldownSeconds(cooldownSeconds)} after closing before opening again"
                            inheritedFromGroupName != null && inheritedSeconds > 0 ->
                                "Inherits \"$inheritedFromGroupName\" cooldown (${DateUtils.formatCooldownSeconds(inheritedSeconds)})"
                            else ->
                                "Optional mandatory break after using before reopening"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEach { sec ->
                    StillpointFilterChip(
                        selected = cooldownSeconds == sec,
                        onClick = { onCooldownSecondsChange(sec) },
                        label = {
                            Text(
                                text = when (sec) {
                                    0 -> if (inheritedFromGroupName != null && inheritedSeconds > 0) "Group" else "Off"
                                    else -> DateUtils.formatCooldownSeconds(sec)
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("${sectionTestTag}_chip_$sec")
                    )
                }
                val isCustom = cooldownSeconds > 0 && cooldownSeconds !in presets
                StillpointFilterChip(
                    selected = isCustom,
                    onClick = { showCustomDial = true },
                    label = {
                        Text(
                            text = if (isCustom) DateUtils.formatCooldownSeconds(cooldownSeconds) else "Custom",
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("${sectionTestTag}_custom")
                )
            }
        }
    }

    if (showCustomDial) {
        val dialConfig = if (customUseSeconds) {
            DialPickerConfig(
                title = "Reopen Cooldown",
                subtitle = "Mandatory wait in seconds before reopening",
                initialValue = (if (cooldownSeconds in 5..300) cooldownSeconds else 30),
                minValue = 5,
                maxValue = 300,
                step = 5,
                dialCycleUnits = 60,
                unitSuffix = "sec",
                valueFormatter = { DateUtils.formatCooldownSeconds(it) }
            )
        } else {
            DialPickerConfig(
                title = "Reopen Cooldown",
                subtitle = "Mandatory wait in minutes before reopening",
                initialValue = (cooldownSeconds / 60).coerceIn(1, 240),
                minValue = 1,
                maxValue = 240,
                step = 1,
                dialCycleUnits = 60,
                unitSuffix = "min",
                valueFormatter = { DateUtils.formatMinutes(it) }
            )
        }
        CircularDialPickerDialog(
            config = dialConfig,
            topContent = {
                StillpointSegmentedRow(
                    options = listOf(
                        StillpointSegmentOption(label = "Seconds", testTag = "${sectionTestTag}_unit_seconds"),
                        StillpointSegmentOption(label = "Minutes", testTag = "${sectionTestTag}_unit_minutes")
                    ),
                    selectedIndex = if (customUseSeconds) 0 else 1,
                    onSelect = { idx -> customUseSeconds = (idx == 0) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            onDismiss = { showCustomDial = false },
            onConfirm = { picked ->
                val resultSeconds = if (customUseSeconds) {
                    picked.coerceIn(5, 14_400)
                } else {
                    (picked * 60).coerceIn(60, 14_400)
                }
                onCooldownSecondsChange(resultSeconds)
                showCustomDial = false
            }
        )
    }
}


