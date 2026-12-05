package com.example.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.ai.GeminiAiEngine
import com.example.core.data.FirestoreSonuRepository
import com.example.core.firebase.authStateFlow
import com.example.core.firebase.signOutUser
import com.example.core.voice.VoiceInputController
import com.example.core.voice.VoiceOutputController
import com.example.ui.auth.AuthScreen
import com.example.ui.chat.ChatScreen
import com.example.ui.components.AuroraBackdrop
import com.example.ui.history.HistoryScreen
import com.example.ui.memory.MemoryScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.MidnightDepth
import com.example.ui.theme.MistSilver
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StarlightWhite
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class SonuDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    ASSISTANT("assistant", R.string.nav_assistant, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
    MEMORY("memory", R.string.nav_memory, Icons.Rounded.Psychology, Icons.Outlined.Psychology),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune)
}

@Composable
fun SonuAppRoot(
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateFlow automatically transitions to authenticated UI */ })
    } else {
        key(user.uid) {
            AuthenticatedSonuApp(user = user)
        }
    }
}

@Composable
private fun AuthenticatedSonuApp(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SonuViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repository = FirestoreSonuRepository(db = db)
                val aiEngine = GeminiAiEngine()
                val voiceOutput = VoiceOutputController(app)
                SonuViewModel(
                    repository = repository,
                    aiEngine = aiEngine,
                    currentUserId = user.uid,
                    voiceInputFactory = { onTranscript ->
                        VoiceInputController(app, onTranscript)
                    },
                    voiceOutput = voiceOutput
                )
            }
        }
    )

    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val turnState by viewModel.chatTurnState.collectAsStateWithLifecycle()
    val voiceInputState by viewModel.voiceInputState.collectAsStateWithLifecycle()
    val voiceOutputState by viewModel.voiceOutputState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(SonuDestination.ASSISTANT) }
    val memoryCount = (memoriesState as? UiState.Success)?.data?.size ?: 0

    AuroraBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            if (useNavRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    NavigationRail(
                        containerColor = MidnightDepth.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        SonuDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AuroraCyan,
                                    selectedTextColor = StarlightWhite,
                                    indicatorColor = AuroraCyan.copy(alpha = 0.18f),
                                    unselectedIconColor = MistSilver,
                                    unselectedTextColor = MistSilver
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxSize()
                        ) {
                            ActiveDestinationContent(
                                currentTab = currentTab,
                                user = user,
                                settings = settings,
                                sessionsState = sessionsState,
                                memoriesState = memoriesState,
                                messagesState = messagesState,
                                activeSessionId = activeSessionId,
                                turnState = turnState,
                                voiceInputState = voiceInputState,
                                voiceOutputState = voiceOutputState,
                                memoryCount = memoryCount,
                                viewModel = viewModel,
                                onNavigateToTab = { currentTab = it },
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onBeforeSignOut = { viewModel.stopAllVoiceActivity() }
                                    )
                                }
                            )
                        }
                    }
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        FloatingGlassBottomBar(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ActiveDestinationContent(
                            currentTab = currentTab,
                            user = user,
                            settings = settings,
                            sessionsState = sessionsState,
                            memoriesState = memoriesState,
                            messagesState = messagesState,
                            activeSessionId = activeSessionId,
                            turnState = turnState,
                            voiceInputState = voiceInputState,
                            voiceOutputState = voiceOutputState,
                            memoryCount = memoryCount,
                            viewModel = viewModel,
                            onNavigateToTab = { currentTab = it },
                            onSignOut = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeSignOut = { viewModel.stopAllVoiceActivity() }
                                )
                            }
                        )
                    }
                }
            }

            // Floating Confirmation Toast Banner
            AnimatedVisibility(
                visible = turnState.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 24.dp, end = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ObsidianVoid.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, EmeraldPulse.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = turnState.statusBanner.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = StarlightWhite,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveDestinationContent(
    currentTab: SonuDestination,
    user: FirebaseUser,
    settings: com.example.core.model.AssistantSettings,
    sessionsState: UiState<List<com.example.core.model.ChatSession>>,
    memoriesState: UiState<List<com.example.core.model.MemoryItem>>,
    messagesState: UiState<List<com.example.core.model.ChatMessage>>,
    activeSessionId: String?,
    turnState: ChatTurnUiState,
    voiceInputState: com.example.core.voice.VoiceInputState,
    voiceOutputState: com.example.core.voice.VoiceOutputState,
    memoryCount: Int,
    viewModel: SonuViewModel,
    onNavigateToTab: (SonuDestination) -> Unit,
    onSignOut: () -> Unit
) {
    when (currentTab) {
        SonuDestination.ASSISTANT -> {
            ChatScreen(
                settings = settings,
                messagesState = messagesState,
                turnState = turnState,
                voiceInputState = voiceInputState,
                voiceOutputState = voiceOutputState,
                memoryCount = memoryCount,
                onSendMessage = { viewModel.sendMessage(it, fromVoice = false) },
                onNewChat = { viewModel.startNewChat() },
                onLanguageChange = { viewModel.updateLanguageMode(it) },
                onStartVoiceInput = { viewModel.startVoiceInput() },
                onStopVoiceInput = { viewModel.stopVoiceInput() },
                onSpeakMessage = { viewModel.speakMessage(it) },
                onStopSpeaking = { viewModel.stopSpeaking() },
                onDismissError = { viewModel.dismissError() }
            )
        }
        SonuDestination.HISTORY -> {
            HistoryScreen(
                sessionsState = sessionsState,
                activeSessionId = activeSessionId,
                onSelectSession = { sessionId ->
                    viewModel.selectSession(sessionId)
                    onNavigateToTab(SonuDestination.ASSISTANT)
                },
                onDeleteSession = { viewModel.deleteSession(it) },
                onNewChat = {
                    viewModel.startNewChat()
                    onNavigateToTab(SonuDestination.ASSISTANT)
                },
                onNavigateBack = { onNavigateToTab(SonuDestination.ASSISTANT) }
            )
        }
        SonuDestination.MEMORY -> {
            MemoryScreen(
                memoriesState = memoriesState,
                autoMemoryEnabled = settings.autoMemoryEnabled,
                onAddMemory = { fact, cat -> viewModel.addManualMemory(fact, cat) },
                onDeleteMemory = { viewModel.deleteMemory(it) },
                onNavigateBack = { onNavigateToTab(SonuDestination.ASSISTANT) }
            )
        }
        SonuDestination.SETTINGS -> {
            SettingsScreen(
                settings = settings,
                voiceOutputState = voiceOutputState,
                userEmail = user.email,
                userDisplayName = user.displayName,
                onSaveSettings = { viewModel.saveSettings(it) },
                onPreviewVoice = { draft, useMl -> viewModel.previewVoice(draft, useMl) },
                onRefreshVoices = { viewModel.refreshTtsVoices() },
                onSignOut = onSignOut,
                onNavigateBack = { onNavigateToTab(SonuDestination.ASSISTANT) }
            )
        }
    }
}

@Composable
private fun FloatingGlassBottomBar(
    currentTab: SonuDestination,
    onSelectTab: (SonuDestination) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            DeepSlateGlass.copy(alpha = 0.90f),
                            ObsidianVoid.copy(alpha = 0.94f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.18f),
                            GlassBorderSubtle
                        )
                    ),
                    shape = RoundedCornerShape(26.dp)
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SonuDestination.entries.forEach { dest ->
                val selected = currentTab == dest
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (selected) {
                                Brush.horizontalGradient(
                                    listOf(
                                        AuroraCyan.copy(alpha = 0.22f),
                                        IrisViolet.copy(alpha = 0.22f)
                                    )
                                )
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) GlassBorderCyan else Color.Transparent,
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable { onSelectTab(dest) }
                        .testTag("nav_${dest.route}")
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = stringResource(dest.labelRes),
                        tint = if (selected) AuroraCyan else MistSilver,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(dest.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) StarlightWhite else MistSilver
                    )
                }
            }
        }
    }
}
