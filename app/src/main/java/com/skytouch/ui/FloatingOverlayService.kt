package com.skytouch.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.skytouch.R
import com.skytouch.core.CommandRouter
import com.skytouch.core.LocalCommand
import com.skytouch.execution.AppLauncher
import com.skytouch.execution.SkyAccessibilityService
import com.skytouch.voice.VoiceController

class FloatingOverlayService : Service() {
    private var root: LinearLayout? = null
    private var voice: VoiceController? = null
    private lateinit var windowManager: WindowManager
    private var statusView: TextView? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createOverlay()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "SkyTouch controls", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }.setContentTitle("SkyTouch is active")
            .setContentText("Floating navigation controls are available")
            .setSmallIcon(R.drawable.ic_drag)
            .setOngoing(true)
            .build()
    }

    private fun createOverlay() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 10, 12, 10)
            setBackgroundColor(0xF21B2633.toInt())
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(TextView(this).apply {
            text = "SkyTouch"
            textSize = 16f
            setTextColor(0xFF55D6BE.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 16, 0)
        }, LinearLayout.LayoutParams(0, 48, 1f))
        header.addView(Button(this).apply {
            text = "Back"
            setOnClickListener { SkyAccessibilityService.instance?.back() ?: showStatus("Enable Accessibility first") }
        })
        header.addView(Button(this).apply {
            text = "Home"
            setOnClickListener { SkyAccessibilityService.instance?.home() ?: showStatus("Enable Accessibility first") }
        })
        header.addView(Button(this).apply {
            text = "Stop"
            setOnClickListener { stopSelf() }
        })
        panel.addView(header)

        val commandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val commandInput = EditText(this).apply {
            hint = "Command / أمر"
            singleLine = true
            setTextColor(-1)
            setHintTextColor(0xFFB0BEC5.toInt())
        }
        commandRow.addView(commandInput, LinearLayout.LayoutParams(0, 52, 1f))
        commandRow.addView(Button(this).apply {
            text = "Go"
            setOnClickListener {
                handleCommand(commandInput.text?.toString().orEmpty())
                commandInput.text?.clear()
            }
        })
        commandRow.addView(Button(this).apply {
            text = "Mic"
            setOnClickListener {
                if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    showStatus("Grant microphone permission in SkyTouch settings")
                } else {
                    voice?.stop()
                    voice = VoiceController(this@FloatingOverlayService, { partial ->
                        showStatus(partial)
                    }, { finalText ->
                        commandInput.setText(finalText)
                        handleCommand(finalText)
                    }, { error -> showStatus(error) }).also { it.start() }
                }
            }
        })
        panel.addView(commandRow)
        statusView = TextView(this).apply {
            text = "Ready • جاهز"
            setTextColor(0xFFB0BEC5.toInt())
            textSize = 12f
            setPadding(4, 6, 4, 2)
        }
        panel.addView(statusView)

        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 120
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        windowManager.addView(panel, params)
        root = panel
    }

    private fun handleCommand(raw: String) {
        when (val command = CommandRouter.route(raw)) {
            is LocalCommand.OpenApp -> {
                val opened = AppLauncher(this).launch(command.name)
                showStatus(if (opened) "Opened ${command.name}" else "App not found: ${command.name}")
            }
            LocalCommand.Back -> showStatus(if (SkyAccessibilityService.instance?.back() == true) "Back" else "Enable Accessibility first")
            LocalCommand.Home -> showStatus(if (SkyAccessibilityService.instance?.home() == true) "Home" else "Enable Accessibility first")
            LocalCommand.Recents -> showStatus(if (SkyAccessibilityService.instance?.recents() == true) "Recent apps" else "Enable Accessibility first")
            LocalCommand.Stop -> { showStatus("Stopped"); stopSelf() }
            is LocalCommand.Scroll -> showStatus("Use manual scrolling in this release")
            null -> showStatus("Unsupported command • أمر غير مدعوم")
        }
    }

    private fun showStatus(message: String) {
        statusView?.text = message
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        voice?.stop()
        voice = null
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "skytouch_controls"
        private const val NOTIFICATION_ID = 7

        fun start(context: android.content.Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(Intent(context, FloatingOverlayService::class.java))
            } else {
                context.startService(Intent(context, FloatingOverlayService::class.java))
            }
        }
    }
}
