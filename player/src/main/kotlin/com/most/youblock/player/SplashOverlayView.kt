package com.most.youblock.player

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.max

/**
 * Заставка в стиле Unity для автономных APK:
 * чёрный фон, логотип из двух колец на Canvas, надпись "Made with" маленькими буквами
 * прямо над крупным словом "YouBlock", а под плашкой — иконка загрузки и текст "Загрузка".
 */
class SplashOverlayView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val scaledDensity = context.resources.displayMetrics.scaledDensity
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * scaledDensity

    private val bgColor = 0xFF000000.toInt()
    private val primaryColor = 0xFFE4E6DE.toInt()
    private val mutedColor = 0xFF8E928D.toInt()
    private val loadingTextColor = 0xFFA8ACA5.toInt()
    private val spinnerTrackColor = 0xFF2C2C2C.toInt()

    private val titleTypeface: Typeface = try {
        Typeface.createFromAsset(context.assets, "fonts/ui.ttf")
    } catch (_: Exception) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.resources.getFont(R.font.russo_one)
            } else {
                Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        } catch (_: Exception) {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = primaryColor
    }

    private val madeWithPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = mutedColor
        textSize = sp(13f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        letterSpacing = 0.08f
    }

    private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryColor
        textSize = sp(32f)
        typeface = titleTypeface
        letterSpacing = 0.02f
    }

    private val spinnerTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = spinnerTrackColor
        strokeWidth = dp(2.2f)
    }

    private val spinnerArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = primaryColor
        strokeWidth = dp(2.2f)
        strokeCap = Paint.Cap.ROUND
    }

    private val loadingTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = loadingTextColor
        textSize = sp(14f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        letterSpacing = 0.04f
    }

    private val spinnerRect = RectF()
    private var spinnerAngle = 0f
    private var contentAlpha = 0f
    private var contentScale = 0.96f
    private var introAnimator: ValueAnimator? = null
    private var spinnerAnimator: ValueAnimator? = null
    private var fadeOutAnimator: ValueAnimator? = null
    private val shownAtMs = android.os.SystemClock.elapsedRealtime()
    private var dismissScheduled = false
    private var dismissed = false

    init {
        setWillNotDraw(false)
        setBackgroundColor(bgColor)
        isClickable = true
        alpha = 1f
        startIntro()
        startSpinner()
    }

    private fun startIntro() {
        introAnimator?.cancel()
        introAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 500L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                contentAlpha = t
                contentScale = 0.96f + 0.04f * t
                invalidate()
            }
            start()
        }
    }

    private fun startSpinner() {
        spinnerAnimator?.cancel()
        spinnerAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                spinnerAngle = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /** Плавно убирает заставку, выдерживая минимум показа в стиле Unity. */
    fun dismissWhenReady(onFinished: () -> Unit) {
        if (dismissScheduled || dismissed) return
        dismissScheduled = true
        val elapsed = android.os.SystemClock.elapsedRealtime() - shownAtMs
        val remaining = max(0L, MIN_SHOW_MS - elapsed)
        postDelayed({
            if (dismissed) return@postDelayed
            fadeOutAnimator?.cancel()
            fadeOutAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = 380L
                addUpdateListener { anim ->
                    alpha = anim.animatedValue as Float
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (!dismissed) {
                            dismissed = true
                            spinnerAnimator?.cancel()
                            visibility = GONE
                            onFinished()
                        }
                    }
                })
                start()
            }
        }, remaining)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val iconSize = dp(54f)
        val gap = dp(16f)

        val madeWithText = "Made with"
        val brandText = "YouBlock"
        val loadingText = "Загрузка"

        val madeWidth = madeWithPaint.measureText(madeWithText)
        val brandWidth = brandPaint.measureText(brandText)
        val textBlockWidth = max(madeWidth, brandWidth)

        val madeMetrics = madeWithPaint.fontMetrics
        val brandMetrics = brandPaint.fontMetrics
        val madeHeight = madeMetrics.descent - madeMetrics.ascent
        val brandHeight = brandMetrics.descent - brandMetrics.ascent
        val lineGap = dp(2f)
        val textBlockHeight = madeHeight + lineGap + brandHeight

        val logoHeight = max(iconSize, textBlockHeight)
        val loaderSize = dp(18f)
        val loaderTextGap = dp(10f)
        val loadingMetrics = loadingTextPaint.fontMetrics
        val loadingTextHeight = loadingMetrics.descent - loadingMetrics.ascent
        val loadingRowHeight = max(loaderSize, loadingTextHeight)
        val sectionGap = dp(28f)

        val combinedHeight = logoHeight + sectionGap + loadingRowHeight
        val logoCenterY = (h - combinedHeight) * 0.5f + logoHeight * 0.5f

        val totalWidth = iconSize + gap + textBlockWidth
        val startX = (w - totalWidth) * 0.5f

        val a = (contentAlpha * 255f).toInt().coerceIn(0, 255)
        ringPaint.alpha = a
        madeWithPaint.alpha = a
        brandPaint.alpha = a
        spinnerTrackPaint.alpha = a
        spinnerArcPaint.alpha = a
        loadingTextPaint.alpha = a

        canvas.save()
        canvas.scale(contentScale, contentScale, w * 0.5f, h * 0.5f)

        // Иконка из двух колец (фирменный логотип YouBlock)
        val iconTop = logoCenterY - iconSize * 0.5f
        val strokeWidth = iconSize * 0.12f
        val radius = iconSize * 0.30f
        ringPaint.strokeWidth = strokeWidth
        canvas.drawCircle(startX + iconSize * 0.35f, iconTop + iconSize * 0.38f, radius, ringPaint)
        canvas.drawCircle(startX + iconSize * 0.65f, iconTop + iconSize * 0.62f, radius, ringPaint)

        // Надпись "Made with" маленькими буквами над "YouBlock"
        val textX = startX + iconSize + gap
        val blockTop = logoCenterY - textBlockHeight * 0.5f
        val madeBaseline = blockTop - madeMetrics.ascent
        val brandBaseline = blockTop + madeHeight + lineGap - brandMetrics.ascent

        canvas.drawText(madeWithText, textX, madeBaseline, madeWithPaint)
        canvas.drawText(brandText, textX, brandBaseline, brandPaint)

        // Иконка загрузки и текст "Загрузка" под плашкой
        val loadingTextWidth = loadingTextPaint.measureText(loadingText)
        val loadingRowWidth = loaderSize + loaderTextGap + loadingTextWidth
        val loadingStartX = (w - loadingRowWidth) * 0.5f
        val loadingCenterY = logoCenterY + logoHeight * 0.5f + sectionGap + loadingRowHeight * 0.5f

        val halfSpinner = loaderSize * 0.5f
        val spinnerCx = loadingStartX + halfSpinner
        spinnerRect.set(
            spinnerCx - halfSpinner,
            loadingCenterY - halfSpinner,
            spinnerCx + halfSpinner,
            loadingCenterY + halfSpinner
        )
        canvas.drawOval(spinnerRect, spinnerTrackPaint)
        canvas.drawArc(spinnerRect, spinnerAngle, 110f, false, spinnerArcPaint)

        val loadingTextX = loadingStartX + loaderSize + loaderTextGap
        val loadingBaseline = loadingCenterY - (loadingMetrics.ascent + loadingMetrics.descent) * 0.5f
        canvas.drawText(loadingText, loadingTextX, loadingBaseline, loadingTextPaint)

        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        introAnimator?.cancel()
        spinnerAnimator?.cancel()
        fadeOutAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    companion object {
        private const val MIN_SHOW_MS = 1800L
    }
}
