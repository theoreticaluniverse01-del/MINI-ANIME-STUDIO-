package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimationPrinciple
import com.example.data.model.BeatType
import com.example.data.model.RigLayer
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.TimelineKeyframe
import com.example.data.model.ViewAngle
import com.example.engine.ImageSheetProcessor
import com.example.engine.RigRenderer.drawStageFrame
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.beatTypeColor
import com.example.ui.components.hexToComposeColor
import com.example.ui.components.principleColor
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun AnimationStageScreen(
    project: StudioProject?,
    activeCharacter: StudioCharacter?,
    keyframes: List<TimelineKeyframe>,
    layers: List<RigLayer>,
    currentFrame: Int,
    isPlaying: Boolean,
    activePrinciple: AnimationPrinciple,
    viewAngle: ViewAngle,
    onionPrev: Boolean,
    onionNext: Boolean,
    showReferenceOverlay: Boolean,
    onFrameChange: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onSelectPrinciple: (AnimationPrinciple) -> Unit,
    onSelectViewAngle: (ViewAngle) -> Unit,
    onToggleOnionPrev: (Boolean) -> Unit,
    onToggleOnionNext: (Boolean) -> Unit,
    onToggleReferenceOverlay: (Boolean) -> Unit,
    onToggleLayer: (String) -> Unit,
    onAddKeyAtFrame: (String) -> Unit,
    onEditKeyframe: (TimelineKeyframe, AnimationPrinciple, BeatType, String) -> Unit,
    onDeleteKeyframe: (TimelineKeyframe) -> Unit,
    onUndo: () -> Unit,
    onClearAll: () -> Unit,
    onGoToProjects: () -> Unit
) {
    if (project == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioEmptyState(
                    icon = Icons.Outlined.MovieCreation,
                    title = "No Active Project",
                    subtitle = "Create or select a project in the Studio tab to start animating on the stage."
                )
                Button(
                    onClick = onGoToProjects,
                    colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
                ) {
                    Text("Go to Studio Projects")
                }
            }
        }
        return
    }

    val totalFrames = project.totalFrames.toInt().coerceIn(12, 300)
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var editingKeyframe by remember { mutableStateOf<TimelineKeyframe?>(null) }
    var clearConfirmOpen by remember { mutableStateOf(false) }

    val refBitmap: ImageBitmap? = remember(activeCharacter?.id, activeCharacter?.localImagePath, activeCharacter?.thumbnailBase64) {
        activeCharacter?.let {
            ImageSheetProcessor.loadBitmap(it.localImagePath, it.thumbnailBase64)?.asImageBitmap()
        }
    }

    val bodyRigColor = remember(layers, activeCharacter?.paletteHexes) {
        val hex = layers.firstOrNull { it.id == "lyr_body" }?.colorHex ?: "#00E5A0"
        hexToComposeColor(hex, MintEmerald)
    }
    val hairRigColor = remember(layers, activeCharacter?.paletteHexes) {
        val hex = layers.firstOrNull { it.id == "lyr_hair" }?.colorHex ?: "#B88CFF"
        hexToComposeColor(hex, ElectricCyan)
    }

    val activeBeat = remember(keyframes, currentFrame) {
        keyframes.firstOrNull { it.frame.toInt() == currentFrame }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StagePreviewCard(
                        modifier = Modifier.weight(1f),
                        currentFrame = currentFrame,
                        totalFrames = totalFrames,
                        fps = project.fps.toInt(),
                        activeBeat = activeBeat,
                        activeCharacterName = activeCharacter?.name,
                        keyframes = keyframes,
                        layers = layers,
                        viewAngle = viewAngle,
                        panOffset = panOffset,
                        zoom = zoom,
                        onionPrev = onionPrev,
                        onionNext = onionNext,
                        refBitmap = refBitmap,
                        showReferenceOverlay = showReferenceOverlay,
                        bodyRigColor = bodyRigColor,
                        hairRigColor = hairRigColor,
                        onPanZoom = { pan, z ->
                            panOffset += pan
                            zoom = (zoom * z).coerceIn(0.5f, 3.2f)
                        },
                        onResetView = {
                            panOffset = Offset.Zero
                            zoom = 1f
                        },
                        onTapCanvas = { onAddKeyAtFrame("lyr_body") },
                        onSelectViewAngle = onSelectViewAngle
                    )
                    TransportBar(
                        currentFrame = currentFrame,
                        totalFrames = totalFrames,
                        isPlaying = isPlaying,
                        onFrameChange = onFrameChange,
                        onTogglePlay = onTogglePlay,
                        onAddKey = { onAddKeyAtFrame("lyr_body") },
                        onUndo = onUndo,
                        onClear = { clearConfirmOpen = true }
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StageControlsStrip(
                        activePrinciple = activePrinciple,
                        onionPrev = onionPrev,
                        onionNext = onionNext,
                        showReferenceOverlay = showReferenceOverlay,
                        hasRefImage = refBitmap != null,
                        onSelectPrinciple = onSelectPrinciple,
                        onToggleOnionPrev = onToggleOnionPrev,
                        onToggleOnionNext = onToggleOnionNext,
                        onToggleReferenceOverlay = onToggleReferenceOverlay
                    )
                    DopeSheetPanel(
                        modifier = Modifier.weight(1f),
                        totalFrames = totalFrames,
                        currentFrame = currentFrame,
                        layers = layers,
                        keyframes = keyframes,
                        onToggleLayer = onToggleLayer,
                        onSelectFrame = onFrameChange,
                        onEditBeat = { editingKeyframe = it },
                        onCreateBeatAt = { f, layerId ->
                            onFrameChange(f)
                            onAddKeyAtFrame(layerId)
                        }
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StagePreviewCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    currentFrame = currentFrame,
                    totalFrames = totalFrames,
                    fps = project.fps.toInt(),
                    activeBeat = activeBeat,
                    activeCharacterName = activeCharacter?.name,
                    keyframes = keyframes,
                    layers = layers,
                    viewAngle = viewAngle,
                    panOffset = panOffset,
                    zoom = zoom,
                    onionPrev = onionPrev,
                    onionNext = onionNext,
                    refBitmap = refBitmap,
                    showReferenceOverlay = showReferenceOverlay,
                    bodyRigColor = bodyRigColor,
                    hairRigColor = hairRigColor,
                    onPanZoom = { pan, z ->
                        panOffset += pan
                        zoom = (zoom * z).coerceIn(0.5f, 3.2f)
                    },
                    onResetView = {
                        panOffset = Offset.Zero
                        zoom = 1f
                    },
                    onTapCanvas = { onAddKeyAtFrame("lyr_body") },
                    onSelectViewAngle = onSelectViewAngle
                )

                TransportBar(
                    currentFrame = currentFrame,
                    totalFrames = totalFrames,
                    isPlaying = isPlaying,
                    onFrameChange = onFrameChange,
                    onTogglePlay = onTogglePlay,
                    onAddKey = { onAddKeyAtFrame("lyr_body") },
                    onUndo = onUndo,
                    onClear = { clearConfirmOpen = true }
                )

                StageControlsStrip(
                    activePrinciple = activePrinciple,
                    onionPrev = onionPrev,
                    onionNext = onionNext,
                    showReferenceOverlay = showReferenceOverlay,
                    hasRefImage = refBitmap != null,
                    onSelectPrinciple = onSelectPrinciple,
                    onToggleOnionPrev = onToggleOnionPrev,
                    onToggleOnionNext = onToggleOnionNext,
                    onToggleReferenceOverlay = onToggleReferenceOverlay
                )

                DopeSheetPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    totalFrames = totalFrames,
                    currentFrame = currentFrame,
                    layers = layers,
                    keyframes = keyframes,
                    onToggleLayer = onToggleLayer,
                    onSelectFrame = onFrameChange,
                    onEditBeat = { editingKeyframe = it },
                    onCreateBeatAt = { f, layerId ->
                        onFrameChange(f)
                        onAddKeyAtFrame(layerId)
                    }
                )
            }
        }
    }

    editingKeyframe?.let { kf ->
        EditKeyframeDialog(
            keyframe = kf,
            onDismiss = { editingKeyframe = null },
            onSave = { p, bt, note ->
                onEditKeyframe(kf, p, bt, note)
                editingKeyframe = null
            },
            onDelete = {
                onDeleteKeyframe(kf)
                editingKeyframe = null
            }
        )
    }

    if (clearConfirmOpen) {
        AlertDialog(
            onDismissRequest = { clearConfirmOpen = false },
            title = { Text("Clear All Timeline Keyframes?") },
            text = { Text("Removes all keyframes in ${project.name}. You can restore them with Undo.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        clearConfirmOpen = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError, contentColor = StudioVoid)
                ) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirmOpen = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StagePreviewCard(
    modifier: Modifier,
    currentFrame: Int,
    totalFrames: Int,
    fps: Int,
    activeBeat: TimelineKeyframe?,
    activeCharacterName: String?,
    keyframes: List<TimelineKeyframe>,
    layers: List<RigLayer>,
    viewAngle: ViewAngle,
    panOffset: Offset,
    zoom: Float,
    onionPrev: Boolean,
    onionNext: Boolean,
    refBitmap: ImageBitmap?,
    showReferenceOverlay: Boolean,
    bodyRigColor: Color,
    hairRigColor: Color,
    onPanZoom: (Offset, Float) -> Unit,
    onResetView: () -> Unit,
    onTapCanvas: () -> Unit,
    onSelectViewAngle: (ViewAngle) -> Unit
) {
    Surface(
        color = Color(0xFF06080D),
        border = BorderStroke(1.dp, StudioOutline),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Stage HUD Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioPanel)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBadge("F$currentFrame/$totalFrames", MintEmerald)
                    StudioBadge("${fps}fps", ElectricCyan)
                    if (!activeCharacterName.isNullOrBlank()) {
                        StudioBadge(activeCharacterName, TextSecondary)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ViewAngle.entries.forEach { angle ->
                        val selected = angle == viewAngle
                        Surface(
                            onClick = { onSelectViewAngle(angle) },
                            color = if (selected) MintEmerald.copy(alpha = 0.18f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (selected) MintEmerald else StudioOutline),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = angle.label.removeSuffix(" View"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MintEmerald else TextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(onClick = onResetView, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Outlined.CenterFocusStrong,
                            contentDescription = "Reset Stage Camera",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Interactive Rig Preview Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, _ ->
                            onPanZoom(pan, z)
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onTapCanvas() }
                        )
                    }
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("stage_preview_canvas")
                ) {
                    drawStageFrame(
                        frame = currentFrame,
                        totalFrames = totalFrames,
                        keyframes = keyframes,
                        layers = layers,
                        viewAngle = viewAngle,
                        panOffset = panOffset,
                        zoom = zoom,
                        onionPrev = onionPrev,
                        onionNext = onionNext,
                        referenceSheet = refBitmap,
                        showReferenceOverlay = showReferenceOverlay,
                        primaryRigColor = bodyRigColor,
                        hairRigColor = hairRigColor
                    )
                }

                // Active Beat HUD Tag
                if (activeBeat != null) {
                    val prin = AnimationPrinciple.fromDisplayName(activeBeat.principle)
                    val pColor = principleColor(prin)
                    Surface(
                        color = StudioPanel.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, pColor.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "${activeBeat.principle} • ${activeBeat.beatType.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = pColor,
                                fontWeight = FontWeight.Bold
                            )
                            if (activeBeat.actionNote.isNotBlank()) {
                                Text(
                                    text = activeBeat.actionNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Tap stage to set keyframe • Drag/pinch to pan & zoom",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportBar(
    currentFrame: Int,
    totalFrames: Int,
    isPlaying: Boolean,
    onFrameChange: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onAddKey: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioOutline),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onFrameChange(if (currentFrame <= 1) totalFrames else currentFrame - 1) },
                    modifier = Modifier.testTag("prev_frame_button")
                ) {
                    Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous Frame", modifier = Modifier.size(18.dp))
                }
                Button(
                    onClick = onTogglePlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlaying) ElectricCyan else MintEmerald,
                        contentColor = StudioVoid
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(if (isPlaying) "Pause" else "Play")
                }
                OutlinedButton(
                    onClick = { onFrameChange(if (currentFrame >= totalFrames) 1 else currentFrame + 1) },
                    modifier = Modifier.testTag("next_frame_button")
                ) {
                    Icon(Icons.Outlined.SkipNext, contentDescription = "Next Frame", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onUndo, modifier = Modifier.testTag("undo_timeline_button")) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo Timeline", tint = TextSecondary)
                }
            }

            Slider(
                value = currentFrame.toFloat(),
                onValueChange = { onFrameChange(it.roundToInt()) },
                valueRange = 1f..totalFrames.toFloat(),
                colors = SliderDefaults.colors(thumbColor = MintEmerald, activeTrackColor = MintEmerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("frame_scrubber")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddKey,
                    colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_keyframe_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("+ Key at F$currentFrame")
                }
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("clear_keys_button")
                ) {
                    Icon(Icons.Outlined.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Clear")
                }
            }
        }
    }
}

@Composable
private fun StageControlsStrip(
    activePrinciple: AnimationPrinciple,
    onionPrev: Boolean,
    onionNext: Boolean,
    showReferenceOverlay: Boolean,
    hasRefImage: Boolean,
    onSelectPrinciple: (AnimationPrinciple) -> Unit,
    onToggleOnionPrev: (Boolean) -> Unit,
    onToggleOnionNext: (Boolean) -> Unit,
    onToggleReferenceOverlay: (Boolean) -> Unit
) {
    Surface(
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioOutline),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("KEY PRINCIPLE & ONION SKIN", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = onionPrev,
                        onClick = { onToggleOnionPrev(!onionPrev) },
                        label = { Text("Prev") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF6BFF9A).copy(alpha = 0.2f),
                            selectedLabelColor = Color(0xFF6BFF9A)
                        )
                    )
                    FilterChip(
                        selected = onionNext,
                        onClick = { onToggleOnionNext(!onionNext) },
                        label = { Text("Next") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFF6B6B).copy(alpha = 0.2f),
                            selectedLabelColor = Color(0xFFFF6B6B)
                        )
                    )
                    if (hasRefImage) {
                        FilterChip(
                            selected = showReferenceOverlay,
                            onClick = { onToggleReferenceOverlay(!showReferenceOverlay) },
                            label = { Text("Sheet") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AnimationPrinciple.entries) { p ->
                    val selected = p == activePrinciple
                    val pColor = principleColor(p)
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPrinciple(p) },
                        label = { Text(p.displayName, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = pColor.copy(alpha = 0.22f),
                            selectedLabelColor = pColor
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DopeSheetPanel(
    modifier: Modifier,
    totalFrames: Int,
    currentFrame: Int,
    layers: List<RigLayer>,
    keyframes: List<TimelineKeyframe>,
    onToggleLayer: (String) -> Unit,
    onSelectFrame: (Int) -> Unit,
    onEditBeat: (TimelineKeyframe) -> Unit,
    onCreateBeatAt: (Int, String) -> Unit
) {
    val hScroll = rememberScrollState()
    val cellWidth = 44.dp

    Surface(
        color = StudioPanel,
        border = BorderStroke(1.dp, StudioOutline),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioPanelElevated)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("DOPE SHEET / X-SHEET", style = MaterialTheme.typography.labelMedium, color = TextSecondary, fontWeight = FontWeight.Bold)
                Text("Tap cell = jump • Tap beat again = edit", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            Row(modifier = Modifier.fillMaxSize()) {
                // Sticky Layer Column
                Column(
                    modifier = Modifier
                        .width(120.dp)
                        .fillMaxHeight()
                        .background(StudioPanel)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(StudioVoid),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "LAYERS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                    layers.forEach { layer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clickable { onToggleLayer(layer.id) }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Checkbox(
                                checked = layer.visible,
                                onCheckedChange = { onToggleLayer(layer.id) },
                                colors = CheckboxDefaults.colors(checkedColor = MintEmerald),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = layer.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (layer.visible) MaterialTheme.colorScheme.onSurface else TextMuted,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Scrollable Frame Grid
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(hScroll)
                ) {
                    // Frame Ruler
                    Row(
                        modifier = Modifier
                            .height(28.dp)
                            .background(StudioVoid)
                    ) {
                        for (f in 1..totalFrames) {
                            val isActive = f == currentFrame
                            val isMajor = f == 1 || f % 8 == 0
                            Box(
                                modifier = Modifier
                                    .width(cellWidth)
                                    .fillMaxHeight()
                                    .clickable { onSelectFrame(f) }
                                    .background(if (isActive) MintEmerald.copy(alpha = 0.25f) else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isMajor || isActive) "$f" else "·",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) MintEmerald else if (isMajor) TextSecondary else TextMuted
                                )
                            }
                        }
                    }

                    // Layer Rows
                    layers.forEach { layer ->
                        Row(modifier = Modifier.height(46.dp)) {
                            for (f in 1..totalFrames) {
                                val beat = keyframes.firstOrNull { it.frame.toInt() == f && it.layerId == layer.id }
                                val isCurrent = f == currentFrame
                                val bt = beat?.let { BeatType.fromWire(it.beatType) }
                                val cellColor = bt?.let { beatTypeColor(it) } ?: Color.Transparent

                                Box(
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .fillMaxHeight()
                                        .background(
                                            when {
                                                beat != null -> cellColor.copy(alpha = 0.18f)
                                                isCurrent -> MintEmerald.copy(alpha = 0.08f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .pointerInput(beat, f, layer.id, isCurrent) {
                                            detectTapGestures(
                                                onTap = {
                                                    if (beat != null && isCurrent) {
                                                        onEditBeat(beat)
                                                    } else {
                                                        onSelectFrame(f)
                                                    }
                                                },
                                                onLongPress = {
                                                    if (beat != null) onEditBeat(beat)
                                                    else onCreateBeatAt(f, layer.id)
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Vertical cell divider
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(1.dp)
                                            .fillMaxHeight()
                                            .background(StudioOutlineSubtle)
                                    )
                                    // Bottom row divider
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(StudioOutlineSubtle)
                                    )
                                    if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(1.dp)
                                                .background(Color.Transparent)
                                        )
                                    }
                                    if (beat != null && bt != null) {
                                        val pColor = principleColor(AnimationPrinciple.fromDisplayName(beat.principle))
                                        Surface(
                                            color = pColor.copy(alpha = 0.24f),
                                            border = BorderStroke(1.dp, if (isCurrent) MintEmerald else pColor),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = bt.badgeLetter,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = pColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditKeyframeDialog(
    keyframe: TimelineKeyframe,
    onDismiss: () -> Unit,
    onSave: (AnimationPrinciple, BeatType, String) -> Unit,
    onDelete: () -> Unit
) {
    var selectedPrinciple by remember(keyframe.id) {
        mutableStateOf(AnimationPrinciple.fromDisplayName(keyframe.principle))
    }
    var selectedBeatType by remember(keyframe.id) {
        mutableStateOf(BeatType.fromWire(keyframe.beatType))
    }
    var actionNote by remember(keyframe.id) { mutableStateOf(keyframe.actionNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Frame ${keyframe.frame}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Beat Type", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BeatType.entries.forEach { bt ->
                        FilterChip(
                            selected = selectedBeatType == bt,
                            onClick = { selectedBeatType = bt },
                            label = { Text(bt.label) }
                        )
                    }
                }
                Text("Animation Principle", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AnimationPrinciple.entries) { p ->
                        FilterChip(
                            selected = selectedPrinciple == p,
                            onClick = { selectedPrinciple = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = actionNote,
                    onValueChange = { actionNote = it },
                    label = { Text("Action Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedPrinciple, selectedBeatType, actionNote) },
                colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = RoseError) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
