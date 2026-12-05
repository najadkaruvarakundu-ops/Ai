package com.example.ui.memory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryItem
import com.example.core.model.MemorySource
import com.example.ui.components.GlassCard
import com.example.ui.main.UiState
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepOnAccent
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.KeralaAmber
import com.example.ui.theme.MistSilver
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.StarlightWhite

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(
    memoriesState: UiState<List<MemoryItem>>,
    autoMemoryEnabled: Boolean,
    onAddMemory: (String, MemoryCategory) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    var newFact by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(MemoryCategory.PERSONAL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.memory_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StarlightWhite
                )
                Text(
                    text = stringResource(R.string.memory_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MistSilver
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (autoMemoryEnabled) EmeraldPulse.copy(alpha = 0.16f) else DeepSlateGlass,
                border = BorderStroke(
                    1.dp,
                    if (autoMemoryEnabled) EmeraldPulse.copy(alpha = 0.5f) else GlassBorderSubtle
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (autoMemoryEnabled) EmeraldPulse else SlateMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (autoMemoryEnabled) "Auto-Learn ON" else "Manual Only",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (autoMemoryEnabled) EmeraldPulse else MistSilver
                    )
                }
            }
        }

        // Add New Personal Memory Composer
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            highlighted = true,
            accentColor = IrisViolet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = newFact,
                    onValueChange = { if (it.length <= 400) newFact = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.memory_add_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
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
                        .testTag("memory_fact_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        val selected = cat == selectedCategory
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) AuroraCyan.copy(alpha = 0.22f) else DeepSlateGlass.copy(alpha = 0.6f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) AuroraCyan else GlassBorderSubtle
                            ),
                            modifier = Modifier
                                .clickable { selectedCategory = cat }
                                .testTag("memory_cat_${cat.name.lowercase()}")
                        ) {
                            Text(
                                text = cat.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) StarlightWhite else MistSilver,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (newFact.isNotBlank()) {
                            onAddMemory(newFact, selectedCategory)
                            newFact = ""
                        }
                    },
                    enabled = newFact.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AuroraCyan,
                        contentColor = DeepOnAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_memory_button")
                ) {
                    Text(stringResource(R.string.memory_add_button))
                }
            }
        }

        // Memory Vault List
        when (memoriesState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AuroraCyan)
                }
            }
            is UiState.Error -> {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = memoriesState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralAlert,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
            is UiState.Success -> {
                val memories = memoriesState.data
                if (memories.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = IrisViolet,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = stringResource(R.string.memory_empty_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = stringResource(R.string.memory_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MistSilver
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(memories, key = { it.id }) { item ->
                            MemoryVaultCard(
                                item = item,
                                onDelete = { onDeleteMemory(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryVaultCard(
    item: MemoryItem,
    onDelete: () -> Unit
) {
    val isAuto = item.resolvedSource() == MemorySource.AUTO
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("memory_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = IrisViolet.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, IrisViolet.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = item.resolvedCategory().displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = StarlightWhite,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isAuto) EmeraldPulse.copy(alpha = 0.16f) else KeralaAmber.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.dp,
                            if (isAuto) EmeraldPulse.copy(alpha = 0.4f) else KeralaAmber.copy(alpha = 0.4f)
                        )
                    ) {
                        Text(
                            text = if (isAuto) {
                                stringResource(R.string.memory_auto_badge)
                            } else {
                                stringResource(R.string.memory_manual_badge)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAuto) EmeraldPulse else KeralaAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = item.fact,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StarlightWhite
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_memory_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = CoralAlert.copy(alpha = 0.85f)
                )
            }
        }
    }
}
