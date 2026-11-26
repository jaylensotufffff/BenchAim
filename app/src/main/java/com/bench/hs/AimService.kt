package com.bench.hs

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs

class AimService : AccessibilityService() {

    companion object {
        @Volatile var instance: AimService? = null
    }

    @Volatile private var busy = false

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    /** Drag from the origin point by (dx, dy). One swipe at a time; extra calls are dropped. */
    fun swipe(dx: Int, dy: Int, screenW: Int, screenH: Int) {
        if (busy) return
        if (abs(dx) < Config.DEADZONE_PX && abs(dy) < Config.DEADZONE_PX) return
        val ox = screenW * Config.ORIGIN_X
        val oy = screenH * Config.ORIGIN_Y
        val ex = (ox + dx).coerceIn(0f, screenW - 1f)
        val ey = (oy + dy).coerceIn(0f, screenH - 1f)
        val path = Path().apply {
            moveTo(ox, oy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, Config.SWIPE_MS))
            .build()
        busy = true
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { busy = false }
            override fun onCancelled(g: GestureDescription?) { busy = false }
        }, null)
        if (!accepted) busy = false
    }
}
