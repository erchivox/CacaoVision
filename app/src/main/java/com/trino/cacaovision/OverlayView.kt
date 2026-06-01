package com.trino.cacaovision

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Vista transparente que se dibuja sobre el PreviewView de la cámara.
 * Recibe una lista de detecciones con sus bounding boxes y las pinta.
 */
class OverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var detections: List<CacaoAnalyzer.Detection> = emptyList()
    private var frameWidth  = 1f
    private var frameHeight = 1f

    // ── Colores por clase ─────────────────────────────────────────────────────
    private val classColors = mapOf(
        "CacaoPrimera" to Color.parseColor("#00C853"),
        "CacaoSegunda" to Color.parseColor("#FFD600"),
        "Mohoso"       to Color.parseColor("#D50000")
    )
    private val defaultColor = Color.parseColor("#2979FF")

    private val boxPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        isAntiAlias = true
    }
    private val fillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 38f
        isFakeBoldText = true
        isAntiAlias = true
    }

    fun updateDetections(
        newDetections: List<CacaoAnalyzer.Detection>,
        srcWidth: Int,
        srcHeight: Int
    ) {
        detections  = newDetections
        frameWidth  = srcWidth.toFloat()
        frameHeight = srcHeight.toFloat()
        invalidate()
    }

    fun clear() {
        detections = emptyList()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val scaleX = width.toFloat()  / frameWidth
        val scaleY = height.toFloat() / frameHeight

        for (det in detections) {
            val color = classColors[det.className] ?: defaultColor

            val left   = det.x1 * frameWidth  * scaleX
            val top    = det.y1 * frameHeight * scaleY
            val right  = det.x2 * frameWidth  * scaleX
            val bottom = det.y2 * frameHeight * scaleY

            // Cuadro
            boxPaint.color = color
            canvas.drawRoundRect(RectF(left, top, right, bottom), 12f, 12f, boxPaint)

            // Etiqueta con fondo
            val label = "${det.className} ${"%.0f".format(det.confidence * 100)}%"
            val textW = textPaint.measureText(label)
            val textH = textPaint.textSize

            fillPaint.color = Color.argb(
                180, Color.red(color), Color.green(color), Color.blue(color)
            )

            if (top - textH - 8f >= 0f) {
                canvas.drawRoundRect(
                    RectF(left, top - textH - 8f, left + textW + 16f, top),
                    8f, 8f, fillPaint
                )
                canvas.drawText(label, left + 8f, top - 4f, textPaint)
            } else {
                canvas.drawRoundRect(
                    RectF(left, bottom, left + textW + 16f, bottom + textH + 8f),
                    8f, 8f, fillPaint
                )
                canvas.drawText(label, left + 8f, bottom + textH, textPaint)
            }
        }
    }
}