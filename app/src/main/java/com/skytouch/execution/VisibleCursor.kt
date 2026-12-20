package com.skytouch.execution

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlin.math.max
import kotlin.math.min

/**
 * Visible, non-interactive pointer for SkyTouch's own automated actions.
 * The real input continues to be dispatched through AccessibilityService.
 */
object VisibleCursor {
    private const val SIZE = 48
    private val main = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var cursorView: CursorView? = null
    private var params: WindowManager.LayoutParams? = null
    private var animator: ValueAnimator? = null
    private var lastX = 24f
    private var lastY = 24f

    fun show(context: Context, x: Float, y: Float, clicked: Boolean) {
        main.post {
            ensureAttached(context)
            animateTo(x, y)
            cursorView?.pulse(clicked)
        }
    }

    fun moveTo(context: Context, x: Float, y: Float) = show(context, x, y, false)

    private fun ensureAttached(context: Context) {
        if (cursorView != null) return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = CursorView(context.applicationContext)
        val layout = WindowManager.LayoutParams(
            SIZE, SIZE,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = lastX.toInt(); y = lastY.toInt() }
        runCatching { wm.addView(view, layout) }.onSuccess {
            windowManager = wm
            cursorView = view
            params = layout
        }
    }

    private fun animateTo(targetX: Float, targetY: Float) {
        val wm = windowManager ?: return
        val layout = params ?: return
        val view = cursorView ?: return
        val maxX = max(0, view.resources.displayMetrics.widthPixels - SIZE)
        val maxY = max(0, view.resources.displayMetrics.heightPixels - SIZE)
        val startX = layout.x.toFloat()
        val startY = layout.y.toFloat()
        val endX = min(maxX.toFloat(), max(0f, targetX - SIZE / 5f))
        val endY = min(maxY.toFloat(), max(0f, targetY - SIZE / 5f))
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                layout.x = (startX + (endX - startX) * f).toInt()
                layout.y = (startY + (endY - startY) * f).toInt()
                lastX = layout.x.toFloat()
                lastY = layout.y.toFloat()
                runCatching { wm.updateViewLayout(view, layout) }
            }
            start()
        }
    }

    private class CursorView(context: Context) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 25, 38); style = Paint.Style.STROKE; strokeWidth = 2.5f }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(45, 212, 191); style = Paint.Style.STROKE; strokeWidth = 3.5f }
        private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5533D6C4; style = Paint.Style.FILL }
        private var showRing = false
        private var ringScale = 1f

        fun pulse(clicked: Boolean) {
            showRing = clicked
            ringScale = 1f
            invalidate()
            if (clicked) postDelayed({ showRing = false; invalidate() }, 420)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (showRing) {
                canvas.drawCircle(11f, 11f, 9f * ringScale, shadow)
                canvas.drawCircle(11f, 11f, 13f * ringScale, ring)
            }
            val arrow = Path().apply {
                moveTo(7f, 4f); lineTo(7f, 34f); lineTo(14f, 26f)
                lineTo(20f, 39f); lineTo(26f, 36f); lineTo(20f, 23f)
                lineTo(32f, 22f); close()
            }
            canvas.drawPath(arrow, fill)
            canvas.drawPath(arrow, outline)
        }
    }
}
