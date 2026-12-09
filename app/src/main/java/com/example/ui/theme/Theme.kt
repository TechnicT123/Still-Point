package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.example.data.local.StillpointSettings
import com.example.ui.components.ProvideFullScreenOverlayHost

enum class AppThemePreset(
    val id: String,
    val displayName: String,
    val tagline: String,
    val previewPrimary: Color,
    val previewSecondary: Color,
    val previewSurface: Color
) {
    DYNAMIC_SYSTEM(
        id = StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM,
        displayName = "System",
        tagline = "Clean Material You",
        previewPrimary = Color(0xFF4A66E0),
        previewSecondary = Color(0xFF0E9AA7),
        previewSurface = Color(0xFFECEFF9)
    ),
    FRUTIGER_AERO(
        id = StillpointSettings.THEME_PRESET_FRUTIGER_AERO,
        displayName = "Frutiger Aero",
        tagline = "Sunlit sky & aqua glass",
        previewPrimary = AeroSkyPrimaryLight,
        previewSecondary = AeroLeafSecondaryLight,
        previewSurface = AeroBackgroundLight
    );

    companion object {
        fun fromId(id: String?): AppThemePreset =
            entries.firstOrNull { it.id == id } ?: DYNAMIC_SYSTEM
    }
}

enum class ThemeDarkMode(val id: String, val label: String) {
    SYSTEM(StillpointSettings.THEME_DARK_MODE_SYSTEM, "Auto"),
    LIGHT(StillpointSettings.THEME_DARK_MODE_LIGHT, "Light"),
    DARK(StillpointSettings.THEME_DARK_MODE_DARK, "Dark");

    companion object {
        fun fromId(id: String?): ThemeDarkMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class AnimationSpeed(
    val id: String,
    val label: String,
    val durationMultiplier: Float,
    val stiffnessMultiplier: Float
) {
    OFF(StillpointSettings.ANIMATION_SPEED_OFF, "Off", 0f, 0f),
    FAST(StillpointSettings.ANIMATION_SPEED_FAST, "Fast", 0.55f, 2.2f),
    NORMAL(StillpointSettings.ANIMATION_SPEED_NORMAL, "Normal", 1.0f, 1.0f),
    RELAXED(StillpointSettings.ANIMATION_SPEED_RELAXED, "Relaxed", 1.6f, 0.44f);

    companion object {
        fun fromId(id: String?): AnimationSpeed =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

private val OrganicDarkColorScheme = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = OnMintPrimaryDark,
    primaryContainer = MintContainerDark,
    onPrimaryContainer = OnMintContainerDark,
    secondary = SageSecondaryDark,
    onSecondary = OnSageSecondaryDark,
    secondaryContainer = SageContainerDark,
    onSecondaryContainer = OnSageContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    background = PineBackgroundDark,
    onBackground = MistOnSurfaceDark,
    surface = PineSurfaceDark,
    onSurface = MistOnSurfaceDark,
    surfaceContainerLowest = PineSurfaceContainerLowestDark,
    surfaceContainerLow = PineSurfaceContainerLowDark,
    surfaceContainer = PineSurfaceContainerDark,
    surfaceContainerHigh = PineSurfaceContainerHighDark,
    surfaceContainerHighest = PineSurfaceContainerHighestDark,
    surfaceVariant = PineSurfaceVariantDark,
    onSurfaceVariant = MutedOnSurfaceVariantDark,
    outline = PineOutlineDark,
    outlineVariant = PineOutlineVariantDark,
    inverseSurface = SageSurfaceLight,
    inverseOnSurface = CharcoalOnSurfaceLight,
    inversePrimary = MossPrimaryLight,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val OrganicLightColorScheme = lightColorScheme(
    primary = MossPrimaryLight,
    onPrimary = OnMossPrimaryLight,
    primaryContainer = MossContainerLight,
    onPrimaryContainer = OnMossContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = OnSlateSecondaryLight,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = OnSlateContainerLight,
    tertiary = TerracottaTertiaryLight,
    onTertiary = OnTerracottaTertiaryLight,
    tertiaryContainer = TerracottaContainerLight,
    onTertiaryContainer = OnTerracottaContainerLight,
    background = SageBackgroundLight,
    onBackground = CharcoalOnSurfaceLight,
    surface = SageSurfaceLight,
    onSurface = CharcoalOnSurfaceLight,
    surfaceContainerLowest = SageSurfaceContainerLowestLight,
    surfaceContainerLow = SageSurfaceContainerLowLight,
    surfaceContainer = SageSurfaceContainerLight,
    surfaceContainerHigh = SageSurfaceContainerHighLight,
    surfaceContainerHighest = SageSurfaceContainerHighestLight,
    surfaceVariant = SageSurfaceVariantLight,
    onSurfaceVariant = MutedOnSurfaceVariantLight,
    outline = SageOutlineLight,
    outlineVariant = SageOutlineVariantLight,
    inverseSurface = PineSurfaceDark,
    inverseOnSurface = MistOnSurfaceDark,
    inversePrimary = MintPrimaryDark,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val AeroLightColorScheme = lightColorScheme(
    primary = AeroSkyPrimaryLight,
    onPrimary = AeroOnPrimaryLight,
    primaryContainer = AeroSkyContainerLight,
    onPrimaryContainer = AeroOnSkyContainerLight,
    secondary = AeroLeafSecondaryLight,
    onSecondary = AeroOnLeafSecondaryLight,
    secondaryContainer = AeroLeafContainerLight,
    onSecondaryContainer = AeroOnLeafContainerLight,
    tertiary = AeroAquaTertiaryLight,
    onTertiary = AeroOnAquaTertiaryLight,
    tertiaryContainer = AeroAquaContainerLight,
    onTertiaryContainer = AeroOnAquaContainerLight,
    background = AeroBackgroundLight,
    onBackground = AeroOnSurfaceLight,
    surface = AeroSurfaceLight,
    onSurface = AeroOnSurfaceLight,
    surfaceContainerLowest = AeroSurfaceLowestLight,
    surfaceContainerLow = AeroSurfaceLowLight,
    surfaceContainer = AeroSurfaceContainerLight,
    surfaceContainerHigh = AeroSurfaceHighLight,
    surfaceContainerHighest = AeroSurfaceHighestLight,
    surfaceVariant = AeroSurfaceContainerLight,
    onSurfaceVariant = AeroOnSurfaceVariantLight,
    outline = AeroOutlineLight,
    outlineVariant = AeroOutlineVariantLight,
    inverseSurface = AeroSurfaceDark,
    inverseOnSurface = AeroOnSurfaceDark,
    inversePrimary = AeroCyanPrimaryDark,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val AeroDarkColorScheme = darkColorScheme(
    primary = AeroCyanPrimaryDark,
    onPrimary = AeroOnPrimaryDark,
    primaryContainer = AeroCyanContainerDark,
    onPrimaryContainer = AeroOnCyanContainerDark,
    secondary = AeroEmeraldSecondaryDark,
    onSecondary = AeroOnEmeraldSecondaryDark,
    secondaryContainer = AeroEmeraldContainerDark,
    onSecondaryContainer = AeroOnEmeraldContainerDark,
    tertiary = AeroLagoonTertiaryDark,
    onTertiary = AeroOnLagoonTertiaryDark,
    tertiaryContainer = AeroLagoonContainerDark,
    onTertiaryContainer = AeroOnLagoonContainerDark,
    background = AeroBackgroundDark,
    onBackground = AeroOnSurfaceDark,
    surface = AeroSurfaceDark,
    onSurface = AeroOnSurfaceDark,
    surfaceContainerLowest = AeroSurfaceLowestDark,
    surfaceContainerLow = AeroSurfaceLowDark,
    surfaceContainer = AeroSurfaceContainerDark,
    surfaceContainerHigh = AeroSurfaceHighDark,
    surfaceContainerHighest = AeroSurfaceHighestDark,
    surfaceVariant = AeroSurfaceContainerDark,
    onSurfaceVariant = AeroOnSurfaceVariantDark,
    outline = AeroOutlineDark,
    outlineVariant = AeroOutlineVariantDark,
    inverseSurface = AeroSurfaceLight,
    inverseOnSurface = AeroOnSurfaceLight,
    inversePrimary = AeroSkyPrimaryLight,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

// Material 3 Expressive Shape Scale — generous organic curves & pill silhouettes
val StillpointShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/**
 * Material 3 Expressive segmented-list corner helper:
 * Groups adjacent rows into a single sculptural card stack with large outer corners
 * and crisp small inner corners separated by tight gaps.
 */
fun expressiveGroupItemShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 24.dp,
    innerRadius: Dp = 6.dp
): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(outerRadius)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerRadius,
            topEnd = outerRadius,
            bottomStart = innerRadius,
            bottomEnd = innerRadius
        )
        count - 1 -> RoundedCornerShape(
            topStart = innerRadius,
            topEnd = innerRadius,
            bottomStart = outerRadius,
            bottomEnd = outerRadius
        )
        else -> RoundedCornerShape(innerRadius)
    }
}

/**
 * Material 3 Expressive spring & tween motion tokens, scaled globally by the user's
 * custom Animation Speed multiplier (0.25x to 3.0x).
 */
object StillpointMotion {
    @Volatile
    var currentSpeed: AnimationSpeed = AnimationSpeed.NORMAL

    @Volatile
    var currentSpeedMultiplier: Float = StillpointSettings.DEFAULT_ANIMATION_SPEED_MULTIPLIER

    private fun resolvedMultiplier(): Float {
        return currentSpeedMultiplier.coerceIn(
            StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
            StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
        )
    }

    fun duration(baseMs: Int, speedMultiplier: Float = resolvedMultiplier()): Int {
        val mult = speedMultiplier.coerceIn(
            StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
            StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
        )
        return (baseMs / mult).toInt().coerceAtLeast(16)
    }

    fun duration(baseMs: Int, speed: AnimationSpeed): Int {
        if (speed == AnimationSpeed.OFF) return 0
        return duration(baseMs, resolvedMultiplier())
    }

    fun <T> tweenSpec(baseMs: Int, speedMultiplier: Float = resolvedMultiplier()): FiniteAnimationSpec<T> {
        return tween(
            durationMillis = duration(baseMs, speedMultiplier),
            easing = FastOutSlowInEasing
        )
    }

    fun <T> expandSpec(speedMultiplier: Float = resolvedMultiplier()): FiniteAnimationSpec<T> {
        return tween(
            durationMillis = duration(280, speedMultiplier),
            easing = FastOutSlowInEasing
        )
    }

    fun <T> spatialFast(speedMultiplier: Float = resolvedMultiplier()): FiniteAnimationSpec<T> {
        val mult = speedMultiplier.coerceIn(0.25f, 3.0f)
        val stiffness = (Spring.StiffnessMedium * mult * mult).coerceIn(55f, 4500f)
        return spring(
            dampingRatio = 0.84f,
            stiffness = stiffness
        )
    }

    fun <T> spatialExpressive(speedMultiplier: Float = resolvedMultiplier()): FiniteAnimationSpec<T> {
        val mult = speedMultiplier.coerceIn(0.25f, 3.0f)
        val stiffness = (Spring.StiffnessMediumLow * mult * mult).coerceIn(45f, 3800f)
        return spring(
            dampingRatio = 0.76f,
            stiffness = stiffness
        )
    }

    fun <T> spatialGentle(speedMultiplier: Float = resolvedMultiplier()): FiniteAnimationSpec<T> {
        val mult = speedMultiplier.coerceIn(0.25f, 3.0f)
        val stiffness = (Spring.StiffnessLow * mult * mult).coerceIn(35f, 3200f)
        return spring(
            dampingRatio = 0.88f,
            stiffness = stiffness
        )
    }

    fun <T> effectsDefault(speedMultiplier: Float = resolvedMultiplier()): FiniteAnimationSpec<T> {
        val mult = speedMultiplier.coerceIn(0.25f, 3.0f)
        val stiffness = (Spring.StiffnessMedium * mult * mult).coerceIn(55f, 4500f)
        return spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = stiffness
        )
    }
}

val LocalAnimationSpeed = staticCompositionLocalOf { AnimationSpeed.NORMAL }
val LocalAnimationSpeedMultiplier = staticCompositionLocalOf { StillpointSettings.DEFAULT_ANIMATION_SPEED_MULTIPLIER }

@Immutable
data class StillpointExtendedColors(
    val elevatedCard: Color,
    val calmGreen: Color,
    val warmAmber: Color,
    val subtleDivider: Color
)

@Immutable
data class StillpointThemeStyle(
    val preset: AppThemePreset = AppThemePreset.DYNAMIC_SYSTEM,
    val isDark: Boolean = false,
    val isSkeuomorphicAero: Boolean = false,
    val aeroAnimatedBubbles: Boolean = true,
    val customAccentColor: Color? = null,
    val aeroTopHighlight: Color = Color(0xECFFFFFF),
    val aeroMidGloss: Color = Color(0x52FFFFFF),
    val aeroBorderTop: Color = Color(0xFFB5D6EE),
    val aeroBorderBottom: Color = Color(0xFF8CB8D9),
    val aeroInnerBevel: Color = Color(0xF2FFFFFF),
    val aeroBackdropTop: Color = Color(0xFFD5EEFF),
    val aeroBackdropMid: Color = Color(0xFFE7F5FE),
    val aeroBackdropBottom: Color = Color(0xFFD9F5EB),
    val aeroHorizonGlow: Color = Color(0x709EDDFF),
    val aeroBubbleTint: Color = Color(0x66FFFFFF),
    val aeroWaveTint: Color = Color(0x385AC9B8)
)

val LocalStillpointColors = staticCompositionLocalOf {
    StillpointExtendedColors(
        elevatedCard = SageSurfaceLight,
        calmGreen = MossPrimaryLight,
        warmAmber = TerracottaTertiaryLight,
        subtleDivider = SageOutlineVariantLight
    )
}

val LocalStillpointThemeStyle = staticCompositionLocalOf {
    StillpointThemeStyle()
}

/**
 * Picks the higher-WCAG-contrast ink color on top of [background] between [darkInk] and [lightInk].
 */
internal fun pickBestContrastColor(
    background: Color,
    darkInk: Color = Color(0xFF0E1B24),
    lightInk: Color = Color(0xFFFFFFFF)
): Color {
    val bgOpaque = background.copy(alpha = 1f).toArgb()
    val darkContrast = ColorUtils.calculateContrast(darkInk.toArgb(), bgOpaque)
    val lightContrast = ColorUtils.calculateContrast(lightInk.toArgb(), bgOpaque)
    return if (darkContrast >= lightContrast) darkInk else lightInk
}

/**
 * Returns the static [ColorScheme] for a preset & polarity (useful for unit tests and previews).
 */
internal fun colorSchemeForPreset(
    preset: AppThemePreset,
    darkTheme: Boolean
): ColorScheme = when (preset) {
    AppThemePreset.FRUTIGER_AERO -> if (darkTheme) AeroDarkColorScheme else AeroLightColorScheme
    AppThemePreset.DYNAMIC_SYSTEM -> if (darkTheme) OrganicDarkColorScheme else OrganicLightColorScheme
}

/**
 * Derives a balanced, WCAG-verified Material 3 ColorScheme from any user-picked custom accent color,
 * preserving the base theme's surface polarity and crisp text contrast.
 */
internal fun applyCustomAccentToColorScheme(
    base: ColorScheme,
    seedArgb: Long,
    darkTheme: Boolean,
    isAero: Boolean
): ColorScheme {
    if (seedArgb == 0L) return base
    val rawInt = seedArgb.toInt() or (0xFF shl 24)
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rawInt, hsl)
    val hue = hsl[0]
    val sat = hsl[1].coerceIn(0.32f, 0.88f)

    // Keep lightness in a contrast-safe range so primary is vivid yet legible in both polarities
    val primary = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, sat.coerceIn(0.45f, 0.86f), 0.74f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, sat.coerceIn(0.45f, 0.86f), 0.36f)))
    }
    val onPrimary = pickBestContrastColor(primary, darkInk = Color(0xFF0A171D), lightInk = Color.White)

    val primaryContainer = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, (sat * 0.70f).coerceIn(0.28f, 0.70f), 0.23f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, (sat * 0.70f).coerceIn(0.32f, 0.80f), 0.89f)))
    }
    val onPrimaryContainer = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, (sat * 0.45f).coerceIn(0.20f, 0.65f), 0.93f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, (sat * 0.75f).coerceIn(0.35f, 0.85f), 0.13f)))
    }

    val secHue = (hue + 32f) % 360f
    val secondary = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(secHue, (sat * 0.62f).coerceIn(0.28f, 0.70f), 0.75f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(secHue, (sat * 0.56f).coerceIn(0.25f, 0.66f), 0.36f)))
    }
    val onSecondary = pickBestContrastColor(secondary, darkInk = Color(0xFF0D181B), lightInk = Color.White)
    val secondaryContainer = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(secHue, (sat * 0.48f).coerceIn(0.22f, 0.56f), 0.22f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(secHue, (sat * 0.52f).coerceIn(0.25f, 0.66f), 0.90f)))
    }
    val onSecondaryContainer = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(secHue, 0.38f, 0.92f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(secHue, 0.55f, 0.14f)))
    }

    val tertHue = (hue + 148f) % 360f
    val tertiary = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(tertHue, 0.70f, 0.74f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(tertHue, 0.64f, 0.37f)))
    }
    val onTertiary = pickBestContrastColor(tertiary, darkInk = Color(0xFF1A1208), lightInk = Color.White)
    val tertiaryContainer = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(tertHue, 0.52f, 0.23f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(tertHue, 0.64f, 0.90f)))
    }
    val onTertiaryContainer = if (darkTheme) {
        Color(ColorUtils.HSLToColor(floatArrayOf(tertHue, 0.45f, 0.93f)))
    } else {
        Color(ColorUtils.HSLToColor(floatArrayOf(tertHue, 0.65f, 0.14f)))
    }

    // Whisper-light neutral surface tinting so text contrast is never degraded
    val tintStrength = if (isAero) 0.045f else 0.035f
    fun tintSurface(orig: Color): Color {
        val blended = ColorUtils.blendARGB(orig.toArgb(), primary.toArgb(), tintStrength)
        return Color(blended)
    }

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = tintSurface(base.background),
        surface = tintSurface(base.surface),
        surfaceContainerLow = tintSurface(base.surfaceContainerLow),
        surfaceContainer = tintSurface(base.surfaceContainer),
        surfaceContainerHigh = tintSurface(base.surfaceContainerHigh),
        surfaceContainerHighest = tintSurface(base.surfaceContainerHighest),
        outline = Color(ColorUtils.blendARGB(base.outline.toArgb(), primary.toArgb(), 0.16f)),
        outlineVariant = Color(ColorUtils.blendARGB(base.outlineVariant.toArgb(), primary.toArgb(), 0.12f))
    )
}

@Composable
fun StillpointTheme(
    darkTheme: Boolean? = null,
    themePresetId: String = StillpointSettings.THEME_PRESET_DYNAMIC_SYSTEM,
    themeDarkModeId: String = StillpointSettings.THEME_DARK_MODE_SYSTEM,
    customAccentColorArgb: Long = 0L,
    animationSpeedId: String = StillpointSettings.ANIMATION_SPEED_NORMAL,
    animationSpeedMultiplier: Float = StillpointSettings.DEFAULT_ANIMATION_SPEED_MULTIPLIER,
    aeroAnimatedBubbles: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val resolvedDark = darkTheme ?: when (ThemeDarkMode.fromId(themeDarkModeId)) {
        ThemeDarkMode.LIGHT -> false
        ThemeDarkMode.DARK -> true
        ThemeDarkMode.SYSTEM -> systemDark
    }
    val preset = AppThemePreset.fromId(themePresetId)
    val animationSpeed = AnimationSpeed.fromId(animationSpeedId)
    val clampedMultiplier = animationSpeedMultiplier.coerceIn(
        StillpointSettings.MIN_ANIMATION_SPEED_MULTIPLIER,
        StillpointSettings.MAX_ANIMATION_SPEED_MULTIPLIER
    )
    StillpointMotion.currentSpeed = animationSpeed
    StillpointMotion.currentSpeedMultiplier = clampedMultiplier

    val context = LocalContext.current
    val isAero = preset == AppThemePreset.FRUTIGER_AERO

    // Memoize the ColorScheme, extended colors, and theme style so theme tokens never
    // trigger unnecessary whole-tree recompositions or frame-by-frame churn.
    val colorScheme = remember(preset, resolvedDark, customAccentColorArgb, dynamicColor) {
        val baseScheme = when (preset) {
            AppThemePreset.DYNAMIC_SYSTEM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (resolvedDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    if (resolvedDark) OrganicDarkColorScheme else OrganicLightColorScheme
                }
            }
            AppThemePreset.FRUTIGER_AERO -> if (resolvedDark) AeroDarkColorScheme else AeroLightColorScheme
        }
        applyCustomAccentToColorScheme(
            base = baseScheme,
            seedArgb = customAccentColorArgb,
            darkTheme = resolvedDark,
            isAero = isAero
        )
    }

    val extendedColors = remember(colorScheme) {
        StillpointExtendedColors(
            elevatedCard = colorScheme.surfaceContainerLow,
            calmGreen = colorScheme.secondary,
            warmAmber = colorScheme.tertiary,
            subtleDivider = colorScheme.outlineVariant
        )
    }

    val themeStyle = remember(preset, resolvedDark, isAero, aeroAnimatedBubbles, customAccentColorArgb, colorScheme) {
        if (isAero) {
            if (resolvedDark) {
                // Luminous Twilight Lagoon Aero Glass — lively, clean & serene
                StillpointThemeStyle(
                    preset = preset,
                    isDark = true,
                    isSkeuomorphicAero = true,
                    aeroAnimatedBubbles = aeroAnimatedBubbles,
                    customAccentColor = customAccentColorArgb.takeIf { it != 0L }?.let { Color(it.toInt() or (0xFF shl 24)) },
                    aeroTopHighlight = Color(0x3CDDF7FF),
                    aeroMidGloss = Color(0x16B8ECFF),
                    aeroBorderTop = Color(0x629CE2FF),
                    aeroBorderBottom = Color(0x2C64BFE6),
                    aeroInnerBevel = Color(0x32DAF5FF),
                    aeroBackdropTop = Color(ColorUtils.blendARGB(0xFF0D2C47.toInt(), colorScheme.primary.toArgb(), 0.16f)),
                    aeroBackdropMid = Color(0xFF091D2E),
                    aeroBackdropBottom = Color(ColorUtils.blendARGB(0xFF092C33.toInt(), colorScheme.secondary.toArgb(), 0.15f)),
                    aeroHorizonGlow = colorScheme.primary.copy(alpha = 0.28f),
                    aeroBubbleTint = Color(0x3098EEFF),
                    aeroWaveTint = colorScheme.secondary.copy(alpha = 0.20f)
                )
            } else {
                // Welcoming Sunlit Frutiger Aero — Radiant Sky, Airy Cloud Glass & Spring Meadow
                StillpointThemeStyle(
                    preset = preset,
                    isDark = false,
                    isSkeuomorphicAero = true,
                    aeroAnimatedBubbles = aeroAnimatedBubbles,
                    customAccentColor = customAccentColorArgb.takeIf { it != 0L }?.let { Color(it.toInt() or (0xFF shl 24)) },
                    aeroTopHighlight = Color(0xFAFFFFFF),
                    aeroMidGloss = Color(0x74FFFFFF),
                    aeroBorderTop = Color(0xFFC2E4FA),
                    aeroBorderBottom = Color(0xFF8CC5EA),
                    aeroInnerBevel = Color(0xFAFFFFFF),
                    aeroBackdropTop = Color(ColorUtils.blendARGB(0xFFBCE6FF.toInt(), colorScheme.primary.toArgb(), 0.10f)),
                    aeroBackdropMid = Color(0xFFF2FAFF),
                    aeroBackdropBottom = Color(ColorUtils.blendARGB(0xFFCFF8E7.toInt(), colorScheme.secondary.toArgb(), 0.10f)),
                    aeroHorizonGlow = colorScheme.primary.copy(alpha = 0.24f),
                    aeroBubbleTint = Color(0x98FFFFFF),
                    aeroWaveTint = colorScheme.secondary.copy(alpha = 0.18f)
                )
            }
        } else {
            StillpointThemeStyle(
                preset = preset,
                isDark = resolvedDark,
                isSkeuomorphicAero = false,
                aeroAnimatedBubbles = false,
                customAccentColor = customAccentColorArgb.takeIf { it != 0L }?.let { Color(it.toInt() or (0xFF shl 24)) }
            )
        }
    }

    CompositionLocalProvider(
        LocalStillpointColors provides extendedColors,
        LocalStillpointThemeStyle provides themeStyle,
        LocalAnimationSpeed provides animationSpeed,
        LocalAnimationSpeedMultiplier provides clampedMultiplier
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StillpointTypography,
            shapes = StillpointShapes
        ) {
            // Ensure EVERY composable — including transparent Scaffolds and custom Boxes —
            // inherits high-contrast onBackground instead of Compose's default Color.Black.
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground
            ) {
                ProvideFullScreenOverlayHost(content = content)
            }
        }
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    StillpointTheme(darkTheme = darkTheme, content = content)
}
