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
import android.graphics.Rect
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

    private var tick = 0f
    private val handler = Handler(Looper.getMainLooper())
    private val animRunnable = object : Runnable {
        override fun run() {
            tick += 0.08f
            invalidate()
            handler.postDelayed(this, 45)
        }
    }

    private val sigilBitmaps: Map<RitualElement, Bitmap?> by lazy {
        mapOf(
            RitualElement.SANGUE to BitmapFactory.decodeResource(resources, R.drawable.estigma_1),
            RitualElement.CONHECIMENTO to BitmapFactory.decodeResource(resources, R.drawable.estigma_2),
            RitualElement.MORTE to BitmapFactory.decodeResource(resources, R.drawable.estigma_3),
            RitualElement.ENERGIA to BitmapFactory.decodeResource(resources, R.drawable.estigma_4),
            RitualElement.MEDO to BitmapFactory.decodeResource(resources, R.drawable.hexatombe_sigil)
        )
    }

    private val bgColor = Color.parseColor("#0A0000")

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val maskPaint = Paint().apply {
        style = Paint.Style.FILL
        color = bgColor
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
        val radius = (minOf(width, height) / 2f) * 0.82f
        if (radius <= 0f) return

        val baseColor = when (element) {
            RitualElement.SANGUE -> Color.parseColor("#C41E3A")
            RitualElement.CONHECIMENTO -> Color.parseColor("#FFD24D")
            RitualElement.MORTE -> Color.parseColor("#6E6E78")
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

        // 1. Desenha a imagem do símbolo ritualístico inteira tintada na cor do elemento
        val bmp = sigilBitmaps[element]
        val imgLeft = (cx - radius).toInt()
        val imgTop = (cy - radius).toInt()
        val imgRight = (cx + radius).toInt()
        val imgBottom = (cy + radius).toInt()
        val dstRect = Rect(imgLeft, imgTop, imgRight, imgBottom)

        if (bmp != null) {
            bitmapPaint.colorFilter = PorterDuffColorFilter(baseColor, PorterDuff.Mode.SRC_IN)
            bitmapPaint.alpha = if (rounds == 3) 255 else 215
            canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
        }

        // 2. Oculta as partes ainda não conjuradas com caixas da mesma cor do fundo (#0A0000)
        // Divisão vertical em 3 terços (1/3 revelado por rodada)
        val totalHeight = imgBottom - imgTop
        val revealedBottom = imgTop + ((totalHeight * rounds) / 3f)
        if (rounds < 3) {
            canvas.drawRect(
                0f,
                revealedBottom,
                width.toFloat(),
                height.toFloat(),
                maskPaint
            )
        }

        // 3. Animações do elemento ativo
        when (element) {
            RitualElement.SANGUE -> drawBloodEffects(canvas, cx, cy, radius, baseColor)
            RitualElement.CONHECIMENTO -> drawKnowledgeEffects(canvas, cx, cy, radius, baseColor)
            RitualElement.MORTE -> drawDeathEffects(canvas, cx, cy, radius)
            RitualElement.ENERGIA -> drawEnergyEffects(canvas, cx, cy, radius)
            RitualElement.MEDO -> drawFearEffects(canvas, cx, cy, radius, baseColor)
        }

        // 4. Borda sutil indicando progresso 0/3 -> 3/3
        ringPaint.color = Color.argb(60, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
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
        canvas.drawText("$rounds / 3", cx, height - 10f, textPaint)
    }

    private fun drawBloodEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        fillPaint.color = Color.argb(110, Color.red(color), Color.green(color), Color.blue(color))
        fillPaint.maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
        val count = 5 + rounds * 3
        for (i in 0 until count) {
            val a = (i * (360f / count)) + tick * 12f
            val rad = Math.toRadians(a.toDouble())
            val wobble = sin(tick * 2f + i) * 9f
            val bx = cx + ((radius * 0.9f + wobble) * cos(rad)).toFloat()
            val by = cy + ((radius * 0.9f + wobble) * sin(rad)).toFloat()
            canvas.drawCircle(bx, by, 6f + (i % 3) * 3f, fillPaint)
        }
    }

    private fun drawKnowledgeEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        ringPaint.color = Color.argb(130 + rounds * 40, Color.red(color), Color.green(color), Color.blue(color))
        ringPaint.strokeWidth = 3f
        val path = Path()
        for (i in 0 until 6) {
            val angle = Math.toRadians((i * 60 + tick * 14).toDouble())
            val px = cx + (radius * 0.92f * cos(angle)).toFloat()
            val py = cy + (radius * 0.92f * sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, ringPaint)
    }

    private fun drawDeathEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        fillPaint.color = Color.argb(200, 12, 12, 14)
        fillPaint.maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
        for (i in 0 until 8) {
            val a = Math.toRadians((i * 45 - tick * 16).toDouble())
            val r = radius * (0.55f + 0.35f * sin(tick + i))
            val ox = cx + (r * cos(a)).toFloat()
            val oy = cy + (r * sin(a)).toFloat()
            canvas.drawCircle(ox, oy, 14f, fillPaint)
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
            val a2 = Math.toRadians((startA + 38).toDouble())
            p.moveTo(cx + (radius * 0.55f * cos(a1)).toFloat(), cy + (radius * 0.55f * sin(a1)).toFloat())
            p.lineTo(
                cx + (radius * 0.82f * cos((a1 + a2) / 2)).toFloat() + Random.nextInt(-16, 16),
                cy + (radius * 0.82f * sin((a1 + a2) / 2)).toFloat() + Random.nextInt(-16, 16)
            )
            p.lineTo(cx + (radius * 0.98f * cos(a2)).toFloat(), cy + (radius * 0.98f * sin(a2)).toFloat())
            canvas.drawPath(p, ringPaint)
        }
    }

    private fun drawFearEffects(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        fillPaint.color = Color.argb(48 + rounds * 20, Color.red(color), Color.green(color), Color.blue(color))
        fillPaint.maskFilter = BlurMaskFilter(36f, BlurMaskFilter.Blur.NORMAL)
        val pulse = 0.72f + 0.2f * sin(tick * 1.6f)
        canvas.drawCircle(cx, cy, radius * pulse, fillPaint)
    }
}
