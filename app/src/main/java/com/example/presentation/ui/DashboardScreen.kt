package com.example.presentation.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.AspectFitMode
import com.example.domain.model.SlideItem
import com.example.domain.model.TransitionType
import com.example.domain.model.VideoProject
import com.example.presentation.mvi.StudioIntent
import com.example.presentation.mvi.StudioState
import com.example.presentation.mvi.StudioTab
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    state: StudioState,
    onIntent: (StudioIntent) -> Unit,
    onPickPhotos: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeProject = state.activeProject
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var newProjectTitle by remember { mutableStateOf("") }

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("New Video Project") },
            text = {
                OutlinedTextField(
                    value = newProjectTitle,
                    onValueChange = { newProjectTitle = it },
                    label = { Text("Project Title") },
                    placeholder = { Text("e.g., Diwali Memories Reel") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_title_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(StudioIntent.CreateNewProject(newProjectTitle))
                        newProjectTitle = ""
                        showNewProjectDialog = false
                    },
                    modifier = Modifier.testTag("confirm_new_project_button")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Editorial Studio Hero Card
        item {
            StudioHeroCard(
                project = activeProject,
                totalDurationMs = state.timelineMetrics.totalDurationMs,
                onPickPhotos = onPickPhotos,
                onCreateProject = { showNewProjectDialog = true },
                onLoadStarter = { onIntent(StudioIntent.LoadStarterStory) }
            )
        }

        // 2. Saved Projects Strip
        if (state.projects.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "YOUR REEL PROJECTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.projects, key = { it.id }) { project ->
                            val selected = project.id == activeProject?.id
                            FilterChip(
                                selected = selected,
                                onClick = { onIntent(StudioIntent.SelectProject(project.id)) },
                                label = {
                                    Text(
                                        text = "${project.name} (${project.slides.size})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.MovieCreation,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("project_chip_${project.id}")
                            )
                        }
                    }
                }
            }
        }

        // 3. Live Aspect-Ratio Video Preview Stage
        if (activeProject != null && activeProject.slides.isNotEmpty()) {
            item {
                LivePreviewStageCard(
                    project = activeProject,
                    state = state,
                    onIntent = onIntent
                )
            }
        }

        // 4. Drag-and-Drop Storyboard Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Drag & Drop Storyboard",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Long-press & drag or use arrows to reorder scenes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = onPickPhotos,
                    modifier = Modifier.testTag("add_photos_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Add Photos")
                }
            }
        }

        // 5. Storyboard Slides (Drag-and-drop reorderable list) or Empty State
        val slides = activeProject?.slides.orEmpty()
        if (slides.isEmpty()) {
            item {
                EmptyStoryboardCard(
                    onPickPhotos = onPickPhotos,
                    onLoadStarter = { onIntent(StudioIntent.LoadStarterStory) }
                )
            }
        } else {
            itemsIndexed(
                items = slides,
                key = { _, slide -> slide.id }
            ) { index, slide ->
                DraggableSlideCard(
                    slide = slide,
                    index = index,
                    totalCount = slides.size,
                    isSelected = slide.id == state.selectedSlideId,
                    onSelect = { onIntent(StudioIntent.SelectSlide(slide.id)) },
                    onReorder = { from, to -> onIntent(StudioIntent.ReorderSlides(from, to)) },
                    onRemove = { onIntent(StudioIntent.RemoveSlide(slide.id)) },
                    onOpenStudio = {
                        onIntent(StudioIntent.SelectSlide(slide.id))
                        onIntent(StudioIntent.SelectTab(StudioTab.STUDIO))
                    }
                )
            }
        }

        // 6. Quick Jump Actions to Hindi Voice AI & Export
        if (slides.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { onIntent(StudioIntent.SelectTab(StudioTab.VOICE_AI)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("quick_open_voice_ai")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Hindi Voice AI")
                    }
                    Button(
                        onClick = { onIntent(StudioIntent.SelectTab(StudioTab.EXPORT)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("quick_open_export")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Export Reel")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun StudioHeroCard(
    project: VideoProject?,
    totalDurationMs: Long,
    onPickPhotos: () -> Unit,
    onCreateProject: () -> Unit,
    onLoadStarter: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_hero_1796292358544),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xAA101218),
                                Color(0xE8101218)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = project?.aspectRatio?.platformTag ?: "YouTube Shorts • Reels",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = formatDurationMmSs(totalDurationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFDCC7)
                    )
                }

                Text(
                    text = project?.name ?: "KathaReel Video Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "Turn photos into cinema-grade social videos with transitions, music, and Hindi AI narration.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD5DAE8)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickPhotos,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hero_pick_photos_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photos")
                    }
                    FilledTonalIconButton(
                        onClick = onCreateProject,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("new_project_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CreateNewFolder,
                            contentDescription = "Create new project"
                        )
                    }
                    OutlinedButton(
                        onClick = onLoadStarter,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.testTag("load_starter_button")
                    ) {
                        Text("Starter")
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePreviewStageCard(
    project: VideoProject,
    state: StudioState,
    onIntent: (StudioIntent) -> Unit
) {
    val activeIndex = resolvePreviewSlideIndex(
        offsets = state.timelineMetrics.slideStartOffsetsMs,
        positionMs = state.previewPositionMs,
        slideCount = project.slides.size
    )
    val currentSlide = project.slides[activeIndex]
    val previewRatio = project.aspectRatio.aspectRatioFloat.coerceIn(0.65f, 2.2f)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.isPreviewPlaying) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.primary
                            )
                    )
                    Text(
                        text = "Live Preview • ${project.aspectRatio.displayName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Text(
                    text = "${state.timelineMetrics.outputWidth}×${state.timelineMetrics.outputHeight} • ${state.timelineMetrics.fps}fps",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            // Aspect-ratio preview viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(previewRatio)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A0C10))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    AnimatedContent(
                        targetState = currentSlide,
                        transitionSpec = {
                            when (targetState.transition) {
                                TransitionType.SLIDE_LEFT ->
                                    slideInHorizontally { it } + fadeIn() togetherWith
                                        slideOutHorizontally { -it } + fadeOut()

                                TransitionType.SLIDE_UP ->
                                    slideInVertically { it } + fadeIn() togetherWith
                                        slideOutVertically { -it / 2 } + fadeOut()

                                else -> fadeIn() togetherWith fadeOut()
                            }
                        },
                        label = "slide_preview_transition"
                    ) { slide ->
                        val scale by animateFloatAsState(
                            targetValue = if (state.isPreviewPlaying &&
                                slide.transition == TransitionType.KEN_BURNS_ZOOM
                            ) 1.08f else 1.0f,
                            animationSpec = spring(stiffness = Spring.StiffnessVeryLow),
                            label = "ken_burns_scale"
                        )
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (slide.aspectFitMode == AspectFitMode.BLUR_PILLARBOX) {
                                AsyncImage(
                                    model = slide.imageUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = 0.35f }
                                )
                            }
                            AsyncImage(
                                model = slide.imageUri,
                                contentDescription = slide.title,
                                contentScale = if (slide.aspectFitMode == AspectFitMode.SMART_FILL) {
                                    ContentScale.Crop
                                } else {
                                    ContentScale.Fit
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                            )
                        }
                    }

                    // Slide badge top-left
                    Surface(
                        color = Color(0xBB101218),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "Scene ${activeIndex + 1}/${project.slides.size} • ${currentSlide.transition.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Hindi caption overlay preview
                    if (project.showCaptionsInVideo && currentSlide.caption.isNotBlank()) {
                        Surface(
                            color = Color(0xCC12141C),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = currentSlide.caption,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Playback controls & scrubber
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalIconButton(
                    onClick = { onIntent(StudioIntent.ToggleTimelinePreview) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("preview_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (state.isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_preview)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val total = state.timelineMetrics.totalDurationMs.coerceAtLeast(1L)
                    Slider(
                        value = state.previewPositionMs.toFloat().coerceIn(0f, total.toFloat()),
                        onValueChange = { onIntent(StudioIntent.SeekPreview(it.toLong())) },
                        valueRange = 0f..total.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("preview_scrubber_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMmSs(state.previewPositionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDurationMmSs(total),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableSlideCard(
    slide: SlideItem,
    index: Int,
    totalCount: Int,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onReorder: (Int, Int) -> Unit,
    onRemove: () -> Unit,
    onOpenStudio: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var isDragging by remember(slide.id) { mutableStateOf(false) }
    var dragOffsetY by remember(slide.id) { mutableFloatStateOf(0f) }
    val elevation by animateDpAsState(
        targetValue = if (isDragging) 12.dp else 0.dp,
        label = "drag_elevation"
    )

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation),
        border = BorderStroke(
            width = if (isDragging || isSelected) 1.5.dp else 1.dp,
            color = when {
                isDragging -> MaterialTheme.colorScheme.primary
                isSelected -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .pointerInput(slide.id, index, totalCount) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        isDragging = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragEnd = {
                        isDragging = false
                        dragOffsetY = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffsetY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY += dragAmount.y
                        val thresholdPx = 110f
                        if (dragOffsetY > thresholdPx && index < totalCount - 1) {
                            onReorder(index, index + 1)
                            dragOffsetY -= thresholdPx
                        } else if (dragOffsetY < -thresholdPx && index > 0) {
                            onReorder(index, index - 1)
                            dragOffsetY += thresholdPx
                        }
                    }
                )
            }
            .clickable { onSelect() }
            .testTag("slide_card_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.DragIndicator,
                contentDescription = stringResource(R.string.cd_drag_handle),
                tint = if (isDragging) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = slide.imageUri,
                    contentDescription = slide.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color(0xCC101218),
                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = slide.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${String.format(Locale.US, "%.1fs", slide.durationMs / 1000.0)} • ${slide.transition.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (slide.caption.isNotBlank()) {
                    Text(
                        text = slide.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Tap Edit in Studio to customize transition & caption",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onOpenStudio() }
                    )
                }
            }

            // Accessible reorder + delete controls (48dp touch targets)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    IconButton(
                        onClick = { if (index > 0) onReorder(index, index - 1) },
                        enabled = index > 0,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("slide_move_up_$index")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.cd_move_slide_up)
                        )
                    }
                    IconButton(
                        onClick = { if (index < totalCount - 1) onReorder(index, index + 1) },
                        enabled = index < totalCount - 1,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("slide_move_down_$index")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_move_slide_down)
                        )
                    }
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("slide_remove_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_remove_slide),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStoryboardCard(
    onPickPhotos: () -> Unit,
    onLoadStarter: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_storyboard_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AddPhotoAlternate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp)
            )
            Text(
                text = "Your Storyboard is Empty",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Select photos from your gallery or load the 3-scene India starter story to begin editing.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPickPhotos) { Text("Select Photos") }
                OutlinedButton(onClick = onLoadStarter) { Text("Load Starter") }
            }
        }
    }
}

fun resolvePreviewSlideIndex(offsets: List<Long>, positionMs: Long, slideCount: Int): Int {
    if (slideCount <= 1 || offsets.isEmpty()) return 0
    for (i in offsets.indices.reversed()) {
        if (positionMs >= offsets[i]) return i.coerceIn(0, slideCount - 1)
    }
    return 0
}

fun formatDurationMmSs(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000.0)
    val mins = (totalSeconds / 60).toInt()
    val secs = totalSeconds % 60.0
    return String.format(Locale.US, "%02d:%04.1f", mins, secs)
}
