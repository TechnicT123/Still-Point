package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.system.DateUtils
import com.example.service.LiveFocusModeState
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointOutlinedButton
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.TimerBadgeStyle
import com.example.ui.theme.aeroGlossSurface
import java.util.Locale

@Composable
fun ActiveFocusModeBanner(
    focusState: LiveFocusModeState,
    onRequestEndEarly: () -> Unit,
    onSkipBreak: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "focusPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotScale"
    )

    val isIndefiniteFixed = focusState.isIndefinite && !focusState.isPomodoro
    val timerDisplaySeconds = if (isIndefiniteFixed) focusState.elapsedSeconds else focusState.remainingSeconds
    val countdownText = remember(timerDisplaySeconds) {
        val hrs = timerDisplaySeconds / 3600L
        val mins = (timerDisplaySeconds % 3600L) / 60L
        val secs = timerDisplaySeconds % 60L
        if (hrs > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    val isBreak = focusState.isBreakPhase
    val bgColors = if (isBreak) {
        listOf(Color(0xFF3E2D16), Color(0xFF5D431E))
    } else {
        listOf(Color(0xFF103F34), Color(0xFF1E5D4E))
    }
    val accentDotColor = if (isBreak) Color(0xFFFFB591) else Color(0xFF7BE0C2)
    val subTextColor = if (isBreak) Color(0xFFF6DFCF) else Color(0xFFCDEEE3)
    val phaseTag = when {
        focusState.isPomodoro && focusState.isIndefinite && isBreak ->
            "BREAK • ROUND ${focusState.currentCycle} (∞)"
        focusState.isPomodoro && focusState.isIndefinite ->
            "WORK • ROUND ${focusState.currentCycle} (∞)"
        focusState.isPomodoro && isBreak ->
            "BREAK • ROUND ${focusState.currentCycle}/${focusState.totalCycles}"
        focusState.isPomodoro ->
            "WORK • ROUND ${focusState.currentCycle}/${focusState.totalCycles}"
        isIndefiniteFixed -> "INDEFINITE FOCUS"
        else -> "FOCUS ACTIVE"
    }

    val themeStyle = LocalStillpointThemeStyle.current
    val bannerShape = RoundedCornerShape(22.dp)
    val aeroBannerBase = if (isBreak) Color(0xFF8C5314) else Color(0xFF0E685C)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_focus_mode_banner"),
        shape = bannerShape,
        color = Color.Transparent
    ) {
        Box(
            modifier = if (themeStyle.isSkeuomorphicAero) {
                Modifier
                    .clip(bannerShape)
                    .aeroGlossSurface(
                        shape = bannerShape,
                        containerColor = aeroBannerBase,
                        isTonalOrOutlined = false,
                        isDark = themeStyle.isDark,
                        enabled = true
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            } else {
                Modifier
                    .background(
                        Brush.horizontalGradient(bgColors),
                        shape = bannerShape
                    )
                    .border(1.5.dp, accentDotColor, bannerShape)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            }
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentDotColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .scale(pulse)
                                    .clip(CircleShape)
                                    .background(accentDotColor)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = phaseTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentDotColor
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "• ${focusState.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = when {
                                    isIndefiniteFixed -> "$countdownText active"
                                    isBreak -> "$countdownText break"
                                    else -> "$countdownText remaining"
                                },
                                style = TimerBadgeStyle,
                                color = Color.White
                            )
                            Text(
                                text = when {
                                    isBreak -> "Apps & sites unlocked • Take a breather"
                                    isIndefiniteFixed -> "${focusState.blockedPackagesCount} apps & ${focusState.blockedDomainsCount} sites blocked • Until disabled"
                                    else -> "${focusState.blockedPackagesCount} apps & ${focusState.blockedDomainsCount} sites blocked"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = subTextColor
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isBreak) {
                            StillpointOutlinedButton(
                                onClick = onSkipBreak,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, accentDotColor),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = accentDotColor),
                                modifier = Modifier.testTag("skip_focus_break_button")
                            ) {
                                Text("Skip", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        StillpointOutlinedButton(
                            onClick = onRequestEndEarly,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xAAFFB591)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFB591)),
                            modifier = Modifier.testTag("end_focus_early_button")
                        ) {
                            Text(
                                text = if (focusState.isIndefinite) "Disable" else "End",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (!isIndefiniteFixed) {
                    val smoothProgress by animateFloatAsState(
                        targetValue = focusState.progress.coerceIn(0f, 1f),
                        animationSpec = StillpointMotion.spatialFast(),
                        label = "banner_focus_progress"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    StillpointProgressBar(
                        progress = smoothProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp),
                        color = accentDotColor,
                        trackColor = Color(0x33FFFFFF)
                    )
                }
            }
        }
    }
}

@Composable
fun BlocksPausedBanner(
    remainingSeconds: Long,
    onResumeNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val countdownText = remember(remainingSeconds) {
        val hrs = remainingSeconds / 3600L
        val mins = (remainingSeconds % 3600L) / 60L
        val secs = remainingSeconds % 60L
        if (hrs > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    StillpointSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("blocks_paused_banner"),
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ALL BLOCKS PAUSED • $countdownText",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = "Apps, websites, schedules & focus pauses are temporarily off",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            StillpointButton(
                onClick = onResumeNow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("banner_resume_blocks_button")
            ) {
                Text("Resume")
            }
        }
    }
}

@Composable
fun EndFocusConfirmationDialog(
    focusState: LiveFocusModeState,
    onDismiss: () -> Unit,
    onConfirmEnd: () -> Unit
) {
    val remMins = ((focusState.remainingSeconds + 59L) / 60L).toInt().coerceAtLeast(1)
    StillpointDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (focusState.isIndefinite) {
                    "Disable ${focusState.label}?"
                } else {
                    "End ${focusState.label} early?"
                },
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Text(
                text = if (focusState.isIndefinite && !focusState.isPomodoro) {
                    "${focusState.label} is running indefinitely until you disable it. Disabling now will immediately unblock your ${focusState.blockedPackagesCount} selected apps and ${focusState.blockedDomainsCount} websites."
                } else if (focusState.isIndefinite && focusState.isPomodoro) {
                    "You are on Round ${focusState.currentCycle} of an indefinite Pomodoro session. Disabling now will immediately unblock your ${focusState.blockedPackagesCount} selected apps and ${focusState.blockedDomainsCount} websites."
                } else {
                    "You still have ${DateUtils.formatMinutes(remMins)} left in your scheduled Focus Mode. Ending early will immediately unblock your ${focusState.blockedPackagesCount} selected apps and ${focusState.blockedDomainsCount} websites."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            StillpointButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("keep_focusing_button")
            ) {
                Text("Keep Focusing")
            }
        },
        dismissButton = {
            StillpointTextButton(
                onClick = onConfirmEnd,
                modifier = Modifier.testTag("confirm_end_focus_button")
            ) {
                Text(
                    text = if (focusState.isIndefinite) "Yes, Disable Focus" else "Yes, End Focus Mode",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    )
}
