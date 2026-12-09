package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.foundation.border
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.system.DateUtils
import com.example.data.system.InstalledAppsProvider
import com.example.service.LiveSessionState
import com.example.ui.theme.LocalStillpointThemeStyle
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointMotion
import com.example.ui.theme.StillpointProgressBar
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.TimerBadgeStyle

@Composable
fun AppIconBadge(
    packageName: String,
    appName: String,
    appsProvider: InstalledAppsProvider,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    // Keyed remember guarantees the previous slot's bitmap is NEVER retained when packageName changes
    // (e.g. switching days on the 7-day chart or re-ordering daily/weekly top app rows).
    var iconBitmap by remember(packageName, appsProvider) {
        mutableStateOf(appsProvider.getCachedAppIcon(packageName))
    }
    LaunchedEffect(packageName, appsProvider) {
        if (iconBitmap == null) {
            iconBitmap = appsProvider.loadAppIcon(packageName)
        }
    }
    val style = LocalStillpointThemeStyle.current
    val bitmap = iconBitmap
    val cornerRadius = (size.value * 0.34f).dp.coerceAtLeast(10.dp)
    val iconShape = RoundedCornerShape(cornerRadius)
    val aeroFrameModifier = if (style.isSkeuomorphicAero) {
        Modifier.border(
            width = 1.dp,
            color = if (style.isDark) Color(0x5584D2FF) else Color(0x99FFFFFF),
            shape = iconShape
        )
    } else {
        Modifier
    }

    val isYouTubeShorts = InstalledAppsProvider.isYouTubeShortsPackage(packageName)

    if (isYouTubeShorts) {
        Box(modifier = modifier.size(size)) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = appName,
                    modifier = Modifier
                        .size(size)
                        .clip(iconShape)
                        .then(aeroFrameModifier)
                )
            } else {
                Surface(
                    modifier = Modifier.size(size),
                    shape = iconShape,
                    color = Color(0xFFD91E18),
                    border = if (style.isSkeuomorphicAero) {
                        BorderStroke(1.dp, style.aeroBorderTop)
                    } else {
                        null
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = appName,
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.56f)
                        )
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFFD91E18),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.44f).dp.coerceAtLeast(16.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size((size.value * 0.28f).dp.coerceAtLeast(10.dp))
                    )
                }
            }
        }
    } else if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = appName,
            modifier = modifier
                .size(size)
                .clip(iconShape)
                .then(aeroFrameModifier)
        )
    } else {
        Surface(
            modifier = modifier.size(size),
            shape = iconShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = if (style.isSkeuomorphicAero) {
                BorderStroke(1.dp, style.aeroBorderTop)
            } else {
                null
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = appName,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(size * 0.54f)
                )
            }
        }
    }
}

@Composable
fun ActiveSessionBanner(
    session: LiveSessionState,
    onEndSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFinalThirty = session.remainingSeconds <= 30L
    val containerColor = if (isFinalThirty) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (isFinalThirty) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    val animatedProgress by animateFloatAsState(
        targetValue = session.progress.coerceIn(0f, 1f),
        animationSpec = StillpointMotion.spatialFast(),
        label = "active_session_progress"
    )

    StillpointSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_session_banner"),
        shape = RoundedCornerShape(28.dp),
        containerColor = containerColor,
        contentColor = contentColor
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(contentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Active timed session",
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (isFinalThirty) "Wrapping up session" else "Timed Session Active",
                            style = MaterialTheme.typography.labelMedium,
                            color = contentColor.copy(alpha = 0.85f)
                        )
                        Text(
                            text = session.appName,
                            style = MaterialTheme.typography.titleMedium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = contentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = DateUtils.formatCountdown(session.remainingSeconds),
                        style = TimerBadgeStyle,
                        color = contentColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            StillpointProgressBar(
                progress = animatedProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp),
                color = contentColor,
                trackColor = contentColor.copy(alpha = 0.18f)
            )

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val plannedMinutes = (session.totalSeconds / 60L).coerceAtLeast(1L)
                Text(
                    text = "${plannedMinutes}m budget • ends automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.82f)
                )
                StillpointButton(
                    onClick = onEndSession,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = contentColor,
                        contentColor = containerColor
                    ),
                    modifier = Modifier.testTag("end_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StopCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("End Now", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun StatPill(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val style = LocalStillpointThemeStyle.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
            alpha = if (style.isSkeuomorphicAero) 0.92f else 1f
        ),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (style.isSkeuomorphicAero) {
            BorderStroke(1.dp, style.aeroBorderTop)
        } else {
            null
        },
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
