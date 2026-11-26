package com.bench.hs

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class OverlayView(ctx: Context) : View(ctx) {
    @Volatile private var boxes: List<Box> = emptyList()
    @Volatile private var target: Box? = null

    // Cyan on purpose: the overlay shows up in the screen capture, so it must not match the target colour.
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f; color = Color.CYAN
    }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 6f; color = Color.GREEN
    }

    fun update(b: List<Box>, t: Box?) {
        boxes = b
        target = t
        postInvalidate()
    }

    override fun onDraw(c: Canvas) {
        for (b in boxes) {
            c.drawRect(b.x1.toFloat(), b.y1.toFloat(), b.x2.toFloat(), b.y2.toFloat(), boxPaint)
        }
        target?.let { c.drawRect(it.x1.toFloat(), it.y1.toFloat(), it.x2.toFloat(), it.y2.toFloat(), targetPaint) }
    }
}
