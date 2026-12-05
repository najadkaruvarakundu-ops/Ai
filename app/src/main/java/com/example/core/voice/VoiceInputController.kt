package com.example.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.core.model.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "VoiceInputController"

data class VoiceInputState(
    val listening: Boolean = false,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val activeLocale: String = "ml-IN",
    val errorMessage: String? = null,
    val recognitionAvailable: Boolean = true
)

class VoiceInputController(
    context: Context,
    private val onFinalTranscript: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var userStoppedManually: Boolean = false

    private val _state = MutableStateFlow(
        VoiceInputState(
            recognitionAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)
        )
    )
    val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    fun startListening(languageMode: LanguageMode) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = _state.value.copy(
                    listening = false,
                    recognitionAvailable = false,
                    errorMessage = "Speech recognition service is not available on this device."
                )
                return@post
            }

            try {
                userStoppedManually = false
                destroyRecognizerInternal()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer

                val localeTag = languageMode.speechLocaleTag
                _state.value = _state.value.copy(
                    listening = true,
                    partialTranscript = "",
                    rmsLevel = 0.1f,
                    activeLocale = localeTag,
                    errorMessage = null,
                    recognitionAvailable = true
                )

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(listening = true, errorMessage = null)
                    }

                    override fun onBeginningOfSpeech() {
                        _state.value = _state.value.copy(listening = true)
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
                        _state.value = _state.value.copy(rmsLevel = normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(rmsLevel = 0f)
                    }

                    override fun onError(error: Int) {
                        val fallbackPartial = _state.value.partialTranscript.trim()
                        val wasManualStop = userStoppedManually
                        userStoppedManually = false
                        destroyRecognizerInternal()

                        val shouldDeliverPartial = fallbackPartial.isNotEmpty() &&
                            (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                                error == SpeechRecognizer.ERROR_NO_MATCH ||
                                wasManualStop)

                        val msg = if (wasManualStop || shouldDeliverPartial) {
                            null
                        } else {
                            mapSpeechError(error)
                        }
                        if (msg != null) {
                            Log.w(TAG, "SpeechRecognizer error=$error ($msg)")
                        }
                        _state.value = _state.value.copy(
                            listening = false,
                            rmsLevel = 0f,
                            partialTranscript = "",
                            errorMessage = msg
                        )
                        if (shouldDeliverPartial) {
                            onFinalTranscript(fallbackPartial)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        userStoppedManually = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val transcript = matches?.firstOrNull()?.trim().orEmpty()
                        destroyRecognizerInternal()
                        _state.value = _state.value.copy(
                            listening = false,
                            rmsLevel = 0f,
                            partialTranscript = "",
                            errorMessage = null
                        )
                        if (transcript.isNotEmpty()) {
                            onFinalTranscript(transcript)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotEmpty()) {
                            _state.value = _state.value.copy(partialTranscript = partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                    if (languageMode == LanguageMode.AUTO_BILINGUAL) {
                        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                    }
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start voice input", e)
                destroyRecognizerInternal()
                _state.value = _state.value.copy(
                    listening = false,
                    rmsLevel = 0f,
                    errorMessage = e.localizedMessage ?: "Unable to start microphone."
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            userStoppedManually = true
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping SpeechRecognizer", e)
                destroyRecognizerInternal()
            }
            _state.value = _state.value.copy(listening = false, rmsLevel = 0f)
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun release() {
        mainHandler.post {
            destroyRecognizerInternal()
        }
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing SpeechRecognizer", e)
        } finally {
            speechRecognizer = null
        }
    }

    private fun mapSpeechError(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio capture failed. Check your microphone."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Network issue during speech recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that—try speaking again clearly."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice engine is busy. Please tap again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the orb to speak."
        else -> "Voice input paused. Please try again."
    }
}
