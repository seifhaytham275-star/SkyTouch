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

        val prefixes = listOf("open ", "افتح ")
        val body = prefixes.firstNotNullOfOrNull { prefix ->
            s.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.trim()
        }

        // Speech recognition often turns "search" into a nearby Arabic/English word.
        // If a known app is followed by ANY extra words, keep it as an agent task.
        val knownApps = listOf(
            "instagram", "إنستجرام", "انستجرام", "انستغرام", "إنستغرام",
            "tiktok", "تيك توك", "youtube", "يوتيوب", "whatsapp", "واتساب"
        )
        if (body != null && knownApps.any { app -> body == app || body.startsWith("$app ") }) {
            if (body != knownApps.firstOrNull { body == it }) return null
        }

        val hasFollowUp = Regex("\\b(and|then|search|find|look for|inside|in)\\b").containsMatchIn(s) ||
            listOf(
                " وابحث", " ثم ", " وبعدها ", " دور على ", " ابحث عن ",
                " دور على", " ابحث", " سيرش", " سوشيال ", " search "
            ).any { s.contains(it) }
        if (hasFollowUp) return null

        return body?.takeIf { it.isNotBlank() }?.let(LocalCommand::OpenApp)
    }
}
