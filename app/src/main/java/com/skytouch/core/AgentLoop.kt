package com.skytouch.core

import com.skytouch.ai.LlmClient
import com.skytouch.ai.PromptBuilder
import com.skytouch.data.SettingsStore
import com.skytouch.safety.SafetyGuard
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AgentLoop(private val store: SettingsStore, private val onStatus: (String) -> Unit) {
    private var job: Job? = null
    private var localFastPathConsumed = false
    private var actionCount = 0
    private val history = mutableListOf<String>()

    fun attach(job: Job) { this.job = job }

    fun stop() {
        job?.cancel()
        job = null
        onStatus("Stopped")
    }

    suspend fun plan(goal: String, screen: String = ""): AgentAction {
        currentCoroutineContext().ensureActive()
        if (!localFastPathConsumed) {
            val local = CommandRouter.route(goal)
            if (local != null) {
                localFastPathConsumed = true
                actionCount += 1
                val action = when (local) {
                    is LocalCommand.OpenApp -> AgentAction("open_app", appName = local.name, message = "Opening ${local.name}")
                    LocalCommand.Back -> AgentAction("back", message = "Going back")
                    LocalCommand.Home -> AgentAction("home", message = "Going home")
                    LocalCommand.Recents -> AgentAction("recents", message = "Showing recent apps")
                    is LocalCommand.Scroll -> AgentAction("scroll", direction = local.direction, message = "Scrolling")
                    LocalCommand.Stop -> AgentAction("done", message = "Stopped")
                }
                history.add("step=$actionCount action=${action.action} result=dispatched")
                return action
            }
            localFastPathConsumed = true
        }

        actionCount += 1
        val settings = store.load()
        val taskContext = buildString {
            appendLine("ORIGINAL GOAL: $goal")
            appendLine("STEP: $actionCount")
            appendLine("COMPLETED ACTION HISTORY:")
            history.forEach { appendLine(it) }
            appendLine("Return exactly one next action. Do not repeat completed steps.")
        }
        val response = LlmClient().complete(
            settings,
            PromptBuilder().build(taskContext, screen)
        )
        currentCoroutineContext().ensureActive()
        val jsonStart = response.indexOf('{')
        val jsonEnd = response.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) {
            return AgentAction("ask_user", message = "AI planner returned invalid JSON. Full response: ${response.take(1200)}")
        }
        val action = runCatching {
            Json { ignoreUnknownKeys = true; isLenient = true }
                .decodeFromString<AgentAction>(response.substring(jsonStart, jsonEnd + 1))
        }.getOrElse {
            return AgentAction("ask_user", message = "Could not parse planner response: ${it.message ?: "invalid action"}")
        }

        val allowed = setOf(
            "back", "home", "recents", "open_app", "suggest_install", "click", "type",
            "scroll", "download", "create_pdf", "ask_user", "done", "need_screenshot"
        )
        if (action.action !in allowed) return AgentAction("ask_user", message = "Unsupported action: ${action.action}")
        if (action.action == "type" && action.text.orEmpty().length > 2000) {
            return AgentAction("ask_user", message = "Text is too long.")
        }
        if (action.action == "click" && (action.nodeId == null || action.nodeId !in 0..159)) {
            return AgentAction("ask_user", message = "Invalid screen target.")
        }

        if (action.action == "done") {
            val compound = Regex("\\b(and|then|search|find|send|type|write|select)\\b|(?:^|\\s)(و|وبعدين|ثم|ابحث|ابعت|اكتب)(?:\\s|$)", RegexOption.IGNORE_CASE)
                .containsMatchIn(goal)
            val onlyOpen = Regex("^\\s*(open|افتح)\\s+[^,;،]+\\s*$", RegexOption.IGNORE_CASE).matches(goal)
            if (compound || (history.any { it.contains("action=open_app") } && !onlyOpen)) {
                return AgentAction("ask_user", message = "The planner reported completion before the compound goal was verified. Re-run the remaining steps.")
            }
        }

        val sensitiveAction = action.action in setOf("send", "delete", "pay", "call", "transfer", "publish") ||
            (action.action == "click" && SafetyGuard().requiresUserControl(action.reason, action.needsConfirmation)) ||
            (action.action == "type" && action.needsConfirmation)
        if (sensitiveAction) {
            return AgentAction("ask_user", message = "Confirmation is required immediately before this irreversible action. No external action was performed.")
        }

        history.add("step=$actionCount action=${action.action} target=${action.reason.take(160)}")
        return action
    }
}
