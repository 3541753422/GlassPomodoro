package com.suiying.glasspomodoro

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * 蓝白玻璃风格的背景：浅蓝渐变底 + 几团柔和光斑，营造磨砂玻璃的通透感。
 */
class GlassBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        basePaint.shader = LinearGradient(
            0f, 0f, w * 0.2f, h,
            intArrayOf(0xFFF8FCFF.toInt(), 0xFFE6F3FF.toInt(), 0xFFD3E9FF.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, basePaint)

        drawBlob(canvas, w * 0.86f, h * 0.08f, w * 0.62f, 0x887FB8FF.toInt())
        drawBlob(canvas, w * 0.04f, h * 0.34f, w * 0.58f, 0x66A9D8FF.toInt())
        drawBlob(canvas, w * 0.92f, h * 0.60f, w * 0.52f, 0x66FFFFFF.toInt())
        drawBlob(canvas, w * 0.38f, h * 1.02f, w * 0.72f, 0x66BBDDFF.toInt())
    }

    private fun drawBlob(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        blobPaint.shader = RadialGradient(
            cx, cy, radius,
            color, color and 0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, blobPaint)
    }
}
