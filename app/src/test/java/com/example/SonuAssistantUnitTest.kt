package com.example

import com.example.core.ai.AiEngine
import com.example.core.ai.ExtractedMemory
import com.example.core.ai.LanguageScriptDetector
import com.example.core.data.SonuDataRepository
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatMessage
import com.example.core.model.ChatSession
import com.example.core.model.LanguageMode
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryItem
import com.example.core.model.MemorySource
import com.example.core.model.PersonalityPreset
import com.example.core.skills.AssistantModuleRegistry
import com.example.ui.main.SonuViewModel
import com.example.ui.main.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SonuAssistantUnitTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `language detector identifies Malayalam, English, and cleans markdown for speech`() {
        assertTrue(LanguageScriptDetector.containsMalayalam("നമസ്കാരം സോനു"))
        assertEquals("ml", LanguageScriptDetector.detectLanguageCode("നമസ്കാരം, എങ്ങനെ ഉണ്ട്?"))
        assertEquals("en", LanguageScriptDetector.detectLanguageCode("Schedule a morning walk"))
        assertFalse(LanguageScriptDetector.containsMalayalam("Hello SONU AI"))

        val cleaned = LanguageScriptDetector.cleanForSpeech("**Hello** `SONU`!\n- Item one\n# Heading")
        assertEquals("Hello SONU! Item one Heading", cleaned)
    }

    @Test
    fun `modular quick skills produce language-aware prompts`() {
        val malayalamSkill = AssistantModuleRegistry.defaultModules.first { it.id == "malayalam_chat" }
        assertTrue(LanguageScriptDetector.containsMalayalam(malayalamSkill.buildPrompt(LanguageMode.MALAYALAM)))
        assertFalse(LanguageScriptDetector.containsMalayalam(malayalamSkill.buildPrompt(LanguageMode.ENGLISH)))
    }

    @Test
    fun `viewModel sends Malayalam prompt, streams reply, saves chat history, and extracts personal memory`() = runTest {
        val fakeRepo = FakeSonuRepository()
        val fakeAi = FakeAiEngine(
            replyChunks = listOf("നമസ്കാരം! ", "കൊച്ചിയിലെ മികച്ച യാത്രാ വിവരങ്ങൾ ഞാൻ തരാം."),
            extractedMemories = listOf(
                ExtractedMemory("Lives in Kochi", MemoryCategory.PERSONAL)
            )
        )
        val viewModel = SonuViewModel(
            repository = fakeRepo,
            aiEngine = fakeAi,
            currentUserId = "user_1"
        )

        val settingsJob = backgroundScope.launch { viewModel.settingsState.collect() }
        val sessionsJob = backgroundScope.launch { viewModel.sessionsState.collect() }
        val messagesJob = backgroundScope.launch { viewModel.messagesState.collect() }
        val memoriesJob = backgroundScope.launch { viewModel.memoriesState.collect() }
        advanceUntilIdle()

        viewModel.sendMessage("നമസ്കാരം, ഞാൻ കൊച്ചിയിൽ നിന്നാണ്.", fromVoice = false)
        advanceUntilIdle()

        val sessions = (viewModel.sessionsState.value as UiState.Success).data
        assertEquals(1, sessions.size)
        assertEquals(2L, sessions.first().messageCount)

        val messages = (viewModel.messagesState.value as UiState.Success).data
        assertEquals(2, messages.size)
        assertEquals("user", messages[0].role)
        assertEquals("assistant", messages[1].role)
        assertTrue(messages[1].content.contains("കൊച്ചി"))

        val memories = (viewModel.memoriesState.value as UiState.Success).data
        assertEquals(1, memories.size)
        assertEquals("Lives in Kochi", memories.first().fact)
        assertEquals(MemorySource.AUTO, memories.first().resolvedSource())

        settingsJob.cancel()
        sessionsJob.cancel()
        messagesJob.cancel()
        memoriesJob.cancel()
    }

    @Test
    fun `viewModel updates personality, voice, and manual memory cleanly`() = runTest {
        val fakeRepo = FakeSonuRepository()
        val viewModel = SonuViewModel(
            repository = fakeRepo,
            aiEngine = FakeAiEngine(emptyList(), emptyList()),
            currentUserId = "user_1"
        )

        val settingsJob = backgroundScope.launch { viewModel.settingsState.collect() }
        val memoriesJob = backgroundScope.launch { viewModel.memoriesState.collect() }
        advanceUntilIdle()

        viewModel.saveSettings(
            AssistantSettings(
                languageMode = LanguageMode.MALAYALAM.name,
                voiceProfileId = "sonu_kerala_warm",
                personalityPreset = PersonalityPreset.MALAYALI_BUDDY.name,
                customInstructions = "Keep replies warm and concise.",
                autoSpeakEnabled = false,
                autoMemoryEnabled = true
            )
        )
        viewModel.addManualMemory("Prefers black coffee in the morning", MemoryCategory.PREFERENCE)
        advanceUntilIdle()

        assertEquals(LanguageMode.MALAYALAM, viewModel.settingsState.value.resolvedLanguageMode())
        assertEquals("sonu_kerala_warm", viewModel.settingsState.value.voiceProfileId)
        assertEquals(PersonalityPreset.MALAYALI_BUDDY, viewModel.settingsState.value.resolvedPersonality())

        val memories = (viewModel.memoriesState.value as UiState.Success).data
        assertEquals(1, memories.size)
        assertEquals(MemoryCategory.PREFERENCE, memories.first().resolvedCategory())

        viewModel.deleteMemory(memories.first().id)
        advanceUntilIdle()
        assertTrue((viewModel.memoriesState.value as UiState.Success).data.isEmpty())

        settingsJob.cancel()
        memoriesJob.cancel()
    }

    @Test
    fun `normalizeChatHistory guarantees alternating user-model turns after prior failures`() {
        val messyHistory = listOf(
            ChatMessage(id = "0", role = "assistant", content = "Orphaned greeting"),
            ChatMessage(id = "1", role = "user", content = "Hello"),
            ChatMessage(id = "2", role = "user", content = "Are you there?"),
            ChatMessage(id = "3", role = "assistant", content = "Yes, I am here!"),
            ChatMessage(id = "4", role = "user", content = "Failed turn without reply")
        )

        val normalized = com.example.core.ai.GeminiAiEngine.normalizeChatHistory(messyHistory)
        assertEquals(2, normalized.size)
        assertEquals("user", normalized[0].first)
        assertEquals("Hello\n\nAre you there?", normalized[0].second)
        assertEquals("model", normalized[1].first)
        assertEquals("Yes, I am here!", normalized[1].second)
    }

    @Test
    fun `viewModel surfaces real Gemini AI errors cleanly without crashing or mocking`() = runTest {
        val fakeRepo = FakeSonuRepository()
        val failingAi = object : AiEngine {
            override fun streamReply(
                history: List<ChatMessage>,
                userPrompt: String,
                settings: AssistantSettings,
                memories: List<MemoryItem>
            ): Flow<String> = flow {
                throw IllegalStateException("App Check token rejected (HTTP 403)")
            }

            override suspend fun extractNewMemories(
                userMessage: String,
                assistantReply: String,
                existingMemories: List<MemoryItem>
            ): List<ExtractedMemory> = emptyList()
        }

        val viewModel = SonuViewModel(
            repository = fakeRepo,
            aiEngine = failingAi,
            currentUserId = "user_1"
        )
        val settingsJob = backgroundScope.launch { viewModel.settingsState.collect() }
        advanceUntilIdle()

        viewModel.sendMessage("Test error propagation", fromVoice = false)
        advanceUntilIdle()

        assertFalse(viewModel.chatTurnState.value.thinking)
        assertEquals("App Check token rejected (HTTP 403)", viewModel.chatTurnState.value.errorMessage)

        settingsJob.cancel()
    }

    @Test
    fun `app check strategy selects debug provider for injected tokens and recaptcha for standalone debug or release APKs`() {
        // 1. Debug build with launch Intent debug token (AI Studio emulator / adb)
        assertEquals(
            com.example.core.firebase.AppCheckProviderStrategy.DEBUG_WITH_INTENT_TOKEN,
            com.example.core.firebase.resolveAppCheckStrategy(
                isDebugBuild = true,
                intentDebugToken = "test-debug-token",
                hasExplicitlyInjectedDebugToken = false,
                hasPersistedDebugSecret = false,
                recaptchaSiteKey = "site-key"
            )
        )

        // 2. Debug build relaunched after an explicitly injected debug token was persisted
        assertEquals(
            com.example.core.firebase.AppCheckProviderStrategy.DEBUG_WITH_PERSISTED_TOKEN,
            com.example.core.firebase.resolveAppCheckStrategy(
                isDebugBuild = true,
                intentDebugToken = null,
                hasExplicitlyInjectedDebugToken = true,
                hasPersistedDebugSecret = true,
                recaptchaSiteKey = "site-key"
            )
        )

        // 3. Standalone debug APK on physical device (no injected token, even if stale unregistered UUID exists)
        assertEquals(
            com.example.core.firebase.AppCheckProviderStrategy.RECAPTCHA,
            com.example.core.firebase.resolveAppCheckStrategy(
                isDebugBuild = true,
                intentDebugToken = null,
                hasExplicitlyInjectedDebugToken = false,
                hasPersistedDebugSecret = true,
                recaptchaSiteKey = "site-key"
            )
        )

        // 4. Release build NEVER uses debug provider even if an intent extra is passed
        assertEquals(
            com.example.core.firebase.AppCheckProviderStrategy.RECAPTCHA,
            com.example.core.firebase.resolveAppCheckStrategy(
                isDebugBuild = false,
                intentDebugToken = "ignored-in-release",
                hasExplicitlyInjectedDebugToken = true,
                hasPersistedDebugSecret = true,
                recaptchaSiteKey = "site-key"
            )
        )

        // 5. Debug fallback when neither debug token nor reCAPTCHA site key exists
        assertEquals(
            com.example.core.firebase.AppCheckProviderStrategy.DEBUG_FALLBACK,
            com.example.core.firebase.resolveAppCheckStrategy(
                isDebugBuild = true,
                intentDebugToken = null,
                hasExplicitlyInjectedDebugToken = false,
                hasPersistedDebugSecret = false,
                recaptchaSiteKey = null
            )
        )
    }

    private class FakeAiEngine(
        private val replyChunks: List<String>,
        private val extractedMemories: List<ExtractedMemory>
    ) : AiEngine {
        override fun streamReply(
            history: List<ChatMessage>,
            userPrompt: String,
            settings: AssistantSettings,
            memories: List<MemoryItem>
        ): Flow<String> = flow {
            val sb = StringBuilder()
            for (chunk in replyChunks) {
                sb.append(chunk)
                emit(sb.toString())
            }
        }

        override suspend fun extractNewMemories(
            userMessage: String,
            assistantReply: String,
            existingMemories: List<MemoryItem>
        ): List<ExtractedMemory> = extractedMemories
    }

    private class FakeSonuRepository : SonuDataRepository {
        private val settingsFlow = MutableStateFlow(AssistantSettings())
        private val sessionsFlow = MutableStateFlow<List<ChatSession>>(emptyList())
        private val messagesBySession = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
        private val memoriesFlow = MutableStateFlow<List<MemoryItem>>(emptyList())
        private var idCounter = 1

        override fun observeSettings(userId: String): Flow<AssistantSettings> = settingsFlow
        override fun observeSessions(userId: String): Flow<List<ChatSession>> = sessionsFlow
        override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> =
            messagesBySession.map { it[sessionId].orEmpty() }
        override fun observeMemories(userId: String): Flow<List<MemoryItem>> = memoriesFlow

        override suspend fun saveSettings(userId: String, settings: AssistantSettings): Result<Unit> {
            settingsFlow.value = settings
            return Result.success(Unit)
        }

        override suspend fun createSession(
            userId: String,
            title: String,
            languageMode: LanguageMode
        ): Result<String> {
            val id = "sess_${idCounter++}"
            sessionsFlow.value = listOf(
                ChatSession(id = id, title = title, languageTag = languageMode.name, messageCount = 0L)
            ) + sessionsFlow.value
            return Result.success(id)
        }

        override suspend fun appendMessage(
            userId: String,
            sessionId: String,
            role: String,
            content: String,
            languageCode: String,
            voiceInputUsed: Boolean,
            updatedTitle: String?
        ): Result<String> {
            val id = "msg_${idCounter++}"
            val msg = ChatMessage(
                id = id,
                role = role,
                content = content,
                languageCode = languageCode,
                voiceInputUsed = voiceInputUsed
            )
            val current = messagesBySession.value.toMutableMap()
            current[sessionId] = current[sessionId].orEmpty() + msg
            messagesBySession.value = current

            sessionsFlow.value = sessionsFlow.value.map { s ->
                if (s.id == sessionId) {
                    s.copy(
                        title = updatedTitle ?: s.title,
                        lastMessagePreview = content,
                        messageCount = s.messageCount + 1L
                    )
                } else s
            }
            return Result.success(id)
        }

        override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
            sessionsFlow.value = sessionsFlow.value.filterNot { it.id == sessionId }
            val current = messagesBySession.value.toMutableMap()
            current.remove(sessionId)
            messagesBySession.value = current
            return Result.success(Unit)
        }

        override suspend fun addMemory(
            userId: String,
            fact: String,
            category: MemoryCategory,
            source: MemorySource
        ): Result<String> {
            val id = "mem_${idCounter++}"
            memoriesFlow.value = listOf(
                MemoryItem(id = id, fact = fact, category = category.name, source = source.name)
            ) + memoriesFlow.value
            return Result.success(id)
        }

        override suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
            memoriesFlow.value = memoriesFlow.value.filterNot { it.id == memoryId }
            return Result.success(Unit)
        }
    }
}
