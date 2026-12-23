package com.most.youblock

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.most.youblock.game.GameMenuBridge
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Меню игры на Canvas поверх экрана игры.
 * Правый верхний угол: главная кнопка (полоски превращаются в крестик).
 * По нажатию вырастает панель: закрыть, координаты, выход.
 * Касания вне меню проходят к игре, поэтому переключение сцен работает.
 */
class MenuOverlayView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val colorButton = 0xFF323A49.toInt()
    private val colorPanel = 0xFF252D3B.toInt()
    private val colorRing = 0xFF4D5769.toInt()
    private val colorRed = 0xFF9E2A2E.toInt()
    private val colorIcon = 0xFFEDEFE8.toInt()
    private val colorGloss = 0x26FFFFFF
    private val colorShadow = 0x80000000.toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var progress = 0f
    private var open = false
    private var consumed = false
    private var animator: ValueAnimator? = null

    private val mainR get() = dp(30f)
    private val subR get() = dp(23f)
    private val gap get() = dp(62f)
    private val margin get() = dp(14f)

    private fun mainCx() = width - margin - mainR
    private fun mainCy() = margin + mainR

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = mainCx()
        val cy = mainCy()
        val e = smooth(progress)
        if (progress > 0.001f) drawPanel(canvas, cx, cy, e)
        for (i in 1..2) {
            val s = itemScale(i)
            if (s > 0.001f) drawSubItem(canvas, cx, cy + gap * i, s, i)
        }
        drawMainButton(canvas, cx, cy, e)
    }

    // ---------- Отрисовка ----------

    /** Панель растёт вниз от главной кнопки. */
    private fun drawPanel(c: Canvas, cx: Float, cy: Float, e: Float) {
        val r = mainR
        val fullBottom = cy + gap * 2 + subR + dp(14f)
        val bottom = cy + (fullBottom - cy) * e
        val cBottom = maxOf(cy, bottom - r)
        fill.setShadowLayer(dp(8f), 0f, dp(4f), colorShadow)
        drawCapsule(c, cx, cy, cBottom, r + dp(2f), colorRing)
        fill.clearShadowLayer()
        drawCapsule(c, cx, cy, cBottom, r, colorPanel)
    }

    /** Капсула между центрами верхнего и нижнего кругов. */
    private fun drawCapsule(c: Canvas, cx: Float, cyTop: Float, cyBottom: Float, r: Float, color: Int) {
        fill.color = color
        c.drawCircle(cx, cyTop, r, fill)
        c.drawCircle(cx, cyBottom, r, fill)
        c.drawRect(cx - r, cyTop, cx + r, cyBottom, fill)
    }

    /** Круглая кнопка: кольцо, заливка и блик сверху. */
    private fun drawRound(c: Canvas, cx: Float, cy: Float, r: Float, color: Int, shadow: Boolean) {
        if (shadow) fill.setShadowLayer(dp(8f), 0f, dp(4f), colorShadow)
        fill.color = colorRing
        c.drawCircle(cx, cy, r + dp(2f), fill)
        fill.clearShadowLayer()
        fill.color = color
        c.drawCircle(cx, cy, r, fill)
        fill.color = colorGloss
        c.drawCircle(cx, cy - r * 0.35f, r * 0.55f, fill)
    }

    private fun drawMainButton(c: Canvas, cx: Float, cy: Float, e: Float) {
        drawRound(c, cx, cy, mainR, colorButton, shadow = true)
        line.color = colorIcon
        line.strokeWidth = dp(3.2f)
        val d = dp(9f) * (1f - e)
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
        c.drawLine(x - dx, y - dy, x + dx, y + dy, line)
    }

    private fun drawSubItem(c: Canvas, cx: Float, cy: Float, s: Float, i: Int) {
        val r = subR * s
        drawRound(c, cx, cy, r, if (i == 2) colorRed else colorButton, shadow = false)
        if (i == 1) {
            // Квадрат: заполненный, когда координаты включены
            val half = dp(9f) * s
            fill.color = colorIcon
            c.drawRect(cx - half, cy - half, cx + half, cy + half, fill)
            fill.color = if (GameMenuBridge.showCoords) colorIcon else colorButton
            val inner = dp(5.5f) * s
            c.drawRect(cx - inner, cy - inner, cx + inner, cy + inner, fill)
        } else {
            val h = dp(8.5f) * s
            line.color = colorIcon
            line.strokeWidth = dp(3.2f)
            c.drawLine(cx - h, cy - h, cx + h, cy + h, line)
            c.drawLine(cx - h, cy + h, cx + h, cy - h, line)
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

    /** Кнопка панели появляется по очереди: 0 — не видна, 1 — полностью. */
    private fun itemScale(i: Int): Float {
        val raw = (progress - 0.25f - (i - 1) * 0.18f) / 0.6f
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
        if (dist(x, y, cx, cy) <= mainR + dp(6f)) {
            setOpen(!open)
            return true
        }
        if (!open) return false

        val hit = subR + dp(6f)
        if (itemScale(1) > 0.8f && dist(x, y, cx, cy + gap) <= hit) {
            GameMenuBridge.showCoords = !GameMenuBridge.showCoords
            invalidate()
            return true
        }
        if (itemScale(2) > 0.8f && dist(x, y, cx, cy + gap * 2) <= hit) {
            (context as? Activity)?.finish()
            return true
        }
        setOpen(false)
        return true
    }

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }
}
