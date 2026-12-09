package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.example.data.local.AppDailyStatEntity
import com.example.data.system.DateUtils
import com.example.data.system.GroupWithUsage
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.WeeklyReportSummary
import com.example.ui.StillpointUiState
import com.example.ui.components.ActiveSessionBanner
import com.example.ui.components.AppIconBadge
import com.example.ui.components.CircularDialPickerDialog
import com.example.ui.components.DialPickerConfig
import com.example.ui.components.SectionHeader
import com.example.ui.components.WeeklyBarChart
import com.example.ui.theme.LocalStillpointColors
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointGlossPill
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.StillpointTonalIconButton
import com.example.ui.theme.expressiveGroupItemShape

@Composable
fun HomeScreen(
    uiState: StillpointUiState,
    appsProvider: InstalledAppsProvider,
    onEndActiveSession: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateToLimits: () -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onShareWeeklyReport: (WeeklyReportSummary) -> Unit,
    onRequestUsageAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalStillpointColors.current
    val report = uiState.weeklyReport
    val todayDateKey = report?.days?.lastOrNull()?.dateKey ?: uiState.todayStat.dateKey
    var selectedDateKey by rememberSaveable { mutableStateOf<String?>(null) }
    val effectiveDateKey = selectedDateKey
        ?.takeIf { key -> report?.days?.any { it.dateKey == key } == true }
        ?: todayDateKey
    val selectedDayIndex = report?.days
        ?.indexOfFirst { it.dateKey == effectiveDateKey }
        ?.takeIf { it >= 0 }
        ?: ((report?.days?.size ?: 1) - 1).coerceAtLeast(0)
    val todayIndex = (report?.days?.lastIndex ?: 0).coerceAtLeast(0)
    val selectedDay = report?.days?.getOrNull(selectedDayIndex)
    val isViewingToday = effectiveDateKey == todayDateKey
    val selectedDayLabel = DateUtils.friendlyDateLabel(effectiveDateKey)
    val selectedDayApps = report?.appsByDate?.get(effectiveDateKey).orEmpty()

    var showGoalDialog by remember { mutableStateOf(false) }
    var showAllDayApps by rememberSaveable(effectiveDateKey) { mutableStateOf(false) }
    var showAllTopApps by rememberSaveable { mutableStateOf(false) }
    var sessionsShadeExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen_lazy"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Airy Expressive Top Header
        item(key = "home_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Still Point",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${DateUtils.dayLabel(todayDateKey)} • ${DateUtils.friendlyDateLabel(todayDateKey)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StillpointTonalIconButton(
                        onClick = { showGoalDialog = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.testTag("home_edit_goal_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Edit daily goal"
                        )
                    }
                    if (report != null) {
                        StillpointTonalIconButton(
                            onClick = { onShareWeeklyReport(report) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.testTag("home_share_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share weekly report"
                            )
                        }
                    }
                    StillpointTonalIconButton(
                        onClick = onOpenSettings,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (uiState.permissions.corePermissionsReady) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            }
                        ),
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings & Setup",
                            tint = if (uiState.permissions.corePermissionsReady) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                    }
                }
            }
        }

        // Compact Setup Strip (only shown if essential permissions are incomplete)
        if (!uiState.permissions.corePermissionsReady) {
            item(key = "home_setup_strip") {
                StillpointSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("finish_setup_card"),
                    shape = RoundedCornerShape(26.dp),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    onClick = onOpenSetup
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Finish Setup (${uiState.permissions.readinessCount}/5)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Enable protections for reliable limits.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        StillpointButton(
                            onClick = onOpenSetup,
                            shape = CircleShape,
                            modifier = Modifier.testTag("finish_setup_button")
                        ) {
                            Text("Setup")
                        }
                    }
                }
            }
        }

        // Active Timed Session Banner
        uiState.liveSession?.let { session ->
            item(key = "home_live_session") {
                ActiveSessionBanner(
                    session = session,
                    onEndSession = onEndActiveSession
                )
            }
        }

        // Material 3 Expressive Screen Time Hero & Interactive 7-Day Overview
        item(key = "home_overview_hero") {
            val selectedDayMins = selectedDay?.totalMinutes ?: uiState.todayStat.totalMinutes
            val goalMins = (selectedDay?.goalMinutes ?: uiState.settings.dailyGoalMinutes).coerceAtLeast(1)
            val targetGoalRatio = (selectedDayMins.toFloat() / goalMins).coerceIn(0f, 1f)
            val animatedGoalRatio by animateFloatAsState(
                targetValue = targetGoalRatio,
                animationSpec = StillpointMotion.spatialExpressive(),
                label = "goalProgressRatio"
            )
            val goalPercent = ((selectedDayMins * 100f) / goalMins).toInt()
            val isOverGoal = selectedDayMins > goalMins
            val selectedDayOpens = selectedDayApps.sumOf { it.opensCount }
            val selectedDayResisted = selectedDay?.pausesResisted ?: uiState.todayStat.pausesResisted
            val selectedDayBlocked = selectedDay?.websitesBlocked ?: uiState.todayStat.websitesBlocked

            val themeStyle = LocalStillpointThemeStyle.current

            StillpointSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_screentime_overview_card"),
                shape = RoundedCornerShape(32.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header row: Day indicator pill + Goal badge (airy, never crowded)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isViewingToday) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isViewingToday) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                                Text(
                                    text = if (isViewingToday) {
                                        "TODAY'S SCREEN TIME"
                                    } else {
                                        "${selectedDayLabel.uppercase()} SCREEN TIME"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isViewingToday) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("home_selected_day_header")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (isOverGoal) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = if (isOverGoal) "Over ($goalPercent%)" else "$goalPercent% of goal",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOverGoal) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Focal Screen Time Readout + optional Back-to-Today pill + Capsule Progress Bar
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            AnimatedContent(
                                targetState = selectedDayMins to goalMins,
                                transitionSpec = {
                                    fadeIn(StillpointMotion.tweenSpec(200)) togetherWith
                                        fadeOut(StillpointMotion.tweenSpec(130))
                                },
                                label = "screenTimeReadout",
                                modifier = Modifier.weight(1f)
                            ) { (mins, goal) ->
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = DateUtils.formatMinutes(mins),
                                        style = MaterialTheme.typography.displayMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("home_selected_day_minutes")
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "/ ${DateUtils.formatMinutes(goal)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 7.dp)
                                    )
                                }
                            }

                            if (!isViewingToday) {
                                StillpointGlossPill(
                                    onClick = { selectedDateKey = todayDateKey },
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("home_back_to_today_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Today,
                                            contentDescription = "Back to today",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Today",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }

                        StillpointProgressBar(
                            progress = animatedGoalRatio,
                            modifier = Modifier.fillMaxWidth(),
                            color = if (isOverGoal) extended.warmAmber else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }

                    // Unified 3-Metric Tonal Strip (Clean, uncluttered single surface with smooth day switch)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                            alpha = if (themeStyle.isSkeuomorphicAero) 0.88f else 1f
                        ),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = Triple(selectedDayOpens, selectedDayResisted, selectedDayBlocked),
                            transitionSpec = {
                                (fadeIn(StillpointMotion.tweenSpec(200)) + slideInVertically(StillpointMotion.spatialFast()) { it / 8 }) togetherWith
                                    fadeOut(StillpointMotion.tweenSpec(130))
                            },
                            label = "day_metrics_transition"
                        ) { (opensVal, resistedVal, blockedVal) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactDayMetric(
                                    label = "Opens",
                                    value = "$opensVal",
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_selected_day_opens")
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(28.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                )
                                CompactDayMetric(
                                    label = "Resisted",
                                    value = "$resistedVal",
                                    accent = extended.calmGreen,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_selected_day_resisted")
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(28.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                )
                                CompactDayMetric(
                                    label = "Blocked",
                                    value = "$blockedVal",
                                    accent = extended.warmAmber,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_selected_day_blocked")
                                )
                            }
                        }
                    }

                    // 7-Day Interactive Bar Chart (Cleanly integrated, clear Today badge)
                    if (report != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Last 7 Days",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val delta = report.percentDeltaVsLastWeek
                                val summaryText = buildString {
                                    append("Avg ${DateUtils.formatMinutes(report.averageDailyMinutes)}/d")
                                    if (delta != null) {
                                        append(if (delta <= 0) " • ${delta}%" else " • +${delta}%")
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        delta == null -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        delta <= 0 -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ) {
                                    Text(
                                        text = summaryText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            delta == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                            delta <= 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onTertiaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            WeeklyBarChart(
                                days = report.days,
                                dailyGoalMinutes = uiState.settings.dailyGoalMinutes.coerceAtLeast(1),
                                selectedIndex = selectedDayIndex,
                                todayIndex = todayIndex,
                                onSelectDay = { idx ->
                                    report.days.getOrNull(idx)?.let { picked ->
                                        selectedDateKey = picked.dateKey
                                    }
                                },
                                primaryColor = MaterialTheme.colorScheme.primary,
                                overGoalColor = extended.warmAmber,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                goalLineColor = MaterialTheme.colorScheme.outline,
                                chartHeightDp = 136.dp
                            )
                        }
                    }

                    if (!uiState.permissions.hasUsageAccess) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRequestUsageAccess() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Grant Usage Access for complete device stats",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Grant",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selected Day (Today by default) App Usage — Smooth Unified Expandable Card
        if (report != null) {
            item(key = "home_day_usage") {
                val dayAppsChevronRotation by animateFloatAsState(
                    targetValue = if (showAllDayApps) 180f else 0f,
                    animationSpec = StillpointMotion.spatialFast(),
                    label = "home_day_apps_chevron"
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = if (isViewingToday) "Today's App Usage" else "$selectedDayLabel's App Usage",
                        modifier = Modifier.testTag("home_day_usage_section"),
                        trailing = if (selectedDayApps.size > 3) {
                            {
                                StillpointIconButton(
                                    onClick = { showAllDayApps = !showAllDayApps },
                                    modifier = Modifier.testTag("home_day_apps_show_all_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = if (showAllDayApps) "Collapse app usage" else "Expand app usage",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .rotate(dayAppsChevronRotation)
                                    )
                                }
                            }
                        } else null
                    )

                    AnimatedContent(
                        targetState = effectiveDateKey,
                        transitionSpec = {
                            (fadeIn(StillpointMotion.tweenSpec(200)) togetherWith
                                fadeOut(StillpointMotion.tweenSpec(130))).using(null)
                        },
                        label = "day_apps_list_transition"
                    ) { targetKey ->
                        val targetApps = report.appsByDate[targetKey].orEmpty()
                        val targetIsToday = targetKey == todayDateKey
                        val targetLabel = DateUtils.friendlyDateLabel(targetKey)
                        if (targetApps.isEmpty()) {
                            ExpressiveEmptyHintCard(
                                text = "No app usage recorded for $targetLabel yet.",
                                testTagName = "home_day_usage_empty"
                            )
                        } else {
                            val maxDayMins = remember(targetApps) {
                                targetApps.maxOfOrNull { it.minutesUsed }?.coerceAtLeast(1) ?: 1
                            }
                            val primaryApps = remember(targetApps) { targetApps.take(3) }
                            val overflowApps = remember(targetApps) { targetApps.drop(3) }

                            StillpointSurfaceCard(
                                shape = RoundedCornerShape(24.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    primaryApps.forEachIndexed { idx, appStat ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = extended.subtleDivider,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                        key(appStat.packageName) {
                                            ExpressiveAppUsageRowContent(
                                                appStat = appStat,
                                                maxMinutes = maxDayMins,
                                                opensSuffix = if (targetIsToday) "today" else "on $targetLabel",
                                                appsProvider = appsProvider,
                                                animateBar = true,
                                                testTagName = "home_day_app_${appStat.packageName}"
                                            )
                                        }
                                    }
                                    if (overflowApps.isNotEmpty()) {
                                        AnimatedVisibility(
                                            visible = showAllDayApps,
                                            enter = expandVertically(
                                                animationSpec = StillpointMotion.expandSpec(),
                                                expandFrom = Alignment.Top
                                            ) + fadeIn(StillpointMotion.tweenSpec(200)),
                                            exit = shrinkVertically(
                                                animationSpec = StillpointMotion.expandSpec(),
                                                shrinkTowards = Alignment.Top
                                            ) + fadeOut(StillpointMotion.tweenSpec(140))
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                overflowApps.forEach { appStat ->
                                                    HorizontalDivider(
                                                        color = extended.subtleDivider,
                                                        modifier = Modifier.padding(horizontal = 16.dp)
                                                    )
                                                    key(appStat.packageName) {
                                                        ExpressiveAppUsageRowContent(
                                                            appStat = appStat,
                                                            maxMinutes = maxDayMins,
                                                            opensSuffix = if (targetIsToday) "today" else "on $targetLabel",
                                                            appsProvider = appsProvider,
                                                            animateBar = false,
                                                            testTagName = "home_day_app_${appStat.packageName}"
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

            // Top Apps (7 Days) — Smooth Unified Expandable Card
            item(key = "home_top_apps") {
                val topAppsChevronRotation by animateFloatAsState(
                    targetValue = if (showAllTopApps) 180f else 0f,
                    animationSpec = StillpointMotion.spatialFast(),
                    label = "home_top_apps_chevron"
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Top Apps (7 Days)",
                        trailing = if (report.topApps.size > 3) {
                            {
                                StillpointIconButton(
                                    onClick = { showAllTopApps = !showAllTopApps },
                                    modifier = Modifier.testTag("home_top_apps_show_all_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = if (showAllTopApps) "Collapse top apps" else "Expand top apps",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .rotate(topAppsChevronRotation)
                                    )
                                }
                            }
                        } else null
                    )

                    if (report.topApps.isEmpty()) {
                        ExpressiveEmptyHintCard(
                            text = "Top app usage for the last 7 days will appear here once recorded.",
                            testTagName = "home_top_apps_empty"
                        )
                    } else {
                        val maxWeekMins = remember(report.topApps) {
                            report.topApps.maxOfOrNull { it.minutesUsed }?.coerceAtLeast(1) ?: 1
                        }
                        val primaryTopApps = remember(report.topApps) { report.topApps.take(3) }
                        val overflowTopApps = remember(report.topApps) { report.topApps.drop(3) }

                        StillpointSurfaceCard(
                            shape = RoundedCornerShape(24.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                primaryTopApps.forEachIndexed { idx, appStat ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            color = extended.subtleDivider,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                    key(appStat.packageName) {
                                        ExpressiveAppUsageRowContent(
                                            appStat = appStat,
                                            maxMinutes = maxWeekMins,
                                            opensSuffix = "this week",
                                            appsProvider = appsProvider,
                                            animateBar = true,
                                            testTagName = "home_top_app_${appStat.packageName}"
                                        )
                                    }
                                }
                                if (overflowTopApps.isNotEmpty()) {
                                    AnimatedVisibility(
                                        visible = showAllTopApps,
                                        enter = expandVertically(
                                            animationSpec = StillpointMotion.expandSpec(),
                                            expandFrom = Alignment.Top
                                        ) + fadeIn(StillpointMotion.tweenSpec(200)),
                                        exit = shrinkVertically(
                                            animationSpec = StillpointMotion.expandSpec(),
                                            shrinkTowards = Alignment.Top
                                        ) + fadeOut(StillpointMotion.tweenSpec(140))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            overflowTopApps.forEach { appStat ->
                                                HorizontalDivider(
                                                    color = extended.subtleDivider,
                                                    modifier = Modifier.padding(horizontal = 16.dp)
                                                )
                                                key(appStat.packageName) {
                                                    ExpressiveAppUsageRowContent(
                                                        appStat = appStat,
                                                        maxMinutes = maxWeekMins,
                                                        opensSuffix = "this week",
                                                        appsProvider = appsProvider,
                                                        animateBar = false,
                                                        testTagName = "home_top_app_${appStat.packageName}"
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

        // App Groups & Stats — Streamlined M3 Expressive Connected Stack
        item(key = "home_app_groups") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "App Groups & Stats",
                    trailing = {
                        StillpointTextButton(onClick = onNavigateToLimits) {
                            Text("Manage")
                        }
                    }
                )

                if (uiState.groups.isEmpty()) {
                    StillpointSurfaceCard(
                        shape = RoundedCornerShape(26.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = onNavigateToLimits,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Create your first app group",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Bundle distracting apps and sites under a shared daily budget.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        uiState.groups.forEachIndexed { idx, groupWithUsage ->
                            StreamlinedGroupStatsCard(
                                groupWithUsage = groupWithUsage,
                                shape = expressiveGroupItemShape(idx, uiState.groups.size),
                                onClick = onNavigateToLimits
                            )
                        }
                    }
                }
            }
        }

        // Recent Timed Sessions — Collapsible Pull-Down Shade to keep Home serene
        if (uiState.recentSessions.isNotEmpty()) {
            item(key = "home_recent_sessions") {
                val cappedSessions = remember(uiState.recentSessions) { uiState.recentSessions.take(8) }
                val chevronRotation by animateFloatAsState(
                    targetValue = if (sessionsShadeExpanded) 180f else 0f,
                    animationSpec = StillpointMotion.spatialFast(),
                    label = "homeSessionsChevron"
                )

                StillpointSurfaceCard(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sessionsShadeExpanded = !sessionsShadeExpanded }
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .testTag("home_sessions_show_all_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Recent Sessions",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${cappedSessions.size} recent mindful check-in${if (cappedSessions.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = if (sessionsShadeExpanded) "Collapse recent sessions" else "Expand recent sessions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(chevronRotation)
                            )
                        }

                        AnimatedVisibility(
                            visible = sessionsShadeExpanded,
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
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                            ) {
                                cappedSessions.forEachIndexed { idx, session ->
                                    key(session.id) {
                                        RecentSessionRowCard(
                                            session = session,
                                            shape = expressiveGroupItemShape(idx, cappedSessions.size)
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

    if (showGoalDialog) {
        CircularDialPickerDialog(
            config = DialPickerConfig(
                title = "Daily Screen Time Goal",
                subtitle = "Drag dial per minute or tap numbers to type",
                initialValue = uiState.settings.dailyGoalMinutes,
                minValue = 15,
                maxValue = 360,
                step = 1,
                dialCycleUnits = 60,
                unitSuffix = "min",
                quickPresets = emptyList(),
                valueFormatter = { DateUtils.formatMinutes(it) }
            ),
            onDismiss = { showGoalDialog = false },
            onConfirm = { picked ->
                onUpdateDailyGoal(picked.coerceAtLeast(15))
                showGoalDialog = false
            }
        )
    }
}

@Composable
private fun CompactDayMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExpressiveEmptyHintCard(
    text: String,
    testTagName: String
) {
    StillpointSurfaceCard(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.QueryStats,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExpressiveAppUsageRowContent(
    appStat: AppDailyStatEntity,
    maxMinutes: Int,
    opensSuffix: String,
    appsProvider: InstalledAppsProvider,
    animateBar: Boolean,
    testTagName: String
) {
    val openWord = if (appStat.opensCount == 1) "open" else "opens"
    val targetFraction = if (appStat.minutesUsed > 0) {
        (appStat.minutesUsed.toFloat() / maxMinutes.coerceAtLeast(1)).coerceIn(0.06f, 1f)
    } else {
        0f
    }
    val barFraction = if (animateBar) {
        val animated by animateFloatAsState(
            targetValue = targetFraction,
            animationSpec = StillpointMotion.spatialFast(),
            label = "app_bar_${appStat.packageName}"
        )
        animated
    } else {
        targetFraction
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTagName)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconBadge(
                packageName = appStat.packageName,
                appName = appStat.appName,
                appsProvider = appsProvider,
                size = 38.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appStat.appName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${appStat.opensCount} $openWord $opensSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = DateUtils.formatMinutes(appStat.minutesUsed),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (targetFraction > 0f) {
            Spacer(modifier = Modifier.height(8.dp))
            StillpointProgressBar(
                progress = barFraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

@Composable
private fun StreamlinedGroupStatsCard(
    groupWithUsage: GroupWithUsage,
    shape: RoundedCornerShape,
    onClick: () -> Unit
) {
    val accent = Color(groupWithUsage.group.colorArgb)
    val hasNoDailyLimit = groupWithUsage.group.dailyLimitMinutes <= 0
    val limit = groupWithUsage.group.dailyLimitMinutes.coerceAtLeast(1)
    val used = groupWithUsage.totalMinutesToday
    val targetProgress = if (hasNoDailyLimit) 0f else (used.toFloat() / limit).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = StillpointMotion.spatialFast(),
        label = "home_group_progress_${groupWithUsage.group.id}"
    )

    val totalOpens = groupWithUsage.apps.sumOf { it.effectiveOpensToday } +
        groupWithUsage.websiteEvaluations.sumOf { it.site.opensToday }
    val totalResisted = groupWithUsage.apps.sumOf { it.rule.pausesResistedToday } +
        groupWithUsage.websiteEvaluations.sumOf { it.site.pausesResistedToday }

    val statusText = when {
        groupWithUsage.activeFullBlockSchedule != null -> "Full Lock"
        hasNoDailyLimit -> "No Limit"
        !groupWithUsage.limitsActiveNow -> "Off-Hours"
        used >= limit -> "Limit Hit"
        else -> "Active"
    }

    val memberPreview = remember(groupWithUsage) {
        val parts = buildList {
            groupWithUsage.apps.take(2).forEach { add("${it.rule.appName} ${it.effectiveIndividualUsedMinutes}m") }
            groupWithUsage.websiteEvaluations.take(1).forEach { add("${it.site.domain} ${it.site.minutesUsedToday}m") }
        }
        val extra = (groupWithUsage.apps.size + groupWithUsage.websiteEvaluations.size) - parts.size
        if (parts.isEmpty()) "" else parts.joinToString(", ") + if (extra > 0) " +$extra" else ""
    }

    StillpointSurfaceCard(
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_group_card_${groupWithUsage.group.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = groupWithUsage.group.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$totalOpens opens • $totalResisted resisted",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (hasNoDailyLimit) {
                            DateUtils.formatMinutes(used)
                        } else {
                            "${DateUtils.formatMinutes(used)} / ${DateUtils.formatMinutes(limit)}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (!hasNoDailyLimit && used >= limit) MaterialTheme.colorScheme.error else accent
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!hasNoDailyLimit) {
                StillpointProgressBar(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp),
                    color = if (used >= limit) MaterialTheme.colorScheme.error else accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            if (memberPreview.isNotEmpty()) {
                Text(
                    text = memberPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecentSessionRowCard(
    session: com.example.data.local.SessionLogEntity,
    shape: RoundedCornerShape
) {
    StillpointSurfaceCard(
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.appName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = DateUtils.friendlyDateLabel(session.dateKey),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = CircleShape,
                color = if (session.completed) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Text(
                    text = if (session.actualSeconds > 0) {
                        "${(session.actualSeconds + 59) / 60}m / ${session.plannedMinutes}m"
                    } else {
                        "${session.plannedMinutes}m"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (session.completed) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
