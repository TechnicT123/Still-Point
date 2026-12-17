package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StillpointSettings
import com.example.data.system.DateUtils
import com.example.ui.theme.LocalStillpointColors
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointSlider
import com.example.ui.theme.StillpointTextButton
import kotlin.math.roundToInt

/**
 * Inline Pause Grayscale subsection rendered inside the Pause Blocks card
 * only when grayscale is actively configured (on any group, app, website, or schedule)
 * or currently paused.
 */
@Composable
internal fun PauseGrayscaleInlineSection(
    remainingSeconds: Long,
    onRequestPauseGrayscale: () -> Unit,
    onResumeGrayscaleNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isGrayscalePaused = remainingSeconds > 0L
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_pause_grayscale_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isGrayscalePaused) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGrayscalePaused) Icons.Rounded.PlayArrow else Icons.Rounded.FilterBAndW,
                    contentDescription = null,
                    tint = if (isGrayscalePaused) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isGrayscalePaused) {
                        "Grayscale Paused (${DateUtils.formatCountdown(remainingSeconds)})"
                    } else {
                        "Pause Grayscale"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isGrayscalePaused) {
                        "Full color restored • App & site limits stay active"
                    } else {
                        "Temporarily disable black & white without pausing limits"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isGrayscalePaused) {
            StillpointButton(
                onClick = onResumeGrayscaleNow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_resume_grayscale_button")
            ) {
                Text("Resume Grayscale Now", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        } else {
            StillpointOutlinedButton(
                onClick = onRequestPauseGrayscale,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_pause_grayscale_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FilterBAndW,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pause Grayscale…", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Interactive size & opacity customization for the floating session timer overlay
 * with a live preview and individual Reset buttons for each slider.
 */
@Composable
internal fun FloatingTimerAppearanceControls(
    compactMode: Boolean,
    scale: Float,
    opacity: Float,
    onScaleChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalStillpointColors.current
    val safeScale = scale.coerceIn(
        StillpointSettings.MIN_FLOATING_TIMER_SCALE,
        StillpointSettings.MAX_FLOATING_TIMER_SCALE
    )
    val safeOpacity = opacity.coerceIn(
        StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
        StillpointSettings.MAX_FLOATING_TIMER_OPACITY
    )

    var scaleDraft by remember { mutableFloatStateOf(safeScale) }
    var isDraggingScale by remember { mutableStateOf(false) }
    var pendingScaleCommit by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(safeScale) {
        val pending = pendingScaleCommit
        if (pending != null) {
            if (kotlin.math.abs(safeScale - pending) <= 0.01f) {
                scaleDraft = safeScale
                pendingScaleCommit = null
            }
        } else if (!isDraggingScale) {
            scaleDraft = safeScale
        }
    }
    LaunchedEffect(pendingScaleCommit) {
        if (pendingScaleCommit != null) {
            kotlinx.coroutines.delay(800L)
            pendingScaleCommit = null
        }
    }

    var opacityDraft by remember { mutableFloatStateOf(safeOpacity) }
    var isDraggingOpacity by remember { mutableStateOf(false) }
    var pendingOpacityCommit by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(safeOpacity) {
        val pending = pendingOpacityCommit
        if (pending != null) {
            if (kotlin.math.abs(safeOpacity - pending) <= 0.01f) {
                opacityDraft = safeOpacity
                pendingOpacityCommit = null
            }
        } else if (!isDraggingOpacity) {
            opacityDraft = safeOpacity
        }
    }
    LaunchedEffect(pendingOpacityCommit) {
        if (pendingOpacityCommit != null) {
            kotlinx.coroutines.delay(800L)
            pendingOpacityCommit = null
        }
    }

    val scalePercent = (scaleDraft * 100f).roundToInt()
    val opacityPercent = (opacityDraft * 100f).roundToInt()
    val defaultScalePercent = (StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE * 100f).roundToInt()
    val defaultOpacityPercent = (StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY * 100f).roundToInt()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_overlay_appearance_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(color = extended.subtleDivider)

        Text(
            text = "Overlay Size & Opacity",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        // Live Overlay Preview Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.surfaceContainerLowest,
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp)
                )
                .testTag("settings_overlay_live_preview"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "LIVE PREVIEW",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            if (compactMode) {
                val diameter = (56f * scaleDraft).dp
                Box(
                    modifier = Modifier
                        .size(diameter)
                        .alpha(opacityDraft)
                        .clip(CircleShape)
                        .background(Color(0xEE18201C))
                        .border(
                            width = (3f * scaleDraft).dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "09:42",
                        color = Color(0xFFF3F7F4),
                        fontWeight = FontWeight.Bold,
                        fontSize = (12.5f * scaleDraft).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape((26f * scaleDraft).dp),
                    color = Color(0xEE18201C),
                    border = BorderStroke(1.dp, Color(0x3DFFFFFF)),
                    modifier = Modifier.alpha(opacityDraft)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = (14f * scaleDraft).dp,
                            vertical = (9f * scaleDraft).dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((8f * scaleDraft).dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size((8f * scaleDraft).dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "09:42",
                            color = Color(0xFFF3F7F4),
                            fontWeight = FontWeight.Bold,
                            fontSize = (14f * scaleDraft).sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "• App",
                            color = Color(0xFFC0CFC6),
                            fontSize = (11.5f * scaleDraft).sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Size Slider + Reset button
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoSizeSelectLarge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Overlay Size",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$scalePercent%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .testTag("settings_overlay_size_value")
                    )
                }
            }
            StillpointSlider(
                value = scaleDraft,
                onValueChange = { raw ->
                    isDraggingScale = true
                    pendingScaleCommit = null
                    scaleDraft = raw.coerceIn(
                        StillpointSettings.MIN_FLOATING_TIMER_SCALE,
                        StillpointSettings.MAX_FLOATING_TIMER_SCALE
                    )
                },
                onValueChangeFinished = {
                    val snapped = ((scaleDraft / 0.05f).roundToInt() * 0.05f).coerceIn(
                        StillpointSettings.MIN_FLOATING_TIMER_SCALE,
                        StillpointSettings.MAX_FLOATING_TIMER_SCALE
                    )
                    scaleDraft = snapped
                    pendingScaleCommit = snapped
                    isDraggingScale = false
                    onScaleChange(snapped)
                },
                valueRange = StillpointSettings.MIN_FLOATING_TIMER_SCALE..StillpointSettings.MAX_FLOATING_TIMER_SCALE,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_overlay_size_slider")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${(StillpointSettings.MIN_FLOATING_TIMER_SCALE * 100).roundToInt()}% – ${(StillpointSettings.MAX_FLOATING_TIMER_SCALE * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                StillpointTextButton(
                    onClick = {
                        isDraggingScale = false
                        pendingScaleCommit = StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE
                        scaleDraft = StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE
                        onScaleChange(StillpointSettings.DEFAULT_FLOATING_TIMER_SCALE)
                    },
                    modifier = Modifier.testTag("settings_overlay_size_reset")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset ($defaultScalePercent%)", maxLines = 1, softWrap = false)
                }
            }
        }

        // Opacity Slider + Reset button
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Opacity,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Overlay Opacity",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$opacityPercent%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .testTag("settings_overlay_opacity_value")
                    )
                }
            }
            StillpointSlider(
                value = opacityDraft,
                onValueChange = { raw ->
                    isDraggingOpacity = true
                    pendingOpacityCommit = null
                    opacityDraft = raw.coerceIn(
                        StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
                        StillpointSettings.MAX_FLOATING_TIMER_OPACITY
                    )
                },
                onValueChangeFinished = {
                    val snapped = ((opacityDraft / 0.05f).roundToInt() * 0.05f).coerceIn(
                        StillpointSettings.MIN_FLOATING_TIMER_OPACITY,
                        StillpointSettings.MAX_FLOATING_TIMER_OPACITY
                    )
                    opacityDraft = snapped
                    pendingOpacityCommit = snapped
                    isDraggingOpacity = false
                    onOpacityChange(snapped)
                },
                valueRange = StillpointSettings.MIN_FLOATING_TIMER_OPACITY..StillpointSettings.MAX_FLOATING_TIMER_OPACITY,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_overlay_opacity_slider")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${(StillpointSettings.MIN_FLOATING_TIMER_OPACITY * 100).roundToInt()}% – ${(StillpointSettings.MAX_FLOATING_TIMER_OPACITY * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                StillpointTextButton(
                    onClick = {
                        isDraggingOpacity = false
                        pendingOpacityCommit = StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY
                        opacityDraft = StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY
                        onOpacityChange(StillpointSettings.DEFAULT_FLOATING_TIMER_OPACITY)
                    },
                    modifier = Modifier.testTag("settings_overlay_opacity_reset")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset ($defaultOpacityPercent%)", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
