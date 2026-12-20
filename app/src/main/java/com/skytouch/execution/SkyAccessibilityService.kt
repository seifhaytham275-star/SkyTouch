package com.skytouch.execution

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Rect
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.skytouch.perception.UiTreeReader
import com.skytouch.perception.UiSnapshot

class SkyAccessibilityService : AccessibilityService() {
    private val reader = UiTreeReader()
    private val snapshotHandler = Handler(Looper.getMainLooper())
    private val snapshotRunnable = Runnable { latestSnapshot = reader.read(this) }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Coalesce bursts instead of rebuilding the full UI tree for every event.
        snapshotHandler.removeCallbacks(snapshotRunnable)
        snapshotHandler.postDelayed(snapshotRunnable, 90)
    }

    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        snapshotHandler.removeCallbacks(snapshotRunnable)
        latestSnapshot = reader.read(this)
    }

    override fun onDestroy() {
        snapshotHandler.removeCallbacks(snapshotRunnable)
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
        val targetBounds = Rect()
        node.getBoundsInScreen(targetBounds)
        if (targetBounds.width() > 0 && targetBounds.height() > 0) {
            VisibleCursor.show(this, targetBounds.exactCenterX(), targetBounds.exactCenterY(), true)
        }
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

    fun typeIntoFocusedField(value: String): Boolean = typeText(null, value, false)

    fun typeText(nodeId: Int?, value: String, submit: Boolean = false): Boolean {
        if (value.length > 2000 || value.contains(Regex("[\\u0000-\\u0008]"))) return false
        if (nodeId != null) {
            val focused = withNode(nodeId) { node ->
                if (!node.isEditable || node.isPassword) false
                else node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ||
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            if (!focused) return false
        }
        val root = targetRootForAutomation() ?: return false
        var focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        root.recycle()
        if (focus == null && nodeId != null) {
            withNode(nodeId) { node ->
                if (node.isEditable && !node.isPassword) {
                    node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    true
                } else false
            }
            val retryRoot = targetRootForAutomation() ?: return false
            focus = retryRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            retryRoot.recycle()
        }
        val target = focus ?: return false
        try {
            if (!target.isEditable || target.isPassword) return false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            }
            val setText = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            val current = target.text?.toString().orEmpty()
            val verified = setText && current == value
            if (!verified) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val previous = clipboard.primaryClip
                clipboard.setPrimaryClip(ClipData.newPlainText("SkyTouch input", value))
                val pasted = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                // ACTION_PASTE is synchronous; do not block the Accessibility main thread.
                if (previous != null) clipboard.setPrimaryClip(previous)
                if (!pasted) return false
            }
            if (submit) {
                target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
            return true
        } finally {
            target.recycle()
        }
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
