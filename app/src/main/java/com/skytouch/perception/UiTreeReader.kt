package com.skytouch.perception

import android.accessibilityservice.AccessibilityService
import com.skytouch.core.UiElement

data class UiSnapshot(val elements: List<UiElement>, val stateHash: Int)

class UiTreeReader {
    fun read(service: AccessibilityService): UiSnapshot {
        val root = service.rootInActiveWindow
        val hash = try {
            (root?.windowId?.toString().orEmpty() + ":" + root?.childCount).hashCode()
        } finally {
            root?.recycle()
        }
        // Deliberately do not extract text or controls from other applications.
        return UiSnapshot(emptyList(), hash)
    }
}
