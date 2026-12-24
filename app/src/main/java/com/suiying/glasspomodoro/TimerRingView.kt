package com.suiying.glasspomodoro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 玻璃质感环形进度：半透明轨道、渐变进度弧、光晕圆点与玻璃内盘。
 */
class TimerRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14f * density
        strokeCap = Paint.Cap.ROUND
        color = 0x33FFFFFF
    }

    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val innerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = 0x80FFFFFF.toInt()
    }

    private val glowArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 28f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val knobGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
        color = 0x66FFFFFF
    }

    private val ringRect = RectF()
    private val shineRect = RectF()
    private var centerX = 0f
    private var centerY = 0f
    private var radius = 0f

    private var accent = 0xFF2E7CF6.toInt()
    private var accentLight = 0xFF8CC5FF.toInt()
    private var appliedMode: SessionType? = null

    private var targetProgress = 0f
    private var shownProgress = 0f
    private var animating = false

    private val animStep = object : Runnable {
        override fun run() {
            val diff = targetProgress - shownProgress
            if (abs(diff) < 0.0008f) {
                shownProgress = targetProgress
                animating = false
                invalidate()
                return
            }
            shownProgress += diff * 0.18f
            invalidate()
            postOnAnimation(this)
        }
    }

    fun setMode(mode: SessionType) {
        if (appliedMode == mode) return
        appliedMode = mode
        when (mode) {
            SessionType.FOCUS -> {
                accent = 0xFF2E7CF6.toInt()
                accentLight = 0xFF8CC5FF.toInt()
            }
            SessionType.SHORT_BREAK -> {
                accent = 0xFF2FA8E0.toInt()
                accentLight = 0xFF8FE0FF.toInt()
            }
            SessionType.LONG_BREAK -> {
                accent = 0xFF5B7CFA.toInt()
                accentLight = 0xFFA9BCFF.toInt()
            }
        }
        updateArcShader()
        invalidate()
    }

    fun setProgress(progress: Float) {
        targetProgress = progress.coerceIn(0f, 1f)
        if (!animating && abs(targetProgress - shownProgress) > 0.0008f) {
            animating = true
            postOnAnimation(animStep)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        val padding = 22f * density
        radius = (minOf(w, h) / 2f - padding).coerceAtLeast(1f)
        ringRect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)

        val innerRadius = (radius - 26f * density).coerceAtLeast(1f)
        innerPaint.shader = RadialGradient(
            centerX - innerRadius * 0.35f,
            centerY - innerRadius * 0.45f,
            innerRadius * 1.6f,
            intArrayOf(0x99FFFFFF.toInt(), 0x40FFFFFF.toInt(), 0x1AFFFFFF.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        val shineRadius = (innerRadius - 8f * density).coerceAtLeast(1f)
        shineRect.set(centerX - shineRadius, centerY - shineRadius, centerX + shineRadius, centerY + shineRadius)

        updateArcShader()
    }

    private fun updateArcShader() {
        if (radius <= 0f) return
        val shader = SweepGradient(
            centerX, centerY,
            intArrayOf(accent, accentLight, accent),
            floatArrayOf(0f, 0.5f, 1f)
        )
        val matrix = Matrix()
        matrix.setRotate(-90f, centerX, centerY)
        shader.setLocalMatrix(matrix)
        arcPaint.shader = shader
        glowArcPaint.color = (accent and 0x00FFFFFF) or 0x55000000
        knobGlowPaint.color = (accent and 0x00FFFFFF) or 0x66000000
    }

    override fun onDraw(canvas: Canvas) {
        if (radius <= 0f) return

        canvas.drawCircle(centerX, centerY, radius, trackPaint)

        val innerRadius = (radius - 26f * density).coerceAtLeast(1f)
        canvas.drawCircle(centerX, centerY, innerRadius, innerPaint)
        canvas.drawCircle(centerX, centerY, innerRadius, innerStrokePaint)

        canvas.drawArc(shineRect, 198f, 64f, false, shinePaint)
        canvas.drawArc(shineRect, 18f, 30f, false, shinePaint)

        val sweep = 360f * shownProgress
        if (sweep > 0.5f) {
            canvas.drawArc(ringRect, -90f, sweep, false, glowArcPaint)
            canvas.drawArc(ringRect, -90f, sweep, false, arcPaint)

            val endAngle = Math.toRadians((-90f + sweep).toDouble())
            val knobX = centerX + (cos(endAngle) * radius).toFloat()
            val knobY = centerY + (sin(endAngle) * radius).toFloat()
            canvas.drawCircle(knobX, knobY, 14f * density, knobGlowPaint)
            canvas.drawCircle(knobX, knobY, 7f * density, knobPaint)
        }
    }
}
