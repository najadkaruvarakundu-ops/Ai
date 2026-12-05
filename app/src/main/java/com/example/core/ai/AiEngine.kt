package com.example.core.ai

import com.example.core.model.AssistantSettings
import com.example.core.model.ChatMessage
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryItem
import kotlinx.coroutines.flow.Flow

data class ExtractedMemory(
    val fact: String,
    val category: MemoryCategory
)

/**
 * Modular AI engine contract so SONU AI can support future tool-calling,
 * multi-agent pipelines, or domain plugins without coupling UI to a specific SDK.
 */
interface AiEngine {
    fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        settings: AssistantSettings,
        memories: List<MemoryItem>
    ): Flow<String>

    suspend fun extractNewMemories(
        userMessage: String,
        assistantReply: String,
        existingMemories: List<MemoryItem>
    ): List<ExtractedMemory>
}

object LanguageScriptDetector {
    private val malayalamRange = '\u0D00'..'\u0D7F'

    fun containsMalayalam(text: String): Boolean =
        text.any { it in malayalamRange }

    fun detectLanguageCode(text: String): String {
        val mlCount = text.count { it in malayalamRange }
        val latinCount = text.count { it in 'a'..'z' || it in 'A'..'Z' }
        return when {
            mlCount > 0 && latinCount > 0 -> {
                if (mlCount >= latinCount / 2) "ml" else "bilingual"
            }
            mlCount > 0 -> "ml"
            else -> "en"
        }
    }

    /**
     * Strips markdown formatting characters so TextToSpeech reads naturally
     * without vocalizing asterisks, hashtags, or backticks.
     */
    fun cleanForSpeech(markdownText: String): String =
        markdownText
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("\\*([^*]+)\\*"), "$1")
            .replace(Regex("__([^_]+)__"), "$1")
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*[-•*]\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
}
