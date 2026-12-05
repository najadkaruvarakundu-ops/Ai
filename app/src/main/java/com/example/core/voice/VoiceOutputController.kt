package com.example.core.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.core.ai.LanguageScriptDetector
import com.example.core.model.AssistantSettings
import com.example.core.model.DeviceTtsVoice
import com.example.core.model.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceOutputController"

data class VoiceOutputState(
    val engineReady: Boolean = false,
    val speaking: Boolean = false,
    val activeMessageId: String? = null,
    val availableEnglishVoices: List<DeviceTtsVoice> = emptyList(),
    val availableMalayalamVoices: List<DeviceTtsVoice> = emptyList(),
    val malayalamLanguageSupported: Boolean = false
)

private data class PendingSpeechRequest(
    val text: String,
    val settings: AssistantSettings,
    val messageId: String?
)

class VoiceOutputController(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var rawVoices: List<Voice> = emptyList()
    @Volatile
    private var lastUtteranceId: String? = null
    @Volatile
    private var pendingSpeech: PendingSpeechRequest? = null

    private val _state = MutableStateFlow(VoiceOutputState())
    val state: StateFlow<VoiceOutputState> = _state.asStateFlow()

    init {
        initializeEngine()
    }

    private fun initializeEngine() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    configureProgressListener()
                    refreshInstalledVoices()
                    _state.value = _state.value.copy(engineReady = true)
                    Log.d(TAG, "TextToSpeech initialized with ${rawVoices.size} voices")
                    val queued = pendingSpeech
                    pendingSpeech = null
                    if (queued != null) {
                        speak(queued.text, queued.settings, queued.messageId)
                    }
                } else {
                    Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to create TextToSpeech engine", e)
        }
    }

    private fun configureProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = _state.value.copy(speaking = true)
            }

            override fun onDone(utteranceId: String?) {
                // Only clear speaking state when the final chunk in the queue completes
                if (utteranceId == null || utteranceId == lastUtteranceId) {
                    _state.value = _state.value.copy(speaking = false, activeMessageId = null)
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                _state.value = _state.value.copy(speaking = false, activeMessageId = null)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "TTS utterance error=$errorCode")
                _state.value = _state.value.copy(speaking = false, activeMessageId = null)
            }
        })
    }

    fun refreshInstalledVoices() {
        val engine = tts ?: return
        val voices = try {
            engine.voices?.toList().orEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enumerate device TTS voices", e)
            emptyList()
        }
        rawVoices = voices

        val mlAvailability = try {
            engine.isLanguageAvailable(Locale.forLanguageTag("ml-IN"))
        } catch (_: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        val mlSupported = mlAvailability >= TextToSpeech.LANG_AVAILABLE

        val mlVoices = voices
            .filter { it.locale?.language.equals("ml", ignoreCase = true) }
            .sortedByDescending { it.quality }
            .take(8)
            .mapIndexed { idx, voice ->
                DeviceTtsVoice(
                    name = voice.name,
                    displayName = buildFriendlyVoiceLabel(voice, "Malayalam", idx + 1),
                    localeTag = voice.locale.toLanguageTag(),
                    isMalayalam = true,
                    isNetworkRequired = voice.isNetworkConnectionRequired
                )
            }

        val enVoices = voices
            .filter { it.locale?.language.equals("en", ignoreCase = true) }
            .sortedWith(
                compareByDescending<Voice> { it.locale?.country.equals("IN", ignoreCase = true) }
                    .thenByDescending { it.quality }
            )
            .take(10)
            .mapIndexed { idx, voice ->
                val region = voice.locale?.country?.takeIf { it.isNotBlank() } ?: "EN"
                DeviceTtsVoice(
                    name = voice.name,
                    displayName = buildFriendlyVoiceLabel(voice, "English ($region)", idx + 1),
                    localeTag = voice.locale.toLanguageTag(),
                    isMalayalam = false,
                    isNetworkRequired = voice.isNetworkConnectionRequired
                )
            }

        _state.value = _state.value.copy(
            availableEnglishVoices = enVoices,
            availableMalayalamVoices = mlVoices,
            malayalamLanguageSupported = mlSupported || mlVoices.isNotEmpty()
        )
    }

    private fun buildFriendlyVoiceLabel(voice: Voice, prefix: String, index: Int): String {
        val shortCode = voice.name
            .substringAfterLast('-')
            .substringAfterLast('_')
            .uppercase(Locale.US)
            .take(8)
        val qualityTag = if (voice.quality >= Voice.QUALITY_HIGH) "HD" else "Std"
        return "$prefix $index · $shortCode ($qualityTag)"
    }

    fun speak(
        text: String,
        settings: AssistantSettings,
        messageId: String? = null
    ) {
        val engine = tts ?: return
        val cleanText = LanguageScriptDetector.cleanForSpeech(text)
        if (cleanText.isBlank()) return

        if (!_state.value.engineReady) {
            pendingSpeech = PendingSpeechRequest(cleanText, settings, messageId)
            return
        }

        val isMalayalam = LanguageScriptDetector.containsMalayalam(cleanText) ||
            settings.resolvedLanguageMode() == LanguageMode.MALAYALAM

        applyVoiceProfile(engine, settings, isMalayalam)

        val chunks = chunkForNaturalPlayback(cleanText)
        val baseId = "${messageId ?: "sonu"}_${UUID.randomUUID()}"
        val finalChunkId = "${baseId}_${chunks.lastIndex}"
        lastUtteranceId = finalChunkId

        _state.value = _state.value.copy(
            speaking = true,
            activeMessageId = messageId
        )

        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = "${baseId}_$index"
            engine.speak(chunk, queueMode, null, utteranceId)
        }
    }

    fun previewVoice(settings: AssistantSettings, useMalayalamSample: Boolean) {
        val persona = settings.resolvedVoicePersona()
        val sampleText = if (useMalayalamSample) persona.previewMalayalam else persona.previewEnglish
        speak(sampleText, settings, messageId = "preview_${persona.id}")
    }

    private fun applyVoiceProfile(
        engine: TextToSpeech,
        settings: AssistantSettings,
        isMalayalam: Boolean
    ) {
        val persona = settings.resolvedVoicePersona()
        val combinedRate = (persona.rate * settings.speechRate.toFloat()).coerceIn(0.6f, 1.8f)
        val combinedPitch = (persona.pitch * settings.speechPitch.toFloat()).coerceIn(0.65f, 1.55f)
        engine.setSpeechRate(combinedRate)
        engine.setPitch(combinedPitch)

        val selectedVoiceName = if (isMalayalam) {
            settings.malayalamTtsVoiceName
        } else {
            settings.englishTtsVoiceName
        }

        val targetLocale = if (isMalayalam) Locale.forLanguageTag("ml-IN") else Locale.forLanguageTag("en-IN")
        val exactMatch = rawVoices.firstOrNull { it.name == selectedVoiceName }
        if (exactMatch != null) {
            engine.voice = exactMatch
            return
        }

        val fallbackVoice = rawVoices
            .filter { it.locale?.language.equals(targetLocale.language, ignoreCase = true) }
            .sortedWith(
                compareByDescending<Voice> {
                    it.locale?.country.equals("IN", ignoreCase = true)
                }.thenByDescending { it.quality }
            )
            .firstOrNull()

        if (fallbackVoice != null) {
            engine.voice = fallbackVoice
        } else {
            val langResult = engine.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        }
    }

    private fun chunkForNaturalPlayback(text: String): List<String> {
        if (text.length <= 360) return listOf(text)
        val sentences = text.split(Regex("(?<=[.!?।\\n])\\s+"))
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (sentence in sentences) {
            if (current.length + sentence.length > 360 && current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                current.clear()
            }
            current.append(sentence).append(' ')
        }
        if (current.isNotBlank()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    fun stop() {
        pendingSpeech = null
        lastUtteranceId = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        _state.value = _state.value.copy(speaking = false, activeMessageId = null)
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            tts = null
        }
    }
}
