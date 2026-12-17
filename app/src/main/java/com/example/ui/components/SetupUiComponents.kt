package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.system.InstalledAppInfo
import com.example.data.system.InstalledAppsProvider
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointAppBackdrop
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointSegmentOption
import com.example.ui.theme.StillpointSegmentedRow
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTextButton
import kotlinx.coroutines.launch

class FullScreenOverlayEntry(
    val id: Any,
    val content: @Composable () -> Unit
)

class FullScreenOverlayHostState {
    val entries = mutableStateListOf<FullScreenOverlayEntry>()

    fun register(entry: FullScreenOverlayEntry) {
        if (entries.none { it.id == entry.id }) {
            entries.add(entry)
        }
    }

    fun unregister(id: Any) {
        entries.removeAll { it.id == id }
    }
}

val LocalFullScreenOverlayHost = staticCompositionLocalOf<FullScreenOverlayHostState?> { null }

/**
 * Root host inside the Activity window that renders full-screen setup overlays on top of all
 * navigation bars and screens while preserving genuine Activity WindowInsets (statusBars,
 * navigationBars, displayCutout, and IME).
 */
@Composable
fun ProvideFullScreenOverlayHost(
    content: @Composable () -> Unit
) {
    if (LocalFullScreenOverlayHost.current != null) {
        content()
        return
    }
    val hostState = remember { FullScreenOverlayHostState() }
    CompositionLocalProvider(LocalFullScreenOverlayHost provides hostState) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            hostState.entries.forEach { entry ->
                key(entry.id) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                // Intercept hit-testing so touches never pass through to underlying
                                // screens behind the overlay, WITHOUT consuming child pointer
                                // changes so nested LazyColumns, TextFields, and clickables scroll
                                // and tap reliably on every touch.
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Main)
                                    }
                                }
                            }
                    ) {
                        entry.content()
                    }
                }
            }
        }
    }
}

/**
 * Dedicated full-screen setup container rendered inside the Activity's root overlay host so it
 * cannot be accidentally dismissed by scrolling and always respects genuine Activity edge-to-edge
 * insets (keeping top bar and bottom bar action buttons completely visible above system bars).
 */
@Composable
fun FullScreenSetupDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    closeButtonTestTag: String = "setup_close_button",
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val host = LocalFullScreenOverlayHost.current
    if (host == null) {
        FullScreenSetupScaffold(
            title = title,
            subtitle = subtitle,
            onDismiss = onDismiss,
            closeButtonTestTag = closeButtonTestTag,
            bottomBar = bottomBar,
            content = content
        )
        return
    }

    val latestTitle by rememberUpdatedState(title)
    val latestSubtitle by rememberUpdatedState(subtitle)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestCloseTag by rememberUpdatedState(closeButtonTestTag)
    val latestBottomBar by rememberUpdatedState(bottomBar)
    val latestContent by rememberUpdatedState(content)

    val entryId = remember { Any() }
    val entry = remember(entryId) {
        FullScreenOverlayEntry(id = entryId) {
            FullScreenSetupScaffold(
                title = latestTitle,
                subtitle = latestSubtitle,
                onDismiss = latestOnDismiss,
                closeButtonTestTag = latestCloseTag,
                bottomBar = latestBottomBar,
                content = latestContent
            )
        }
    }

    DisposableEffect(host, entry) {
        host.register(entry)
        onDispose {
            host.unregister(entry.id)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenSetupScaffold(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
    closeButtonTestTag: String,
    bottomBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val enterAlpha = remember { Animatable(0f) }
    val enterOffsetY = remember { Animatable(48f) }
    LaunchedEffect(Unit) {
        launch { enterAlpha.animateTo(1f, StillpointMotion.tweenSpec(190)) }
        launch { enterOffsetY.animateTo(0f, StillpointMotion.spatialFast()) }
    }

    StillpointAppBackdrop(
        enableScrollParallax = false,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = enterAlpha.value
                translationY = enterOffsetY.value
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentAlignment = Alignment.TopCenter
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopAppBar(
                        windowInsets = WindowInsets.statusBars,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                            navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                        ),
                        navigationIcon = {
                            StillpointIconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .testTag(closeButtonTestTag)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    val style = LocalStillpointThemeStyle.current
                    Surface(
                        color = if (style.isSkeuomorphicAero) {
                            if (style.isDark) MaterialTheme.colorScheme.surfaceContainer else Color(0xEAF2FAFF)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = if (style.isSkeuomorphicAero) 0.dp else 2.dp,
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.union(WindowInsets.ime)
                                )
                        ) {
                            HorizontalDivider(
                                color = if (style.isSkeuomorphicAero) {
                                    style.aeroBorderTop
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                bottomBar()
                            }
                        }
                    }
                },
                content = content
            )
        }
    }
}

/**
 * Emits a unified, visually connected pull-down "Apps Shade" drawer inside a setup screen's LazyColumn.
 * Keeping the full app list inside an expandable drawer avoids cluttering setup screens while making
 * it unmistakably clear that app search and selection belong inside the pulled-down shade.
 */
@OptIn(ExperimentalMaterial3Api::class)
fun LazyListScope.collapsibleAppsShadeSection(
    keyPrefix: String,
    title: String = "Select Apps",
    summaryText: String,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    shadeToggleTestTag: String,
    installedApps: List<InstalledAppInfo>,
    filteredApps: List<InstalledAppInfo>,
    appsProvider: InstalledAppsProvider,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchTestTag: String,
    checkedPackages: Set<String>,
    onToggleApp: (InstalledAppInfo, Boolean) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    rowTestTagPrefix: String,
    checkboxTestTagPrefix: String,
    showExceptModeSwitch: Boolean = false,
    allAppsExcept: Boolean = false,
    onExceptModeChange: (Boolean) -> Unit = {},
    modeSelectedTestTag: String = "${keyPrefix}_mode_selected",
    modeExceptTestTag: String = "${keyPrefix}_mode_except",
    badgeProvider: (InstalledAppInfo, Boolean) -> Pair<String, Boolean>? = { _, checked ->
        if (checked) "Selected" to true else null
    },
    secondarySubtitleProvider: (InstalledAppInfo, Boolean) -> String = { app, _ -> app.packageName },
    onCustomizeSingleApp: ((InstalledAppInfo) -> Unit)? = null,
    lockedPackages: Set<String> = emptySet(),
    isExceptModeLocked: Boolean = false,
    onLockedItemClick: (() -> Unit)? = null,
    bottomSpacing: Dp = 0.dp
) {
    item(key = "${keyPrefix}_shade_header") {
        val chevronRotation by animateFloatAsState(
            targetValue = if (isExpanded) 180f else 0f,
            animationSpec = StillpointMotion.spatialFast(),
            label = "${keyPrefix}_shade_chevron"
        )

        StillpointSurfaceCard(
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = bottomSpacing)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Consistent Settings-style pull-down shade header with downward arrow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleExpanded)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag(shadeToggleTestTag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isExpanded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = if (isExpanded) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse $title" else "Expand $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(chevronRotation)
                    )
                }

                // Smooth pull-down shade drawer
                AnimatedVisibility(
                    visible = isExpanded,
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
                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                    ) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${keyPrefix}_shade_drawer_controls"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showExceptModeSwitch) {
                                StillpointSegmentedRow(
                                    options = listOf(
                                        StillpointSegmentOption("Only Selected", modeSelectedTestTag),
                                        StillpointSegmentOption(
                                            if (isExceptModeLocked) "All Except (Locked)" else "All Except...",
                                            modeExceptTestTag
                                        )
                                    ),
                                    selectedIndex = if (allAppsExcept) 1 else 0,
                                    onSelect = { idx ->
                                        if (idx == 1 && isExceptModeLocked) {
                                            onLockedItemClick?.invoke()
                                        } else {
                                            onExceptModeChange(idx == 1)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    text = if (allAppsExcept) {
                                        "All current & newly installed apps are included automatically. Check apps to exempt."
                                    } else if (lockedPackages.isNotEmpty()) {
                                        "Check unguarded apps to include. Already-guarded apps are passcode-locked."
                                    } else {
                                        "Check the apps to include inside this group."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Search ${installedApps.size} installed apps...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(searchTestTag)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${filteredApps.size} shown • ${checkedPackages.size} checked",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StillpointTextButton(onClick = onSelectAllVisible) {
                                        Text("Select all")
                                    }
                                    StillpointTextButton(onClick = onClearSelection) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (filteredApps.isEmpty()) {
                            Text(
                                text = "No matching launchable apps found",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 16.dp)
                            )
                        } else {
                            // Bounded lazy list keeps expandVertically silky-smooth even with 100+ apps
                            val estimatedHeightDp = (filteredApps.size * 64).coerceIn(72, 340).dp
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(estimatedHeightDp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .testTag("${keyPrefix}_shade_apps_list")
                            ) {
                                itemsIndexed(
                                    items = filteredApps,
                                    key = { _, app -> "${keyPrefix}_app_${app.packageName}" }
                                ) { idx, app ->
                                    val isAppLocked = app.packageName in lockedPackages
                                    val checked = app.packageName in checkedPackages
                                    val badge = if (isAppLocked) ("Locked" to false) else badgeProvider(app, checked)
                                    val subtitle = if (isAppLocked) {
                                        "Already guarded • Unlock to move"
                                    } else {
                                        secondarySubtitleProvider(app, checked)
                                    }

                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isAppLocked -> Color.Transparent
                                                        checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable {
                                                    if (isAppLocked) {
                                                        onLockedItemClick?.invoke()
                                                    } else {
                                                        onToggleApp(app, !checked)
                                                    }
                                                }
                                                .alpha(if (isAppLocked) 0.65f else 1f)
                                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                                .testTag("${rowTestTagPrefix}${app.packageName}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (isAppLocked) {
                                                Box(
                                                    modifier = Modifier.size(48.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Lock,
                                                        contentDescription = "${app.appName} is passcode-locked",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            } else {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { isChecked -> onToggleApp(app, isChecked) },
                                                    modifier = Modifier.testTag("${checkboxTestTagPrefix}${app.packageName}")
                                                )
                                            }
                                            AppIconBadge(
                                                packageName = app.packageName,
                                                appName = app.appName,
                                                appsProvider = appsProvider,
                                                size = 34.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = app.appName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (badge != null) {
                                                val (badgeLabel, isPrimary) = badge
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = if (isPrimary) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                                    }
                                                ) {
                                                    Text(
                                                        text = badgeLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isPrimary) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (onCustomizeSingleApp != null && !isAppLocked) {
                                                StillpointIconButton(onClick = { onCustomizeSingleApp(app) }) {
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

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                        StillpointTextButton(
                            onClick = onToggleExpanded,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${keyPrefix}_shade_collapse_button")
                        ) {
                            Icon(Icons.Rounded.ExpandLess, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Close App Selection")
                        }
                    }
                }
            }
        }
    }
}
