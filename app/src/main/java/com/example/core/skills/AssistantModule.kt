package com.example.core.skills

import com.example.core.model.LanguageMode

/**
 * Extensible modular capability contract for SONU AI.
 * Future features (e.g., Calendar, Smart Home, Camera Vision, Device Routines)
 * can implement AssistantModule and register in AssistantModuleRegistry.
 */
interface AssistantModule {
    val id: String
    val title: String
    val subtitle: String
    val badge: String
    fun buildPrompt(languageMode: LanguageMode): String
}

data class QuickSkillModule(
    override val id: String,
    override val title: String,
    override val subtitle: String,
    override val badge: String,
    private val englishPrompt: String,
    private val malayalamPrompt: String
) : AssistantModule {
    override fun buildPrompt(languageMode: LanguageMode): String = when (languageMode) {
        LanguageMode.MALAYALAM -> malayalamPrompt
        LanguageMode.ENGLISH -> englishPrompt
        LanguageMode.AUTO_BILINGUAL -> if (id == "malayalam_chat") malayalamPrompt else englishPrompt
    }
}

object AssistantModuleRegistry {
    val defaultModules: List<AssistantModule> = listOf(
        QuickSkillModule(
            id = "malayalam_chat",
            title = "മലയാളത്തിൽ സംസാരിക്കാം",
            subtitle = "Warm everyday Malayalam chat",
            badge = "മലയാളം",
            englishPrompt = "Greet me warmly in Malayalam and ask how my day is going.",
            malayalamPrompt = "നമസ്കാരം സോനു! എന്റെ ഇന്നത്തെ ദിവസം മികച്ചതാക്കാൻ ഒരു ചെറിയ പ്രചോദനവും പ്ലാനും പറയാമോ?"
        ),
        QuickSkillModule(
            id = "bilingual_translate",
            title = "English ↔ Malayalam Bridge",
            subtitle = "Natural idioms & voice translation",
            badge = "Bilingual",
            englishPrompt = "Help me translate an English message into natural, polite spoken Malayalam. Ask me what I want to say.",
            malayalamPrompt = "എനിക്ക് ഒരു മലയാളം സന്ദേശം മനോഹരമായ ഇംഗ്ലീഷിലേക്ക് വിവർത്തനം ചെയ്യണം. ഞാൻ പറയുന്നത് ശ്രദ്ധിക്കാമോ?"
        ),
        QuickSkillModule(
            id = "daily_focus",
            title = "Executive Daily Focus",
            subtitle = "3-step high-clarity action plan",
            badge = "Focus",
            englishPrompt = "Help me structure my top 3 priorities for today in a crisp, calm 30-second briefing.",
            malayalamPrompt = "ഇന്നത്തെ എന്റെ പ്രധാന 3 കാര്യങ്ങൾ കൃത്യമായി പ്ലാൻ ചെയ്യാൻ സഹായിക്കാമോ?"
        ),
        QuickSkillModule(
            id = "remember_me",
            title = "Teach SONU About Me",
            subtitle = "Build your personal memory vault",
            badge = "Memory",
            englishPrompt = "Ask me 3 quick questions about my lifestyle, interests, and preferences so you can remember them for future chats.",
            malayalamPrompt = "എന്നെക്കുറിച്ചും എന്റെ ഇഷ്ടങ്ങളെക്കുറിച്ചും ഓർത്തുവയ്ക്കാൻ 3 ചെറിയ ചോദ്യങ്ങൾ ചോദിക്കാമോ?"
        )
    )
}
