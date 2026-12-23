package com.most.youblock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.most.youblock.game.GameControls

/**
 * Меню поверх игры, рисуется через Canvas.
 * Закрыто: круглая кнопка справа сверху.
 * Открыто: панель с тремя кнопками сверху вниз — закрыть меню, координаты, выход.
 * Касания мимо меню уходят игре (например, для переключения сцен).
 */
class GameMenuView(
    context: Context,
    private val controls: GameControls,
    private val onExit: () -> Unit
) : View(context) {

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var open = false

    private val buttonColor = Color.parseColor("#323A49")
    private val panelColor = Color.parseColor("#252D3B")
    private val exitColor = Color.parseColor("#942528")
    private val iconColor = Color.parseColor("#F2F2F2")

    private val btnR: Float get() = 26f * dp
    private val margin: Float get() = 18f * dp
    private val step: Float get() = 72f * dp

    private fun centerX(): Float = width - margin - btnR
    private fun rowY(i: Int): Float = margin + btnR + i * step

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = centerX()

        if (!open) {
            circle(canvas, cx, rowY(0), buttonColor)
            hamburger(canvas, cx, rowY(0))
            return
        }

        val half = btnR + 10f * dp
        rect.set(cx - half, margin, cx + half, rowY(2) + btnR + 10f * dp)
        paint.style = Paint.Style.FILL
        paint.color = panelColor
        canvas.drawRoundRect(rect, 26f * dp, 26f * dp, paint)

        circle(canvas, cx, rowY(0), buttonColor)
        close(canvas, cx, rowY(0), iconColor)

        circle(canvas, cx, rowY(1), buttonColor)
        square(canvas, cx, rowY(1), controls.showCoords)

        circle(canvas, cx, rowY(2), exitColor)
        close(canvas, cx, rowY(2), iconColor)
    }

    private fun circle(c: Canvas, x: Float, y: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        c.drawCircle(x, y, btnR, paint)
    }

    private fun hamburger(c: Canvas, x: Float, y: Float) {
        paint.style = Paint.Style.STROKE
        paint.color = iconColor
        paint.strokeWidth = 2.5f * dp
        paint.strokeCap = Paint.Cap.ROUND
        val w = 11f * dp
        val gap = 6f * dp
        c.drawLine(x - w, y - gap, x + w, y - gap, paint)
        c.drawLine(x - w, y, x + w, y, paint)
        c.drawLine(x - w, y + gap, x + w, y + gap, paint)
    }

    private fun close(c: Canvas, x: Float, y: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.strokeWidth = 3f * dp
        paint.strokeCap = Paint.Cap.ROUND
        val s = 9f * dp
        c.drawLine(x - s, y - s, x + s, y + s, paint)
        c.drawLine(x - s, y + s, x + s, y - s, paint)
    }

    /** Квадрат — переключатель координат: заполнен, когда координаты включены. */
    private fun square(c: Canvas, x: Float, y: Float, filled: Boolean) {
        val s = 9f * dp
        val r = 3f * dp
        rect.set(x - s, y - s, x + s, y + s)
        if (filled) {
            paint.style = Paint.Style.FILL
            paint.color = iconColor
        } else {
            paint.style = Paint.Style.STROKE
            paint.color = iconColor
            paint.strokeWidth = 3f * dp
        }
        c.drawRoundRect(rect, r, r, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return false
        val x = event.x
        val y = event.y
        val cx = centerX()

        if (!open) {
            if (hit(x, y, cx, rowY(0))) {
                open = true
                invalidate()
                return true
            }
            return false
        }

        when {
            hit(x, y, cx, rowY(0)) -> open = false
            hit(x, y, cx, rowY(1)) -> controls.showCoords = !controls.showCoords
            hit(x, y, cx, rowY(2)) -> {
                open = false
                onExit()
            }
            else -> open = false
        }
        invalidate()
        return true
    }

    private fun hit(x: Float, y: Float, cx: Float, cy: Float): Boolean {
        val r = btnR + 8f * dp
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= r * r
    }
}
