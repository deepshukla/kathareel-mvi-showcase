package com.example.presentation.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.HindiDialect
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceStyle
import com.example.presentation.mvi.AsyncOperationState
import com.example.presentation.mvi.StudioIntent
import com.example.presentation.mvi.StudioState
import java.util.Locale

@Composable
fun HindiVoiceScreen(
    state: StudioState,
    onIntent: (StudioIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val voice = project.voiceover
    val wordCount = voice.scriptDevanagari.trim()
        .split(Regex("\\s+"))
        .count { it.isNotBlank() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hindi_voice_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Regional Dialect Selector
        item {
            SectionCard(
                title = "Regional Hindi Dialect",
                subtitle = "Narrate effortlessly in Standard Hindi or authentic regional dialects",
                icon = Icons.Filled.Language
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(HindiDialect.entries) { dialect ->
                        val isSelected = voice.dialect == dialect
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .width(156.dp)
                                .clickable { onIntent(StudioIntent.UpdateDialect(dialect)) }
                                .testTag("dialect_card_${dialect.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = dialect.nativeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = dialect.englishName,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                                Text(
                                    text = dialect.regionLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Voice Delivery Persona & Pace
        item {
            SectionCard(
                title = "AI Voice Artist Persona",
                subtitle = "Customize tone, voice gender, and speaking pace for studio narration",
                icon = Icons.Filled.RecordVoiceOver
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VoiceStyle.entries) { style ->
                        FilterChip(
                            selected = voice.style == style,
                            onClick = { onIntent(StudioIntent.UpdateVoiceStyle(style)) },
                            label = { Text(style.label) },
                            modifier = Modifier.testTag("voice_style_${style.name}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Voice:",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    VoiceGender.entries.forEach { gender ->
                        FilterChip(
                            selected = voice.gender == gender,
                            onClick = { onIntent(StudioIntent.UpdateVoiceGender(gender)) },
                            label = { Text(gender.label) },
                            modifier = Modifier.testTag("voice_gender_${gender.name}")
                        )
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Speaking Pace", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = String.format(Locale.US, "%.2fx", voice.speakingRate),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Slider(
                        value = voice.speakingRate,
                        onValueChange = { onIntent(StudioIntent.UpdateSpeakingRate(it)) },
                        valueRange = 0.75f..1.35f,
                        modifier = Modifier.testTag("speaking_rate_slider")
                    )
                }
            }
        }

        // 3. AI Script Writer & Devanagari Editor
        item {
            SectionCard(
                title = "Hindi Narration Script (${voice.dialect.nativeName})",
                subtitle = "Let Gemini AI analyze your photos and write a regional-dialect script",
                icon = Icons.Filled.AutoAwesome
            ) {
                OutlinedTextField(
                    value = state.aiTopicHint,
                    onValueChange = { onIntent(StudioIntent.UpdateAiTopicHint(it)) },
                    label = { Text("Optional Story Prompt / Mood") },
                    placeholder = { Text("e.g., Festive family road trip vlog with poetic hook") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_topic_hint_input")
                )

                val scriptRunning = state.scriptGenerationState is AsyncOperationState.Running
                FilledTonalButton(
                    onClick = { onIntent(StudioIntent.GenerateHindiScriptWithAi) },
                    enabled = !scriptRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("generate_hindi_script_button")
                ) {
                    if (scriptRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text((state.scriptGenerationState as AsyncOperationState.Running).statusMessage)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Auto-Write ${voice.dialect.englishName} Script from Slides")
                    }
                }

                if (state.scriptGenerationState is AsyncOperationState.Error) {
                    AiErrorBanner(
                        message = state.scriptGenerationState.message,
                        onDismiss = { onIntent(StudioIntent.DismissAiError) }
                    )
                }

                OutlinedTextField(
                    value = voice.scriptDevanagari,
                    onValueChange = { onIntent(StudioIntent.UpdateVoiceScript(it)) },
                    label = { Text("Devanagari Voiceover Script") },
                    placeholder = { Text("यहाँ अपनी हिंदी स्क्रिप्ट लिखें या AI से जनरेट करें...") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hindi_script_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$wordCount words written",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Ideal for video: ~${state.timelineMetrics.recommendedHindiWordCount} words",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (voice.scriptTransliteration.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "HINGLISH PRONUNCIATION GUIDE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = voice.scriptTransliteration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (state.lastDialectNotes.isNotBlank()) {
                                Text(
                                    text = state.lastDialectNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. AI Voice Synthesis & Waveform Preview
        item {
            SectionCard(
                title = "AI Voice Synthesis Studio",
                subtitle = "Generate broadcast-ready Hindi voice audio synced to your reel",
                icon = Icons.Filled.Mic
            ) {
                val synthRunning = state.voiceSynthesisState is AsyncOperationState.Running
                Button(
                    onClick = { onIntent(StudioIntent.SynthesizeHindiVoice) },
                    enabled = !synthRunning && voice.scriptDevanagari.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("synthesize_voice_button")
                ) {
                    if (synthRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text((state.voiceSynthesisState as AsyncOperationState.Running).statusMessage)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Synthesize ${voice.dialect.nativeName} AI Voiceover")
                    }
                }

                if (state.voiceSynthesisState is AsyncOperationState.Error) {
                    AiErrorBanner(
                        message = state.voiceSynthesisState.message,
                        onDismiss = { onIntent(StudioIntent.DismissAiError) }
                    )
                }

                if (voice.hasSynthesizedAudio) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("synthesized_waveform_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = voice.synthesisEngineLabel.ifBlank { "AI Studio Voice Ready" },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Duration: ${formatDurationMmSs(voice.durationMs)} • Ready for MP4 mix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onIntent(StudioIntent.ToggleVoicePreview) },
                                    modifier = Modifier.testTag("voice_preview_play_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.isVoicePreviewPlaying) {
                                            Icons.Filled.Pause
                                        } else {
                                            Icons.Filled.PlayArrow
                                        },
                                        contentDescription = "Preview synthesized Hindi voiceover",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (state.isVoicePreviewPlaying) "Stop" else "Listen")
                                }
                            }

                            WaveformBarVisualizer(
                                peaks = voice.waveformPeaks.ifEmpty { List(28) { 0.35f } },
                                isPlaying = state.isVoicePreviewPlaying,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun WaveformBarVisualizer(
    peaks: List<Float>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.secondary
    val idleColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    Canvas(modifier = modifier) {
        val barCount = peaks.size.coerceAtLeast(1)
        val gap = 4.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
        peaks.forEachIndexed { idx, amp ->
            val heightFrac = amp.coerceIn(0.14f, 1f)
            val barH = size.height * heightFrac
            val x = idx * (barWidth + gap)
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = if (isPlaying) activeColor else idleColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun AiErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}
