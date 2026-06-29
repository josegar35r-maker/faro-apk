package com.faroapp.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils

/**
 * SOS Beacon: Red pulsing beacon with 3 rings.
 * Used in SosFragment for battery-optimized mode.
 * Color: #FF6B5E (alert red) with alpha fading.
 */
class SosBeaconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val sosColor = Color.parseColor("#FF6B5E")
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var animator: ValueAnimator? = null
    private var animationProgress = 0f

    private val coreRadius = 20f

    init {
        corePaint.color = sosColor
        corePaint.style = Paint.Style.FILL

        shadowPaint.color = ColorUtils.setAlphaComponent(sosColor, 64)
        shadowPaint.style = Paint.Style.FILL

        startAnimation()
    }

    private fun startAnimation() {
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1070
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { animator ->
                animationProgress = animator.animatedValue as Float
                invalidate()
            }
        }
        animator?.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val centerX = width / 2f
        val centerY = height / 2f
        val maxRadius = minOf(width, height) / 2f - 20f

        // Draw 3 staggered red rings
        for (ring in 0..2) {
            val ringProgress = (animationProgress + ring * 0.33f) % 1f
            val ringRadius = maxRadius * ringProgress
            val alpha = (0.85f * (1f - ringProgress) * 255).toInt()

            ringPaint.color = ColorUtils.setAlphaComponent(sosColor, alpha)
            ringPaint.style = Paint.Style.STROKE
            ringPaint.strokeWidth = 3f

            if (ringRadius > 0) {
                canvas.drawCircle(centerX, centerY, ringRadius, ringPaint)
            }
        }

        // Draw red shadow
        canvas.drawCircle(centerX, centerY, coreRadius + 8f, shadowPaint)

        // Draw red core
        canvas.drawCircle(centerX, centerY, coreRadius, corePaint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }
}
