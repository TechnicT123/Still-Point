package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.system.DateUtils
import com.example.data.system.DayReportPoint
import com.example.ui.theme.StillpointMotion

@Composable
fun WeeklyBarChart(
    days: List<DayReportPoint>,
    dailyGoalMinutes: Int,
    selectedIndex: Int,
    onSelectDay: (Int) -> Unit,
    primaryColor: Color,
    overGoalColor: Color,
    trackColor: Color,
    goalLineColor: Color,
    modifier: Modifier = Modifier,
    chartHeightDp: Dp = 148.dp,
    todayIndex: Int = days.lastIndex
) {
    val maxVal = maxOf(
        dailyGoalMinutes,
        days.maxOfOrNull { it.totalMinutes } ?: 60,
        30
    ).toFloat()

    // Spring-animated bar ratios for Material 3 Expressive tactile feel
    val animatedRatios = days.map { day ->
        val target = (day.totalMinutes / maxVal).coerceIn(0f, 1f)
        val animated by animateFloatAsState(
            targetValue = target,
            animationSpec = StillpointMotion.spatialExpressive(),
            label = "barRatio_${day.dateKey}"
        )
        animated
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeightDp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barCount = days.size.coerceAtLeast(1)
                val slotWidth = size.width / barCount
                val barWidth = (slotWidth * 0.48f).coerceAtMost(32.dp.toPx())
                val topReserve = 14.dp.toPx()
                val chartHeight = (size.height - topReserve - 4.dp.toPx()).coerceAtLeast(24.dp.toPx())
                val bottomY = topReserve + chartHeight

                // Soft pill backdrop behind the currently inspected day
                if (selectedIndex in days.indices) {
                    val haloWidth = (barWidth + 12.dp.toPx()).coerceAtMost(slotWidth - 2.dp.toPx())
                    val haloLeft = selectedIndex * slotWidth + (slotWidth - haloWidth) / 2f
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.11f),
                        topLeft = Offset(haloLeft.coerceAtLeast(0f), topReserve - 4.dp.toPx()),
                        size = Size(haloWidth, chartHeight + 8.dp.toPx()),
                        cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                    )
                }

                // Dashed goal line across chart
                val goalY = bottomY - chartHeight * (dailyGoalMinutes / maxVal).coerceIn(0f, 1f)
                drawLine(
                    color = goalLineColor.copy(alpha = 0.48f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )

                days.forEachIndexed { idx, day ->
                    val isSelected = idx == selectedIndex
                    val isToday = idx == todayIndex
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val centerX = left + barWidth / 2f
                    val pillCorner = CornerRadius(barWidth / 2f, barWidth / 2f)

                    // Expressive marker dot above Today's column so Today is always unmistakable
                    if (isToday) {
                        drawCircle(
                            color = primaryColor,
                            radius = 3.5.dp.toPx(),
                            center = Offset(centerX, 5.dp.toPx())
                        )
                    }

                    // Capsule background track
                    drawRoundRect(
                        color = when {
                            isSelected -> trackColor.copy(alpha = 0.78f)
                            isToday -> primaryColor.copy(alpha = 0.14f)
                            else -> trackColor.copy(alpha = 0.46f)
                        },
                        topLeft = Offset(left, topReserve),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = pillCorner
                    )

                    // Subtle ring outline on Today's track when inspecting a different day
                    if (isToday && !isSelected) {
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.45f),
                            topLeft = Offset(left, topReserve),
                            size = Size(barWidth, chartHeight),
                            cornerRadius = pillCorner,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }

                    val ratio = animatedRatios.getOrElse(idx) { 0f }
                    val minVisibleHeight = if (day.totalMinutes > 0) 8.dp.toPx() else 0f
                    val barHeight = (chartHeight * ratio).coerceAtLeast(minVisibleHeight)
                    if (barHeight > 0f) {
                        val barColor = when {
                            day.totalMinutes > dailyGoalMinutes && isSelected -> overGoalColor
                            day.totalMinutes > dailyGoalMinutes -> overGoalColor.copy(alpha = 0.62f)
                            isSelected -> primaryColor
                            isToday -> primaryColor.copy(alpha = 0.78f)
                            else -> primaryColor.copy(alpha = 0.44f)
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, bottomY - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = pillCorner
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxSize()) {
                days.forEachIndexed { idx, day ->
                    val isToday = idx == todayIndex
                    val friendly = if (isToday) "Today" else DateUtils.friendlyDateLabel(day.dateKey)
                    val desc = "$friendly, ${DateUtils.formatMinutes(day.totalMinutes)}"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .testTag("weekly_bar_day_$idx")
                            .semantics { contentDescription = desc }
                            .clickable { onSelectDay(idx) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEachIndexed { idx, day ->
                val isSelected = idx == selectedIndex
                val isToday = idx == todayIndex
                val labelText = if (isToday) "Today" else day.dayLabel.take(3)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .testTag("weekly_bar_label_$idx")
                        .clickable { onSelectDay(idx) }
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isSelected && isToday -> {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("weekly_bar_today_badge")
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                        isToday -> {
                            // Today stays clearly labeled with a bordered pill even when viewing another day
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.testTag("weekly_bar_today_badge")
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        isSelected -> {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
