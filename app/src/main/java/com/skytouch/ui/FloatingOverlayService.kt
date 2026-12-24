package com.skytouch.ui

import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.skytouch.R
import com.skytouch.core.AgentAction
import com.skytouch.core.AgentLoop
import com.skytouch.core.CommandRouter
import com.skytouch.core.LocalCommand
import com.skytouch.data.SettingsStore
import com.skytouch.execution.AppLauncher
import com.skytouch.execution.SkyAccessibilityService
import com.skytouch.files.PdfCreator
import com.skytouch.files.SafeDownloader
import com.skytouch.safety.SafetyGuard
import com.skytouch.voice.AndroidVoice
import com.skytouch.voice.VoiceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class FloatingOverlayService : Service() {
    private var root: LinearLayout? = null
    private var voice: VoiceController? = null
    private var speech: AndroidVoice? = null
    private var voiceOutputEnabled = true
    private lateinit var windowManager: WindowManager
    private var statusView: TextView? = null
    private var installRow: LinearLayout? = null
    private var pendingInstallName: String? = null
    private var pendingInstallPackage: String? = null
    private var pendingInstallGoal: String? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var activeAgent: AgentLoop? = null
    private var taskGeneration: Long = 0
    private var compactMode = false
    private var listeningEnabled = false
    private var waveformJob: Job? = null
    private var voiceRestartJob: Job? = null
    private var waveformView: AudioWaveformView? = null
    private var partialTranscript = ""
    private var commandInputView: EditText? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        speech = AndroidVoice(this, SettingsStore(this).load().language, SettingsStore(this).load().voiceName)
        startForeground(NOTIFICATION_ID, buildNotification())
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createOverlay()
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startVoiceCapture()
        }
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "SkyDive controls", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("SkyDive is active")
            .setContentText(if (listeningEnabled) "Microphone active • say a command" else "Floating controls are ready")
            .setSmallIcon(R.drawable.ic_drag)
            .setOngoing(true)
            .build()
    }

    private fun createOverlay() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(7), dp(9), dp(7))
            background = roundedSurface(0xF20B1728.toInt(), 0xFF72C9FF.toInt(), 30f)
            elevation = dp(12).toFloat()
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandBlock.addView(TextView(this).apply {
            text = "SkyDive"
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xFF9AD9FF.toInt())
        })
        brandBlock.addView(TextView(this).apply {
            text = "READY"
            textSize = 8f
            letterSpacing = 0.16f
            setTextColor(0xFF8FA4B8.toInt())
        })
        header.addView(brandBlock, LinearLayout.LayoutParams(0, dp(34), 1f))
        waveformView = AudioWaveformView()
        header.addView(waveformView, LinearLayout.LayoutParams(dp(72), dp(28)).apply { marginEnd = dp(7) })
        header.addView(Button(this).apply {
            text = "MOVE"
            contentDescription = "Drag to move SkyDive"
            styleAction(this)
            setOnTouchListener { _, event -> handlePanelDrag(event); true }
        })
        panel.addView(header)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actionRow.addView(Button(this).apply { text = "Back"; styleAction(this); setOnClickListener { runNavigation("back") } }, weightedButtonParams())
        actionRow.addView(Button(this).apply { text = "Home"; styleAction(this); setOnClickListener { runNavigation("home") } }, weightedButtonParams())
        actionRow.addView(Button(this).apply { text = "Cancel"; styleAction(this, danger = true); setOnClickListener { cancelCurrentTask() } }, weightedButtonParams())
        panel.addView(actionRow)

        val commandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val commandInput = EditText(this).apply {
            hint = "Tell SkyDive what to do…"
            setSingleLine(true)
            setTextColor(-1)
            setHintTextColor(0xFF8FA4B8.toInt())
            textSize = 14f
            setPadding(dp(12), 0, dp(10), 0)
            background = roundedSurface(0xFF111B27.toInt(), 0xFF344354.toInt(), 14f)
        }
        commandInputView = commandInput
        commandInput.setOnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                setOverlayFocusable(true)
                view.post { view.requestFocus() }
            }
            false
        }
        commandInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) setOverlayFocusable(false)
        }
        commandRow.addView(commandInput, LinearLayout.LayoutParams(0, dp(38), 1f))
        commandRow.addView(Button(this).apply {
            text = "GO"
            styleAction(this, primary = true)
            setOnClickListener {
                val command = commandInput.text?.toString().orEmpty()
                commandInput.text?.clear()
                commandInput.clearFocus()
                hideOverlayKeyboard(commandInput)
                setOverlayFocusable(false)
                handleCommand(command)
            }
        })
        commandRow.addView(Button(this).apply {
            text = "Mic"
            styleAction(this)
            setOnClickListener {
                speech?.stopSpeaking()
                if (listeningEnabled) {
                    listeningEnabled = false
                    waveformJob?.cancel()
                    waveformJob = null
                    voiceRestartJob?.cancel()
                    voiceRestartJob = null
                    updateVoiceNotification()
                    voice?.stop()
                    voice = null
                    showStatus("Voice listening paused")
                } else {
                    startVoiceCapture(commandInput)
                }
            }
        })
        commandRow.addView(Button(this).apply {
            text = "Voice"
            styleAction(this)
            setOnClickListener {
                voiceOutputEnabled = !voiceOutputEnabled
                text = if (voiceOutputEnabled) "Voice" else "Muted"
                if (!voiceOutputEnabled) speech?.stopSpeaking()
                showStatus(if (voiceOutputEnabled) "Voice output enabled" else "Voice output disabled")
            }
        })
        panel.addView(commandRow)
        statusView = TextView(this).apply {
            text = "Ready • جاهز"
            setTextColor(0xFFB8C7D6.toInt())
            textSize = 10f
            setPadding(dp(9), dp(5), dp(9), dp(5))
            background = roundedSurface(0xFF14202D.toInt(), 0xFF293B4D.toInt(), 12f)
        }
        panel.addView(statusView)

        installRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = android.view.View.GONE
            addView(Button(this@FloatingOverlayService).apply {
                text = "INSTALL"
                styleAction(this, primary = true)
                setOnClickListener { approveInstall() }
            }, LinearLayout.LayoutParams(0, 48, 1f))
            addView(Button(this@FloatingOverlayService).apply {
                text = "NOT NOW"
                styleAction(this)
                setOnClickListener { clearInstallSuggestion(); showStatus("Installation cancelled") }
            }, LinearLayout.LayoutParams(0, 48, 1f))
        }
        panel.addView(installRow)

        val prefs = getSharedPreferences("overlay_layout", MODE_PRIVATE)
        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(360)).coerceAtLeast(dp(280)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(8)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        overlayParams = params
        windowManager.addView(panel, params)
        root = panel
    }

    private fun onTaskStep(step: Int, total: Int, label: String) {
        statusView?.text = "STEP $step/$total • $label"
    }

    private fun updateAudioLevel(level: Float) {
        waveformView?.setAudioLevel(level)
    }

    private fun updateVoiceNotification() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun startVoiceCapture(target: EditText? = commandInputView) {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            showStatus("Grant microphone permission in Android settings")
            return
        }
        listeningEnabled = true
        updateVoiceNotification()
        updateAudioLevel(0f)
        voice?.stop()
        voice = VoiceController(this, { partial ->
            partialTranscript = partial
        }, { finalText ->
            partialTranscript = ""
            target?.setText(finalText)
            target?.clearFocus()
            if (target != null) hideOverlayKeyboard(target)
            setOverlayFocusable(false)
            showStatus("Heard: $finalText")
            handleCommand(finalText)
            scheduleVoiceRestart(650, target)
        }, { error ->
            if (listeningEnabled) {
                showStatus(error + " • retrying")
                scheduleVoiceRestart(1200, target)
            }
        }, { level ->
            updateAudioLevel(level)
        }).also { it.start(SettingsStore(this).load().language) }
        showStatus("Listening…")
    }

    private fun scheduleVoiceRestart(waitMs: Long, target: EditText?) {
        voiceRestartJob?.cancel()
        voiceRestartJob = serviceScope.launch {
            delay(waitMs)
            if (listeningEnabled) startVoiceCapture(target)
        }
    }

    private fun hideOverlay() {
        root?.let { view -> runCatching { windowManager.removeView(view) } }
        root = null
        showStatus("SkyDive panel hidden. Voice control remains active; say Open SkyDive to show it.")
    }

    private fun showOverlay() {
        if (root != null) return
        if (!Settings.canDrawOverlays(this)) {
            showStatus("Allow display over other apps first")
            return
        }
        createOverlay()
        showStatus("SkyDive is ready • Listening")
    }

    private fun cancelCurrentTask() {
        val agent = activeAgent
        if (agent == null) {
            SettingsStore(this).clearActiveTask()
            showStatus("No active task to cancel. SkyDive is still ready.")
            return
        }
        // Invalidate the current run before cancelling it so its completion callback
        // cannot overwrite the status or agent reference of a newer task.
        taskGeneration += 1
        activeAgent = null
        SettingsStore(this).clearActiveTask()
        agent.stop()
        showStatus("Task cancelled. Floating controls remain active.")
    }

    private fun handleCommand(raw: String) {
        if (raw.isBlank()) return
        if (raw.trim().equals("open skydive", true) || raw.trim().equals("show skydive", true) || raw.trim().equals("افتح سكاي دايف", true)) { showOverlay(); return }
        when (val command = CommandRouter.route(raw)) {
            is LocalCommand.OpenApp -> {
                val opened = AppLauncher(this).launch(command.name)
                if (opened) {
                    showStatus("Opened ${command.name}")
                } else {
                    pendingInstallName = command.name
                    pendingInstallPackage = null
                    pendingInstallGoal = raw
                    showInstallSuggestion(command.name, "This app is not installed. Open its Google Play listing?")
                }
            }
            LocalCommand.Back -> runNavigation("back")
            LocalCommand.Home -> runNavigation("home")
            LocalCommand.Recents -> runNavigation("recents")
            LocalCommand.Stop -> cancelCurrentTask()
            LocalCommand.HideOverlay -> hideOverlay()
            LocalCommand.ShowOverlay -> showOverlay()
            is LocalCommand.Scroll -> {
                val ok = SkyAccessibilityService.instance?.scrollScreen(command.direction) == true
                showStatus(if (ok) "Scrolled" else "Enable Accessibility and open a scrollable screen")
            }
            is LocalCommand.Search -> runAgentTask("Search for " + command.query)
            LocalCommand.ContinueTask -> {
                val saved = SettingsStore(this).activeTask()
                if (saved.isBlank()) showStatus("No paused task to continue.")
                else runAgentTask(saved)
            }
            LocalCommand.ClearMemory -> {
                SettingsStore(this).clearUserMemory()
                showStatus("Saved preferences and task history cleared.")
            }
            LocalCommand.TaskStatus -> showStatus(if (activeAgent == null) "No task is running." else "Task is running. Check the current step above.")
            is LocalCommand.Remember -> {
                SettingsStore(this).rememberPreference(command.note)
                showStatus("Saved to long-term memory.")
            }
            null -> runAgentTask(raw)
        }
    }

    private fun runAgentTask(goal: String) {
        // Only one agent may control the device at a time. A new task supersedes
        // the previous task rather than allowing two planners to issue gestures.
        taskGeneration += 1
        val generation = taskGeneration
        activeAgent?.let { previous ->
            activeAgent = null
            previous.stop()
        }
        SettingsStore(this).saveActiveTask(goal)
        if (SkyAccessibilityService.instance == null) {
            showStatus("Enable SkyDive Accessibility first so I can read and control app screens.")
            return
        }
        showStatus("Agent is planning…")
        serviceScope.launch {
            var taskAgent: AgentLoop? = null
            runCatching {
                val agent = AgentLoop(SettingsStore(this@FloatingOverlayService)) { status ->
                    if (generation == taskGeneration) statusView?.text = status
                }
                taskAgent = agent
                activeAgent = agent
                agent.attach(kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]!!)
                var finished = false
                var step = 0
                val maxSteps = SettingsStore(this@FloatingOverlayService).load().maxSteps.coerceIn(1, 20)
                // Count exact repeated actions per unchanged screen. Different taps (different
                // coordinates) are different actions; tolerate a couple of retries before stopping.
                val repeatedActionCounts = mutableMapOf<String, Int>()
                while (!finished && step < maxSteps) {
                    step++
                    val access = SkyAccessibilityService.instance
                    val screen = (if (SkyAccessibilityService.latestSnapshot.elements.isNotEmpty())
                        SkyAccessibilityService.latestSnapshot else access?.refreshScreen())
                        ?.toAgentContext().orEmpty()
                    val action = agent.plan(goal, screen)
                    statusView?.text = "STEP $step/$maxSteps • ${action.message.ifBlank { action.action }}"
                    onTaskStep(step, maxSteps, action.message.ifBlank { action.action })
                    if (action.action !in setOf("wait", "done", "ask_user")) {
                        // Include every action parameter. In particular, two chess taps on
                        // different squares must never be mistaken for duplicate clicks.
                        val actionKey = action.toString() + "|" + screen
                        val repeatCount = (repeatedActionCounts[actionKey] ?: 0) + 1
                        repeatedActionCounts[actionKey] = repeatCount
                        if (repeatCount > 3) {
                            showStatus("Paused safely after 3 identical attempts on an unchanged screen. The screen may not be responding.")
                            finished = true
                            continue
                        }
                    }
                    val needsConfirmation = action.needsConfirmation ||
                        SafetyGuard().requiresUserControl(action.action + " " + action.reason)
                    if (needsConfirmation && !confirmIrreversibleAction(action)) {
                        showStatus("Action cancelled. No external change was made.")
                        finished = true
                        continue
                    }
                    var actionSucceeded = true
                    when (action.action) {
                        "open_app" -> {
                            val app = action.appName.orEmpty()
                            if (app.isBlank() || !AppLauncher(this@FloatingOverlayService).launch(app)) {
                                pendingInstallName = app
                                pendingInstallPackage = null
                                pendingInstallGoal = goal
                                showInstallSuggestion(app, "This app is not installed. Open its Google Play listing?")
                                actionSucceeded = false
                                finished = true
                            } else waitForScreenReady()
                        }
                        "suggest_install" -> {
                            val app = action.appName.orEmpty()
                            val packageName = action.text.orEmpty().takeIf { it.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) }
                            if (app.isBlank()) {
                                showStatus("The required app could not be identified.")
                            } else {
                                pendingInstallName = app
                                pendingInstallPackage = packageName
                                pendingInstallGoal = goal
                                showInstallSuggestion(app, action.message.ifBlank { "This app is needed for your task. Install it from Google Play?" })
                            }
                            actionSucceeded = false
                            finished = true
                        }
                        "web_search" -> {
                            val query = action.text.orEmpty().trim()
                            if (query.isBlank()) {
                                showStatus("Search query is empty")
                                actionSucceeded = false
                                finished = true
                            } else {
                                val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                val opened = runCatching { startActivity(searchIntent); true }.getOrDefault(false)
                                if (opened) {
                                    showStatus("Searching the web: $query")
                                    waitForScreenReady()
                                } else {
                                    showStatus("No browser is available to open web search")
                                    actionSucceeded = false
                                    finished = true
                                }
                            }
                        }
                        "back", "home", "recents" -> { runNavigation(action.action); delay(140) }
                        "click" -> {
                            if (access?.clickElement(action.nodeId ?: -1) != true) {
                                showStatus("Click failed. Re-checking the screen and choosing a recovery action…")
                                actionSucceeded = false
                                agent.recordFailure(action, "Target not clickable or no longer present", screen)
                                waitForScreenReady()
                            } else waitForScreenReady()
                        }
                        "type" -> {
                            val text = action.text.orEmpty()
                            if (access?.typeText(action.nodeId, text, false) != true) {
                                showStatus("Typing failed. Re-checking the screen…")
                                actionSucceeded = false
                                agent.recordFailure(action, "No safe editable field was available", screen)
                                waitForScreenReady()
                            } else {
                                showStatus("Text entered. Checking the next step…")
                                waitForScreenReady()
                            }
                        }
                        "tap" -> {
                            val metrics = resources.displayMetrics
                            val x = action.x ?: -1
                            val y = action.y ?: -1
                            val valid = x in 0 until metrics.widthPixels && y in 0 until metrics.heightPixels
                            if (!SettingsStore(this@FloatingOverlayService).load().gamingMode || !valid || access?.let { com.skytouch.execution.GestureExecutor(it).tap(x.toFloat(), y.toFloat()) } != true) {
                                showStatus("Gaming tap rejected. Enable Gaming Mode and use coordinates grounded in the visible screen.")
                                actionSucceeded = false
                                finished = true
                            } else waitForScreenReady()
                        }
                        "swipe" -> {
                            val metrics = resources.displayMetrics
                            val x = action.x ?: -1; val y = action.y ?: -1
                            val endX = action.endX ?: -1; val endY = action.endY ?: -1
                            val valid = x in 0 until metrics.widthPixels && endX in 0 until metrics.widthPixels && y in 0 until metrics.heightPixels && endY in 0 until metrics.heightPixels
                            if (!SettingsStore(this@FloatingOverlayService).load().gamingMode || !valid || access?.let { com.skytouch.execution.GestureExecutor(it).swipe(x.toFloat(), y.toFloat(), endX.toFloat(), endY.toFloat()) } != true) {
                                showStatus("Gaming swipe rejected. Enable Gaming Mode and use coordinates grounded in the visible screen.")
                                actionSucceeded = false
                                finished = true
                            } else waitForScreenReady()
                        }
                        "scroll" -> {
                            if (access?.scrollScreen(action.direction ?: "down") != true) {
                                showStatus("Scroll failed. Re-checking the screen…")
                                actionSucceeded = false
                                agent.recordFailure(action, "No scrollable container found", screen)
                                waitForScreenReady()
                            } else waitForScreenReady()
                        }
                        "download" -> {
                            val downloadId = SafeDownloader(this@FloatingOverlayService).enqueue(action.text.orEmpty())
                            showStatus("Download started • ID $downloadId")
                            finished = true
                        }
                        "create_pdf" -> {
                            val name = PdfCreator(this@FloatingOverlayService).create(action.message.ifBlank { "SkyDive Report" }, action.text.orEmpty())
                            showStatus("PDF saved to Downloads: $name")
                            finished = true
                        }
                        "wait" -> {
                            delay(180)
                            waitForScreenReady()
                        }
                        "done" -> {
                            SettingsStore(this@FloatingOverlayService).rememberCompletedTask(goal)
                            SettingsStore(this@FloatingOverlayService).clearActiveTask()
                            showStatus(action.message.ifBlank { "Task completed and saved to memory." })
                            finished = true
                        }
                        "ask_user" -> {
                            showStatus(action.message.ifBlank { "Task paused for your input." })
                            finished = true
                        }
                        else -> {
                            actionSucceeded = false
                            finished = true
                        }
                    }
                    if (actionSucceeded) {
                        // Reuse the latest accessibility snapshot; the next loop reads the screen once.
                        agent.recordExecution(action, "executed",
                            SkyAccessibilityService.latestSnapshot.toAgentContext())
                    }
                }
                if (step >= maxSteps && !finished) showStatus("Paused at the $maxSteps-step task limit. You can continue with a new instruction.")
                if (activeAgent === agent) activeAgent = null
            }.onFailure { error ->
                taskAgent?.let { if (activeAgent === it) activeAgent = null }
                if (generation == taskGeneration) {
                    if (error is kotlinx.coroutines.CancellationException) {
                        showStatus("Task cancelled. Floating controls remain active.")
                    } else {
                        showStatus(error.message ?: "Could not complete this task")
                    }
                }
            }
        }
    }


    private suspend fun confirmIrreversibleAction(action: AgentAction): Boolean =
        suspendCancellableCoroutine { continuation ->
            val dialog = AlertDialog.Builder(this)
                .setTitle("Confirm irreversible action")
                .setMessage("SkyDive is about to perform: ${action.action}\n${action.reason}\n\nContinue?")
                .setPositiveButton("Confirm") { _, _ ->
                    if (continuation.isActive) continuation.resume(true)
                }
                .setNegativeButton("Cancel") { _, _ ->
                    if (continuation.isActive) continuation.resume(false)
                }
                .setOnCancelListener {
                    if (continuation.isActive) continuation.resume(false)
                }
                .create()
            dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            dialog.setOnDismissListener {
                if (continuation.isActive) continuation.resume(false)
            }
            continuation.invokeOnCancellation { dialog.dismiss() }
            dialog.show()
        }

    private suspend fun waitForScreenReady() {
        // Accessibility events update the cached tree asynchronously. Avoid repeated full traversals.
        delay(140)
        if (SkyAccessibilityService.latestSnapshot.elements.isEmpty()) {
            SkyAccessibilityService.instance?.refreshScreen()
        }
    }

    private fun setOverlayFocusable(focusable: Boolean) {
        val params = overlayParams ?: return
        val desired = if (focusable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (desired != params.flags) {
            params.flags = desired
            runCatching { root?.let { windowManager.updateViewLayout(it, params) } }
        }
    }

    private fun hideOverlayKeyboard(view: android.view.View) {
        val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun showInstallSuggestion(appName: String, message: String) {
        statusView?.text = message + "\n" + appName
        installRow?.visibility = android.view.View.VISIBLE
        if (voiceOutputEnabled) speech?.speak("The app " + appName + " is not installed. Would you like to install it?")
    }

    private fun clearInstallSuggestion() {
        installRow?.visibility = android.view.View.GONE
        pendingInstallName = null
        pendingInstallPackage = null
        pendingInstallGoal = null
    }

    private fun approveInstall() {
        val app = pendingInstallName ?: return
        val packageName = pendingInstallPackage
        val goal = pendingInstallGoal
        clearInstallSuggestion()
        val launcher = AppLauncher(this)
        if (packageName != null && launcher.isInstalled(packageName)) {
            if (launcher.launch(packageName)) {
                showStatus("App already installed. Resuming task…")
                goal?.let { runAgentTask(it) }
            } else showStatus("App is installed, but Android could not open it.")
            return
        }
        if (!launcher.openStoreListing(app, packageName)) {
            showStatus("Could not open Google Play. Check your internet connection.")
            return
        }
        showStatus("Google Play opened. Install the app there; SkyDive will check when you return.")
        serviceScope.launch {
            var installed = false
            for (attempt in 0 until 120) {
                delay(1500)
                val found = if (packageName != null) launcher.isInstalled(packageName) else launcher.isLaunchable(app)
                if (found) {
                    installed = true
                    break
                }
            }
            if (installed) {
                showStatus("App installed. Opening it and resuming your task…")
                delay(500)
                val opened = if (packageName != null) launcher.launch(packageName) else launcher.launch(app)
                if (opened) goal?.let { runAgentTask(it) }
                else showStatus("Installed, but could not launch " + app + " automatically.")
            } else {
                showStatus("Installation was not detected. You can ask SkyDive to try again.")
            }
        }
    }

    private var dragStartX = 0
    private var dragStartY = 0
    private var dragOriginX = 0
    private var dragOriginY = 0

    private fun handlePanelDrag(event: MotionEvent): Boolean {
        val params = overlayParams ?: return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragStartX = event.rawX.toInt()
                dragStartY = event.rawY.toInt()
                dragOriginX = params.x
                dragOriginY = params.y
            }
            MotionEvent.ACTION_MOVE -> {
                params.x = (dragOriginX + event.rawX.toInt() - dragStartX).coerceAtLeast(0)
                params.y = (dragOriginY + event.rawY.toInt() - dragStartY).coerceAtLeast(0)
                runCatching { root?.let { windowManager.updateViewLayout(it, params) } }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val screenWidth = resources.displayMetrics.widthPixels
                val panelWidth = root?.width ?: params.width
                params.x = if (params.x + panelWidth / 2 < screenWidth / 2) 0 else (screenWidth - panelWidth).coerceAtLeast(0)
                getSharedPreferences("overlay_layout", MODE_PRIVATE).edit().putInt("x", params.x).putInt("y", params.y).apply()
                runCatching { root?.let { windowManager.updateViewLayout(it, params) } }
            }
        }
        return true
    }

    private fun togglePanelSize() {
        val params = overlayParams ?: return
        compactMode = !compactMode
        params.width = if (compactMode) dp(300) else (resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(360)).coerceAtLeast(dp(280))
        runCatching { root?.let { windowManager.updateViewLayout(it, params) } }
        showStatus(if (compactMode) "Compact panel" else "Expanded panel")
    }


    private inner class AudioWaveformView : View(this@FloatingOverlayService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF79D5FF.toInt()
            strokeWidth = dp(3).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private var level = 0f
        private val factors = floatArrayOf(0.28f, 0.52f, 0.82f, 1f, 0.82f, 0.52f, 0.28f)

        fun setAudioLevel(rmsDb: Float) {
            level = ((rmsDb + 2f) / 14f).coerceIn(0.08f, 1f)
            postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val center = height / 2f
            val step = (width - dp(12)).toFloat() / (factors.size - 1)
            for (i in factors.indices) {
                val amplitude = (0.12f + level * factors[i]).coerceIn(0.12f, 1f)
                val half = (height * 0.42f * amplitude).coerceAtLeast(dp(2).toFloat())
                val x = dp(6) + i * step
                canvas.drawLine(x, center - half, x, center + half, paint)
            }
        }
    }

    private fun roundedSurface(color: Int, strokeColor: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            if (Color.alpha(strokeColor) != 0) setStroke(dp(1), strokeColor)
        }

    private fun styleAction(button: Button, primary: Boolean = false, danger: Boolean = false) {
        button.isAllCaps = false
        button.textSize = 11f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        button.setTextColor(if (primary) 0xFF08231F.toInt() else if (danger) 0xFFFFA7A7.toInt() else 0xFFD6E2EC.toInt())
        button.background = roundedSurface(
            if (primary) 0xFF65E6CF.toInt() else if (danger) 0xFF442B35.toInt() else 0xFF263646.toInt(),
            if (primary) 0xFF65E6CF.toInt() else if (danger) 0xFF87515E.toInt() else 0xFF40566B.toInt(),
            12f
        )
        button.minHeight = dp(32)
        button.minimumHeight = dp(32)
        button.minWidth = dp(0)
        button.minimumWidth = dp(0)
        button.setPadding(dp(10), 0, dp(10), 0)
        button.stateListAnimator = null
    }

    private fun weightedButtonParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginEnd = dp(5) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun runNavigation(action: String) {
        val service = SkyAccessibilityService.instance
        val success = when (action) {
            "back" -> service?.back() == true
            "home" -> service?.home() == true
            "recents" -> service?.recents() == true
            else -> false
        }
        showStatus(if (success) action.replaceFirstChar { it.uppercase() } else "Enable Accessibility first")
    }

    private fun showStatus(message: String) {
        statusView?.text = message
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        if (message.startsWith("PDF saved") || message.startsWith("Text entered") ||
            message.startsWith("Download started") || message.startsWith("Task paused") ||
            message.startsWith("App not found") || message.startsWith("Could not complete")) {
            if (voiceOutputEnabled) speech?.speak(message)
        }
    }

    override fun onDestroy() {
        activeAgent?.stop()
        activeAgent = null
        serviceScope.cancel()
        voice?.stop()
        voice = null
        speech?.shutdown()
        speech = null
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        listeningEnabled = false
        waveformJob?.cancel()
        waveformJob = null
        voiceRestartJob?.cancel()
        voiceRestartJob = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "skytouch_controls"
        private const val NOTIFICATION_ID = 7
        fun start(context: android.content.Context) {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(Intent(context, FloatingOverlayService::class.java))
            else context.startService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}