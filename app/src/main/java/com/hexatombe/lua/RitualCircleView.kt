package com.hexatombe.lua

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class RitualElement(val label: String) {
    SANGUE("Sangue"),
    CONHECIMENTO("Conhecimento"),
    MORTE("Morte"),
    ENERGIA("Energia"),
    MEDO("Medo")
}

class RitualCircleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var element: RitualElement = RitualElement.SANGUE
        set(value) {
            field = value
            invalidate()
        }

    var rounds: Int = 0
        set(value) {
            field = value.coerceIn(0, 3)
            invalidate()
        }

    private var tick = 0f
    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            tick += 0.08f
            invalidate()
            handler.postDelayed(this, 45)
        }
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.post(animRunnable)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(animRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (minOf(width, height) / 2f) * 0.78f
        if (radius <= 0f) return

        val baseColor = when (element) {
            RitualElement.SANGUE -> Color.parseColor("#C41E3A")
            RitualElement.CONHECIMENTO -> Color.parseColor("#FFD24D")
            RitualElement.MORTE -> Color.parseColor("#444444")
            RitualElement.ENERGIA -> {
                val colors = listOf(
                    Color.parseColor("#FF3CAC"),
                    Color.parseColor("#9D4EDD"),
                    Color.parseColor("#00F5A0")
                )
                colors[(tick.toInt() / 3) % colors.size]
            }
            RitualElement.MEDO -> Color.parseColor("#00E5FF")
        }

        // Fundo sutil do círculo
        ringPaint.color = Color.argb(55, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        ringPaint.strokeWidth = 8f
        ringPaint.maskFilter = null
        canvas.drawCircle(cx, cy, radius, ringPaint)

        // Efeito específico de cada elemento
        when (element) {
            RitualElement.SANGUE -> drawBloodEffects(canvas, cx, cy, radius, baseColor)
            RitualElement.CONHECIMENTO -> drawKnowledgeEffects(canvas, cx, cy, radius, baseColor)
            RitualElement.MORTE -> drawDeathEffects(canvas, cx, cy, radius)
            RitualElement.ENERGIA -> drawEnergyEffects(canvas, cx, cy, radius)
            RitualElement.MEDO -> drawFearEffects(canvas, cx, cy, radius, baseColor)
        }

        // Arco preenchido conforme rodadas (1/3, 2/3, 3/3)
        if (rounds > 0) {
            val sweep = (rounds / 3f) * 360f
            val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

            glowPaint.color = baseColor
            glowPaint.strokeWidth = 18f
            glowPaint.maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
            canvas.drawArc(rect, -90f, sweep, false, glowPaint)

            ringPaint.color = baseColor
            ringPaint.strokeWidth = 10f
            canvas.drawArc(rect, -90f, sweep, false, ringPaint)

            // Círculo interno secundário
            val innerRect = RectF(cx - radius * 0.72f, cy - radius * 0.72f, cx + radius * 0.72f, cy + radius * 0.72f)
            ringPaint.strokeWidth = 4f
            canvas.drawArc(innerRect, 90f, sweep, false, ringPaint)
        }

        // Marcadores das 3 rodadas
        for (i in 0 until 3) {
            val angle = Math.toRadians((-90 + i * 120).toDouble())
            val mx = cx + (radius * cos(angle)).toFloat()
            val my = cy + (radius * sin(angle)).toFloat()
            fillPaint.color = if (i < rounds) baseColor else Color.parseColor("#333333")
            fillPaint.maskFilter = if (i < rounds) BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL) else null
            canvas.drawCircle(mx, my, 12f, fillPaint)
        }

        textPaint.color = if (rounds == 3) baseColor else Color.parseColor("#F5E6E6")
        textPaint.textSize = radius * 0.28f
        canvas.drawText("$rounds / 3", cx, cy + radius * 0.1f, textPaint)
    }

    private fun drawBloodEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        fillPaint.color = Color.argb(95, Color.red(color), Color.green(color), Color.blue(color))
        fillPaint.maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
        val count = 6 + rounds * 3
        for (i in 0 until count) {
            val a = (i * (360f / count)) + tick * 12f
            val rad = Math.toRadians(a.toDouble())
            val wobble = sin(tick * 2f + i) * 10f
            val bx = cx + ((radius * 0.85f + wobble) * cos(rad)).toFloat()
            val by = cy + ((radius * 0.85f + wobble) * sin(rad)).toFloat()
            canvas.drawCircle(bx, by, 7f + (i % 3) * 3f, fillPaint)
        }
    }

    private fun drawKnowledgeEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        ringPaint.color = Color.argb(120 + rounds * 40, Color.red(color), Color.green(color), Color.blue(color))
        ringPaint.strokeWidth = 3f
        val path = Path()
        val pts = 6
        for (i in 0 until pts) {
            val angle = Math.toRadians((i * 60 + tick * 15).toDouble())
            val px = cx + (radius * 0.68f * cos(angle)).toFloat()
            val py = cy + (radius * 0.68f * sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, ringPaint)
    }

    private fun drawDeathEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        fillPaint.color = Color.argb(190, 12, 12, 14)
        fillPaint.maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
        for (i in 0 until 8) {
            val a = Math.toRadians((i * 45 - tick * 18).toDouble())
            val r = radius * (0.45f + 0.35f * sin(tick + i))
            val ox = cx + (r * cos(a)).toFloat()
            val oy = cy + (r * sin(a)).toFloat()
            canvas.drawCircle(ox, oy, 16f, fillPaint)
        }
    }

    private fun drawEnergyEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val chaosColors = listOf(
            Color.parseColor("#FF3CAC"),
            Color.parseColor("#9D4EDD"),
            Color.parseColor("#00F5A0")
        )
        val arcs = 3 + rounds * 2
        for (i in 0 until arcs) {
            ringPaint.color = chaosColors[(i + tick.toInt()) % chaosColors.size]
            ringPaint.strokeWidth = 4f
            val startA = Random.nextFloat() * 360f
            val p = Path()
            val a1 = Math.toRadians(startA.toDouble())
            val a2 = Math.toRadians((startA + 40).toDouble())
            p.moveTo(cx + (radius * 0.5f * cos(a1)).toFloat(), cy + (radius * 0.5f * sin(a1)).toFloat())
            p.lineTo(
                cx + (radius * 0.78f * cos((a1 + a2) / 2)).toFloat() + Random.nextInt(-18, 18),
                cy + (radius * 0.78f * sin((a1 + a2) / 2)).toFloat() + Random.nextInt(-18, 18)
            )
            p.lineTo(cx + (radius * 0.95f * cos(a2)).toFloat(), cy + (radius * 0.95f * sin(a2)).toFloat())
            canvas.drawPath(p, ringPaint)
        }
    }

    private fun drawFearEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        fillPaint.color = Color.argb(45 + rounds * 20, Color.red(color), Color.green(color), Color.blue(color))
        fillPaint.maskFilter = BlurMaskFilter(36f, BlurMaskFilter.Blur.NORMAL)
        val pulse = 0.7f + 0.2f * sin(tick * 1.6f)
        canvas.drawCircle(cx, cy, radius * pulse, fillPaint)
    }
}
