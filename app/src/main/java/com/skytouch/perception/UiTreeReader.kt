package com.skytouch.perception

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
import com.skytouch.core.UiElement

data class UiSnapshot(val elements: List<UiElement>, val stateHash: Int, val packageName: String = "") {
    fun toAgentContext(): String = buildString {
        appendLine("FOREGROUND APP: ${packageName.ifBlank { "unknown" }}")
        appendLine("SCREEN SUMMARY: ${elements.size} visible controls; ${elements.count { it.clickable }} clickable; ${elements.count { it.editable }} editable; ${elements.count { it.scrollable }} scrollable.")
        append(elements.joinToString("\n") {
        "#${it.id} ${it.className} label='${it.text.take(100)}' desc='${it.contentDesc.take(100)}' bounds=${it.bounds} clickable=${it.clickable} editable=${it.editable} scrollable=${it.scrollable} hint='${it.hintText.take(80)}' viewId='${it.viewId}' focused=${it.focused}"
        })
    }
}

/** Reads only the foreground app's visible labels and safe editable hints. */
class UiTreeReader {
    fun read(service: AccessibilityService): UiSnapshot {
        val root = (service as? com.skytouch.execution.SkyAccessibilityService)
            ?.targetRootForAutomation() ?: return UiSnapshot(emptyList(), 0, "")
        val packageName = root.packageName?.toString().orEmpty()
        val output = mutableListOf<UiElement>()
        try {
            fun visit(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 22 || output.size >= 160) return
                val password = node.isPassword
                val editable = node.isEditable
                val label = if (!password && !editable) node.text?.toString().orEmpty()
                    else if (!password && editable) node.hintText?.toString().orEmpty()
                    else ""
                val desc = if (!password) node.contentDescription?.toString().orEmpty() else ""
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (label.isNotBlank() || desc.isNotBlank() || node.isClickable || editable || node.isScrollable) {
                    output += UiElement(
                        id = output.size,
                        text = label.take(120),
                        contentDesc = desc.take(120),
                        className = node.className?.toString().orEmpty().substringAfterLast('.'),
                        bounds = "${rect.left},${rect.top},${rect.right},${rect.bottom}",
                        clickable = node.isClickable,
                        editable = editable,
                        scrollable = node.isScrollable,
                        hintText = if (!password) node.hintText?.toString().orEmpty().take(120) else "",
                        viewId = node.viewIdResourceName.orEmpty().take(160),
                        focused = node.isFocused
                    )
                }
                for (i in 0 until node.childCount) {
                    if (output.size >= 160) break
                    val child = node.getChild(i) ?: continue
                    try { visit(child, depth + 1) } finally { child.recycle() }
                }
            }
            visit(root, 0)
        } finally { root.recycle() }
        return UiSnapshot(output, output.hashCode(), packageName)
    }
}
