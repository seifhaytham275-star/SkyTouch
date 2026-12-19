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
    private val compoundIntent = Regex(
        """\b(and|then|after|search|find|look for|inside|send|type|write|reply|buy|play|call|click|tap|open|enter)\b|[;,]|\b(?:و|وبعدين|ثم|ابحث|ابعت|ارسل|اكتب|رد|شغل|اتصل|دور)\b""",
        RegexOption.IGNORE_CASE
    )
    private fun normalize(raw: String) = raw.trim().lowercase().replace(Regex("\\s+"), " ")

    fun route(raw: String): LocalCommand? {
        val s = normalize(raw)
        if (s.isBlank() || compoundIntent.containsMatchIn(s)) return null
        return when (s) {
            "back", "رجوع", "ارجع", "إرجع", "عودة" -> LocalCommand.Back
            "home", "الرئيسية", "الشاشة الرئيسية" -> LocalCommand.Home
            "recents", "recent apps", "التطبيقات الاخيرة", "التطبيقات الأخيرة" -> LocalCommand.Recents
            "stop", "قف", "توقف", "إيقاف" -> LocalCommand.Stop
            "scroll down", "انزل تحت", "اسحب لأسفل" -> LocalCommand.Scroll("down")
            "scroll up", "اطلع فوق", "اسحب لأعلى" -> LocalCommand.Scroll("up")
            else -> {
                val prefix = listOf("open ", "افتح ").firstOrNull(s::startsWith) ?: return null
                val name = s.removePrefix(prefix).trim()
                if (name.isBlank() || name.split(" ").size > 3) null else LocalCommand.OpenApp(name)
            }
        }
    }
}
