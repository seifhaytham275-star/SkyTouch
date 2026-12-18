package com.skytouch.core

sealed interface LocalCommand {
    data class OpenApp(val name: String) : LocalCommand
    data object Back : LocalCommand
    data object Home : LocalCommand
    data object Recents : LocalCommand
    data class Scroll(val direction: String) : LocalCommand
    data object Stop : LocalCommand
}

object CommandRouter {
    fun route(raw: String): LocalCommand? {
        val s = raw.trim().lowercase().replace(Regex("\\s+"), " ")
        if (s in setOf("back", "رجوع", "ارجع", "إرجع", "عودة")) return LocalCommand.Back
        if (s in setOf("home", "الرئيسية", "الشاشة الرئيسية")) return LocalCommand.Home
        if (s in setOf("recents", "recent apps", "التطبيقات الاخيرة", "التطبيقات الأخيرة")) return LocalCommand.Recents
        if (s in setOf("stop", "قف", "توقف", "إيقاف")) return LocalCommand.Stop
        if (s in setOf("scroll down", "انزل تحت", "اسحب لأسفل")) return LocalCommand.Scroll("down")
        if (s in setOf("scroll up", "اطلع فوق", "اسحب لأعلى")) return LocalCommand.Scroll("up")

        // Route only a standalone app-launch command locally. Compound instructions
        // such as "open Instagram and search ..." must go to the agent planner.
        val hasFollowUp = Regex("\\b(and|then|search|find|look for|inside|in)\\b").containsMatchIn(s) ||
            listOf(" وابحث", " ثم ", " وبعدها ", " دور على ", " ابحث عن ").any { s.contains(it) }
        if (hasFollowUp) return null

        val prefixes = listOf("open ", "افتح ")
        val app = prefixes.firstNotNullOfOrNull { prefix ->
            s.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.trim()
        }
        return app?.takeIf { it.isNotBlank() }?.let(LocalCommand::OpenApp)
    }
}
