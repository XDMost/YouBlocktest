package com.most.youblock

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.most.youblock.game.GameMenuBridge
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Меню игры на Canvas в стиле конструктора:
 * тёмные скруглённые карточки с тонкой рамкой, светлые иконки,
 * активная кнопка заливается светлым, как выбранная вкладка.
 * Касания вне меню проходят к игре, поэтому переключение сцен работает.
 */
class MenuOverlayView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    // Палитра конструктора
    private val colorPanel = 0xFF2C2C2C.toInt()
    private val colorCard = 0xFF383838.toInt()
    private val colorBorder = 0xFF4A4A4A.toInt()
    private val colorText = 0xFFE4E6DE.toInt()
    private val colorDark = 0xFF2C2C2C.toInt()
    private val colorShadow = 0x80000000.toInt()

    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val iconP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()

    private var progress = 0f
    private var open = false
    private var consumed = false
    private var animator: ValueAnimator? = null

    private val mainHalf get() = dp(26f)
    private val subHalf get() = dp(24f)
    private val gap get() = dp(64f)
    private val margin get() = dp(14f)
    private val radius get() = dp(14f)

    private fun isHorizontal(): Boolean = width > height
    private fun mainCx() = width - margin - mainHalf
    private fun mainCy() = margin + mainHalf
    private fun subCx(i: Int) = if (isHorizontal()) mainCx() - gap * i else mainCx()
    private fun subCy(i: Int) = if (isHorizontal()) mainCy() else mainCy() + gap * i

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = mainCx()
        val cy = mainCy()
        val e = smooth(progress)
        if (progress > 0.001f) drawPanel(canvas, cx, cy, e)
        for (i in 1..5) {
            val s = itemScale(i)
            if (s > 0.001f) drawSubItem(canvas, subCx(i), subCy(i), s, i)
        }
        drawMainButton(canvas, cx, cy, e)
    }

    // ---------- Отрисовка ----------

    /** Панель вырастает влево в горизонтальном режиме и вниз — в вертикальном. */
    private fun drawPanel(c: Canvas, cx: Float, cy: Float, e: Float) {
        val half = dp(31f)
        if (isHorizontal()) {
            val right = cx + mainHalf
            val fullLeft = cx - gap * 5 - subHalf - dp(12f)
            val left = right - (right - fullLeft) * e
            val r = minOf(dp(20f), (right - left) / 2f).coerceAtLeast(0f)
            rect.set(left, cy - half, right, cy + half)
            fillP.setShadowLayer(dp(10f), 0f, dp(5f), colorShadow)
            fillP.color = colorPanel
            c.drawRoundRect(rect, r, r, fillP)
            fillP.clearShadowLayer()
            strokeP.color = colorBorder
            strokeP.strokeWidth = dp(1f)
            c.drawRoundRect(rect, r, r, strokeP)
        } else {
            val top = cy - mainHalf
            val fullBottom = cy + gap * 5 + subHalf + dp(12f)
            val bottom = top + (fullBottom - top) * e
            val r = minOf(dp(20f), (bottom - top) / 2f).coerceAtLeast(0f)
            rect.set(cx - half, top, cx + half, bottom)
            fillP.setShadowLayer(dp(10f), 0f, dp(5f), colorShadow)
            fillP.color = colorPanel
            c.drawRoundRect(rect, r, r, fillP)
            fillP.clearShadowLayer()
            strokeP.color = colorBorder
            strokeP.strokeWidth = dp(1f)
            c.drawRoundRect(rect, r, r, strokeP)
        }
    }

    /** Карточка: заливка, тонкая рамка, опциональная тень. */
    private fun drawCard(c: Canvas, cx: Float, cy: Float, half: Float, fill: Int, shadow: Boolean) {
        val r = radius.coerceAtMost(half)
        rect.set(cx - half, cy - half, cx + half, cy + half)
        if (shadow) fillP.setShadowLayer(dp(10f), 0f, dp(5f), colorShadow)
        fillP.color = fill
        c.drawRoundRect(rect, r, r, fillP)
        fillP.clearShadowLayer()
        strokeP.color = colorBorder
        strokeP.strokeWidth = dp(1f)
        c.drawRoundRect(rect, r, r, strokeP)
    }

    private fun drawMainButton(c: Canvas, cx: Float, cy: Float, e: Float) {
        drawCard(c, cx, cy, mainHalf, colorCard, shadow = true)
        iconP.color = colorText
        iconP.strokeWidth = dp(2.8f)
        val d = dp(8f) * (1f - e)
        val len = dp(22f)
        drawBar(c, cx, cy - d, len, 45f * e)
        drawBar(c, cx, cy, len * (1f - e), 0f)
        drawBar(c, cx, cy + d, len, -45f * e)
    }

    /** Полоска заданной длины, повёрнутая на угол, с центром в (x, y). */
    private fun drawBar(c: Canvas, x: Float, y: Float, len: Float, angleDeg: Float) {
        if (len < 1f) return
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = (cos(rad) * len / 2).toFloat()
        val dy = (sin(rad) * len / 2).toFloat()
        c.drawLine(x - dx, y - dy, x + dx, y + dy, iconP)
    }

    private fun drawSubItem(c: Canvas, cx: Float, cy: Float, s: Float, i: Int) {
        val half = subHalf * s
        if (i == 1) {
            // Координаты: при включении кнопка заливается светлым, как выбранная вкладка
            val active = GameMenuBridge.showCoords
            drawCard(c, cx, cy, half, if (active) colorText else colorCard, shadow = false)
            val sq = dp(9f) * s
            iconP.color = if (active) colorDark else colorText
            iconP.strokeWidth = dp(2.4f)
            rect.set(cx - sq, cy - sq, cx + sq, cy + sq)
            c.drawRoundRect(rect, dp(3f), dp(3f), iconP)
        } else if (i == 2) {
            // Отладка: три столбика, заливаются, когда включено
            val active = GameMenuBridge.showDebug
            drawCard(c, cx, cy, half, if (active) colorText else colorCard, shadow = false)
            fillP.color = if (active) colorDark else colorText
            val bw = dp(4f) * s
            for ((k, hgt) in listOf(10f, 16f, 22f).withIndex()) {
                val left = cx - dp(9f) * s + k * dp(6.5f) * s
                val bottom = cy + dp(11f) * s
                c.drawRect(left, bottom - dp(hgt) * s, left + bw, bottom, fillP)
            }
        } else if (i == 3) {
            // Свободная камера: крестовина перемещения со стрелками
            val active = GameMenuBridge.freeCamera
            drawCard(c, cx, cy, half, if (active) colorText else colorCard, shadow = false)
            val h = dp(10.5f) * s
            val tip = dp(3.5f) * s
            iconP.color = if (active) colorDark else colorText
            iconP.strokeWidth = dp(2.3f)
            c.drawLine(cx - h, cy, cx + h, cy, iconP)
            c.drawLine(cx, cy - h, cx, cy + h, iconP)
            // Наконечники стрелок
            c.drawLine(cx - h, cy, cx - h + tip, cy - tip, iconP)
            c.drawLine(cx - h, cy, cx - h + tip, cy + tip, iconP)
            c.drawLine(cx + h, cy, cx + h - tip, cy - tip, iconP)
            c.drawLine(cx + h, cy, cx + h - tip, cy + tip, iconP)
            c.drawLine(cx, cy - h, cx - tip, cy - h + tip, iconP)
            c.drawLine(cx, cy - h, cx + tip, cy - h + tip, iconP)
            c.drawLine(cx, cy + h, cx - tip, cy + h - tip, iconP)
            c.drawLine(cx, cy + h, cx + tip, cy + h - tip, iconP)
        } else if (i == 4) {
            // Хитбоксы: синий (статичный) и красный (динамичный) контуры
            val active = GameMenuBridge.showHitboxes
            drawCard(c, cx, cy, half, if (active) colorText else colorCard, shadow = false)
            val s1 = dp(8f) * s
            val s2 = dp(4.5f) * s
            iconP.strokeWidth = dp(2.2f)
            iconP.color = 0xFF3390FF.toInt()
            rect.set(cx - s1, cy - s1, cx + s1 * 0.45f, cy + s1 * 0.45f)
            c.drawRect(rect, iconP)
            iconP.color = 0xFFFF3D3D.toInt()
            rect.set(cx - s2 * 0.35f, cy - s2 * 0.35f, cx + s1, cy + s1)
            c.drawRect(rect, iconP)
        } else {
            // Выход обратно: стрелка влево
            drawCard(c, cx, cy, half, colorCard, shadow = false)
            val h = dp(9f) * s
            iconP.color = colorText
            iconP.strokeWidth = dp(2.8f)
            c.drawLine(cx - h, cy, cx + h, cy, iconP)
            c.drawLine(cx - h, cy, cx - h * 0.35f, cy - h * 0.8f, iconP)
            c.drawLine(cx - h, cy, cx - h * 0.35f, cy + h * 0.8f, iconP)
        }
    }

    // ---------- Анимация ----------

    private fun setOpen(value: Boolean) {
        open = value
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, if (value) 1f else 0f).apply {
            duration = 260L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /** Кнопки панели появляются по очереди: 0 — не видна, 1 — полностью. */
    private fun itemScale(i: Int): Float {
        val raw = (progress - 0.08f - (i - 1) * 0.10f) / 0.50f
        return smooth(raw)
    }

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    // ---------- Касания ----------

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        return when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                consumed = handleDown(ev.x, ev.y)
                consumed
            }
            else -> consumed
        }
    }

    /** Возвращает true, если касание пришлось на меню. */
    private fun handleDown(x: Float, y: Float): Boolean {
        val cx = mainCx()
        val cy = mainCy()
        if (dist(x, y, cx, cy) <= mainHalf + dp(8f)) {
            setOpen(!open)
            return true
        }
        if (!open) return false

        val hit = subHalf + dp(8f)
        if (itemScale(1) > 0.5f && dist(x, y, subCx(1), subCy(1)) <= hit) {
            GameMenuBridge.showCoords = !GameMenuBridge.showCoords
            invalidate()
            return true
        }
        if (itemScale(2) > 0.5f && dist(x, y, subCx(2), subCy(2)) <= hit) {
            GameMenuBridge.showDebug = !GameMenuBridge.showDebug
            invalidate()
            return true
        }
        if (itemScale(3) > 0.5f && dist(x, y, subCx(3), subCy(3)) <= hit) {
            GameMenuBridge.freeCamera = !GameMenuBridge.freeCamera
            invalidate()
            return true
        }
        if (itemScale(4) > 0.5f && dist(x, y, subCx(4), subCy(4)) <= hit) {
            GameMenuBridge.showHitboxes = !GameMenuBridge.showHitboxes
            invalidate()
            return true
        }
        if (itemScale(5) > 0.5f && dist(x, y, subCx(5), subCy(5)) <= hit) {
            GameMenuBridge.freeCamera = false
            (context as? Activity)?.finish()
            return true
        }
        return false
    }

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }
}
