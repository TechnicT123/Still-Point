package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private data class ResolvedCornerRadii(
    val topStart: Float,
    val topEnd: Float,
    val bottomEnd: Float,
    val bottomStart: Float
)

private fun resolveCornerRadii(shape: Shape, size: Size, density: Density): ResolvedCornerRadii {
    val maxRadius = (minOf(size.width, size.height) / 2f).coerceAtLeast(0f)
    return if (shape is CornerBasedShape) {
        ResolvedCornerRadii(
            topStart = shape.topStart.toPx(size, density).coerceIn(0f, maxRadius),
            topEnd = shape.topEnd.toPx(size, density).coerceIn(0f, maxRadius),
            bottomEnd = shape.bottomEnd.toPx(size, density).coerceIn(0f, maxRadius),
            bottomStart = shape.bottomStart.toPx(size, density).coerceIn(0f, maxRadius)
        )
    } else {
        ResolvedCornerRadii(0f, 0f, 0f, 0f)
    }
}

private fun buildInsetRoundRectPath(
    size: Size,
    radii: ResolvedCornerRadii,
    insetPx: Float
): Path {
    val left = insetPx
    val top = insetPx
    val right = (size.width - insetPx).coerceAtLeast(left)
    val bottom = (size.height - insetPx).coerceAtLeast(top)
    val maxInner = (minOf(right - left, bottom - top) / 2f).coerceAtLeast(0f)
    val tl = (radii.topStart - insetPx).coerceIn(0f, maxInner)
    val tr = (radii.topEnd - insetPx).coerceIn(0f, maxInner)
    val br = (radii.bottomEnd - insetPx).coerceIn(0f, maxInner)
    val bl = (radii.bottomStart - insetPx).coerceIn(0f, maxInner)
    return Path().apply {
        addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                topLeftCornerRadius = CornerRadius(tl, tl),
                topRightCornerRadius = CornerRadius(tr, tr),
                bottomRightCornerRadius = CornerRadius(br, br),
                bottomLeftCornerRadius = CornerRadius(bl, bl)
            )
        )
    }
}

/**
 * Builds an upper specular gloss dome Path that hugs the exact curved top corners of ANY
 * rounded card or pill button concentrically (zero overhanging edges or flat corner mismatches).
 */
private fun buildCurvedGlossDomePath(
    size: Size,
    radii: ResolvedCornerRadii,
    insetPx: Float,
    glossHeightPx: Float,
    bottomArchPx: Float
): Path {
    val left = insetPx
    val top = insetPx
    val right = (size.width - insetPx).coerceAtLeast(left + 1f)
    val innerWidth = (right - left).coerceAtLeast(1f)
    val bottom = (top + glossHeightPx).coerceAtMost((size.height - insetPx).coerceAtLeast(top + 1f))
    val actualHeight = (bottom - top).coerceAtLeast(1f)

    // Keep top corner arcs concentric with the outer shape while never exceeding available gloss height
    val maxArc = minOf(innerWidth / 2f, actualHeight)
    val tl = (radii.topStart - insetPx).coerceIn(0f, maxArc)
    val tr = (radii.topEnd - insetPx).coerceIn(0f, maxArc)
    val sideBottomY = (bottom - bottomArchPx).coerceAtLeast(top + maxOf(tl, tr))

    return Path().apply {
        moveTo(left, top + tl)
        if (tl > 0.5f) {
            arcTo(
                rect = Rect(left, top, left + tl * 2f, top + tl * 2f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
        } else {
            lineTo(left, top)
        }
        lineTo(right - tr, top)
        if (tr > 0.5f) {
            arcTo(
                rect = Rect(right - tr * 2f, top, right, top + tr * 2f),
                startAngleDegrees = 270f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
        } else {
            lineTo(right, top)
        }
        lineTo(right, sideBottomY)
        if (bottomArchPx > 0.5f) {
            quadraticTo(
                x1 = (left + right) / 2f,
                y1 = (bottom + bottomArchPx).coerceAtMost(size.height * 0.62f),
                x2 = left,
                y2 = sideBottomY
            )
        } else {
            lineTo(left, sideBottomY)
        }
        close()
    }
}

private fun DrawScope.drawAeroBubble(
    center: Offset,
    radius: Float,
    fillBrush: Brush,
    rimColor: Color,
    specularColor: Color,
    causticColor: Color
) {
    drawCircle(brush = fillBrush, radius = radius, center = center)
    // Soft iridescent lower-right caustic bounce inside the bubble
    drawCircle(
        color = causticColor,
        radius = (radius * 0.34f).coerceAtLeast(2f),
        center = Offset(center.x + radius * 0.26f, center.y + radius * 0.28f)
    )
    drawCircle(
        color = rimColor,
        radius = radius,
        center = center,
        style = Stroke(width = 1.25.dp.toPx())
    )
    // Crisp glossy double-sparkle reflection in upper-left of the bubble
    drawCircle(
        color = specularColor,
        radius = (radius * 0.23f).coerceAtLeast(2f),
        center = Offset(center.x - radius * 0.34f, center.y - radius * 0.34f)
    )
    drawCircle(
        color = specularColor.copy(alpha = specularColor.alpha * 0.72f),
        radius = (radius * 0.10f).coerceAtLeast(1.2f),
        center = Offset(center.x - radius * 0.10f, center.y - radius * 0.49f)
    )
}

/**
 * Resolves a guaranteed high-contrast content color for any [containerColor], including
 * alpha-modified or custom-blended surfaces where Material 3's exact-equality `contentColorFor`
 * would otherwise return [Color.Unspecified] and fall back to black.
 */
@Composable
fun resolveContentColorFor(containerColor: Color): Color {
    val scheme = MaterialTheme.colorScheme
    val exact = scheme.contentColorFor(containerColor)
    if (exact != Color.Unspecified) return exact

    val opaque = containerColor.copy(alpha = 1f)
    val opaqueMatch = scheme.contentColorFor(opaque)
    if (opaqueMatch != Color.Unspecified) return opaqueMatch

    val effectiveBg = if (containerColor.alpha < 1f) {
        containerColor.compositeOver(scheme.background)
    } else {
        containerColor
    }
    return pickBestContrastColor(
        background = effectiveBg,
        darkInk = Color(0xFF0D2233),
        lightInk = Color(0xFFF0F8FF)
    )
}

/**
 * Full-bleed app backdrop.
 * - System theme: crisp Material 3 background with guaranteed [onBackground] content color.
 * - Frutiger Aero theme: playful, relaxing sunlit sky-to-aqua-meadow atmosphere with scroll-reactive
 *   multi-depth parallax waves & sun glow, plus optional gently floating translucent soap bubbles.
 *   All geometry and brushes are cached in [drawWithCache] and animated strictly inside [onDrawBehind]
 *   so scrolling and bubble motion trigger zero recompositions.
 */
@Composable
fun StillpointAppBackdrop(
    modifier: Modifier = Modifier,
    enableScrollParallax: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    val speedMultiplier = LocalAnimationSpeedMultiplier.current
    val bgColor = MaterialTheme.colorScheme.background
    val onBgColor = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    // Cumulative vertical scroll offset captured from any scrollable child via NestedScrollConnection.
    val parallaxScrollPx = remember { mutableFloatStateOf(0f) }
    val bubbleClockSec = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(style.isSkeuomorphicAero, style.aeroAnimatedBubbles, speedMultiplier) {
        if (!style.isSkeuomorphicAero || !style.aeroAnimatedBubbles) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    bubbleClockSec.floatValue += dtSec * speedMultiplier
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val parallaxConnection = remember(style.isSkeuomorphicAero, enableScrollParallax) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (style.isSkeuomorphicAero && enableScrollParallax && consumed.y != 0f) {
                    parallaxScrollPx.floatValue = (parallaxScrollPx.floatValue - consumed.y)
                        .coerceIn(-40_000f, 40_000f)
                }
                return Offset.Zero
            }
        }
    }

    val aeroBackdropModifier = if (style.isSkeuomorphicAero) {
        Modifier
            .then(if (enableScrollParallax) Modifier.nestedScroll(parallaxConnection) else Modifier)
            .drawWithCache {
                val baseGradient = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to style.aeroBackdropTop,
                        0.48f to style.aeroBackdropMid,
                        1.0f to style.aeroBackdropBottom
                    )
                )

                data class BubbleSpec(
                    val baseX: Float,
                    val baseY: Float,
                    val radius: Float,
                    val parallaxDepth: Float,
                    val riseSpeedPxPerSec: Float,
                    val swayAmpPx: Float,
                    val swayFreq: Float,
                    val phase: Float,
                    val brush: Brush
                )

                data class BubbleSeed(
                    val xFrac: Float,
                    val yFrac: Float,
                    val radiusFrac: Float,
                    val minR: Float,
                    val maxR: Float,
                    val parallaxDepth: Float,
                    val riseSpeed: Float,
                    val swayAmp: Float,
                    val swayFreq: Float,
                    val phase: Float,
                    val accent: Color
                )

                val bubbleSeeds = listOf(
                    BubbleSeed(0.86f, 0.11f, 0.145f, 26f, 86f, 0.34f, 19f, 14f, 0.42f, 0.2f, primary),
                    BubbleSeed(0.71f, 0.21f, 0.062f, 13f, 38f, 0.22f, 27f, 10f, 0.62f, 1.4f, tertiary),
                    BubbleSeed(0.14f, 0.27f, 0.105f, 20f, 60f, 0.28f, 22f, 13f, 0.50f, 2.3f, secondary),
                    BubbleSeed(0.32f, 0.16f, 0.036f, 8f, 22f, 0.18f, 32f, 9f, 0.72f, 0.8f, tertiary),
                    BubbleSeed(0.52f, 0.46f, 0.055f, 11f, 34f, 0.19f, 29f, 11f, 0.58f, 3.6f, primary),
                    BubbleSeed(0.90f, 0.62f, 0.125f, 22f, 72f, 0.38f, 17f, 15f, 0.38f, 4.5f, tertiary),
                    BubbleSeed(0.64f, 0.71f, 0.040f, 9f, 24f, 0.21f, 31f, 8f, 0.68f, 2.1f, secondary),
                    BubbleSeed(0.18f, 0.80f, 0.165f, 28f, 92f, 0.44f, 15f, 16f, 0.34f, 0.9f, primary),
                    BubbleSeed(0.35f, 0.89f, 0.055f, 12f, 32f, 0.24f, 25f, 9f, 0.66f, 5.1f, secondary),
                    BubbleSeed(0.78f, 0.92f, 0.08f, 16f, 48f, 0.30f, 21f, 12f, 0.48f, 2.9f, secondary)
                )

                val bubbles = bubbleSeeds.map { s ->
                    val r = (size.width * s.radiusFrac).coerceIn(s.minR, s.maxR)
                    val originFillBrush = Brush.radialGradient(
                        colors = if (style.isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.07f),
                                s.accent.copy(alpha = 0.14f),
                                s.accent.copy(alpha = 0.25f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.38f),
                                s.accent.copy(alpha = 0.13f),
                                Color.White.copy(alpha = 0.56f)
                            )
                        },
                        center = Offset(-r * 0.22f, -r * 0.22f),
                        radius = r.coerceAtLeast(1f)
                    )
                    BubbleSpec(
                        baseX = size.width * s.xFrac,
                        baseY = size.height * s.yFrac,
                        radius = r,
                        parallaxDepth = s.parallaxDepth,
                        riseSpeedPxPerSec = s.riseSpeed,
                        swayAmpPx = s.swayAmp,
                        swayFreq = s.swayFreq,
                        phase = s.phase,
                        brush = originFillBrush
                    )
                }

                // Oversized wave ribbons so smooth scroll parallax never exposes hard top/bottom seams
                val padX = size.width * 0.18f
                val padY = size.height * 0.14f

                val lowerWavePath = Path().apply {
                    moveTo(-padX, size.height * 0.75f)
                    cubicTo(
                        size.width * 0.26f, size.height * 0.65f,
                        size.width * 0.68f, size.height * 0.85f,
                        size.width + padX, size.height * 0.70f
                    )
                    lineTo(size.width + padX, size.height + padY)
                    lineTo(-padX, size.height + padY)
                    close()
                }
                val lowerWaveBrush = Brush.linearGradient(
                    colors = if (style.isDark) {
                        listOf(
                            primary.copy(alpha = 0.15f),
                            secondary.copy(alpha = 0.18f),
                            tertiary.copy(alpha = 0.12f)
                        )
                    } else {
                        listOf(
                            primary.copy(alpha = 0.13f),
                            secondary.copy(alpha = 0.18f),
                            tertiary.copy(alpha = 0.14f)
                        )
                    },
                    start = Offset(0f, size.height * 0.68f),
                    end = Offset(size.width, size.height)
                )

                val upperRibbonPath = Path().apply {
                    moveTo(-padX, size.height * 0.24f)
                    cubicTo(
                        size.width * 0.30f, size.height * 0.08f,
                        size.width * 0.66f, size.height * 0.28f,
                        size.width + padX, size.height * 0.13f
                    )
                    lineTo(size.width + padX, -padY)
                    lineTo(-padX, -padY)
                    close()
                }
                val upperRibbonBrush = Brush.horizontalGradient(
                    colors = if (style.isDark) {
                        listOf(
                            primary.copy(alpha = 0.20f),
                            tertiary.copy(alpha = 0.16f),
                            secondary.copy(alpha = 0.12f)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.54f),
                            primary.copy(alpha = 0.16f),
                            tertiary.copy(alpha = 0.15f)
                        )
                    }
                )

                val sunRadius = (size.width * 0.64f).coerceAtLeast(1f)
                val sunOriginBrush = Brush.radialGradient(
                    colors = if (style.isDark) {
                        listOf(primary.copy(alpha = 0.20f), tertiary.copy(alpha = 0.08f), Color.Transparent)
                    } else {
                        listOf(Color.White.copy(alpha = 0.86f), style.aeroHorizonGlow, Color.Transparent)
                    },
                    center = Offset.Zero,
                    radius = sunRadius
                )
                val sunBaseX = size.width * 0.14f
                val sunBaseY = size.height * 0.04f

                val bubbleRim = if (style.isDark) Color(0x4C9CEBFF) else Color(0xA6FFFFFF)
                val bubbleSpec = if (style.isDark) Color(0x62E2FAFF) else Color(0xE0FFFFFF)
                val bubbleCaustic = if (style.isDark) secondary.copy(alpha = 0.14f) else secondary.copy(alpha = 0.12f)

                fun softBoundedShift(raw: Float, maxShift: Float): Float {
                    return maxShift * (raw / (maxShift + abs(raw)))
                }

                onDrawBehind {
                    val scroll = parallaxScrollPx.floatValue
                    val t = if (style.aeroAnimatedBubbles) bubbleClockSec.floatValue else 0f

                    drawRect(brush = baseGradient)

                    // Upper aurora ribbon glides subtly with scroll
                    val upperDy = softBoundedShift(-scroll * 0.14f, size.height * 0.10f)
                    val upperDx = sin(scroll * 0.0014f) * (size.width * 0.05f)
                    translate(left = upperDx, top = upperDy) {
                        drawPath(path = upperRibbonPath, brush = upperRibbonBrush)
                    }

                    // Sunburst horizon glow drifts gently with scroll
                    val sunDy = softBoundedShift(-scroll * 0.11f, size.height * 0.09f)
                    val sunDx = softBoundedShift(scroll * 0.05f, size.width * 0.08f)
                    translate(left = sunBaseX + sunDx, top = sunBaseY + sunDy) {
                        drawCircle(brush = sunOriginBrush, radius = sunRadius, center = Offset.Zero)
                    }

                    // Lower aqua meadow wave shifts smoothly in depth as you scroll
                    val lowerDy = softBoundedShift(-scroll * 0.18f, size.height * 0.11f)
                    val lowerDx = -sin(scroll * 0.0017f) * (size.width * 0.06f)
                    translate(left = lowerDx, top = lowerDy) {
                        drawPath(path = lowerWavePath, brush = lowerWaveBrush)
                    }

                    // Soap bubbles stay anchored independently of list scroll and only gently float with time
                    bubbles.forEach { b ->
                        val wrapHeight = size.height + b.radius * 2.4f
                        val rawY = b.baseY - t * b.riseSpeedPxPerSec
                        val wrappedY = (((rawY + b.radius * 1.2f) % wrapHeight) + wrapHeight) % wrapHeight - b.radius * 1.2f
                        val swayX = if (style.aeroAnimatedBubbles) {
                            sin(t * b.swayFreq + b.phase) * b.swayAmpPx
                        } else {
                            0f
                        }
                        val cx = b.baseX + swayX
                        translate(left = cx, top = wrappedY) {
                            drawAeroBubble(
                                center = Offset.Zero,
                                radius = b.radius,
                                fillBrush = b.brush,
                                rimColor = bubbleRim,
                                specularColor = bubbleSpec,
                                causticColor = bubbleCaustic
                            )
                        }
                    }
                }
            }
    } else {
        Modifier
    }

    CompositionLocalProvider(LocalContentColor provides onBgColor) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgColor)
                .then(aeroBackdropModifier),
            content = content
        )
    }
}

/**
 * Tactile spring-scale feedback modifier for friendly, responsive card & button taps.
 */
fun Modifier.friendlyPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f
): Modifier = composed {
    val speedMultiplier = LocalAnimationSpeedMultiplier.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = StillpointMotion.spatialFast(speedMultiplier),
        label = "friendlyPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Theme-aware elevated card surface.
 * - In System theme: crisp tonal Material 3 container with guaranteed contrast.
 * - In Frutiger Aero theme: playful glossy Nintendo Wii Channel / Windows Vista Aqua Glass
 *   panel with curved concentric specular gloss dome, pearlescent inner bevel, and aqua reflection.
 */
@Composable
fun StillpointSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    val resolvedContentColor = if (contentColor != Color.Unspecified) {
        contentColor
    } else {
        resolveContentColorFor(containerColor)
    }
    val interactionSource = remember { MutableInteractionSource() }

    if (style.isSkeuomorphicAero) {
        val scheme = MaterialTheme.colorScheme
        val isNeutralSurface =
            containerColor == scheme.surfaceContainerLow ||
                containerColor == scheme.surfaceContainer ||
                containerColor == scheme.surface ||
                containerColor == scheme.surfaceContainerLowest

        val topGlass = remember(containerColor, style.isDark, isNeutralSurface) {
            if (style.isDark) {
                Color(ColorUtils.blendARGB(containerColor.toArgb(), 0xFF3E7AA6.toInt(), if (isNeutralSurface) 0.34f else 0.22f))
            } else {
                Color(ColorUtils.blendARGB(containerColor.toArgb(), 0xFFFFFFFF.toInt(), if (isNeutralSurface) 0.96f else 0.56f))
            }
        }
        val midGlass = remember(containerColor, style.isDark, isNeutralSurface) {
            if (style.isDark) {
                Color(ColorUtils.blendARGB(containerColor.toArgb(), 0xFF173652.toInt(), if (isNeutralSurface) 0.24f else 0.12f))
            } else {
                Color(ColorUtils.blendARGB(containerColor.toArgb(), 0xFFF7FCFF.toInt(), if (isNeutralSurface) 0.78f else 0.24f))
            }
        }
        val bottomGlass = remember(containerColor, style.isDark, isNeutralSurface) {
            if (style.isDark) {
                Color(ColorUtils.blendARGB(containerColor.toArgb(), 0xFF0E2C42.toInt(), if (isNeutralSurface) 0.28f else 0.14f))
            } else {
                Color(ColorUtils.blendARGB(containerColor.toArgb(), 0xFFE2F5FE.toInt(), if (isNeutralSurface) 0.48f else 0.16f))
            }
        }

        val borderBrush = remember(style.aeroBorderTop, style.aeroBorderBottom) {
            Brush.verticalGradient(listOf(style.aeroBorderTop, style.aeroBorderBottom))
        }
        val shadowColor = if (style.isDark) Color(0x78000A16) else Color(0x220B629E)

        val clickMod = if (onClick != null) {
            Modifier
                .friendlyPressScale(interactionSource)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
        } else {
            Modifier.clip(shape)
        }

        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Box(
                modifier = modifier
                    .shadow(
                        elevation = if (style.isDark) 4.dp else 3.dp,
                        shape = shape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor
                    )
                    .then(clickMod)
                    .drawWithCache {
                        val radii = resolveCornerRadii(shape, size, this)
                        val baseBrush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to topGlass,
                                0.44f to midGlass,
                                1.0f to bottomGlass
                            )
                        )
                        val insetPx = 1.5.dp.toPx()
                        val glossHeight = (size.height * 0.44f).coerceIn(20.dp.toPx(), 58.dp.toPx())
                        val archPx = (size.height * 0.03f).coerceIn(0f, 3.dp.toPx())
                        val glossPath = buildCurvedGlossDomePath(
                            size = size,
                            radii = radii,
                            insetPx = insetPx,
                            glossHeightPx = glossHeight,
                            bottomArchPx = archPx
                        )
                        val glossBrush = Brush.verticalGradient(
                            colors = listOf(
                                style.aeroTopHighlight.copy(alpha = if (style.isDark) 0.15f else 0.78f),
                                style.aeroMidGloss.copy(alpha = if (style.isDark) 0.04f else 0.24f),
                                Color.Transparent
                            ),
                            startY = insetPx,
                            endY = insetPx + glossHeight
                        )
                        val bevelPath = buildInsetRoundRectPath(size, radii, insetPx)
                        val bevelBrush = Brush.verticalGradient(
                            colors = listOf(
                                style.aeroInnerBevel,
                                Color.Transparent,
                                if (style.isDark) Color(0x1680DCFF) else Color(0x4DFFFFFF)
                            ),
                            startY = insetPx,
                            endY = size.height.coerceAtLeast(insetPx + 2f)
                        )
                        val bevelStroke = Stroke(width = 1.1.dp.toPx())

                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            drawPath(path = glossPath, brush = glossBrush)
                            drawPath(path = bevelPath, brush = bevelBrush, style = bevelStroke)
                        }
                    }
                    .border(BorderStroke(1.dp, borderBrush), shape),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.then(
                if (onClick != null) Modifier.friendlyPressScale(interactionSource) else Modifier
            ),
            shape = shape,
            color = containerColor,
            contentColor = resolvedContentColor
        ) {
            Box(
                modifier = if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                },
                content = content
            )
        }
    }
}

/**
 * Shared cached modifier that draws the iconic curved Nintendo Wii / Windows Vista / Mac Aqua
 * glossy gel surface with a concentric upper specular reflection dome and soft bottom bounce glow.
 */
@Composable
fun Modifier.aeroGlossSurface(
    shape: Shape,
    containerColor: Color,
    isTonalOrOutlined: Boolean,
    isDark: Boolean,
    enabled: Boolean
): Modifier {
    val effectiveBase = if (enabled) containerColor else containerColor.copy(alpha = 0.55f)
    val topColor = remember(effectiveBase, isTonalOrOutlined, isDark) {
        if (isTonalOrOutlined) {
            if (isDark) {
                Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFF4F82A8.toInt(), 0.34f))
            } else {
                Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFFFFFFFF.toInt(), 0.86f))
            }
        } else {
            Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFFFFFFFF.toInt(), 0.36f))
        }
    }
    val lowerMidColor = remember(effectiveBase, isTonalOrOutlined, isDark) {
        if (isTonalOrOutlined) {
            if (isDark) {
                Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFF0E2133.toInt(), 0.24f))
            } else {
                Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFFCDE8FB.toInt(), 0.40f))
            }
        } else {
            Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFF002442.toInt(), 0.20f))
        }
    }
    val bottomBounce = remember(effectiveBase, isTonalOrOutlined, isDark) {
        if (isTonalOrOutlined) {
            if (isDark) {
                Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFF5FA8D3.toInt(), 0.24f))
            } else {
                Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFFE6F8FF.toInt(), 0.55f))
            }
        } else {
            Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFF9DF0FF.toInt(), 0.26f))
        }
    }
    val borderTop = remember(effectiveBase, isTonalOrOutlined, isDark) {
        if (isTonalOrOutlined) {
            if (isDark) Color(0x529CE0FF) else Color(0xFFA8D0EC)
        } else {
            Color.White.copy(alpha = 0.56f)
        }
    }
    val borderBottom = remember(effectiveBase, isTonalOrOutlined, isDark) {
        if (isTonalOrOutlined) {
            if (isDark) Color(0x2870BFE6) else Color(0xFF7EB0D4)
        } else {
            Color(ColorUtils.blendARGB(effectiveBase.toArgb(), 0xFF06253E.toInt(), 0.36f)).copy(alpha = 0.72f)
        }
    }

    return this
        .drawWithCache {
            val radii = resolveCornerRadii(shape, size, this)
            val baseBrush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to topColor,
                    0.46f to effectiveBase,
                    0.50f to lowerMidColor,
                    0.86f to effectiveBase,
                    1.0f to bottomBounce
                )
            )
            val insetPx = 1.6.dp.toPx()
            val glossHeight = (size.height * 0.46f).coerceAtLeast(6.dp.toPx())
            val archPx = (size.height * 0.06f).coerceIn(1.dp.toPx(), 3.5.dp.toPx())
            val glossPath = buildCurvedGlossDomePath(
                size = size,
                radii = radii,
                insetPx = insetPx,
                glossHeightPx = glossHeight,
                bottomArchPx = archPx
            )
            val topHighlightAlpha = when {
                !enabled -> 0.14f
                isTonalOrOutlined && isDark -> 0.20f
                isTonalOrOutlined -> 0.84f
                else -> 0.52f
            }
            val midHighlightAlpha = when {
                !enabled -> 0.03f
                isTonalOrOutlined && isDark -> 0.06f
                isTonalOrOutlined -> 0.28f
                else -> 0.14f
            }
            val glossBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = topHighlightAlpha),
                    Color.White.copy(alpha = midHighlightAlpha)
                ),
                startY = insetPx,
                endY = insetPx + glossHeight
            )
            val bevelPath = buildInsetRoundRectPath(size, radii, 1.2.dp.toPx())
            val bevelBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.30f else 0.82f),
                    Color.Transparent
                ),
                startY = 1.dp.toPx(),
                endY = (size.height * 0.48f).coerceAtLeast(2.dp.toPx())
            )
            val bevelStroke = Stroke(width = 1.dp.toPx())

            onDrawBehind {
                drawRect(brush = baseBrush)
                drawPath(path = glossPath, brush = glossBrush)
                drawPath(path = bevelPath, brush = bevelBrush, style = bevelStroke)
            }
        }
        .border(
            BorderStroke(1.dp, Brush.verticalGradient(listOf(borderTop, borderBottom))),
            shape
        )
}

/**
 * Glossy Wii / Windows Vista gel pill surface helper (falls back to crisp M3 Surface in System theme).
 */
@Composable
fun StillpointGlossPill(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.Unspecified,
    cornerRadius: Dp = 50.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    val resolvedContentColor = if (contentColor != Color.Unspecified) {
        contentColor
    } else {
        resolveContentColorFor(containerColor)
    }
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    if (style.isSkeuomorphicAero) {
        val clickMod = if (onClick != null) {
            Modifier
                .friendlyPressScale(interactionSource, pressedScale = 0.96f)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
        } else {
            Modifier.clip(shape)
        }

        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Box(
                modifier = modifier
                    .shadow(2.5.dp, shape, spotColor = Color(0x340A4673))
                    .then(clickMod)
                    .aeroGlossSurface(
                        shape = shape,
                        containerColor = containerColor,
                        isTonalOrOutlined = false,
                        isDark = style.isDark,
                        enabled = true
                    ),
                contentAlignment = Alignment.Center,
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.then(
                if (onClick != null) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.96f) else Modifier
            ),
            shape = shape,
            color = containerColor,
            contentColor = resolvedContentColor
        ) {
            Box(
                modifier = if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                },
                contentAlignment = Alignment.Center,
                content = content
            )
        }
    }
}

/**
 * Primary action button that renders crisp Material 3 in System theme and authentic curved-gloss
 * Wii / Windows Vista Aero gel styling when Frutiger Aero is active.
 */
@Composable
fun StillpointButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            contentPadding = contentPadding,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (enabled) colors.containerColor else colors.disabledContainerColor
    val fgColor = if (enabled) colors.contentColor else colors.disabledContentColor
    val shadowColor = if (style.isDark) Color(0x88000814) else Color(0x380A4E82)

    CompositionLocalProvider(
        LocalContentColor provides fgColor,
        LocalTextStyle provides MaterialTheme.typography.labelLarge
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(
                    minWidth = ButtonDefaults.MinWidth,
                    minHeight = ButtonDefaults.MinHeight
                )
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.965f) else Modifier
                )
                .shadow(
                    elevation = if (enabled) 3.dp else 0.dp,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
                .clip(shape)
                .aeroGlossSurface(
                    shape = shape,
                    containerColor = bgColor,
                    isTonalOrOutlined = false,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Secondary tonal button that renders crisp M3 FilledTonalButton in System theme and frosted
 * aqua-glass styling in Frutiger Aero.
 */
@Composable
fun StillpointTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.filledTonalShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            contentPadding = contentPadding,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (enabled) colors.containerColor else colors.disabledContainerColor
    val fgColor = if (enabled) colors.contentColor else colors.disabledContentColor
    val shadowColor = if (style.isDark) Color(0x66000814) else Color(0x260E5280)

    CompositionLocalProvider(
        LocalContentColor provides fgColor,
        LocalTextStyle provides MaterialTheme.typography.labelLarge
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(
                    minWidth = ButtonDefaults.MinWidth,
                    minHeight = ButtonDefaults.MinHeight
                )
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.965f) else Modifier
                )
                .shadow(
                    elevation = if (enabled) 2.dp else 0.dp,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
                .clip(shape)
                .aeroGlossSurface(
                    shape = shape,
                    containerColor = bgColor,
                    isTonalOrOutlined = true,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Outlined secondary button that renders crisp M3 OutlinedButton in System theme and beveled
 * translucent Wii / Windows Vista crystal glass in Frutiger Aero.
 */
@Composable
fun StillpointOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            border = border,
            contentPadding = contentPadding,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val glassBase = if (style.isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val fgColor = if (enabled) {
        if (colors.contentColor != Color.Unspecified) colors.contentColor else MaterialTheme.colorScheme.onSurface
    } else {
        colors.disabledContentColor
    }

    CompositionLocalProvider(
        LocalContentColor provides fgColor,
        LocalTextStyle provides MaterialTheme.typography.labelLarge
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(
                    minWidth = ButtonDefaults.MinWidth,
                    minHeight = ButtonDefaults.MinHeight
                )
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.965f) else Modifier
                )
                .clip(shape)
                .aeroGlossSurface(
                    shape = shape,
                    containerColor = glassBase,
                    isTonalOrOutlined = true,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Text action button: crisp M3 [TextButton] in System theme, soft frosted-glass sky pill in
 * Frutiger Aero so NO button looks unthemed.
 */
@Composable
fun StillpointTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        TextButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            contentPadding = contentPadding,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val fgColor = if (enabled) {
        if (colors.contentColor != Color.Unspecified) colors.contentColor else MaterialTheme.colorScheme.primary
    } else {
        colors.disabledContentColor
    }
    val pillBase = if (style.isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)
    }

    CompositionLocalProvider(
        LocalContentColor provides fgColor,
        LocalTextStyle provides MaterialTheme.typography.labelLarge
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.95f) else Modifier
                )
                .clip(shape)
                .aeroGlossSurface(
                    shape = shape,
                    containerColor = pillBase,
                    isTonalOrOutlined = true,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Circular icon button: standard M3 [IconButton] in System theme, tactile frosted water-droplet
 * glass orb in Frutiger Aero.
 */
@Composable
fun StillpointIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        IconButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (colors.containerColor != Color.Transparent && colors.containerColor != Color.Unspecified) {
        colors.containerColor
    } else if (style.isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val fgColor = if (enabled) {
        if (colors.contentColor != Color.Unspecified) colors.contentColor else MaterialTheme.colorScheme.onSurface
    } else {
        colors.disabledContentColor
    }

    CompositionLocalProvider(LocalContentColor provides fgColor) {
        Box(
            modifier = modifier
                .size(44.dp)
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.92f) else Modifier
                )
                .shadow(
                    elevation = if (enabled) 2.dp else 0.dp,
                    shape = CircleShape,
                    spotColor = if (style.isDark) Color(0x66000814) else Color(0x280E5688)
                )
                .clip(CircleShape)
                .aeroGlossSurface(
                    shape = CircleShape,
                    containerColor = bgColor,
                    isTonalOrOutlined = true,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Tonal circular icon button: M3 [FilledTonalIconButton] in System theme, playful glossy jewel
 * glass orb in Frutiger Aero.
 */
@Composable
fun StillpointTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    content: @Composable () -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            content = content
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (enabled) colors.containerColor else colors.disabledContainerColor
    val fgColor = if (enabled) {
        if (colors.contentColor != Color.Unspecified) colors.contentColor else resolveContentColorFor(bgColor)
    } else {
        colors.disabledContentColor
    }

    CompositionLocalProvider(LocalContentColor provides fgColor) {
        Box(
            modifier = modifier
                .size(44.dp)
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.92f) else Modifier
                )
                .shadow(
                    elevation = if (enabled) 2.5.dp else 0.dp,
                    shape = CircleShape,
                    spotColor = if (style.isDark) Color(0x70000814) else Color(0x2E0B5282)
                )
                .clip(CircleShape)
                .aeroGlossSurface(
                    shape = CircleShape,
                    containerColor = bgColor,
                    isTonalOrOutlined = true,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Filter / selection chip: M3 [FilterChip] in System theme, glossy aqua-gel capsule when selected
 * and translucent crystal pill when unselected in Frutiger Aero.
 */
@Composable
fun StillpointFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primary,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = label,
            modifier = modifier,
            enabled = enabled,
            leadingIcon = leadingIcon,
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = if (selectedContainerColor == MaterialTheme.colorScheme.primary) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    selectedContainerColor
                },
                selectedLabelColor = if (selectedContainerColor == MaterialTheme.colorScheme.primary) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    selectedContentColor
                }
            )
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (selected) {
        selectedContainerColor
    } else if (style.isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val fgColor = if (selected) {
        selectedContentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    CompositionLocalProvider(
        LocalContentColor provides fgColor,
        LocalTextStyle provides MaterialTheme.typography.labelLarge
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(minHeight = 36.dp)
                .semantics { this.selected = selected }
                .then(
                    if (enabled) Modifier.friendlyPressScale(interactionSource, pressedScale = 0.95f) else Modifier
                )
                .shadow(
                    elevation = if (selected) 2.5.dp else 1.dp,
                    shape = CircleShape,
                    spotColor = if (style.isDark) Color(0x66000814) else Color(0x280D5285)
                )
                .clip(CircleShape)
                .aeroGlossSurface(
                    shape = CircleShape,
                    containerColor = bgColor,
                    isTonalOrOutlined = !selected,
                    isDark = style.isDark,
                    enabled = enabled
                )
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick
                )
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            label()
        }
    }
}

data class StillpointSegmentOption(
    val label: String,
    val testTag: String? = null
)

/**
 * Single-choice segmented control: M3 [SingleChoiceSegmentedButtonRow] in System theme, recessed
 * aqua-glass pill track with a luminous glossy active gel capsule in Frutiger Aero.
 */
@Composable
fun StillpointSegmentedRow(
    options: List<StillpointSegmentOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    icon = if (options.size >= 5) {
                        {}
                    } else {
                        { SegmentedButtonDefaults.Icon(active = index == selectedIndex) }
                    },
                    modifier = if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier
                ) {
                    Text(
                        text = option.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
    }

    val trackBg = if (style.isDark) {
        Color(0xFF0E2030)
    } else {
        Color(0xFFD5EAF8)
    }
    val trackBorder = if (style.isDark) {
        Color(0x458AD6FA)
    } else {
        Color(0xFF9AC5E4)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(trackBg)
            .border(1.dp, trackBorder, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selectedIndex
            val interactionSource = remember { MutableInteractionSource() }
            val segModifier = (if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier)
                .weight(1f)
                .defaultMinSize(minHeight = 38.dp)
                .semantics { selected = isSelected }
                .friendlyPressScale(interactionSource, pressedScale = 0.96f)
                .clip(CircleShape)
                .then(
                    if (isSelected) {
                        Modifier
                            .shadow(2.dp, CircleShape, spotColor = Color(0x36084D7E))
                            .aeroGlossSurface(
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.primary,
                                isTonalOrOutlined = false,
                                isDark = style.isDark,
                                enabled = true
                            )
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    role = Role.Tab,
                    onClick = { onSelect(index) }
                )
                .padding(horizontal = 8.dp, vertical = 8.dp)

            Box(
                modifier = segModifier,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Toggle switch: M3 [Switch] in System theme, authentic glossy aqua-emerald gel pill track with a
 * 3D pearlescent glass orb thumb in Frutiger Aero.
 */
@Composable
fun StillpointSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
        return
    }

    val speedMultiplier = LocalAnimationSpeedMultiplier.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
            checked -> MaterialTheme.colorScheme.primary
            style.isDark -> Color(0xFF1D354A)
            else -> Color(0xFFC5DEEF)
        },
        animationSpec = StillpointMotion.tweenSpec(200, speedMultiplier),
        label = "aeroSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = StillpointMotion.spatialFast(speedMultiplier),
        label = "aeroSwitchThumb"
    )

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(CircleShape)
            .aeroGlossSurface(
                shape = CircleShape,
                containerColor = trackColor,
                isTonalOrOutlined = !checked,
                isDark = style.isDark,
                enabled = enabled
            )
            .then(
                if (onCheckedChange != null) {
                    Modifier.clickable(
                        enabled = enabled,
                        role = Role.Switch,
                        onClick = { onCheckedChange(!checked) }
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        // 3D Pearlescent Glass Orb Thumb
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .shadow(2.dp, CircleShape, spotColor = Color(0x45063052))
                .clip(CircleShape)
                .drawWithCache {
                    val orbBrush = Brush.radialGradient(
                        colors = listOf(
                            Color.White,
                            Color(0xFFF0F9FF),
                            Color(0xFFCDE7FA)
                        ),
                        center = Offset(size.width * 0.35f, size.height * 0.30f),
                        radius = (size.width * 0.85f).coerceAtLeast(1f)
                    )
                    val shineBrush = Brush.verticalGradient(
                        colors = listOf(Color(0xF5FFFFFF), Color.Transparent),
                        startY = 1.dp.toPx(),
                        endY = size.height * 0.52f
                    )
                    onDrawBehind {
                        drawCircle(brush = orbBrush)
                        drawOval(
                            brush = shineBrush,
                            topLeft = Offset(size.width * 0.18f, size.height * 0.08f),
                            size = Size(size.width * 0.64f, size.height * 0.40f)
                        )
                    }
                }
                .border(0.8.dp, Color(0x99FFFFFF), CircleShape)
        )
    }
}

/**
 * Progress bar: crisp M3 [LinearProgressIndicator] in System theme, luminous crystal-tube aqua gel
 * bar with specular shine in Frutiger Aero.
 */
@Composable
fun StillpointProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    val clamped = progress.coerceIn(0f, 1f)
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        LinearProgressIndicator(
            progress = { clamped },
            modifier = modifier
                .height(10.dp)
                .clip(CircleShape),
            color = color,
            trackColor = trackColor,
            strokeCap = StrokeCap.Round
        )
        return
    }

    val aeroTrack = if (style.isDark) Color(0xFF102436) else Color(0xFFD5EBFA)
    val aeroTrackBorder = if (style.isDark) Color(0x448AD8FF) else Color(0xFF9AC6E6)
    val topBar = remember(color) { Color(ColorUtils.blendARGB(color.toArgb(), 0xFFFFFFFF.toInt(), 0.42f)) }
    val bottomBar = remember(color) { Color(ColorUtils.blendARGB(color.toArgb(), 0xFF002642.toInt(), 0.18f)) }

    Box(
        modifier = modifier
            .height(12.dp)
            .clip(CircleShape)
            .background(aeroTrack)
            .border(1.dp, aeroTrackBorder, CircleShape)
    ) {
        if (clamped > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(CircleShape)
                    .drawWithCache {
                        val barBrush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to topBar,
                                0.48f to color,
                                0.52f to bottomBar,
                                1.0f to color
                            )
                        )
                        val glossBrush = Brush.verticalGradient(
                            colors = listOf(Color(0x9EFFFFFF), Color(0x1AFFFFFF)),
                            startY = 0f,
                            endY = size.height * 0.52f
                        )
                        onDrawBehind {
                            drawRect(brush = barBrush)
                            drawRect(brush = glossBrush, size = Size(size.width, size.height * 0.48f))
                        }
                    }
            )
        }
    }
}

/**
 * Theme-aware dialog popup.
 * - In System theme: crisp Material 3 [AlertDialog].
 * - In Frutiger Aero: authentic Windows Vista / Wii frosted Aero glass popup window with curved
 *   top specular shine, exact corner-aligned inner bevel, and refined glass border.
 */
@Composable
fun StillpointDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            properties = properties
        )
        return
    }

    val dialogBg = if (style.isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties
    ) {
        StillpointSurfaceCard(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(min = 280.dp, max = 520.dp),
            shape = RoundedCornerShape(28.dp),
            containerColor = dialogBg,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.secondary) {
                            icon()
                        }
                    }
                }
                if (title != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                        LocalTextStyle provides MaterialTheme.typography.headlineSmall
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart
                        ) {
                            title()
                        }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                        LocalTextStyle provides MaterialTheme.typography.bodyMedium
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            text()
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/**
 * Theme-aware popup dropdown menu so context menus also share the frosted Wii/Vista Aero
 * glass framing when Frutiger Aero is active.
 */
@Composable
fun StillpointDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = LocalStillpointThemeStyle.current
    if (!style.isSkeuomorphicAero) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            content = content
        )
        return
    }

    val menuBg = if (style.isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val menuBorder = if (style.isDark) {
        BorderStroke(1.dp, Color(0x6684C4E8))
    } else {
        BorderStroke(1.dp, Color(0xFFA9C3D8))
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        containerColor = menuBg,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = menuBorder,
        content = content
    )
}

/**
 * Clean HSV Custom Accent Color Studio Dialog for choosing any custom theme accent color.
 */
@Composable
fun CustomAccentColorDialog(
    initialColorArgb: Long,
    onDismiss: () -> Unit,
    onResetDefault: () -> Unit,
    onApplyColor: (Long) -> Unit
) {
    val initialHsl = remember(initialColorArgb) {
        val out = FloatArray(3)
        val seed = if (initialColorArgb != 0L) {
            initialColorArgb.toInt() or (0xFF shl 24)
        } else {
            0xFF096FC7.toInt()
        }
        ColorUtils.colorToHSL(seed, out)
        out
    }
    var hue by remember { mutableFloatStateOf(initialHsl[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsl[1].coerceIn(0.35f, 0.90f)) }
    var lightness by remember { mutableFloatStateOf(initialHsl[2].coerceIn(0.30f, 0.62f)) }

    val previewColorInt = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness))
    val previewColor = Color(previewColorInt)
    val hexLabel = String.format(Locale.US, "#%06X", previewColorInt and 0xFFFFFF)

    StillpointDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("custom_accent_color_dialog"),
        title = {
            Text(
                text = "Custom Accent Color",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live preview pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    previewColor,
                                    Color(ColorUtils.blendARGB(previewColorInt, 0xFFFFFFFF.toInt(), 0.22f))
                                )
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = hexLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = pickBestContrastColor(previewColor)
                    )
                }

                // Hue spectrum bar + slider
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Hue",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFFFF3B30),
                                        Color(0xFFFFCC00),
                                        Color(0xFF34C759),
                                        Color(0xFF00C7BE),
                                        Color(0xFF007AFF),
                                        Color(0xFFAF52DE),
                                        Color(0xFFFF2D55),
                                        Color(0xFFFF3B30)
                                    )
                                )
                            )
                    )
                    Slider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = previewColor,
                            activeTrackColor = previewColor
                        ),
                        modifier = Modifier.testTag("custom_color_hue_slider")
                    )
                }

                // Vibrancy (Saturation)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Vibrancy",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(saturation * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = saturation,
                        onValueChange = { saturation = it },
                        valueRange = 0.30f..0.90f,
                        colors = SliderDefaults.colors(
                            thumbColor = previewColor,
                            activeTrackColor = previewColor
                        )
                    )
                }

                // Brightness (Lightness)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tone",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(lightness * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = lightness,
                        onValueChange = { lightness = it },
                        valueRange = 0.28f..0.64f,
                        colors = SliderDefaults.colors(
                            thumbColor = previewColor,
                            activeTrackColor = previewColor
                        )
                    )
                }
            }
        },
        confirmButton = {
            StillpointButton(
                onClick = { onApplyColor(previewColorInt.toLong() and 0xFFFFFFFFL) },
                shape = CircleShape,
                modifier = Modifier.testTag("custom_color_apply_button")
            ) {
                Text("Apply Color")
            }
        },
        dismissButton = {
            Row {
                if (initialColorArgb != 0L) {
                    StillpointTextButton(
                        onClick = onResetDefault,
                        modifier = Modifier.testTag("custom_color_reset_button")
                    ) {
                        Text("Theme Default")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                StillpointTextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

/**
 * Theme-aware slider matching Material 3 System and glossy Frutiger Aero styling.
 */
@Composable
fun StillpointSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val style = LocalStillpointThemeStyle.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = if (style.isSkeuomorphicAero) {
            SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = if (style.isDark) Color(0xFF1D354A) else Color(0xFFC5DEEF)
            )
        } else {
            SliderDefaults.colors()
        }
    )
}

