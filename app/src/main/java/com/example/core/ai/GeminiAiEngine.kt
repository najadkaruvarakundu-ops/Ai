package com.example.core.ai

import android.util.Log
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatMessage
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiAiEngine : AiEngine {

    private val memorySchema: Schema = Schema.obj(
        properties = mapOf(
            "memories" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "fact" to Schema.string(
                            description = "A concise, standalone personal fact, preference, or goal about the user (max 200 chars)."
                        ),
                        "category" to Schema.enumeration(
                            values = listOf("PERSONAL", "PREFERENCE", "GOAL", "LANGUAGE", "CONTEXT"),
                            description = "Category of the personal memory."
                        )
                    )
                ),
                description = "Zero to two durable new personal facts worth remembering across future conversations. Return empty list if none."
            )
        )
    )

    private val primaryMemoryModel by lazy {
        createMemoryModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackMemoryModel by lazy {
        createMemoryModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun createMemoryModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = memorySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.75f
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun buildSystemPrompt(
        settings: AssistantSettings,
        memories: List<MemoryItem>
    ): String = buildString {
        appendLine("You are SONU AI, a personal voice-first AI assistant designed for natural, intelligent, human-like conversations.")
        appendLine()
        appendLine("## Personality")
        appendLine(settings.resolvedPersonality().systemPersona)
        if (settings.customInstructions.isNotBlank()) {
            appendLine()
            appendLine("## User's Custom Personality Instructions")
            appendLine(settings.customInstructions.trim())
        }
        appendLine()
        appendLine("## Language Rules (Malayalam & English)")
        appendLine(settings.resolvedLanguageMode().promptDirective)
        appendLine("Keep responses naturally spoken and well-structured for both reading on a mobile screen and voice playback. Avoid overly long walls of markdown symbols unless the user asks for code or a detailed list.")
        if (memories.isNotEmpty()) {
            appendLine()
            appendLine("## Personal Memory About the User (Use subtly and naturally when relevant)")
            memories.take(25).forEach { mem ->
                appendLine("- [${mem.resolvedCategory().displayName}] ${mem.fact}")
            }
        }
    }

    companion object {
        /**
         * Ensures chat history passed to Gemini startChat() strictly alternates
         * user -> model turns, never starts with model, and never ends with a
         * dangling user turn (which can occur if a previous turn failed before reply).
         */
        fun normalizeChatHistory(history: List<ChatMessage>): List<Pair<String, String>> {
            val normalized = mutableListOf<Pair<String, String>>()
            for (msg in history.takeLast(20)) {
                val text = msg.content.trim()
                if (text.isEmpty()) continue
                val role = if (msg.isFromUser()) "user" else "model"
                if (normalized.isEmpty()) {
                    if (role == "user") {
                        normalized.add(role to text)
                    }
                } else {
                    val last = normalized.last()
                    if (last.first == role) {
                        normalized[normalized.lastIndex] = role to "${last.second}\n\n$text"
                    } else {
                        normalized.add(role to text)
                    }
                }
            }
            if (normalized.lastOrNull()?.first == "user") {
                normalized.removeAt(normalized.lastIndex)
            }
            return normalized
        }
    }

    override fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        settings: AssistantSettings,
        memories: List<MemoryItem>
    ): Flow<String> = flow {
        val systemPrompt = buildSystemPrompt(settings, memories)
        val chatHistory: List<Content> = normalizeChatHistory(history)
            .map { (role, text) -> content(role) { text(text) } }

        val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt)
        val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt)

        var emittedAnyText = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primary.startChat(history = chatHistory)
                val buffer = StringBuilder()
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAnyText = true
                        buffer.append(delta)
                        emit(buffer.toString())
                    }
                }
                if (buffer.isBlank()) {
                    throw IllegalStateException("Primary model returned an empty response.")
                }
            }
            return@flow
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnyText) throw e
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAnyText || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }

        withTimeout(FALLBACK_TIMEOUT_MS) {
            val chat = fallback.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            if (buffer.isBlank()) {
                throw IllegalStateException("SONU AI returned an empty response. Please try again.")
            }
        }
    }

    override suspend fun extractNewMemories(
        userMessage: String,
        assistantReply: String,
        existingMemories: List<MemoryItem>
    ): List<ExtractedMemory> {
        if (userMessage.trim().length < 8) return emptyList()

        val existingContext = if (existingMemories.isEmpty()) {
            "None yet."
        } else {
            existingMemories.take(30).joinToString("\n") { "- ${it.fact}" }
        }

        val extractionPrompt = """
            Analyze the user's latest message in this conversation and extract ONLY durable personal facts, preferences, name, location, occupation, language preference, or ongoing goals that the user explicitly revealed about themselves.
            Do NOT extract ephemeral questions, greetings, trivia, or facts already present in Existing Memories.
            If nothing new and durable about the user was shared, return an empty memories array.

            Existing Memories:
            $existingContext

            User Message:
            $userMessage

            Assistant Reply:
            $assistantReply
        """.trimIndent()

        val jsonText = runWithFallback(primaryMemoryModel, fallbackMemoryModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(extractionPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) return emptyList()

        return try {
            val root = JSONObject(jsonText)
            val array = root.optJSONArray("memories") ?: return emptyList()
            val results = mutableListOf<ExtractedMemory>()
            val existingLower = existingMemories.map { it.fact.lowercase() }.toSet()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val fact = obj.optString("fact", "").trim().take(380)
                val cat = MemoryCategory.fromRaw(obj.optString("category", "PERSONAL"))
                if (fact.length >= 4 && fact.lowercase() !in existingLower) {
                    results.add(ExtractedMemory(fact = fact, category = cat))
                }
            }
            results.take(2)
        } catch (e: Exception) {
            Log.w(TAG, "Could not parse memory extraction JSON", e)
            emptyList()
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary memory model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary memory model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
