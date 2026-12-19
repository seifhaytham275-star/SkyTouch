package com.skytouch.safety

class SafetyGuard {
    private val sensitiveTerms = listOf(
        "send", "submit", "delete", "remove", "pay", "buy", "call", "uninstall", "transfer", "publish",
        "إرسال", "ابعت", "ارسل", "احذف", "حذف", "مسح", "دفع", "شراء", "اتصال", "اتصل", "تحويل", "انشر"
    )

    fun requiresUserControl(targetOrAction: String, llmFlag: Boolean = false): Boolean {
        if (llmFlag) return true
        val value = targetOrAction.trim()
        return sensitiveTerms.any { term ->
            Regex("(^|[^\\p{L}])" + Regex.escape(term) + "([^\\p{L}]|$)", RegexOption.IGNORE_CASE)
                .containsMatchIn(value)
        }
    }
}
