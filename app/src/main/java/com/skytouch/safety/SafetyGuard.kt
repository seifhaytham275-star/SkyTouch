package com.skytouch.safety

class SafetyGuard {
    private val sensitiveTerms = listOf(
        "send", "delete", "pay", "buy", "call", "uninstall", "password", "transfer",
        "إرسال", "احذف", "حذف", "مسح", "دفع", "شراء", "اتصال", "اتصل", "إلغاء تثبيت", "كلمة سر", "تحويل"
    )

    fun requiresUserControl(text: String, llmFlag: Boolean = false): Boolean =
        llmFlag || sensitiveTerms.any { text.contains(it, ignoreCase = true) }
}
