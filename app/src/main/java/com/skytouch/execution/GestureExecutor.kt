package com.skytouch.execution

import android.accessibilityservice.GestureDescription
import android.graphics.Path

class GestureExecutor(private val service: SkyAccessibilityService) {
    fun tap(x: Float, y: Float): Boolean {
        VisibleCursor.show(service, x, y, true)
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun swipe(x: Float, y: Float, endX: Float, endY: Float): Boolean {
        VisibleCursor.show(service, x, y, false)
        VisibleCursor.moveTo(service, endX, endY)
        val path = Path().apply { moveTo(x, y); lineTo(endX, endY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun scroll(direction: String): Boolean {
        val metrics = service.resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val startY = if (direction == "down") metrics.heightPixels * .35f else metrics.heightPixels * .75f
        val endY = if (direction == "down") metrics.heightPixels * .75f else metrics.heightPixels * .35f
        return swipe(x, startY, x, endY)
    }
}
