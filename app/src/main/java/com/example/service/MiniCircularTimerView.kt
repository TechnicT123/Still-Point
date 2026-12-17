package com.example.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import com.example.R
import kotlin.math.min

/**
 * Compact circular floating countdown clock overlay (~58dp diameter) showing
 * a progress sweep ring around a centered countdown readout. Supports custom
 * theme accent colors and glossy Frutiger Aero skeuomorphic glass rendering.
 */
class MiniCircularTimerView(context: Context) : View(context) {

    private var countdownText: String = "0:00"
    private var progressFraction: Float = 1f
    private var warningState: Boolean = false
    private var accentColorInt: Int = DEFAULT_ACCENT_COLOR
    private var aeroGlassStyle: Boolean = false
    private var overlayScale: Float = 1.0f

    private var sizePx = dp(58f).toInt()
    private var strokePx = dp(4f)
    private var borderPx = dp(1.25f)
    private val arcRect = RectF()
    private val glossRect = RectF()

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = "#EE10211C".toColorInt()
    }

    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = borderPx
        color = "#557BE0C2".toColorInt()
    }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        color = "#2C4740".toColorInt()
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        strokeCap = Paint.Cap.ROUND
        color = DEFAULT_ACCENT_COLOR
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        textSize = sp(12.5f)
        val rubik = try {
            ResourcesCompat.getFont(context, R.font.rubik)
        } catch (_: Exception) {
            null
        }
        typeface = Typeface.create(rubik ?: Typeface.SANS_SERIF, Typeface.BOLD)
        fontFeatureSettings = "tnum"
    }

    init {
        elevation = dp(8f)
        contentDescription = "Session timer. Double-tap to hide for 10 seconds."
    }

    fun update(
        countdown: String,
        progress: Float,
        isWarning: Boolean,
        accentColor: Int = DEFAULT_ACCENT_COLOR,
        isAeroStyle: Boolean = false,
        scale: Float = 1.0f
    ) {
        val safeProgress = if (progress.isNaN() || progress.isInfinite()) 0f else progress.coerceIn(0f, 1f)
        val safeScale = if (scale.isNaN() || scale.isInfinite()) 1.0f else scale.coerceIn(0.75f, 1.45f)
        val scaleChanged = kotlin.math.abs(overlayScale - safeScale) > 0.005f
        if (!scaleChanged &&
            countdownText == countdown &&
            progressFraction == safeProgress &&
            warningState == isWarning &&
            accentColorInt == accentColor &&
            aeroGlassStyle == isAeroStyle
        ) {
            return
        }
        countdownText = countdown
        progressFraction = safeProgress
        warningState = isWarning
        accentColorInt = accentColor
        aeroGlassStyle = isAeroStyle
        if (scaleChanged) {
            overlayScale = safeScale
            sizePx = dp(58f * overlayScale).toInt().coerceAtLeast(dp(42f).toInt())
            strokePx = dp(4f * overlayScale)
            borderPx = dp(1.25f * overlayScale)
            outerBorderPaint.strokeWidth = borderPx
            trackPaint.strokeWidth = strokePx
            progressPaint.strokeWidth = strokePx
        }

        val ringColor = if (isWarning) WARNING_ACCENT_COLOR else accentColor
        progressPaint.color = ringColor
        if (isAeroStyle) {
            outerBorderPaint.color = Color.argb(115, 220, 240, 255)
            trackPaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 56)
        } else {
            outerBorderPaint.color = ColorUtils.setAlphaComponent(ringColor, 110)
            trackPaint.color = ColorUtils.blendARGB("#10211C".toColorInt(), ringColor, 0.24f)
            backgroundPaint.shader = null
            backgroundPaint.color = ColorUtils.blendARGB("#EE0D1916".toColorInt(), accentColor, 0.10f)
        }
        textPaint.color = if (isWarning) "#FFB591".toColorInt() else Color.WHITE
        val baseSp = if (countdown.length > 5) 10.5f else 12.5f
        textPaint.textSize = sp(baseSp * overlayScale)
        contentDescription = "Remaining time $countdown. Double-tap to hide for 10 seconds."
        updateAeroShaders(width.toFloat(), height.toFloat())
        if (scaleChanged) {
            requestLayout()
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAeroShaders(w.toFloat(), h.toFloat())
    }

    private fun updateAeroShaders(w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        if (aeroGlassStyle) {
            val topColor = ColorUtils.blendARGB("#EE1D3B56".toColorInt(), accentColorInt, 0.28f)
            val bottomColor = ColorUtils.blendARGB("#F50C1B29".toColorInt(), accentColorInt, 0.14f)
            backgroundPaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                topColor, bottomColor,
                Shader.TileMode.CLAMP
            )
            glossPaint.shader = LinearGradient(
                0f, 0f, 0f, h * 0.50f,
                Color.argb(95, 255, 255, 255),
                Color.argb(8, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        } else {
            backgroundPaint.shader = null
            glossPaint.shader = null
        }
    }

    internal fun currentCountdown(): String = countdownText
    internal fun currentProgress(): Float = progressFraction
    internal fun isWarningState(): Boolean = warningState
    internal fun currentScale(): Float = overlayScale

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) / 2f - borderPx

        canvas.drawCircle(cx, cy, radius, backgroundPaint)

        if (aeroGlassStyle) {
            val inset = radius * 0.16f
            glossRect.set(
                cx - radius + inset,
                cy - radius + borderPx * 1.5f,
                cx + radius - inset,
                cy + radius * 0.08f
            )
            canvas.drawOval(glossRect, glossPaint)
        }

        canvas.drawCircle(cx, cy, radius, outerBorderPaint)

        val ringInset = borderPx + dp(3.5f * overlayScale) + strokePx / 2f
        arcRect.set(ringInset, ringInset, w - ringInset, h - ringInset)
        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        val sweep = (progressFraction * 360f).coerceIn(0f, 360f)
        if (sweep > 0.5f) {
            canvas.drawArc(arcRect, -90f, sweep, false, progressPaint)
        }

        val fm = textPaint.fontMetrics
        val baselineY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(countdownText, cx, baselineY, textPaint)
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    companion object {
        private val DEFAULT_ACCENT_COLOR = "#7BE0C2".toColorInt()
        private val WARNING_ACCENT_COLOR = "#FF9E64".toColorInt()
    }
}
