package com.skytouch.execution

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.skytouch.perception.UiTreeReader
import com.skytouch.perception.UiSnapshot

class SkyAccessibilityService : AccessibilityService() {
    private val reader = UiTreeReader()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        latestSnapshot = reader.read(this)
    }

    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        latestSnapshot = reader.read(this)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * The floating panel is a separate Android window. Never use its accessibility
     * tree as the task target; select the active/focused window belonging to another app.
     */
    fun targetRootForAutomation(): AccessibilityNodeInfo? {
        val candidates = windows.mapNotNull { window ->
            val root = window.root ?: return@mapNotNull null
            if (root.packageName?.toString() == packageName) {
                root.recycle()
                null
            } else {
                Triple(window, root, (if (window.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) 100 else 0) +
                    (if (window.isFocused) 4 else 0) +
                    (if (window.isActive) 2 else 0))
            }
        }
        val selected = candidates.maxByOrNull { it.third }
        candidates.filter { it !== selected }.forEach { it.second.recycle() }
        if (selected != null) return selected.second

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot.packageName?.toString() != packageName) return activeRoot
        activeRoot?.recycle()
        return null
    }

    fun refreshScreen(): UiSnapshot = reader.read(this).also { latestSnapshot = it }
    fun back(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun recents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    /** IDs are short-lived and valid only for the most recently read target-app screen. */
    fun clickElement(id: Int): Boolean = withNode(id) { node ->
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            true
        } else {
            var parent = node.parent
            var depth = 0
            var clicked = false
            while (parent != null && depth < 6 && !clicked) {
                val next = parent.parent
                if (parent.isClickable) clicked = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                parent.recycle()
                parent = next
                depth++
            }
            parent?.recycle()
            if (clicked) true else {
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    GestureExecutor(this).tap(rect.exactCenterX(), rect.exactCenterY())
                } else false
            }
        }
    }

    fun typeIntoFocusedField(value: String): Boolean {
        if (value.length > 2000 || value.contains(Regex("[\\u0000-\\u0008]"))) return false
        val root = targetRootForAutomation() ?: return false
        return try {
            val focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
            try {
                if (!focus.isEditable || focus.isPassword) return false
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
                }
                focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            } finally { focus.recycle() }
        } finally { root.recycle() }
    }

    fun scrollScreen(direction: String): Boolean {
        val root = targetRootForAutomation() ?: return false
        return try {
            val target = findScrollable(root) ?: return false
            try {
                target.performAction(
                    if (direction == "up") AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                )
            } finally { target.recycle() }
        } finally { root.recycle() }
    }

    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return AccessibilityNodeInfo.obtain(node)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = try { findScrollable(child) } finally { child.recycle() }
            if (found != null) return found
        }
        return null
    }

    private fun withNode(id: Int, action: (AccessibilityNodeInfo) -> Boolean): Boolean {
        if (id !in 0..159) return false
        val root = targetRootForAutomation() ?: return false
        return try {
            var index = 0
            fun visit(node: AccessibilityNodeInfo, depth: Int): Boolean? {
                if (depth > 22) return null
                val qualifies = (node.text?.isNotBlank() == true && !node.isPassword && !node.isEditable) ||
                    (node.contentDescription?.isNotBlank() == true && !node.isPassword) ||
                    node.isClickable || node.isEditable || node.isScrollable
                if (qualifies) {
                    if (index == id) return action(node)
                    index++
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    val result = try { visit(child, depth + 1) } finally { child.recycle() }
                    if (result != null) return result
                }
                return null
            }
            visit(root, 0) ?: false
        } finally { root.recycle() }
    }

    companion object {
        @Volatile var instance: SkyAccessibilityService? = null
            private set
        @Volatile var latestSnapshot: UiSnapshot = UiSnapshot(emptyList(), 0)
            private set
    }
}
