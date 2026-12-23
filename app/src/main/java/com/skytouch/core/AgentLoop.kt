package com.skytouch.core

import com.skytouch.ai.LlmClient
import com.skytouch.ai.PromptBuilder
import com.skytouch.data.SettingsStore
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

    fun recordExecution(action: AgentAction, result: String, screen: String) {
        if (action.action != "wait" && action.action != "done" && action.action != "ask_user") {
            history.add("result=verified step=" + actionCount + " action=" + action.action + " outcome=" + result + " screen=" + screen.take(1200))
        }
    }

    fun recordFailure(action: AgentAction, reason: String, screen: String) {
        history.add("result=failed step=" + actionCount + " action=" + action.action + " reason=" + reason.take(240) + " screen=" + screen.take(800))
    }

    fun stop() {
        job?.cancel()
        job = null
        onStatus("Stopped")
    }

    suspend fun plan(goal: String, screen: String = ""): AgentAction {
        currentCoroutineContext().ensureActive()

        // Common Google search commands do not need an LLM planning round-trip.
        val directSearch = listOf(
            Regex("^\\s*(?:open\\s+google\\s+and\\s+)?search\\s+(?:for\\s+)?(.+?)\\s*$", RegexOption.IGNORE_CASE),
            Regex("^\\s*open\\s+google\\s+and\\s+search\\s+for\\s+(.+?)\\s*$", RegexOption.IGNORE_CASE),
            Regex("^\\s*افتح\\s+جوجل\\s+و(?:ابحث|دور)\\s+(?:عن\\s+)?(.+?)\\s*$", RegexOption.IGNORE_CASE)
        ).firstNotNullOfOrNull { it.find(goal)?.groupValues?.getOrNull(1)?.trim() }
        if (!directSearch.isNullOrBlank()) {
            actionCount += 1
            history.add("step=$actionCount action=web_search result=local_fast_path")
            return AgentAction("web_search", text = directSearch, message = "Searching for $directSearch")
        }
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
                    is LocalCommand.Search -> AgentAction("web_search", text = local.query, message = "Searching")
                    LocalCommand.ContinueTask -> AgentAction("ask_user", message = "No paused task is available in this planner instance.")
                    LocalCommand.ClearMemory -> AgentAction("ask_user", message = "Memory controls are available from the floating command handler.")
                    LocalCommand.TaskStatus -> AgentAction("ask_user", message = "Task status is shown on the floating panel.")
                    is LocalCommand.Remember -> AgentAction("ask_user", message = "Use the floating command handler to save memory.")
                    LocalCommand.Stop -> AgentAction("done", message = "Stopped")
                    LocalCommand.HideOverlay -> AgentAction("done", message = "Hide the floating panel")
                    LocalCommand.ShowOverlay -> AgentAction("done", message = "Show the floating panel")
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
            appendLine("PERSISTENT TASK MEMORY:")
            appendLine(store.taskMemory().ifBlank { "No saved task history." })
            appendLine("USER PREFERENCES AND PROJECT MEMORY:")
            appendLine(store.userMemory().ifBlank { "No saved preferences yet." })
            appendLine("GAMING MODE: ${if (settings.gamingMode) "ON" else "OFF"}")
            appendLine("COMPLETED ACTION HISTORY:")
            history.forEach { appendLine(it) }
            appendLine("Return exactly one next action. Do not repeat completed steps.")
        }
        val response = LlmClient().complete(settings, PromptBuilder().build(taskContext, screen, settings.gamingMode))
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
            "back", "home", "recents", "open_app", "suggest_install", "web_search", "click", "type",
            "scroll", "tap", "swipe", "download", "create_pdf", "wait", "ask_user", "done"
        )
        if (action.action !in allowed) return AgentAction("ask_user", message = "Unsupported action: ${action.action}")
        if (action.action == "type" && action.text.orEmpty().length > 2000) {
            return AgentAction("ask_user", message = "Text is too long.")
        }
        if (action.action == "web_search" && action.text.orEmpty().isBlank()) {
            return AgentAction("ask_user", message = "I need a search query before I can search the web.")
        }
        if (action.action == "tap" && (action.x == null || action.y == null || action.x !in 0..10000 || action.y !in 0..10000)) return AgentAction("ask_user", message = "Invalid tap coordinates.")
        if (action.action == "swipe" && (listOf(action.x, action.y, action.endX, action.endY).any { it == null || it !in 0..10000 })) return AgentAction("ask_user", message = "Invalid swipe coordinates.")
        if (!settings.gamingMode && action.action in setOf("tap", "swipe")) return AgentAction("ask_user", message = "Enable Gaming Mode before using coordinate gestures.")
        if (action.action == "click" && (action.nodeId == null || action.nodeId !in 0..159)) {
            return AgentAction("ask_user", message = "Invalid screen target.")
        }

        if (action.action == "done") {
            val compound = Regex("\\b(and|then|after|search|find|send|type|write|select|click|tap|navigate|reply|enter)\\b|(?:^|\\s)(و|وبعدين|ثم|ابحث|ابعت|اكتب|اضغط|ادخل|انتقل)(?:\\s|$)|[,;،]", RegexOption.IGNORE_CASE)
                .containsMatchIn(goal)
            val onlyOpen = Regex("^\\s*(open|افتح)\\s+[^,;،]+\\s*$", RegexOption.IGNORE_CASE).matches(goal)
            val verifiedSteps = history.count { it.startsWith("result=verified") }
            if ((compound && verifiedSteps < 2) || (history.any { it.contains("action=open_app") } && !onlyOpen && verifiedSteps < 2)) {
                return AgentAction("wait", message = "Checking the next screen before marking the task complete.")
            }
        }

        history.add("step=$actionCount action=${action.action} target=${action.reason.take(160)}")
        return action
    }
}
