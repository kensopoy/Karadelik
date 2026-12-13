package com.dkajan.blackhole

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

class EmeraldWaveBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bgPaint = Paint().apply {
        color = Color.parseColor("#FAF5E8")
        style = Paint.Style.FILL
    }

    private val patternPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EFE9D6")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val emeraldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val emeraldLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#136F46")
        style = Paint.Style.FILL
    }

    private val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D4AF37")
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }

    private val topPath = Path()
    private val topInnerPath = Path()
    private val topGoldPath = Path()
    private val bottomPath = Path()
    private val bottomInnerPath = Path()
    private val bottomGoldPath = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val wf = w.toFloat()
        val hf = h.toFloat()

        emeraldPaint.shader = LinearGradient(
            0f, 0f, wf, hf * 0.25f,
            Color.parseColor("#043B24"),
            Color.parseColor("#0D6942"),
            Shader.TileMode.CLAMP
        )

        // Top-left curved emerald wave
        topPath.reset()
        topPath.moveTo(0f, 0f)
        topPath.lineTo(wf * 0.54f, 0f)
        topPath.cubicTo(wf * 0.36f, hf * 0.08f, wf * 0.16f, hf * 0.14f, 0f, hf * 0.25f)
        topPath.close()

        topInnerPath.reset()
        topInnerPath.moveTo(0f, 0f)
        topInnerPath.lineTo(wf * 0.42f, 0f)
        topInnerPath.cubicTo(wf * 0.26f, hf * 0.06f, wf * 0.12f, hf * 0.11f, 0f, hf * 0.18f)
        topInnerPath.close()

        topGoldPath.reset()
        topGoldPath.moveTo(wf * 0.54f, 0f)
        topGoldPath.cubicTo(wf * 0.36f, hf * 0.08f, wf * 0.16f, hf * 0.14f, 0f, hf * 0.25f)

        // Bottom curved emerald wave
        bottomPath.reset()
        bottomPath.moveTo(0f, hf)
        bottomPath.lineTo(0f, hf * 0.91f)
        bottomPath.cubicTo(wf * 0.32f, hf * 0.96f, wf * 0.68f, hf * 0.93f, wf, hf * 0.87f)
        bottomPath.lineTo(wf, hf)
        bottomPath.close()

        bottomInnerPath.reset()
        bottomInnerPath.moveTo(0f, hf)
        bottomInnerPath.lineTo(0f, hf * 0.94f)
        bottomInnerPath.cubicTo(wf * 0.35f, hf * 0.98f, wf * 0.72f, hf * 0.95f, wf, hf * 0.90f)
        bottomInnerPath.lineTo(wf, hf)
        bottomInnerPath.close()

        bottomGoldPath.reset()
        bottomGoldPath.moveTo(0f, hf * 0.91f)
        bottomGoldPath.cubicTo(wf * 0.32f, hf * 0.96f, wf * 0.68f, hf * 0.93f, wf, hf * 0.87f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle geometric diamond lattice in top area
        val step = 76f
        val maxY = height * 0.35f
        var y = 0f
        while (y < maxY) {
            var x = 0f
            while (x < width) {
                canvas.drawLine(x, y + step / 2f, x + step / 2f, y, patternPaint)
                canvas.drawLine(x + step / 2f, y, x + step, y + step / 2f, patternPaint)
                canvas.drawLine(x + step, y + step / 2f, x + step / 2f, y + step, patternPaint)
                canvas.drawLine(x + step / 2f, y + step, x, y + step / 2f, patternPaint)
                x += step
            }
            y += step
        }

        canvas.drawPath(topPath, emeraldPaint)
        canvas.drawPath(topInnerPath, emeraldLightPaint)
        canvas.drawPath(topGoldPath, goldPaint)

        canvas.drawPath(bottomPath, emeraldPaint)
        canvas.drawPath(bottomInnerPath, emeraldLightPaint)
        canvas.drawPath(bottomGoldPath, goldPaint)
    }
}
