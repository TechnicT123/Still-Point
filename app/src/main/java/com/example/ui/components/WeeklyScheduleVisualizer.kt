package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ScheduleRuleMode
import com.example.data.local.ScheduleTimeRule
import com.example.data.system.DateUtils
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointSurfaceCard
import java.util.Calendar

private data class TimelineRun(
    val mode: ScheduleRuleMode,
    val startSlot: Int,
    val endSlot: Int, // exclusive, 1..96
    val dualGrayscaleAndFullBlock: Boolean = false
)

private fun extractDayRuns(daySlots: Array<DateUtils.WeeklyScheduleSlotState>): List<TimelineRun> {
    val runs = mutableListOf<TimelineRun>()
    var idx = 0
    while (idx < daySlots.size) {
        val current = daySlots[idx]
        val mode = current.primaryMode
        if (mode == null) {
            idx++
            continue
        }
        val dual = current.isGrayscaleAndFullBlock
        var end = idx + 1
        while (
            end < daySlots.size &&
            daySlots[end].primaryMode == mode &&
            daySlots[end].isGrayscaleAndFullBlock == dual
        ) {
            end++
        }
        runs += TimelineRun(
            mode = mode,
            startSlot = idx,
            endSlot = end,
            dualGrayscaleAndFullBlock = dual
        )
        idx = end
    }
    return runs
}

private fun formatDayRunsSummary(runs: List<TimelineRun>): String {
    if (runs.isEmpty()) return "Default behavior (no schedule rule)"
    return runs.joinToString(" • ") { run ->
        val startMin = run.startSlot * 15
        val endMin = run.endSlot * 15
        val range = if (run.startSlot == 0 && run.endSlot == 96) {
            "All day"
        } else {
            val endText = if (endMin >= 1440) "12:00 AM" else DateUtils.formatTimeOfDay(endMin)
            "${DateUtils.formatTimeOfDay(startMin)}–$endText"
        }
        val label = if (run.dualGrayscaleAndFullBlock) {
            "Grayscale + Full Block"
        } else {
            run.mode.shortLabel
        }
        "$label $range"
    }
}

/**
 * Interactive 7-day (Mon–Sun) x 24-hour visual timeline showing exactly when Limits Active,
 * Limits Disabled, Grayscale, and Full Block rules apply across the week, including overnight
 * wrap-around and dual-colored split bars (top half gray, bottom half red) whenever Grayscale
 * and Full Block are both active simultaneously.
 */
@Composable
fun WeeklyScheduleVisualizer(
    rules: List<ScheduleTimeRule>,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val grid = remember(rules) { DateUtils.buildWeeklyScheduleSlotGrid(rules) }
    val hasAnyDualGrayscaleAndFullBlock = remember(grid) {
        grid.any { dayRow -> dayRow.any { it.isGrayscaleAndFullBlock } }
    }
    val nowCal = remember { Calendar.getInstance() }
    val todayBit = remember(nowCal) { DateUtils.dayBitForCalendar(nowCal) }
    val nowFraction = remember(nowCal) {
        val mins = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        (mins / 1440f).coerceIn(0f, 1f)
    }
    var selectedDayBit by remember(todayBit) { mutableIntStateOf(todayBit) }

    val themeStyle = LocalStillpointThemeStyle.current
    val limitsActiveColor = MaterialTheme.colorScheme.primary
    val limitsDisabledColor = MaterialTheme.colorScheme.tertiary
    val fullBlockColor = MaterialTheme.colorScheme.error
    val grayscaleColor = MaterialTheme.colorScheme.outline
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(
        alpha = if (themeStyle.isDark) 0.55f else 0.72f
    )
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val nowMarkerColor = MaterialTheme.colorScheme.onSurface

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            if (!compact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weekly Schedule Visualizer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasAnyDualGrayscaleAndFullBlock) {
                                "Tap any day to inspect • Split Gray/Red bars show Grayscale + Full Block together"
                            } else {
                                "Tap any day to inspect • Full Block > Disabled > Grayscale > Limits"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val dayLabelWidth = if (compact) 34.dp else 46.dp

            // Hour ticks header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(dayLabelWidth))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("12a", "6a", "12p", "6p", "12a").forEach { tick ->
                        Text(
                            text = tick,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }

            // 7 Day rows (Mon=0 .. Sun=6)
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
                for (dayBit in 0..6) {
                    val isToday = dayBit == todayBit
                    val isSelected = !compact && dayBit == selectedDayBit
                    val dayRuns = remember(grid, dayBit) { extractDayRuns(grid[dayBit]) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (isSelected) {
                                    Modifier.background(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .then(
                                if (!compact) {
                                    Modifier
                                        .clickable { selectedDayBit = dayBit }
                                        .padding(vertical = 2.dp, horizontal = 2.dp)
                                        .testTag("weekly_visualizer_day_$dayBit")
                                } else {
                                    Modifier
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (compact) {
                                DateUtils.SHORT_DAY_NAMES[dayBit].take(2)
                            } else {
                                DateUtils.SHORT_DAY_NAMES[dayBit]
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.width(dayLabelWidth)
                        )

                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (compact) 11.dp else 18.dp)
                                .clip(RoundedCornerShape(if (compact) 4.dp else 7.dp))
                        ) {
                            val barHeight = size.height
                            val barWidth = size.width
                            val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

                            // Base empty timeline track
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset.Zero,
                                size = size,
                                cornerRadius = radius
                            )

                            // Subtle 6-hour interval dividers
                            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                                val x = barWidth * frac
                                drawLine(
                                    color = gridLineColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, barHeight),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Colored rule segments
                            val segRadius = CornerRadius(
                                (barHeight * 0.36f).coerceAtLeast(2f),
                                (barHeight * 0.36f).coerceAtLeast(2f)
                            )
                            dayRuns.forEach { run ->
                                val left = (run.startSlot / 96f) * barWidth
                                val right = (run.endSlot / 96f) * barWidth
                                val segWidth = (right - left).coerceAtLeast(2f)
                                if (run.dualGrayscaleAndFullBlock) {
                                    val halfHeight = barHeight / 2f
                                    val segPath = Path().apply {
                                        addRoundRect(
                                            RoundRect(
                                                rect = Rect(left, 0f, left + segWidth, barHeight),
                                                cornerRadius = segRadius
                                            )
                                        )
                                    }
                                    clipPath(segPath) {
                                        // Top half: Grayscale (gray)
                                        drawRect(
                                            color = grayscaleColor,
                                            topLeft = Offset(left, 0f),
                                            size = Size(segWidth, halfHeight)
                                        )
                                        // Lower half: Full Block (red)
                                        drawRect(
                                            color = fullBlockColor,
                                            topLeft = Offset(left, halfHeight),
                                            size = Size(segWidth, barHeight - halfHeight)
                                        )
                                        // Subtle crisp split hairline for instant readability
                                        drawLine(
                                            color = Color.White.copy(alpha = if (themeStyle.isDark) 0.28f else 0.45f),
                                            start = Offset(left, halfHeight),
                                            end = Offset(left + segWidth, halfHeight),
                                            strokeWidth = 0.75.dp.toPx()
                                        )
                                    }
                                } else {
                                    val fillColor = when (run.mode) {
                                        ScheduleRuleMode.LIMITS_ACTIVE -> limitsActiveColor
                                        ScheduleRuleMode.LIMITS_DISABLED -> limitsDisabledColor
                                        ScheduleRuleMode.FULL_BLOCK -> fullBlockColor
                                        ScheduleRuleMode.GRAYSCALE -> grayscaleColor
                                    }
                                    drawRoundRect(
                                        color = fillColor,
                                        topLeft = Offset(left, 0f),
                                        size = Size(segWidth, barHeight),
                                        cornerRadius = segRadius
                                    )
                                }
                                // Crisp Frutiger Aero top specular sheen along each segment
                                if (themeStyle.isSkeuomorphicAero && segWidth > 4f) {
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = if (themeStyle.isDark) 0.22f else 0.36f),
                                        topLeft = Offset(left + 1f, 1f),
                                        size = Size((segWidth - 2f).coerceAtLeast(1f), barHeight * 0.36f),
                                        cornerRadius = segRadius
                                    )
                                }
                            }

                            // Current-time marker on today's row
                            if (isToday) {
                                val nowX = (barWidth * nowFraction).coerceIn(1.5.dp.toPx(), barWidth - 1.5.dp.toPx())
                                drawLine(
                                    color = nowMarkerColor,
                                    start = Offset(nowX, 0f),
                                    end = Offset(nowX, barHeight),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                        }
                    }
                }
            }

            // Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VisualizerLegendDot(color = limitsActiveColor, label = "Limits Active")
                VisualizerLegendDot(color = limitsDisabledColor, label = "Limits Disabled")
                VisualizerLegendDot(color = fullBlockColor, label = "Full Block")
                VisualizerLegendDot(color = grayscaleColor, label = "Grayscale")
                if (hasAnyDualGrayscaleAndFullBlock) {
                    VisualizerSplitLegendDot(
                        topColor = grayscaleColor,
                        bottomColor = fullBlockColor,
                        label = "Grayscale + Full Block",
                        modifier = Modifier.testTag("weekly_visualizer_legend_dual")
                    )
                }
            }

            // Selected day detail readout (full interactive mode)
            if (!compact) {
                val selectedRuns = remember(grid, selectedDayBit) { extractDayRuns(grid[selectedDayBit]) }
                val dayLabel = DateUtils.SHORT_DAY_NAMES[selectedDayBit]
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$dayLabel: ${formatDayRunsSummary(selectedRuns)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("weekly_visualizer_selected_summary")
                    )
                }
            }
        }
    }

    if (compact) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp)
                )
                .testTag("weekly_schedule_visualizer_compact")
        ) {
            content()
        }
    } else {
        StillpointSurfaceCard(
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = modifier
                .fillMaxWidth()
                .testTag("weekly_schedule_visualizer")
        ) {
            content()
        }
    }
}

@Composable
private fun VisualizerLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VisualizerSplitLegendDot(
    topColor: Color,
    bottomColor: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
        ) {
            val halfH = size.height / 2f
            drawRect(
                color = topColor,
                topLeft = Offset.Zero,
                size = Size(size.width, halfH)
            )
            drawRect(
                color = bottomColor,
                topLeft = Offset(0f, halfH),
                size = Size(size.width, size.height - halfH)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
