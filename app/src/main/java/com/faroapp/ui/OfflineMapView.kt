package com.faroapp.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * OfflineMapView: Simplified offline map visualization.
 * Shows zones: Caracas, La Guaira, Yaracuy
 * Marks: Refugios (green), Hospitales (red), Agua (yellow), Yo (white)
 *
 * This is a stub map implementation. Production would use pre-cached tile pack.
 */
class OfflineMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#7A8FA1")
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E8F1F8")
        textSize = 14f
        textAlign = Paint.Align.CENTER
    }

    private val refugioPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4FD3C4")
        style = Paint.Style.FILL
    }

    private val hospitalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF6B5E")
        style = Paint.Style.FILL
    }

    private val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC24B")
        style = Paint.Style.FILL
    }

    private val mePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val centerX = width / 2f
        val centerY = height / 2f

        // Draw simple map boundaries
        linePaint.style = Paint.Style.STROKE
        canvas.drawRect(20f, 20f, width - 20f, height - 20f, linePaint)

        // Draw zones (simplified regions)
        canvas.drawText("Caracas", 150f, 80f, textPaint)
        canvas.drawText("La Guaira", 150f, 200f, textPaint)
        canvas.drawText("Yaracuy", 150f, 320f, textPaint)

        // Draw refuge markers
        // Refugio 1 (Caracas)
        canvas.drawCircle(120f, 100f, 8f, refugioPaint)
        canvas.drawText("Refugio 1", 120f, 125f, textPaint)

        // Refugio 2 (La Guaira)
        canvas.drawCircle(180f, 200f, 8f, refugioPaint)
        canvas.drawText("Refugio 2", 180f, 225f, textPaint)

        // Hospital (Caracas)
        canvas.drawCircle(200f, 100f, 8f, hospitalPaint)

        // Water source (Yaracuy)
        canvas.drawCircle(100f, 320f, 8f, waterPaint)

        // Current position (Me) - centered
        canvas.drawCircle(centerX, centerY, 10f, mePaint)
        canvas.drawText("Yo", centerX, centerY + 25f, textPaint)
    }
}
