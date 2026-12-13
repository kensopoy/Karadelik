package com.dkajan.blackhole

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.random.Random

class MatrixRainView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789@#$%&*+=-<>?/\\アイウエオカキクケコサシスセソ"
    private val fontSize = 34f
    private var columnCount = 0
    private var drops = IntArray(0)
    private var speeds = IntArray(0)
    private var tick = 0

    private val bgPaint = Paint().apply {
        color = Color.argb(42, 0, 0, 0)
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = fontSize
    }

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(180, 255, 200)
        typeface = Typeface.MONOSPACE
        textSize = fontSize
        isFakeBoldText = true
    }

    private val trailColors = intArrayOf(
        Color.rgb(0, 255, 102),
        Color.rgb(0, 220, 85),
        Color.rgb(0, 180, 68),
        Color.rgb(0, 140, 52),
        Color.rgb(0, 100, 36),
        Color.rgb(0, 65, 22),
        Color.rgb(0, 35, 12)
    )

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        columnCount = (w / fontSize).toInt().coerceAtLeast(1)
        val maxRows = (h / fontSize).toInt().coerceAtLeast(10)
        drops = IntArray(columnCount) { Random.nextInt(-maxRows, maxRows) }
        speeds = IntArray(columnCount) { Random.nextInt(1, 3) }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(3, 8, 4))

        val maxRows = (height / fontSize).toInt() + 12
        tick++

        for (i in 0 until columnCount) {
            val x = i * fontSize
            val headRow = drops[i]

            val chHead = chars[Random.nextInt(chars.length)].toString()
            val headY = headRow * fontSize
            if (headY in 0f..(height + fontSize)) {
                canvas.drawText(chHead, x, headY, headPaint)
            }

            for (t in 1..trailColors.size) {
                val row = headRow - t
                val y = row * fontSize
                if (y in 0f..(height + fontSize)) {
                    textPaint.color = trailColors[t - 1]
                    val ch = chars[((i * 17 + row * 31 + tick / 3) and 0x7FFFFFFF) % chars.length].toString()
                    canvas.drawText(ch, x, y, textPaint)
                }
            }

            if (tick % speeds[i] == 0) {
                drops[i]++
                if (drops[i] - trailColors.size > maxRows && Random.nextFloat() > 0.7f) {
                    drops[i] = Random.nextInt(-12, 0)
                    speeds[i] = Random.nextInt(1, 3)
                }
            }
        }

        postInvalidateDelayed(45L)
    }
}
