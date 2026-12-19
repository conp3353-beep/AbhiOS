package com.abhi.visionos

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View

class HandOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var handLandmarks: List<List<PointF>> = emptyList()
    private var cursorPoint: PointF? = null
    private var isPinching: Boolean = false

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 255, 255, 255)
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.FILL
    }

    private val cursorRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 6f
        style = Paint.Style.STROKE
    }

    private val cursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val connections = listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,
        0 to 5, 5 to 6, 6 to 7, 7 to 8,
        5 to 9, 9 to 10, 10 to 11, 11 to 12,
        9 to 13, 13 to 14, 14 to 15, 15 to 16,
        13 to 17, 17 to 18, 18 to 19, 19 to 20,
        0 to 17
    )

    fun updateHands(hands: List<List<PointF>>, cursor: PointF?, pinching: Boolean) {
        this.handLandmarks = hands
        this.cursorPoint = cursor
        this.isPinching = pinching
        postInvalidate()
    }

    fun clear() {
        handLandmarks = emptyList()
        cursorPoint = null
        isPinching = false
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        for (hand in handLandmarks) {
            for ((start, end) in connections) {
                if (start < hand.size && end < hand.size) {
                    val p1 = hand[start]
                    val p2 = hand[end]
                    canvas.drawLine(p1.x, p1.y, p2.x, p2.y, linePaint)
                }
            }
            for (pt in hand) {
                canvas.drawCircle(pt.x, pt.y, 6f, dotPaint)
            }
        }

        cursorPoint?.let { c ->
            val color = if (isPinching) Color.parseColor("#22C55E") else Color.parseColor("#38BDF8")
            cursorRingPaint.color = color
            cursorFillPaint.color = Color.argb(if (isPinching) 140 else 70, Color.red(color), Color.green(color), Color.blue(color))
            val radius = if (isPinching) 18f else 24f
            canvas.drawCircle(c.x, c.y, radius, cursorFillPaint)
            canvas.drawCircle(c.x, c.y, radius, cursorRingPaint)
        }
    }
}
