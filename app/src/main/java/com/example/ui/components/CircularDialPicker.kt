package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.ui.theme.ClockDialReadoutStyle
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.RubikFontFamily
import com.example.ui.theme.StillpointButton
import com.example.ui.theme.StillpointDialog
import com.example.ui.theme.StillpointFilterChip
import com.example.ui.theme.StillpointIconButton
import com.example.ui.theme.StillpointSurfaceCard
import com.example.ui.theme.StillpointTextButton
import com.example.ui.theme.StillpointTonalIconButton
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class DialPickerConfig(
    val title: String,
    val subtitle: String,
    val initialValue: Int,
    val minValue: Int = 0,
    val maxValue: Int = 240,
    val step: Int = 1,
    val dialCycleUnits: Int = 60,
    val unitSuffix: String = "min",
    val zeroLabel: String = "Unlimited",
    val quickPresets: List<Int> = emptyList(),
    val valueFormatter: (Int) -> String,
    val tickLabelFormatter: (Int) -> String = { it.toString() }
)

/**
 * Material 3 Expressive metric selector button that opens the circular dial & exact-entry picker.
 */
@Composable
fun DialMetricButton(
    label: String,
    valueText: String,
    supportingText: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StillpointSurfaceCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = if (enabled) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        onClick = if (enabled) onClick else null,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (supportingText != null) {
                    Text(
                        text = supportingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = ManropeFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/**
 * Google Clock–inspired circular radial dial dialog with:
 * - Clean Rubik/Manrope tabular numerals
 * - 1-unit granular clockwise drag & fine steppers
 * - Direct numeric keyboard input (type exact minutes/seconds/opens anytime)
 */
@Composable
fun CircularDialPickerDialog(
    config: DialPickerConfig,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    topContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var rawUnits by remember(config.initialValue) {
        mutableFloatStateOf(config.initialValue.coerceIn(config.minValue, config.maxValue).toFloat())
    }
    var snappedValue by remember(config.initialValue) {
        mutableIntStateOf(
            snapValue(config.initialValue, config.minValue, config.maxValue, config.step)
        )
    }
    var showTypeInput by remember { mutableStateOf(false) }
    var typedText by remember(config.initialValue) {
        mutableStateOf(snappedValue.toString())
    }

    fun applySnapped(next: Int, syncTyped: Boolean = true) {
        val clamped = snapValue(next, config.minValue, config.maxValue, config.step)
        rawUnits = clamped.toFloat()
        if (clamped != snappedValue) {
            snappedValue = clamped
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (syncTyped) {
            typedText = clamped.toString()
        }
    }

    fun updateFromDialUnits(newRaw: Float) {
        val clamped = newRaw.coerceIn(config.minValue.toFloat(), config.maxValue.toFloat())
        rawUnits = clamped
        val nextSnapped = snapValue(clamped.roundToInt(), config.minValue, config.maxValue, config.step)
        if (nextSnapped != snappedValue) {
            snappedValue = nextSnapped
            typedText = nextSnapped.toString()
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    StillpointDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(config.title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = config.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StillpointIconButton(
                    onClick = { showTypeInput = !showTypeInput },
                    modifier = Modifier.testTag("dial_toggle_input_button")
                ) {
                    Icon(
                        imageVector = if (showTypeInput) Icons.Rounded.Dialpad else Icons.Rounded.Keyboard,
                        contentDescription = if (showTypeInput) "Hide keyboard entry" else "Type exact number",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                topContent?.invoke()

                // Clean tabular numeric readout card + steppers (tapping center opens keyboard input)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StillpointTonalIconButton(
                            onClick = { applySnapped(snappedValue - config.step) },
                            enabled = snappedValue > config.minValue,
                            modifier = Modifier.testTag("dial_decrement_button")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                        }

                        val readoutText = if (snappedValue == 0 && config.minValue == 0) {
                            config.zeroLabel
                        } else {
                            config.valueFormatter(snappedValue)
                        }
                        val readoutStyle = when {
                            readoutText.length >= 15 -> ClockDialReadoutStyle.copy(
                                fontSize = 17.sp,
                                lineHeight = 22.sp
                            )
                            readoutText.length >= 11 -> ClockDialReadoutStyle.copy(
                                fontSize = 20.sp,
                                lineHeight = 26.sp
                            )
                            readoutText.length >= 8 -> ClockDialReadoutStyle.copy(
                                fontSize = 25.sp,
                                lineHeight = 30.sp
                            )
                            else -> ClockDialReadoutStyle
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showTypeInput = !showTypeInput }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = readoutText,
                                style = readoutStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("dial_readout_text")
                            )
                            Text(
                                text = if (showTypeInput) "Typing mode • Tap to close" else "Tap numbers to type",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        StillpointTonalIconButton(
                            onClick = { applySnapped(snappedValue + config.step) },
                            enabled = snappedValue < config.maxValue,
                            modifier = Modifier.testTag("dial_increment_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase")
                        }
                    }
                }

                // Direct numeric keyboard entry (synced live with the circular dial)
                AnimatedVisibility(visible = showTypeInput) {
                    OutlinedTextField(
                        value = typedText,
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }.take(4)
                            typedText = digitsOnly
                            digitsOnly.toIntOrNull()?.let { parsed ->
                                val clamped = parsed.coerceIn(config.minValue, config.maxValue)
                                rawUnits = clamped.toFloat()
                                snappedValue = clamped
                            }
                        },
                        label = {
                            Text("Type ${config.unitSuffix} (${config.minValue}–${config.maxValue})")
                        },
                        suffix = { Text(config.unitSuffix, style = MaterialTheme.typography.labelMedium) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = RubikFontFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val finalVal = typedText.toIntOrNull()?.coerceIn(config.minValue, config.maxValue)
                                    ?: snappedValue
                                applySnapped(finalVal, syncTyped = true)
                                showTypeInput = false
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dial_numeric_input")
                    )
                }

                // Circular Google Clock-style dial face with minor ticks + Rubik numerals
                ClockDialCanvas(
                    currentValue = snappedValue,
                    rawUnits = rawUnits,
                    minValue = config.minValue,
                    maxValue = config.maxValue,
                    step = config.step,
                    dialCycleUnits = config.dialCycleUnits,
                    tickLabelFormatter = config.tickLabelFormatter,
                    onUnitsChanged = { updateFromDialUnits(it) },
                    modifier = Modifier
                        .size(230.dp)
                        .testTag("circular_dial_canvas")
                )

                // Single No-Limit / Off chip when minValue == 0 (no cluttered preset time buttons)
                if (config.minValue == 0) {
                    StillpointFilterChip(
                        selected = snappedValue == 0,
                        onClick = { applySnapped(0) },
                        label = {
                            Text(
                                text = config.zeroLabel,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("dial_unlimited_chip")
                    )
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = {
                    val committed = typedText.toIntOrNull()?.coerceIn(config.minValue, config.maxValue)
                        ?: snappedValue
                    onConfirm(snapValue(committed, config.minValue, config.maxValue, config.step))
                },
                shape = CircleShape,
                modifier = Modifier.testTag("dial_confirm_button")
            ) {
                Text("Set")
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
private fun ClockDialCanvas(
    currentValue: Int,
    rawUnits: Float,
    minValue: Int,
    maxValue: Int,
    step: Int,
    dialCycleUnits: Int,
    tickLabelFormatter: (Int) -> String,
    onUnitsChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dialTypeface = remember(context) {
        try {
            ResourcesCompat.getFont(context, R.font.rubik) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
    }

    val faceColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val textColor = MaterialTheme.colorScheme.onSurface
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    var lastDragAngle by remember { mutableFloatStateOf(0f) }
    var liveRawUnits by remember(rawUnits) { mutableFloatStateOf(rawUnits) }
    val latestCurrentValue by rememberUpdatedState(currentValue)
    val latestOnUnitsChanged by rememberUpdatedState(onUnitsChanged)

    Box(
        modifier = modifier
            .pointerInput(dialCycleUnits, minValue, maxValue, step) {
                detectTapGestures { tapOffset ->
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val angleDeg = pointToClockwiseDegrees(tapOffset, center)
                    val snapped = resolveClockTapValue(
                        angleDeg = angleDeg,
                        currentValue = latestCurrentValue,
                        minValue = minValue,
                        maxValue = maxValue,
                        step = step,
                        dialCycleUnits = dialCycleUnits
                    )
                    liveRawUnits = snapped.toFloat()
                    latestOnUnitsChanged(snapped.toFloat())
                }
            }
            .pointerInput(dialCycleUnits, minValue, maxValue, step) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        lastDragAngle = pointToClockwiseDegrees(startOffset, center)
                        liveRawUnits = latestCurrentValue.toFloat()
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val newAngle = pointToClockwiseDegrees(change.position, center)
                        var deltaDeg = newAngle - lastDragAngle
                        if (deltaDeg > 180f) deltaDeg -= 360f
                        if (deltaDeg < -180f) deltaDeg += 360f
                        lastDragAngle = newAngle

                        val deltaUnits = (deltaDeg / 360f) * dialCycleUnits.coerceAtLeast(1)
                        liveRawUnits = (liveRawUnits + deltaUnits)
                            .coerceIn(minValue.toFloat(), maxValue.toFloat())
                        latestOnUnitsChanged(liveRawUnits)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (size.minDimension / 2f) - 4.dp.toPx()
            val dialRadius = outerRadius - 10.dp.toPx()
            val tickOuterRadius = dialRadius - 5.dp.toPx()
            val tickInnerRadius = dialRadius - 9.dp.toPx()
            val labelRadius = dialRadius - 27.dp.toPx()

            // Outer progress ring showing overall position across [minValue..maxValue]
            val overallRatio = if (maxValue > minValue) {
                ((currentValue - minValue).toFloat() / (maxValue - minValue)).coerceIn(0f, 1f)
            } else 0f
            drawArc(
                color = faceColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f),
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            )
            if (overallRatio > 0f) {
                drawArc(
                    color = tertiaryColor,
                    startAngle = -90f,
                    sweepAngle = 360f * overallRatio,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                    size = Size(outerRadius * 2f, outerRadius * 2f),
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Clock face circle
            drawCircle(
                color = faceColor,
                radius = dialRadius,
                center = center
            )

            // Fine granular tick marks around the perimeter (60 ticks when cycle allows, else cycle count)
            val minorTickCount = if (dialCycleUnits >= 30) 60 else dialCycleUnits.coerceIn(12, 60)
            for (t in 0 until minorTickCount) {
                val isMajor = (t % (minorTickCount / 12).coerceAtLeast(1)) == 0
                val deg = (t.toFloat() / minorTickCount) * 360f
                val rad = ((deg - 90f) * PI / 180.0)
                val rIn = if (isMajor) tickInnerRadius - 2.dp.toPx() else tickInnerRadius
                drawLine(
                    color = subtleTextColor.copy(alpha = if (isMajor) 0.45f else 0.18f),
                    start = Offset(
                        x = center.x + (rIn * cos(rad)).toFloat(),
                        y = center.y + (rIn * sin(rad)).toFloat()
                    ),
                    end = Offset(
                        x = center.x + (tickOuterRadius * cos(rad)).toFloat(),
                        y = center.y + (tickOuterRadius * sin(rad)).toFloat()
                    ),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Current angle within lap
            val cycle = dialCycleUnits.coerceAtLeast(1)
            val modUnits = currentValue % cycle
            val activeDeg = if (currentValue > 0 && modUnits == 0) 360f else (modUnits.toFloat() / cycle) * 360f
            val activeRad = ((activeDeg - 90f) * PI / 180.0)
            val knobCenter = Offset(
                x = center.x + (labelRadius * cos(activeRad)).toFloat(),
                y = center.y + (labelRadius * sin(activeRad)).toFloat()
            )

            // Selector needle & knob
            drawCircle(
                color = primaryColor,
                radius = 4.dp.toPx(),
                center = center
            )
            if (currentValue > 0 || minValue > 0) {
                drawLine(
                    color = primaryColor,
                    start = center,
                    end = knobCenter,
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = primaryColor,
                    radius = 18.dp.toPx(),
                    center = knobCenter
                )
            }

            // 12 radial numbers in Rubik
            val textPaint = Paint().apply {
                isAntiAlias = true
                textAlign = Paint.Align.CENTER
                textSize = 13.dp.toPx()
                typeface = Typeface.create(dialTypeface, Typeface.BOLD)
            }

            for (i in 0 until 12) {
                val deg = i * 30f
                val rad = ((deg - 90f) * PI / 180.0)
                val pos = Offset(
                    x = center.x + (labelRadius * cos(rad)).toFloat(),
                    y = center.y + (labelRadius * sin(rad)).toFloat()
                )
                val lapBase = (currentValue / cycle) * cycle
                val tickVal = if (i == 0 && currentValue >= cycle) {
                    lapBase
                } else {
                    lapBase + ((i * cycle) / 12)
                }
                val normActive = ((activeDeg % 360f) + 360f) % 360f
                val angDist = minOf(
                    kotlin.math.abs(normActive - deg),
                    360f - kotlin.math.abs(normActive - deg)
                )
                val isSelectedTick = (currentValue > 0 || minValue > 0) && angDist < 11f

                textPaint.color = when {
                    isSelectedTick -> onPrimaryColor.toArgb()
                    tickVal <= maxValue -> textColor.toArgb()
                    else -> subtleTextColor.copy(alpha = 0.42f).toArgb()
                }
                val baselineY = pos.y - ((textPaint.descent() + textPaint.ascent()) / 2f)
                drawContext.canvas.nativeCanvas.drawText(
                    tickLabelFormatter(tickVal),
                    pos.x,
                    baselineY,
                    textPaint
                )
            }
        }
    }
}

private fun pointToClockwiseDegrees(point: Offset, center: Offset): Float {
    val dx = point.x - center.x
    val dy = point.y - center.y
    val rad = atan2(dy.toDouble(), dx.toDouble())
    val degFromTop = (Math.toDegrees(rad) + 90.0).toFloat()
    return ((degFromTop % 360f) + 360f) % 360f
}

internal fun resolveClockTapValue(
    angleDeg: Float,
    currentValue: Int,
    minValue: Int,
    maxValue: Int,
    step: Int,
    dialCycleUnits: Int
): Int {
    val cycle = dialCycleUnits.coerceAtLeast(1)
    val currentLap = (currentValue / cycle).coerceAtLeast(0)
    val unitsInLap = ((angleDeg / 360f) * cycle).roundToInt() % cycle
    val candidate = if (unitsInLap == 0) {
        if (currentLap >= 1) {
            currentLap * cycle
        } else if (minValue > 0 && angleDeg > 180f) {
            cycle
        } else {
            minValue
        }
    } else {
        currentLap * cycle + unitsInLap
    }
    return snapValue(candidate, minValue, maxValue, step)
}

private fun snapValue(value: Int, minValue: Int, maxValue: Int, step: Int): Int {
    val safeStep = step.coerceAtLeast(1)
    val snapped = ((value.toFloat() / safeStep).roundToInt()) * safeStep
    return snapped.coerceIn(minValue, maxValue)
}
