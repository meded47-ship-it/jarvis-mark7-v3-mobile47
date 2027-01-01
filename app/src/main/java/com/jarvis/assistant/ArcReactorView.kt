package com.jarvis.assistant

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mode { IDLE, LISTENING, THINKING, SPEAKING, ALERT }

    var mode: Mode = Mode.IDLE
        set(value) {
            field = value
            invalidate()
        }

    private var phase = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val rBase = minOf(cx, cy) * 0.90f

        val speed = when (mode) {
            Mode.THINKING -> 0.055f
            Mode.ALERT -> 0.065f
            Mode.SPEAKING -> 0.038f
            Mode.LISTENING -> 0.028f
            Mode.IDLE -> 0.014f
        }
        phase += speed

        val color = when (mode) {
            Mode.LISTENING -> Color.parseColor("#7DFFB2")
            Mode.THINKING -> Color.parseColor("#FFB547")
            Mode.ALERT -> Color.parseColor("#FF6B6B")
            Mode.SPEAKING, Mode.IDLE -> Color.parseColor("#4DE1FF")
        }

        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val pulse = 1f + sin(phase * 3f) * if (mode == Mode.SPEAKING || mode == Mode.ALERT) 0.06f else 0.025f

        // Holografik dış hale
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy, rBase * pulse,
            intArrayOf(Color.argb(120, r, g, b), Color.argb(24, r, g, b), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, rBase * pulse, paint)
        paint.shader = null

        // Dış derece çentikleri
        canvas.save()
        canvas.rotate(phase * 18f, cx, cy)
        paint.style = Paint.Style.STROKE
        for (i in 0 until 48) {
            val ang = Math.toRadians((i * 7.5)).toFloat()
            val len = if (i % 4 == 0) 18f else 9f
            paint.strokeWidth = if (i % 4 == 0) 3.5f else 1.8f
            paint.color = Color.argb(if (i % 4 == 0) 190 else 80, r, g, b)
            canvas.drawLine(
                cx + cos(ang) * (rBase * 0.88f - len),
                cy + sin(ang) * (rBase * 0.88f - len),
                cx + cos(ang) * (rBase * 0.88f),
                cy + sin(ang) * (rBase * 0.88f),
                paint
            )
        }
        canvas.restore()

        // Kesikli dış halka
        canvas.save()
        canvas.rotate(-phase * 36f, cx, cy)
        paint.strokeWidth = 5f
        paint.color = Color.argb(145, r, g, b)
        paint.pathEffect = DashPathEffect(floatArrayOf(34f, 16f, 10f, 16f), 0f)
        canvas.drawCircle(cx, cy, rBase * 0.72f, paint)
        paint.pathEffect = null
        canvas.restore()

        // Stark üçlü ark segmenti
        canvas.save()
        canvas.rotate(phase * 70f, cx, cy)
        paint.strokeWidth = 10f
        paint.color = color
        val oval = RectF(
            cx - rBase * 0.52f * pulse, cy - rBase * 0.52f * pulse,
            cx + rBase * 0.52f * pulse, cy + rBase * 0.52f * pulse
        )
        for (i in 0..2) {
            canvas.drawArc(oval, i * 120f + 10f, 78f, false, paint)
        }
        canvas.restore()

        // Merkez üçgen (Mark 7 reaktör izi)
        canvas.save()
        canvas.rotate(-phase * 25f, cx, cy)
        val triR = rBase * 0.25f * pulse
        val path = Path()
        for (i in 0..2) {
            val a = Math.toRadians((i * 120.0 - 90.0)).toFloat()
            val px = cx + cos(a) * triR
            val py = cy + sin(a) * triR
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
        canvas.restore()

        // İç enerji çekirdeği
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy, rBase * 0.26f * pulse,
            intArrayOf(Color.WHITE, color, Color.TRANSPARENT),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, rBase * 0.26f * pulse, paint)
        paint.shader = null

        postInvalidateOnAnimation()
    }
}
