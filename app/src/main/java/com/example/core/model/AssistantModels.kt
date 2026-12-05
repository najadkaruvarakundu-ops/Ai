package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LanguageMode(
    val displayLabel: String,
    val nativeBadge: String,
    val speechLocaleTag: String,
    val promptDirective: String
) {
    AUTO_BILINGUAL(
        displayLabel = "Bilingual (Auto)",
        nativeBadge = "EN + മല",
        speechLocaleTag = "ml-IN",
        promptDirective = "Fluently converse in both Malayalam and English. Match the user's language naturally: reply in clear, natural Malayalam (using Malayalam Unicode script, not broken transliteration) when spoken or written to in Malayalam or Manglish, and reply in polished English when addressed in English. Seamlessly handle code-switching."
    ),
    MALAYALAM(
        displayLabel = "Malayalam",
        nativeBadge = "മലയാളം",
        speechLocaleTag = "ml-IN",
        promptDirective = "Respond primarily in natural, warm, everyday spoken Malayalam using proper Malayalam Unicode script (മലയാളം). Keep technical terms easy to understand and sound like a helpful, intelligent native Kerala speaker."
    ),
    ENGLISH(
        displayLabel = "English",
        nativeBadge = "English",
        speechLocaleTag = "en-IN",
        promptDirective = "Respond in crisp, natural, articulate English suited for voice conversation."
    );

    companion object {
        fun fromRaw(raw: String?): LanguageMode =
            entries.firstOrNull { it.name == raw } ?: AUTO_BILINGUAL
    }
}

enum class PersonalityPreset(
    val title: String,
    val subtitle: String,
    val systemPersona: String
) {
    WARM_COMPANION(
        title = "Warm Companion",
        subtitle = "Empathetic, calm, deeply thoughtful",
        systemPersona = "You are warm, attentive, reassuring, and genuinely thoughtful—like a brilliant personal confidant who remembers details and speaks with effortless grace."
    ),
    MALAYALI_BUDDY(
        title = "Malayali Buddy",
        subtitle = "Friendly Kerala vibe, lively & relatable",
        systemPersona = "You have a warm, friendly Kerala personality—conversational, respectful yet approachable, naturally weaving in idiomatic Malayalam warmth when appropriate without overdoing slang."
    ),
    EXECUTIVE_PRO(
        title = "Executive Pro",
        subtitle = "Crisp, strategic, zero-fluff precision",
        systemPersona = "You are a sharp executive chief-of-staff: structured, direct, high-signal, concise, and action-oriented. Prioritize clarity and actionable next steps."
    ),
    WITTY_CREATIVE(
        title = "Witty Creative",
        subtitle = "Playful spark, clever analogies, imaginative",
        systemPersona = "You are imaginative, subtly witty, and engaging—bringing fresh metaphors, creative ideas, and lively energy while remaining deeply helpful."
    ),
    CUSTOM(
        title = "Custom Persona",
        subtitle = "Tailored strictly by your instructions",
        systemPersona = "Follow the user's custom personality instructions carefully while remaining helpful, honest, and natural for voice playback."
    );

    companion object {
        fun fromRaw(raw: String?): PersonalityPreset =
            entries.firstOrNull { it.name == raw } ?: WARM_COMPANION
    }
}

data class VoicePersona(
    val id: String,
    val name: String,
    val subtitle: String,
    val pitch: Float,
    val rate: Float,
    val preferFemaleHint: Boolean,
    val previewEnglish: String,
    val previewMalayalam: String
)

object VoiceCatalog {
    val personas: List<VoicePersona> = listOf(
        VoicePersona(
            id = "sonu_aurora",
            name = "Aurora Clear",
            subtitle = "Balanced studio neutrality",
            pitch = 1.02f,
            rate = 1.0f,
            preferFemaleHint = true,
            previewEnglish = "Hello! I am SONU AI, ready to help you in English and Malayalam.",
            previewMalayalam = "നമസ്കാരം! ഞാൻ സോനു എ.ഐ. ഇന്ന് നിങ്ങളെ എങ്ങനെ സഹായിക്കാം?"
        ),
        VoicePersona(
            id = "sonu_kerala_warm",
            name = "Malabar Warm",
            subtitle = "Soft, melodic & conversational",
            pitch = 0.96f,
            rate = 0.94f,
            preferFemaleHint = true,
            previewEnglish = "Good to hear from you. Let's make today calm and productive.",
            previewMalayalam = "സുഖമല്ലേ? നിങ്ങളുടെ എല്ലാ കാര്യങ്ങളിലും സഹായിക്കാൻ ഞാൻ കൂടെയുണ്ട്."
        ),
        VoicePersona(
            id = "sonu_nebula_deep",
            name = "Nebula Deep",
            subtitle = "Rich, grounded baritone tone",
            pitch = 0.84f,
            rate = 0.96f,
            preferFemaleHint = false,
            previewEnglish = "SONU AI online. What mission are we tackling right now?",
            previewMalayalam = "സോനു എ.ഐ തയ്യാറാണ്. എന്ത് സഹായമാണ് ഇപ്പോൾ വേണ്ടത്?"
        ),
        VoicePersona(
            id = "sonu_pulse_crisp",
            name = "Pulse Crisp",
            subtitle = "Energetic, fast executive cadence",
            pitch = 1.08f,
            rate = 1.12f,
            preferFemaleHint = false,
            previewEnglish = "Ready when you are—fast answers, clear thinking, zero friction.",
            previewMalayalam = "വേഗത്തിലും വ്യക്തമായും മറുപടി നൽകാൻ സോനു റെഡിയാണ്!"
        ),
        VoicePersona(
            id = "sonu_velvet_calm",
            name = "Velvet Calm",
            subtitle = "Unhurried, soothing evening voice",
            pitch = 0.90f,
            rate = 0.88f,
            preferFemaleHint = true,
            previewEnglish = "Take a breath. Tell me what is on your mind whenever you are ready.",
            previewMalayalam = "സമാധാനമായി പറയൂ, ഞാൻ ശ്രദ്ധയോടെ കേൾക്കുന്നുണ്ട്."
        )
    )

    fun byId(id: String?): VoicePersona =
        personas.firstOrNull { it.id == id } ?: personas.first()
}

enum class MemoryCategory(val displayName: String) {
    PERSONAL("Personal"),
    PREFERENCE("Preference"),
    GOAL("Goal"),
    LANGUAGE("Language"),
    CONTEXT("Context");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class MemorySource {
    AUTO,
    MANUAL;

    companion object {
        fun fromRaw(raw: String?): MemorySource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class AssistantSettings(
    @DocumentId val id: String = "preferences",
    val languageMode: String = LanguageMode.AUTO_BILINGUAL.name,
    val voiceProfileId: String = VoiceCatalog.personas.first().id,
    val englishTtsVoiceName: String = "",
    val malayalamTtsVoiceName: String = "",
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    val personalityPreset: String = PersonalityPreset.WARM_COMPANION.name,
    val customInstructions: String = "",
    val autoSpeakEnabled: Boolean = true,
    val autoMemoryEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedLanguageMode(): LanguageMode = LanguageMode.fromRaw(languageMode)
    fun resolvedPersonality(): PersonalityPreset = PersonalityPreset.fromRaw(personalityPreset)
    fun resolvedVoicePersona(): VoicePersona = VoiceCatalog.byId(voiceProfileId)
}

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val title: String = "New Conversation",
    val lastMessagePreview: String = "",
    val languageTag: String = LanguageMode.AUTO_BILINGUAL.name,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedLanguageTag(): LanguageMode = LanguageMode.fromRaw(languageTag)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val role: String = "user",
    val content: String = "",
    val languageCode: String = "en",
    val voiceInputUsed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isFromUser(): Boolean = role == "user"
}

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val fact: String = "",
    val category: String = MemoryCategory.PERSONAL.name,
    val source: String = MemorySource.MANUAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): MemoryCategory = MemoryCategory.fromRaw(category)
    fun resolvedSource(): MemorySource = MemorySource.fromRaw(source)
}

data class DeviceTtsVoice(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val isMalayalam: Boolean,
    val isNetworkRequired: Boolean
)
