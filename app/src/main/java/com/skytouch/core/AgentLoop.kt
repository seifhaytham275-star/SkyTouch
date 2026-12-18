package com.skytouch.core

import com.skytouch.ai.LlmClient
import com.skytouch.ai.PromptBuilder
import com.skytouch.data.SettingsStore
import com.skytouch.safety.SafetyGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

class AgentLoop(
    private val store: SettingsStore,
    private val onStatus: (String) -> Unit
) {
    private var job: Job? = null

    fun attach(job: Job) { this.job = job }

    fun stop() {
        job?.cancel()
        job = null
        onStatus("Stopped")
    }

    suspend fun plan(goal: String): AgentAction {
        currentCoroutineContext().ensureActive()
        val local = CommandRouter.route(goal)
        if (local != null) return when (local) {
            is LocalCommand.OpenApp -> AgentAction("open_app", appName = local.name, message = "Opening ${local.name}")
            LocalCommand.Back -> AgentAction("back", message = "Going back")
            LocalCommand.Home -> AgentAction("home", message = "Going home")
            LocalCommand.Recents -> AgentAction("recents", message = "Showing recent apps")
            is LocalCommand.Scroll -> AgentAction("ask_user", message = "Use the device's own scrolling controls.")
            LocalCommand.Stop -> AgentAction("done", message = "Stopped")
        }

        val settings = store.load()
        val response = LlmClient().complete(settings, PromptBuilder().build(goal))
        currentCoroutineContext().ensureActive()
        val cleaned = response.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val action = Json { ignoreUnknownKeys = true }.decodeFromString<AgentAction>(cleaned)
        if (SafetyGuard().requiresUserControl(goal, action.needsConfirmation)) {
            return AgentAction("ask_user", message = "Please perform this sensitive action yourself.", needsConfirmation = true)
        }
        if (action.action !in setOf("back", "home", "recents", "open_app", "ask_user", "done")) {
            return AgentAction("ask_user", message = "This action is not supported. Use the phone controls directly.")
        }
        return action
    }
}
