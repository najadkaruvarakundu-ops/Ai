package com.example.ui.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.model.AssistantSettings
import com.example.core.model.ChatMessage
import com.example.core.model.LanguageMode
import com.example.core.skills.AssistantModule
import com.example.core.skills.AssistantModuleRegistry
import com.example.core.voice.VoiceInputState
import com.example.core.voice.VoiceOutputState
import com.example.ui.components.AudioWaveformBars
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguageModePillRow
import com.example.ui.components.SonuReactiveOrb
import com.example.ui.main.ChatTurnUiState
import com.example.ui.main.UiState
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepOnAccent
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.KeralaAmber
import com.example.ui.theme.MistSilver
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.StarlightWhite

@Composable
fun ChatScreen(
    settings: AssistantSettings,
    messagesState: UiState<List<ChatMessage>>,
    turnState: ChatTurnUiState,
    voiceInputState: VoiceInputState,
    voiceOutputState: VoiceOutputState,
    memoryCount: Int,
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    onLanguageChange: (LanguageMode) -> Unit,
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onSpeakMessage: (ChatMessage) -> Unit,
    onStopSpeaking: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var draftText by remember { mutableStateOf("") }
    var micPermissionDenied by remember { mutableStateOf(false) }
    var showPermissionRationale by remember { mutableStateOf(false) }

    val hasMicPermission = {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            showPermissionRationale = false
            onStartVoiceInput()
        } else {
            micPermissionDenied = true
            showPermissionRationale = true
        }
    }

    fun triggerVoiceToggle() {
        if (voiceInputState.listening) {
            onStopVoiceInput()
        } else if (hasMicPermission()) {
            micPermissionDenied = false
            showPermissionRationale = false
            onStartVoiceInput()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, turnState.streamingReply.length, turnState.thinking) {
        val totalItems = messages.size + (if (turnState.thinking || turnState.streamingReply.isNotEmpty()) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        // Top Frosted Header
        ChatHeaderBar(
            settings = settings,
            memoryCount = memoryCount,
            onLanguageChange = onLanguageChange,
            onNewChat = onNewChat
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Auto-learned Memory Toast
        AnimatedVisibility(
            visible = turnState.recentMemoryNotice != null,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(14.dp),
                color = EmeraldPulse.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, EmeraldPulse.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = EmeraldPulse,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = turnState.recentMemoryNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StarlightWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Microphone permission rationale card
        AnimatedVisibility(visible = showPermissionRationale) {
            MicPermissionCard(
                permanentlyDeniedHint = micPermissionDenied,
                onRequestAgain = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                onDismiss = { showPermissionRationale = false }
            )
        }

        // Inline Error Banner (AI or Voice)
        val combinedError = turnState.errorMessage ?: voiceInputState.errorMessage
        AnimatedVisibility(visible = combinedError != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(14.dp),
                color = CoralAlert.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = combinedError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StarlightWhite,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = StarlightWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Conversation Canvas or Empty Welcome Stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                messagesState is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AuroraCyan)
                    }
                }
                messagesState is UiState.Error -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoralAlert,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                }
                messages.isEmpty() && !turnState.thinking -> {
                    WelcomeOrbStage(
                        settings = settings,
                        voiceInputState = voiceInputState,
                        voiceOutputState = voiceOutputState,
                        onOrbTap = { triggerVoiceToggle() },
                        onModuleSelected = { module ->
                            onSendMessage(module.buildPrompt(settings.resolvedLanguageMode()))
                        }
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items = messages, key = { it.id }) { msg ->
                            MessageGlassBubble(
                                message = msg,
                                isCurrentlySpeaking = voiceOutputState.speaking &&
                                    voiceOutputState.activeMessageId == msg.id,
                                onSpeakClick = { onSpeakMessage(msg) },
                                onCopyClick = {
                                    clipboardManager.setText(AnnotatedString(msg.content))
                                }
                            )
                        }

                        if (turnState.thinking || turnState.streamingReply.isNotEmpty()) {
                            item(key = "streaming_reply") {
                                StreamingReplyCard(
                                    streamingText = turnState.streamingReply,
                                    thinking = turnState.thinking
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Speaking Pill
        AnimatedVisibility(visible = voiceOutputState.speaking) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = KeralaAmber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, KeralaAmber.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clickable { onStopSpeaking() }
                        .testTag("stop_speaking_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioWaveformBars(
                            active = true,
                            rmsLevel = 0.5f,
                            barColor = KeralaAmber,
                            modifier = Modifier.height(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.chat_speaking),
                            style = MaterialTheme.typography.labelLarge,
                            color = KeralaAmber
                        )
                        Icon(
                            imageVector = Icons.Rounded.StopCircle,
                            contentDescription = stringResource(R.string.cd_stop_voice),
                            tint = KeralaAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Live Listening HUD
        AnimatedVisibility(visible = voiceInputState.listening) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                highlighted = true,
                accentColor = AuroraCyan
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AudioWaveformBars(
                        active = true,
                        rmsLevel = voiceInputState.rmsLevel,
                        barColor = AuroraCyan
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.chat_listening)} (${voiceInputState.activeLocale})",
                            style = MaterialTheme.typography.labelMedium,
                            color = AuroraCyan
                        )
                        Text(
                            text = voiceInputState.partialTranscript.ifBlank {
                                "Speak naturally in Malayalam or English…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = StarlightWhite,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onStopVoiceInput,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CoralAlert.copy(alpha = 0.22f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_voice_input),
                            tint = CoralAlert
                        )
                    }
                }
            }
        }

        // Frosted Input + Voice Dock
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            shape = RoundedCornerShape(26.dp),
            highlighted = voiceInputState.listening
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Mic Orb Button (48dp target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (voiceInputState.listening) {
                                Brush.linearGradient(listOf(CoralAlert, IrisViolet))
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        AuroraCyan.copy(alpha = 0.24f),
                                        IrisViolet.copy(alpha = 0.28f)
                                    )
                                )
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (voiceInputState.listening) CoralAlert else GlassBorderCyan,
                            shape = CircleShape
                        )
                        .clickable { triggerVoiceToggle() }
                        .testTag("voice_input_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceInputState.listening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.cd_voice_input),
                        tint = if (voiceInputState.listening) StarlightWhite else AuroraCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }

                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chat_input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = StarlightWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = AuroraCyan
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (draftText.isNotBlank() && !turnState.thinking) {
                                onSendMessage(draftText)
                                draftText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                // Send Button (48dp target)
                val canSend = draftText.isNotBlank() && !turnState.thinking
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) {
                                Brush.linearGradient(listOf(AuroraCyan, IrisViolet))
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        ElevatedGlass.copy(alpha = 0.6f),
                                        ElevatedGlass.copy(alpha = 0.6f)
                                    )
                                )
                            }
                        )
                        .clickable(enabled = canSend) {
                            onSendMessage(draftText)
                            draftText = ""
                        }
                        .testTag("send_message_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_message),
                        tint = if (canSend) DeepOnAccent else SlateMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatHeaderBar(
    settings: AssistantSettings,
    memoryCount: Int,
    onLanguageChange: (LanguageMode) -> Unit,
    onNewChat: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sonu_brand_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = StarlightWhite
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = IrisViolet.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, IrisViolet.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = settings.resolvedPersonality().title,
                            style = MaterialTheme.typography.labelSmall,
                            color = StarlightWhite,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "${settings.resolvedVoicePersona().name} · $memoryCount memories active",
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSilver
                )
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(DeepSlateGlass.copy(alpha = 0.78f))
                    .border(1.dp, GlassBorderSubtle, CircleShape)
                    .testTag("new_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddComment,
                    contentDescription = stringResource(R.string.cd_new_chat),
                    tint = AuroraCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        LanguageModePillRow(
            selectedMode = settings.resolvedLanguageMode(),
            onSelect = onLanguageChange
        )
    }
}

@Composable
private fun WelcomeOrbStage(
    settings: AssistantSettings,
    voiceInputState: VoiceInputState,
    voiceOutputState: VoiceOutputState,
    onOrbTap: () -> Unit,
    onModuleSelected: (AssistantModule) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SonuReactiveOrb(
                    size = 152.dp,
                    listening = voiceInputState.listening,
                    speaking = voiceOutputState.speaking,
                    thinking = false,
                    rmsLevel = voiceInputState.rmsLevel,
                    onClick = onOrbTap,
                    modifier = Modifier.testTag("welcome_voice_orb")
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.chat_empty_greeting),
                    style = MaterialTheme.typography.headlineMedium,
                    color = StarlightWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.chat_empty_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MistSilver,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "QUICK SKILLS",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuroraCyan
                )
                Text(
                    text = settings.resolvedLanguageMode().displayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted
                )
            }
        }

        items(AssistantModuleRegistry.defaultModules, key = { it.id }) { module ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skill_card_${module.id}"),
                onClick = { onModuleSelected(module) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = module.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        Text(
                            text = module.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MistSilver
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AuroraCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = module.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = AuroraCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageGlassBubble(
    message: ChatMessage,
    isCurrentlySpeaking: Boolean,
    onSpeakClick: () -> Unit,
    onCopyClick: () -> Unit
) {
    val isUser = message.isFromUser()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                AuroraCyan.copy(alpha = 0.24f),
                                IrisViolet.copy(alpha = 0.26f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = GlassBorderCyan,
                        shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = StarlightWhite
                    )
                    if (message.voiceInputUsed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = AuroraCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Voice",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraCyan
                            )
                        }
                    }
                }
            }
        } else {
            GlassCard(
                modifier = Modifier.widthIn(max = 330.dp),
                shape = RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp),
                highlighted = isCurrentlySpeaking,
                accentColor = KeralaAmber
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isCurrentlySpeaking) KeralaAmber else AuroraCyan)
                            )
                            Text(
                                text = "SONU AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraCyan,
                                fontWeight = FontWeight.Bold
                            )
                            if (message.languageCode == "ml" || message.languageCode == "bilingual") {
                                Text(
                                    text = "· മലയാളം",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KeralaAmber
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = onSpeakClick,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("speak_message_button")
                            ) {
                                Icon(
                                    imageVector = if (isCurrentlySpeaking) {
                                        Icons.Rounded.StopCircle
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    contentDescription = stringResource(R.string.cd_speak_message),
                                    tint = if (isCurrentlySpeaking) KeralaAmber else MistSilver,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onCopyClick,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_message),
                                    tint = MistSilver,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = StarlightWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingReplyCard(
    streamingText: String,
    thinking: Boolean
) {
    GlassCard(
        modifier = Modifier.widthIn(max = 330.dp),
        shape = RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp),
        highlighted = true,
        accentColor = IrisViolet
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = AuroraCyan,
                    strokeWidth = 2.dp
                )
                Text(
                    text = if (streamingText.isBlank() && thinking) {
                        stringResource(R.string.chat_thinking)
                    } else {
                        "SONU AI · Streaming…"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = AuroraCyan
                )
            }
            if (streamingText.isNotBlank()) {
                Text(
                    text = streamingText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = StarlightWhite
                )
            }
        }
    }
}

@Composable
private fun MicPermissionCard(
    permanentlyDeniedHint: Boolean,
    onRequestAgain: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        highlighted = true,
        accentColor = KeralaAmber
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chat_mic_permission_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = KeralaAmber
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MistSilver,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = if (permanentlyDeniedHint) {
                    stringResource(R.string.chat_mic_permission_denied)
                } else {
                    stringResource(R.string.chat_mic_permission_body)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MistSilver
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRequestAgain,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AuroraCyan,
                        contentColor = DeepOnAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("grant_mic_permission_button")
                ) {
                    Text(stringResource(R.string.chat_mic_permission_grant))
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    border = BorderStroke(1.dp, GlassBorderSubtle),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chat_mic_permission_settings),
                        color = StarlightWhite
                    )
                }
            }
        }
    }
}
