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
    private var previousAction: String = ""
    private var actionCount: Int = 0
    fun attach(job: Job) { this.job = job }
    fun stop() { job?.cancel(); job = null; onStatus("Stopped") }

    suspend fun plan(goal: String, screen: String = ""): AgentAction {
        currentCoroutineContext().ensureActive()
        val local = if (!localFastPathConsumed) CommandRouter.route(goal) else null
        if (local != null) {
            localFastPathConsumed = true
            actionCount += 1
            previousAction = local.toString()
            return when (local) {
            is LocalCommand.OpenApp -> AgentAction("open_app", appName = local.name, message = "Opening ${local.name}")
            LocalCommand.Back -> AgentAction("back", message = "Going back")
            LocalCommand.Home -> AgentAction("home", message = "Going home")
            LocalCommand.Recents -> AgentAction("recents", message = "Showing recent apps")
            is LocalCommand.Scroll -> AgentAction("scroll", direction = local.direction, message = "Scrolling")
            LocalCommand.Stop -> AgentAction("done", message = "Stopped")
            }
        }
        actionCount += 1
        val settings = store.load()
        val response = LlmClient().complete(settings, PromptBuilder().build(goal + "\\nPrior action: " + previousAction + "\\nAction count: " + actionCount, screen))
        currentCoroutineContext().ensureActive()
        val jsonStart = response.indexOf('{')
        val jsonEnd = response.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) {
            return AgentAction("ask_user", message = "The AI planner returned an invalid action. Check the model/API settings and try again.")
        }
        val action = runCatching {
            Json { ignoreUnknownKeys = true; isLenient = true }
                .decodeFromString<AgentAction>(response.substring(jsonStart, jsonEnd + 1))
        }.getOrElse {
            return AgentAction("ask_user", message = "Could not read the AI planner response. Try again or check the selected model.")
        }
        if (SafetyGuard().requiresUserControl(goal, action.needsConfirmation)) {
            return AgentAction("ask_user", message = "This action needs your direct confirmation. I will not submit or change anything.")
        }
        if (action.action !in setOf("back", "home", "recents", "open_app", "suggest_install", "click", "type", "scroll", "download", "create_pdf", "ask_user", "done")) {
            return AgentAction("ask_user", message = "Unsupported action.")
        }
        if (action.action == "done" && actionCount == 1 && goal.trim().split(Regex("\\\\s+")).size > 3) return AgentAction("ask_user", message = "The full multi-step goal has not been verified yet.")
        previousAction = action.action
        if (action.action == "type" && action.text.orEmpty().length > 2000) return AgentAction("ask_user", message = "Text is too long.")
        if (action.action == "click" && (action.nodeId == null || action.nodeId !in 0..159)) return AgentAction("ask_user", message = "Invalid screen target.")
        return action
    }
}
