package com.skytouch.perception

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
import com.skytouch.core.UiElement

data class UiSnapshot(val elements: List<UiElement>, val stateHash: Int) {
    fun toAgentContext(): String = elements.joinToString("\n") {
        "#${it.id} ${it.className} label='${it.text.take(100)}' desc='${it.contentDesc.take(100)}' bounds=${it.bounds} clickable=${it.clickable} editable=${it.editable} scrollable=${it.scrollable}"
    }
}

/** Reads only visible UI labels; password fields and editable field contents are never collected. */
class UiTreeReader {
    fun read(service: AccessibilityService): UiSnapshot {
        val root = service.rootInActiveWindow ?: return UiSnapshot(emptyList(), 0)
        val output = mutableListOf<UiElement>()
        try {
            fun visit(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 18 || output.size >= 90) return
                val password = node.isPassword
                val editable = node.isEditable
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                val label = if (!password && !editable) node.text?.toString().orEmpty() else ""
                val desc = if (!password) node.contentDescription?.toString().orEmpty() else ""
                if (label.isNotBlank() || desc.isNotBlank() || node.isClickable || editable || node.isScrollable) {
                    output += UiElement(
                        id = output.size,
                        text = label.take(120),
                        contentDesc = desc.take(120),
                        className = node.className?.toString().orEmpty().substringAfterLast('.'),
                        bounds = "${rect.left},${rect.top},${rect.right},${rect.bottom}",
                        clickable = node.isClickable,
                        editable = editable,
                        scrollable = node.isScrollable
                    )
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    try { visit(child, depth + 1) } finally { child.recycle() }
                }
            }
            visit(root, 0)
        } finally { root.recycle() }
        return UiSnapshot(output, output.hashCode())
    }
}