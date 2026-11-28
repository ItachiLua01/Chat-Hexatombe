package com.hexatombe.lua

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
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

    var ritualName: String = "Ritual"
        set(value) {
            field = value
            invalidate()
        }

    private var customBitmap: Bitmap? = null

    fun setSymbolDrawable(resName: String?) {
        if (resName.isNullOrBlank()) {
            customBitmap = null
        } else {
            val resId = context.resources.getIdentifier(resName, "drawable", context.packageName)
            customBitmap = if (resId != 0) {
                BitmapFactory.decodeResource(resources, resId)
            } else {
                null
            }
        }
        invalidate()
    }

    private var tick = 0f
    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            tick += 0.06f
            invalidate()
            handler.postDelayed(this, 33)
        }
    }

    private val defaultBitmaps: Map<RitualElement, Bitmap?> by lazy {
        mapOf(
            RitualElement.SANGUE to BitmapFactory.decodeResource(resources, R.drawable.estigma_1),
            RitualElement.CONHECIMENTO to BitmapFactory.decodeResource(resources, R.drawable.estigma_2),
            RitualElement.MORTE to BitmapFactory.decodeResource(resources, R.drawable.estigma_3),
            RitualElement.ENERGIA to BitmapFactory.decodeResource(resources, R.drawable.estigma_4),
            RitualElement.MEDO to BitmapFactory.decodeResource(resources, R.drawable.hexatombe_sigil)
        )
    }

    private val energyPalette = intArrayOf(
        Color.parseColor("#FF3CAC"), // Rosa
        Color.parseColor("#9D4EDD"), // Roxo
        Color.parseColor("#00F5A0"), // Verde
        Color.parseColor("#00E5FF")  // Ciano
    )

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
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

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val clamped = t.coerceIn(0f, 1f)
        val a = (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * clamped).toInt()
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * clamped).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * clamped).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * clamped).toInt()
        return Color.argb(a, r, g, b)
    }

    private fun smoothEnergyColor(phaseOffset: Float = 0f): Int {
        val pos = ((tick * 0.45f) + phaseOffset) % energyPalette.size
        val idx0 = pos.toInt() % energyPalette.size
        val idx1 = (idx0 + 1) % energyPalette.size
        val frac = pos - pos.toInt()
        // Smoothstep for extra fluid transition
        val smoothT = frac * frac * (3f - 2f * frac)
        return lerpColor(energyPalette[idx0], energyPalette[idx1], smoothT)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val labelReserve = 34f
        val availH = (height - labelReserve).coerceAtLeast(1f)
        val cx = width / 2f
        val cy = availH / 2f
        val radius = (minOf(width.toFloat(), availH) / 2f) * 0.84f
        if (radius <= 0f) return

        val baseColor = when (element) {
            RitualElement.SANGUE -> Color.parseColor("#D61C38")
            RitualElement.CONHECIMENTO -> Color.parseColor("#FFD24D")
            RitualElement.MORTE -> Color.parseColor("#757582")
            RitualElement.ENERGIA -> smoothEnergyColor(0f)
            RitualElement.MEDO -> Color.parseColor("#00E5FF")
        }

        // 1. Símbolo do ritual selecionado (centralizado no círculo base, com ocultação radial)
        val bmp = customBitmap ?: defaultBitmaps[element]
        if (bmp != null && rounds > 0 && bmp.width > 0 && bmp.height > 0) {
            val maxDim = radius * 1.66f
            val scale = minOf(maxDim / bmp.width.toFloat(), maxDim / bmp.height.toFloat())
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val dstRect = RectF(
                cx - drawW / 2f,
                cy - drawH / 2f,
                cx + drawW / 2f,
                cy + drawH / 2f
            )

            canvas.save()
            if (rounds < 3) {
                val clipRadius = radius * 1.15f
                val clipOval = RectF(cx - clipRadius, cy - clipRadius, cx + clipRadius, cy + clipRadius)
                val sweepAngle = (rounds / 3f) * 360f
                val clipPath = Path().apply {
                    moveTo(cx, cy)
                    arcTo(clipOval, -90f, sweepAngle, false)
                    close()
                }
                canvas.clipPath(clipPath)
            }
            bitmapPaint.maskFilter = null
            bitmapPaint.colorFilter = PorterDuffColorFilter(baseColor, PorterDuff.Mode.SRC_IN)
            bitmapPaint.alpha = if (rounds == 3) 255 else 230
            canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
            canvas.restore()
        }

        // 2. Animações aprimoradas por elemento
        when (element) {
            RitualElement.SANGUE -> drawBloodEffects(canvas, cx, cy, radius, baseColor)
            RitualElement.CONHECIMENTO -> drawKnowledgeEffects(canvas, cx, cy, radius, baseColor)
            RitualElement.MORTE -> drawDeathEffects(canvas, cx, cy, radius)
            RitualElement.ENERGIA -> drawEnergyEffects(canvas, cx, cy, radius)
            RitualElement.MEDO -> drawFearEffects(canvas, cx, cy, radius, baseColor)
        }

        // 3. Anel de progresso 0/3 -> 3/3
        ringPaint.color = Color.argb(65, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        ringPaint.strokeWidth = 4f
        canvas.drawCircle(cx, cy, radius, ringPaint)

        if (rounds > 0) {
            val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            ringPaint.color = baseColor
            ringPaint.strokeWidth = 7f
            canvas.drawArc(rect, -90f, (rounds / 3f) * 360f, false, ringPaint)
        }

        textPaint.color = if (rounds == 3) baseColor else Color.parseColor("#E6D5D5")
        textPaint.textSize = 28f
        canvas.drawText("$rounds / 3", cx, height - 8f, textPaint)
    }

    private fun drawBloodEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        fillPaint.color = Color.argb(125, Color.red(color), Color.green(color), Color.blue(color))
        fillPaint.maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
        val count = 8 + rounds * 4
        for (i in 0 until count) {
            val a = (i * (360f / count)) + tick * 10f
            val rad = Math.toRadians(a.toDouble())
            val drip = sin(tick * 2.4f + i * 0.9f) * 14f
            val bx = cx + ((radius * 0.88f + drip) * cos(rad)).toFloat()
            val by = cy + ((radius * 0.88f + drip) * sin(rad)).toFloat()
            canvas.drawCircle(bx, by, 5f + (i % 4) * 3f, fillPaint)
        }
    }

    private fun drawKnowledgeEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        ringPaint.color = Color.argb(150 + rounds * 35, Color.red(color), Color.green(color), Color.blue(color))
        ringPaint.strokeWidth = 3f
        for (layer in 0..1) {
            val path = Path()
            val dir = if (layer == 0) 1 else -1
            val scale = if (layer == 0) 0.94f else 0.72f
            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60 + tick * 14 * dir).toDouble())
                val px = cx + (radius * scale * cos(angle)).toFloat()
                val py = cy + (radius * scale * sin(angle)).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            canvas.drawPath(path, ringPaint)
        }
    }

    private fun drawDeathEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        fillPaint.color = Color.argb(215, 10, 10, 12)
        fillPaint.maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
        for (i in 0 until 12) {
            val a = Math.toRadians((i * 30 - tick * 18).toDouble())
            val r = radius * (0.45f + 0.45f * sin(tick * 1.3f + i))
            val ox = cx + (r * cos(a)).toFloat()
            val oy = cy + (r * sin(a)).toFloat()
            canvas.drawCircle(ox, oy, 12f + (i % 3) * 4f, fillPaint)
        }
    }

    private fun drawEnergyEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val arcs = 4 + rounds * 3
        for (i in 0 until arcs) {
            ringPaint.color = smoothEnergyColor(i * 0.55f)
            ringPaint.strokeWidth = 4f
            val startA = Random.nextFloat() * 360f
            val p = Path()
            val a1 = Math.toRadians(startA.toDouble())
            val a2 = Math.toRadians((startA + 42).toDouble())
            p.moveTo(cx + (radius * 0.45f * cos(a1)).toFloat(), cy + (radius * 0.45f * sin(a1)).toFloat())
            p.lineTo(
                cx + (radius * 0.72f * cos((a1 + a2) / 2)).toFloat() + Random.nextInt(-20, 20),
                cy + (radius * 0.72f * sin((a1 + a2) / 2)).toFloat() + Random.nextInt(-20, 20)
            )
            p.lineTo(cx + (radius * 0.98f * cos(a2)).toFloat(), cy + (radius * 0.98f * sin(a2)).toFloat())
            canvas.drawPath(p, ringPaint)
        }
    }

    private fun drawFearEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        fillPaint.color = Color.argb(42 + rounds * 20, Color.red(color), Color.green(color), Color.blue(color))
        fillPaint.maskFilter = BlurMaskFilter(38f, BlurMaskFilter.Blur.NORMAL)
        val pulse1 = 0.65f + 0.25f * sin(tick * 1.5f)
        val pulse2 = 0.85f + 0.15f * cos(tick * 1.2f)
        canvas.drawCircle(cx, cy, radius * pulse1, fillPaint)
        canvas.drawCircle(cx, cy, radius * pulse2, fillPaint)
    }
}
