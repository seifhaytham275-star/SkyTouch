package com.skytouch.core

sealed interface LocalCommand {
    data class OpenApp(val name: String) : LocalCommand
    data object Back : LocalCommand
    data object Home : LocalCommand
    data object Recents : LocalCommand
    data class Scroll(val direction: String) : LocalCommand
    data object Stop : LocalCommand
    data object HideOverlay : LocalCommand
    data object ShowOverlay : LocalCommand
    data class Search(val query: String) : LocalCommand
    data object ContinueTask : LocalCommand
    data object ClearMemory : LocalCommand
    data object TaskStatus : LocalCommand
    data class Remember(val note: String) : LocalCommand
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

    private fun normalize(raw: String) = raw.trim().replace(Regex("\\s+"), " ")

    private fun hasCompoundIntent(value: String): Boolean {
        val words = Regex("[\\p{L}\\p{N}]+").findAll(value).map { it.value }.toSet()
        return words.any { it in compoundWords } || value.any { it in charArrayOf(';', ',', '،') }
    }

    fun route(raw: String): LocalCommand? {
        val normalized = normalize(raw)
        val s = normalized.lowercase()
        if (s.isBlank()) return null
        when (s) {
            "back", "رجوع", "ارجع", "إرجع", "عودة" -> return LocalCommand.Back
            "home", "الرئيسية", "الشاشة الرئيسية" -> return LocalCommand.Home
            "recents", "recent apps", "التطبيقات الاخيرة", "التطبيقات الأخيرة" -> return LocalCommand.Recents
            "stop", "قف", "توقف", "إيقاف", "cancel task", "cancel the task", "الغاء المهمة", "إلغاء المهمة", "الغى المهمة", "الغي المهمة" -> return LocalCommand.Stop
            "close yourself", "hide yourself", "close skydive", "hide skydive", "اقفل نفسك", "اخفي الشريط", "اقفل الشريط" -> return LocalCommand.HideOverlay
            "open skydive", "show skydive", "افتح سكاي دايف", "افتح سكاي دايف", "اظهر سكاي دايف", "أظهر سكاي دايف" -> return LocalCommand.ShowOverlay
            "scroll down", "انزل تحت", "اسحب لأسفل" -> return LocalCommand.Scroll("down")
            "scroll up", "اطلع فوق", "اسحب لأعلى" -> return LocalCommand.Scroll("up")
            "continue", "continue task", "resume", "كمل", "كمل المهمة", "استكمل" -> return LocalCommand.ContinueTask
            "forget memory", "clear memory", "امسح الذاكرة", "امسح الميموري" -> return LocalCommand.ClearMemory
            "task status", "status", "حالة المهمة", "حالة التاسك" -> return LocalCommand.TaskStatus
        }
        val rememberPrefix = listOf("remember ", "save memory ", "افتكر ", "احفظ ").firstOrNull(s::startsWith)
        if (rememberPrefix != null) return normalized.drop(rememberPrefix.length).trim().takeIf { it.isNotBlank() }?.let(LocalCommand::Remember)
        val searchPrefix = listOf("search for ", "search ", "ابحث عن ", "دور على ").firstOrNull(s::startsWith)
        if (searchPrefix != null) return normalized.drop(searchPrefix.length).trim().takeIf { it.isNotBlank() }?.let(LocalCommand::Search)
        val prefix = listOf("open ", "افتح ").firstOrNull(s::startsWith) ?: return null
        val appName = s.removePrefix(prefix).trim()
        if (appName.isBlank() || hasCompoundIntent(appName)) return null
        return LocalCommand.OpenApp(appName)
    }
}