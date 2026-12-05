package com.example.ui.main

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiEngine
import com.example.core.ai.LanguageScriptDetector
import com.example.core.data.SonuDataRepository
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatMessage
import com.example.core.model.ChatSession
import com.example.core.model.LanguageMode
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryItem
import com.example.core.model.MemorySource
import com.example.core.voice.VoiceInputController
import com.example.core.voice.VoiceInputState
import com.example.core.voice.VoiceOutputController
import com.example.core.voice.VoiceOutputState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SonuViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ChatTurnUiState(
    val thinking: Boolean = false,
    val streamingReply: String = "",
    val errorMessage: String? = null,
    val recentMemoryNotice: String? = null,
    val statusBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class SonuViewModel(
    private val repository: SonuDataRepository,
    private val aiEngine: AiEngine,
    private val currentUserId: String,
    private val voiceInputFactory: (((String) -> Unit) -> VoiceInputController)? = null,
    private val voiceOutput: VoiceOutputController? = null
) : ViewModel() {

    private val voiceInput: VoiceInputController? = voiceInputFactory?.invoke { transcript ->
        sendMessage(prompt = transcript, fromVoice = true)
    }

    val voiceInputState: StateFlow<VoiceInputState> =
        voiceInput?.state ?: MutableStateFlow(VoiceInputState(recognitionAvailable = false)).asStateFlow()

    val voiceOutputState: StateFlow<VoiceOutputState> =
        voiceOutput?.state ?: MutableStateFlow(VoiceOutputState()).asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _chatTurnState = MutableStateFlow(ChatTurnUiState())
    val chatTurnState: StateFlow<ChatTurnUiState> = _chatTurnState.asStateFlow()

    val settingsState: StateFlow<AssistantSettings> = repository.observeSettings(currentUserId)
        .catch { error ->
            val root = unwrapFirestoreOrRethrow(error)
            Log.w(TAG, "Failed to observe settings", root)
            emit(AssistantSettings())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AssistantSettings()
        )

    val sessionsState: StateFlow<UiState<List<ChatSession>>> = repository.observeSessions(currentUserId)
        .map<List<ChatSession>, UiState<List<ChatSession>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrRethrow(error)
            Log.w(TAG, "Failed to observe sessions", root)
            emit(UiState.Error(root.message ?: "Unable to sync chat history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> = repository.observeMemories(currentUserId)
        .map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrRethrow(error)
            Log.w(TAG, "Failed to observe memories", root)
            emit(UiState.Error(root.message ?: "Unable to load memories."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = unwrapFirestoreOrRethrow(error)
                        Log.w(TAG, "Failed to observe messages for $sessionId", root)
                        emit(UiState.Error(root.message ?: "Unable to load messages."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Success(emptyList())
        )

    private var activeGenerationJob: kotlinx.coroutines.Job? = null

    fun startNewChat() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        stopSpeaking()
        _activeSessionId.value = null
        _chatTurnState.value = ChatTurnUiState()
    }

    fun selectSession(sessionId: String) {
        if (_activeSessionId.value != sessionId) {
            activeGenerationJob?.cancel()
            activeGenerationJob = null
        }
        stopSpeaking()
        _activeSessionId.value = sessionId
        _chatTurnState.value = _chatTurnState.value.copy(
            thinking = false,
            errorMessage = null,
            streamingReply = ""
        )
    }

    fun sendMessage(prompt: String, fromVoice: Boolean = false) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _chatTurnState.value.thinking) return

        stopSpeaking()
        activeGenerationJob = viewModelScope.launch {
            val currentSettings = settingsState.value
            val currentMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
            val priorMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()

            _chatTurnState.value = _chatTurnState.value.copy(
                thinking = true,
                streamingReply = "",
                errorMessage = null
            )

            try {
                // 1. Ensure an active synced Firestore session exists
                val sessionId = _activeSessionId.value ?: run {
                    val generatedTitle = deriveSessionTitle(cleanPrompt)
                    val created = repository.createSession(
                        userId = currentUserId,
                        title = generatedTitle,
                        languageMode = currentSettings.resolvedLanguageMode()
                    ).getOrElse { err ->
                        throw IllegalStateException(err.localizedMessage ?: "Failed to create conversation.")
                    }
                    _activeSessionId.value = created
                    created
                }

                // 2. Persist user message
                val userLangCode = LanguageScriptDetector.detectLanguageCode(cleanPrompt)
                repository.appendMessage(
                    userId = currentUserId,
                    sessionId = sessionId,
                    role = "user",
                    content = cleanPrompt,
                    languageCode = userLangCode,
                    voiceInputUsed = fromVoice,
                    updatedTitle = if (priorMessages.isEmpty()) deriveSessionTitle(cleanPrompt) else null
                ).getOrElse { err ->
                    throw IllegalStateException(err.localizedMessage ?: "Failed to save message.")
                }

                // 3. Stream Gemini reply
                var finalReply = ""
                aiEngine.streamReply(
                    history = priorMessages,
                    userPrompt = cleanPrompt,
                    settings = currentSettings,
                    memories = currentMemories
                ).collect { partial ->
                    finalReply = partial
                    _chatTurnState.value = _chatTurnState.value.copy(
                        streamingReply = partial
                    )
                }

                if (finalReply.isBlank()) {
                    throw IllegalStateException("SONU AI returned an empty response. Please try again.")
                }

                // 4. Persist assistant reply
                val replyLangCode = LanguageScriptDetector.detectLanguageCode(finalReply)
                val savedMsgId = repository.appendMessage(
                    userId = currentUserId,
                    sessionId = sessionId,
                    role = "assistant",
                    content = finalReply,
                    languageCode = replyLangCode,
                    voiceInputUsed = false
                ).getOrNull()

                _chatTurnState.value = _chatTurnState.value.copy(
                    thinking = false,
                    streamingReply = ""
                )

                // 5. Natural voice playback if enabled or voice-triggered
                if (currentSettings.autoSpeakEnabled || fromVoice) {
                    voiceOutput?.speak(finalReply, currentSettings, savedMsgId)
                }

                // 6. Background personal memory extraction
                if (currentSettings.autoMemoryEnabled) {
                    launchMemoryExtraction(cleanPrompt, finalReply, currentMemories)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "SONU AI request timed out", e)
                _chatTurnState.value = _chatTurnState.value.copy(
                    thinking = false,
                    streamingReply = "",
                    errorMessage = "SONU AI took too long to respond. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat turn failed", e)
                _chatTurnState.value = _chatTurnState.value.copy(
                    thinking = false,
                    streamingReply = "",
                    errorMessage = e.localizedMessage ?: "Something went wrong. Please try again."
                )
            }
        }
    }

    private fun launchMemoryExtraction(
        userMessage: String,
        assistantReply: String,
        existingMemories: List<MemoryItem>
    ) {
        viewModelScope.launch {
            try {
                val extracted = aiEngine.extractNewMemories(
                    userMessage = userMessage,
                    assistantReply = assistantReply,
                    existingMemories = existingMemories
                )
                if (extracted.isNotEmpty()) {
                    extracted.forEach { item ->
                        repository.addMemory(
                            userId = currentUserId,
                            fact = item.fact,
                            category = item.category,
                            source = MemorySource.AUTO
                        )
                    }
                    val firstFact = extracted.first().fact
                    _chatTurnState.value = _chatTurnState.value.copy(
                        recentMemoryNotice = "Remembered: $firstFact"
                    )
                    delay(4500L)
                    if (_chatTurnState.value.recentMemoryNotice == "Remembered: $firstFact") {
                        _chatTurnState.value = _chatTurnState.value.copy(recentMemoryNotice = null)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background memory extraction skipped", e)
            }
        }
    }

    fun deleteSession(sessionId: String) {
        if (_activeSessionId.value == sessionId) {
            activeGenerationJob?.cancel()
            activeGenerationJob = null
        }
        viewModelScope.launch {
            val result = repository.deleteSession(currentUserId, sessionId)
            if (result.isSuccess && _activeSessionId.value == sessionId) {
                _activeSessionId.value = null
                _chatTurnState.value = ChatTurnUiState()
            } else if (result.isFailure) {
                showStatusBanner(result.exceptionOrNull()?.localizedMessage ?: "Failed to delete chat.")
            }
        }
    }

    fun addManualMemory(fact: String, category: MemoryCategory) {
        val clean = fact.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val result = repository.addMemory(
                userId = currentUserId,
                fact = clean,
                category = category,
                source = MemorySource.MANUAL
            )
            if (result.isSuccess) {
                showStatusBanner("Saved to Personal Memory")
            } else {
                showStatusBanner(result.exceptionOrNull()?.localizedMessage ?: "Could not save memory.")
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val result = repository.deleteMemory(currentUserId, memoryId)
            if (result.isFailure) {
                showStatusBanner(result.exceptionOrNull()?.localizedMessage ?: "Could not delete memory.")
            }
        }
    }

    fun updateLanguageMode(mode: LanguageMode) {
        val updated = settingsState.value.copy(languageMode = mode.name)
        saveSettings(updated, showToast = false)
    }

    fun saveSettings(settings: AssistantSettings, showToast: Boolean = true) {
        viewModelScope.launch {
            val result = repository.saveSettings(currentUserId, settings)
            if (result.isSuccess) {
                if (showToast) showStatusBanner("SONU preferences synced")
            } else {
                showStatusBanner(result.exceptionOrNull()?.localizedMessage ?: "Failed to save settings.")
            }
        }
    }

    fun startVoiceInput() {
        stopSpeaking()
        voiceInput?.startListening(settingsState.value.resolvedLanguageMode())
    }

    fun stopVoiceInput() {
        voiceInput?.stopListening()
    }

    fun speakMessage(message: ChatMessage) {
        if (voiceOutputState.value.speaking && voiceOutputState.value.activeMessageId == message.id) {
            stopSpeaking()
        } else {
            voiceOutput?.speak(message.content, settingsState.value, message.id)
        }
    }

    fun previewVoice(settings: AssistantSettings, useMalayalamSample: Boolean) {
        voiceOutput?.previewVoice(settings, useMalayalamSample)
    }

    fun stopSpeaking() {
        voiceOutput?.stop()
    }

    fun refreshTtsVoices() {
        voiceOutput?.refreshInstalledVoices()
    }

    fun dismissError() {
        _chatTurnState.value = _chatTurnState.value.copy(errorMessage = null)
        voiceInput?.clearError()
    }

    fun stopAllVoiceActivity() {
        voiceInput?.stopListening()
        voiceOutput?.stop()
    }

    private fun showStatusBanner(message: String) {
        viewModelScope.launch {
            _chatTurnState.value = _chatTurnState.value.copy(statusBanner = message)
            delay(3200L)
            if (_chatTurnState.value.statusBanner == message) {
                _chatTurnState.value = _chatTurnState.value.copy(statusBanner = null)
            }
        }
    }

    private fun deriveSessionTitle(firstPrompt: String): String {
        val singleLine = firstPrompt.replace('\n', ' ').trim()
        return if (singleLine.length <= 44) singleLine else singleLine.take(41).trimEnd() + "…"
    }

    private fun unwrapFirestoreOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    override fun onCleared() {
        super.onCleared()
        voiceInput?.release()
        voiceOutput?.release()
    }
}
