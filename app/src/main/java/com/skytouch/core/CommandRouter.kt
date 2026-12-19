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
    private val compoundWords = setOf(
        "and", "then", "after", "search", "find", "look", "send", "type", "write",
        "reply", "buy", "play", "call", "click", "tap", "enter", "select", "open",
        "at", "to", "into", "profile", "account", "page", "post", "reel", "story",
        "on", "for", "from", "with", "username",
        "و", "وبعدين", "ثم", "ابحث", "دور", "ابعت", "ارسل", "أرسل", "اكتب",
        "رد", "شغل", "اتصل", "اضغط", "اختار", "حدد", "على", "إلى", "الى",
        "حساب", "صفحة", "بروفايل", "منشور", "ريل", "ستوري", "عند", "داخل"
    )

    private fun normalize(raw: String) = raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun hasCompoundIntent(value: String): Boolean {
        val words = Regex("[\\p{L}\\p{N}]+").findAll(value).map { it.value }.toSet()
        return words.any { it in compoundWords } || value.any { it in charArrayOf(';', ',', '،') }
    }

    fun route(raw: String): LocalCommand? {
        val s = normalize(raw)
        if (s.isBlank()) return null
        when (s) {
            "back", "رجوع", "ارجع", "إرجع", "عودة" -> return LocalCommand.Back
            "home", "الرئيسية", "الشاشة الرئيسية" -> return LocalCommand.Home
            "recents", "recent apps", "التطبيقات الاخيرة", "التطبيقات الأخيرة" -> return LocalCommand.Recents
            "stop", "قف", "توقف", "إيقاف" -> return LocalCommand.Stop
            "scroll down", "انزل تحت", "اسحب لأسفل" -> return LocalCommand.Scroll("down")
            "scroll up", "اطلع فوق", "اسحب لأعلى" -> return LocalCommand.Scroll("up")
        }
        val prefix = listOf("open ", "افتح ").firstOrNull(s::startsWith) ?: return null
        val appName = s.removePrefix(prefix).trim()
        if (appName.isBlank() || hasCompoundIntent(appName)) return null
        return LocalCommand.OpenApp(appName)
    }
}