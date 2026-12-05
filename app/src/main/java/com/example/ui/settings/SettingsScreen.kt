package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AssistantSettings
import com.example.core.model.DeviceTtsVoice
import com.example.core.model.LanguageMode
import com.example.core.model.PersonalityPreset
import com.example.core.model.VoiceCatalog
import com.example.core.voice.VoiceOutputState
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguageModePillRow
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepOnAccent
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.KeralaAmber
import com.example.ui.theme.MistSilver
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.StarlightWhite
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    voiceOutputState: VoiceOutputState,
    userEmail: String?,
    userDisplayName: String?,
    onSaveSettings: (AssistantSettings) -> Unit,
    onPreviewVoice: (AssistantSettings, Boolean) -> Unit,
    onRefreshVoices: () -> Unit,
    onSignOut: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    var languageMode by remember(settings) { mutableStateOf(settings.resolvedLanguageMode()) }
    var voiceProfileId by remember(settings) { mutableStateOf(settings.voiceProfileId) }
    var englishVoiceName by remember(settings) { mutableStateOf(settings.englishTtsVoiceName) }
    var malayalamVoiceName by remember(settings) { mutableStateOf(settings.malayalamTtsVoiceName) }
    var speechRate by remember(settings) { mutableDoubleStateOf(settings.speechRate) }
    var speechPitch by remember(settings) { mutableDoubleStateOf(settings.speechPitch) }
    var personalityPreset by remember(settings) { mutableStateOf(settings.resolvedPersonality()) }
    var customInstructions by remember(settings) { mutableStateOf(settings.customInstructions) }
    var autoSpeakEnabled by remember(settings) { mutableStateOf(settings.autoSpeakEnabled) }
    var autoMemoryEnabled by remember(settings) { mutableStateOf(settings.autoMemoryEnabled) }

    LaunchedEffect(Unit) {
        onRefreshVoices()
    }

    fun buildDraftSettings(): AssistantSettings = settings.copy(
        languageMode = languageMode.name,
        voiceProfileId = voiceProfileId,
        englishTtsVoiceName = englishVoiceName,
        malayalamTtsVoiceName = malayalamVoiceName,
        speechRate = speechRate,
        speechPitch = speechPitch,
        personalityPreset = personalityPreset.name,
        customInstructions = customInstructions,
        autoSpeakEnabled = autoSpeakEnabled,
        autoMemoryEnabled = autoMemoryEnabled
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StarlightWhite
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MistSilver
                )
            }
        }

        // 1. Conversation Language
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Translate,
                title = stringResource(R.string.settings_section_language),
                accent = AuroraCyan
            ) {
                LanguageModePillRow(
                    selectedMode = languageMode,
                    onSelect = { languageMode = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when (languageMode) {
                        LanguageMode.AUTO_BILINGUAL -> "SONU seamlessly detects Malayalam, Manglish, and English in real time."
                        LanguageMode.MALAYALAM -> "SONU listens and replies primarily in natural spoken മലയാളം."
                        LanguageMode.ENGLISH -> "SONU listens and responds exclusively in crisp English."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MistSilver
                )
            }
        }

        // 2. Selectable Assistant Voices & Acoustic Tuning
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.RecordVoiceOver,
                title = stringResource(R.string.settings_section_voice),
                accent = KeralaAmber
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceCatalog.personas.forEach { persona ->
                        val selected = persona.id == voiceProfileId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) KeralaAmber.copy(alpha = 0.15f) else DeepSlateGlass.copy(alpha = 0.52f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) KeralaAmber.copy(alpha = 0.7f) else GlassBorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { voiceProfileId = persona.id }
                                .testTag("voice_persona_${persona.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = persona.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StarlightWhite
                                    )
                                    Text(
                                        text = persona.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MistSilver
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected voice",
                                        tint = KeralaAmber,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Preview Buttons (English & Malayalam)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onPreviewVoice(buildDraftSettings(), false) },
                        border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("preview_voice_en_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = AuroraCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview EN", color = StarlightWhite)
                    }
                    OutlinedButton(
                        onClick = { onPreviewVoice(buildDraftSettings(), true) },
                        border = BorderStroke(1.dp, KeralaAmber.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("preview_voice_ml_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = KeralaAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview മലയാളം", color = StarlightWhite)
                    }
                }

                // Speed & Pitch fine-tuning sliders
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Voice Speed: ${String.format(Locale.US, "%.2fx", speechRate)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MistSilver
                )
                Slider(
                    value = speechRate.toFloat(),
                    onValueChange = { speechRate = it.toDouble() },
                    valueRange = 0.7f..1.4f,
                    colors = SliderDefaults.colors(
                        thumbColor = AuroraCyan,
                        activeTrackColor = AuroraCyan,
                        inactiveTrackColor = GlassBorderSubtle
                    )
                )
                Text(
                    text = "Voice Pitch: ${String.format(Locale.US, "%.2fx", speechPitch)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MistSilver
                )
                Slider(
                    value = speechPitch.toFloat(),
                    onValueChange = { speechPitch = it.toDouble() },
                    valueRange = 0.75f..1.35f,
                    colors = SliderDefaults.colors(
                        thumbColor = IrisViolet,
                        activeTrackColor = IrisViolet,
                        inactiveTrackColor = GlassBorderSubtle
                    )
                )

                // Device Installed System TTS Voices (English & Malayalam)
                if (voiceOutputState.availableMalayalamVoices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    DeviceVoiceChipPicker(
                        title = "Device Malayalam TTS Voices",
                        voices = voiceOutputState.availableMalayalamVoices,
                        selectedVoiceName = malayalamVoiceName,
                        onSelect = { malayalamVoiceName = it }
                    )
                } else if (voiceOutputState.engineReady && !voiceOutputState.malayalamLanguageSupported) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tip: Install Malayalam voice data in Android Text-to-Speech settings for native മലയാളം speech output.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KeralaAmber
                    )
                }
                if (voiceOutputState.availableEnglishVoices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    DeviceVoiceChipPicker(
                        title = "Device English TTS Voices",
                        voices = voiceOutputState.availableEnglishVoices,
                        selectedVoiceName = englishVoiceName,
                        onSelect = { englishVoiceName = it }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                ToggleSettingRow(
                    label = stringResource(R.string.settings_auto_speak),
                    subtitle = "Automatically read SONU replies aloud",
                    checked = autoSpeakEnabled,
                    onCheckedChange = { autoSpeakEnabled = it },
                    tag = "toggle_auto_speak"
                )
            }
        }

        // 3. Customizable Assistant Personality
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Psychology,
                title = stringResource(R.string.settings_section_personality),
                accent = IrisViolet
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PersonalityPreset.entries.forEach { preset ->
                        val selected = preset == personalityPreset
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) IrisViolet.copy(alpha = 0.24f) else DeepSlateGlass.copy(alpha = 0.56f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) IrisViolet else GlassBorderSubtle
                            ),
                            modifier = Modifier
                                .clickable { personalityPreset = preset }
                                .testTag("personality_${preset.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = preset.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistSilver
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.settings_custom_prompt_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = customInstructions,
                    onValueChange = { if (it.length <= 1000) customInstructions = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.settings_custom_prompt_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = StarlightWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GlassBorderCyan,
                        unfocusedBorderColor = GlassBorderSubtle,
                        focusedContainerColor = DeepSlateGlass.copy(alpha = 0.55f),
                        unfocusedContainerColor = DeepSlateGlass.copy(alpha = 0.4f),
                        cursorColor = AuroraCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_personality_input")
                )

                Spacer(modifier = Modifier.height(10.dp))
                ToggleSettingRow(
                    label = stringResource(R.string.settings_auto_memory),
                    subtitle = "Save personal preferences mentioned in chats",
                    checked = autoMemoryEnabled,
                    onCheckedChange = { autoMemoryEnabled = it },
                    tag = "toggle_auto_memory"
                )
            }
        }

        // Save Preferences Primary CTA
        item {
            Button(
                onClick = { onSaveSettings(buildDraftSettings()) },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuroraCyan,
                    contentColor = DeepOnAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_save),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 4. Account & Cloud Sync
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.PersonOutline,
                title = stringResource(R.string.settings_section_memory),
                accent = AuroraCyan
            ) {
                Text(
                    text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Signed-in Google Account",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite
                )
                if (!userEmail.isNullOrBlank()) {
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = CoralAlert,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_sign_out),
                        color = CoralAlert
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    accent: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = StarlightWhite
                )
            }
            content()
        }
    }
}

@Composable
private fun ToggleSettingRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = StarlightWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MistSilver
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = DeepOnAccent,
                checkedTrackColor = AuroraCyan,
                uncheckedThumbColor = MistSilver,
                uncheckedTrackColor = DeepSlateGlass
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceVoiceChipPicker(
    title: String,
    voices: List<DeviceTtsVoice>,
    selectedVoiceName: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MistSilver
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val autoSelected = selectedVoiceName.isBlank()
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (autoSelected) AuroraCyan.copy(alpha = 0.22f) else DeepSlateGlass.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, if (autoSelected) AuroraCyan else GlassBorderSubtle),
                modifier = Modifier.clickable { onSelect("") }
            ) {
                Text(
                    text = "System Best",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (autoSelected) StarlightWhite else MistSilver,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            voices.forEach { voice ->
                val selected = voice.name == selectedVoiceName
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) AuroraCyan.copy(alpha = 0.22f) else DeepSlateGlass.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, if (selected) AuroraCyan else GlassBorderSubtle),
                    modifier = Modifier.clickable { onSelect(voice.name) }
                ) {
                    Text(
                        text = voice.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) StarlightWhite else MistSilver,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
