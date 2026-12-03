package com.example.presentation.ui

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.AspectFitMode
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.BuiltInMusicMood
import com.example.domain.model.TransitionType
import com.example.presentation.mvi.StudioIntent
import com.example.presentation.mvi.StudioState
import java.util.Locale

@Composable
fun StudioEditorScreen(
    state: StudioState,
    onIntent: (StudioIntent) -> Unit,
    onPickMusicFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val selectedSlide = project.slides.getOrNull(state.selectedSlideIndex)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_editor_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Automatic Aspect Ratio Adjustments
        item {
            SectionCard(
                title = "Automatic Aspect Ratio",
                subtitle = "Instantly optimizes framing for YouTube, Shorts, Reels & Instagram",
                icon = Icons.Filled.AspectRatio
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AspectRatioPreset.entries) { preset ->
                        val isSelected = project.aspectRatio == preset
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .width(126.dp)
                                .clickable { onIntent(StudioIntent.SelectAspectRatio(preset)) }
                                .testTag("aspect_ratio_${preset.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier.height(34.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(28.dp)
                                            .aspectRatio(preset.aspectRatioFloat.coerceIn(0.56f, 2.2f))
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(
                                                width = 2.dp,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                shape = RoundedCornerShape(4.dp)
                                            )
                                    )
                                }
                                Text(
                                    text = preset.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                                Text(
                                    text = preset.platformTag,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Auto-fit mode selector
                if (selectedSlide != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Photo Auto-Framing",
                            style = MaterialTheme.typography.titleSmall
                        )
                        TextButton(
                            onClick = { onIntent(StudioIntent.ApplyFitModeToAll(selectedSlide.aspectFitMode)) }
                        ) {
                            Text("Apply to All")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AspectFitMode.entries.forEach { fitMode ->
                            FilterChip(
                                selected = selectedSlide.aspectFitMode == fitMode,
                                onClick = {
                                    onIntent(StudioIntent.UpdateSlideFitMode(selectedSlide.id, fitMode))
                                },
                                label = { Text(fitMode.label, maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("fit_mode_${fitMode.name}")
                            )
                        }
                    }
                }
            }
        }

        // 2. Customizable Transitions, Timing & Captions
        if (selectedSlide != null) {
            item {
                SectionCard(
                    title = "Transitions & Scene Pacing",
                    subtitle = "Select a scene below to fine-tune transitions, duration & Hindi captions",
                    icon = Icons.Filled.AutoFixHigh
                ) {
                    // Scene selector strip
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(project.slides, key = { _, s -> s.id }) { idx, slide ->
                            val active = slide.id == selectedSlide.id
                            Box(
                                modifier = Modifier
                                    .size(width = 76.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onIntent(StudioIntent.SelectSlide(slide.id)) }
                                    .testTag("studio_scene_thumb_$idx")
                            ) {
                                AsyncImage(
                                    model = slide.imageUri,
                                    contentDescription = slide.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(bottomEnd = 6.dp),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Transition Effect",
                            style = MaterialTheme.typography.titleSmall
                        )
                        TextButton(
                            onClick = { onIntent(StudioIntent.ApplyTransitionToAll(selectedSlide.transition)) },
                            modifier = Modifier.testTag("apply_transition_all_button")
                        ) {
                            Text("Apply to All")
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TransitionType.entries) { transition ->
                            FilterChip(
                                selected = selectedSlide.transition == transition,
                                onClick = {
                                    onIntent(
                                        StudioIntent.UpdateSlideTransition(
                                            selectedSlide.id,
                                            transition
                                        )
                                    )
                                },
                                label = { Text(transition.label) },
                                modifier = Modifier.testTag("transition_chip_${transition.name}")
                            )
                        }
                    }

                    // Duration slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Scene Duration",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f sec", selectedSlide.durationMs / 1000.0),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = selectedSlide.durationMs.toFloat(),
                            onValueChange = {
                                onIntent(
                                    StudioIntent.UpdateSlideDuration(
                                        selectedSlide.id,
                                        (it / 500f).toInt() * 500L
                                    )
                                )
                            },
                            valueRange = 1500f..8000f,
                            steps = 12,
                            modifier = Modifier.testTag("slide_duration_slider")
                        )
                    }

                    // Caption editor + toggle
                    OutlinedTextField(
                        value = selectedSlide.caption,
                        onValueChange = {
                            onIntent(StudioIntent.UpdateSlideCaption(selectedSlide.id, it))
                        },
                        label = { Text("On-Screen Caption (Hindi or English)") },
                        placeholder = { Text("e.g., जयपुर की सुनहरी शाम") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(imageVector = Icons.Filled.Subtitles, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slide_caption_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Burn captions into exported video",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = project.showCaptionsInVideo,
                            onCheckedChange = { onIntent(StudioIntent.ToggleShowCaptions(it)) },
                            modifier = Modifier.testTag("burn_captions_switch")
                        )
                    }
                }
            }
        }

        // 3. Background Music & Dual-Channel Audio Mixer
        item {
            SectionCard(
                title = "Background Music & Audio Mixer",
                subtitle = "Royalty-free Indian ambient scores or import your own audio track",
                icon = Icons.Filled.LibraryMusic
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.musicTrack.title,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = project.musicTrack.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = { onIntent(StudioIntent.ToggleMusicPreview) },
                            enabled = project.musicTrack.isEnabled,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("music_preview_button")
                        ) {
                            Icon(
                                imageVector = if (state.isMusicPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Preview background music"
                            )
                        }
                        FilledTonalButton(
                            onClick = onPickMusicFile,
                            modifier = Modifier.testTag("pick_custom_music_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BuiltInMusicMood.entries) { mood ->
                        val selected = project.musicTrack.customUri == null &&
                            project.musicTrack.builtInMood == mood
                        FilterChip(
                            selected = selected,
                            onClick = { onIntent(StudioIntent.SelectBuiltInMusic(mood)) },
                            label = { Text(mood.title) },
                            modifier = Modifier.testTag("music_mood_${mood.id}")
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Dual channel audio mix sliders
                VolumeSliderRow(
                    label = "Hindi Voiceover Level",
                    value = project.voiceoverVolume,
                    onValueChange = { onIntent(StudioIntent.UpdateVoiceoverVolume(it)) },
                    testTag = "voiceover_volume_slider"
                )
                VolumeSliderRow(
                    label = "Background Music Level (auto-ducks under voice)",
                    value = project.musicVolume,
                    onValueChange = { onIntent(StudioIntent.UpdateMusicVolume(it)) },
                    testTag = "music_volume_slider"
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun VolumeSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(text = label, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun SectionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}
