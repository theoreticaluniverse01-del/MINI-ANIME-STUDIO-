package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimationPrinciple
import com.example.data.model.StoryboardShot
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.StudioScene
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.principleColor
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataUiState

@Composable
fun SceneStoryboardScreen(
    project: StudioProject?,
    scenesState: DataUiState<List<StudioScene>>,
    shotsState: DataUiState<List<StoryboardShot>>,
    characters: List<StudioCharacter>,
    selectedSceneId: String?,
    busy: Boolean,
    onSelectScene: (String) -> Unit,
    onCreateScene: (title: String, desc: String, script: String, camera: String, lighting: String, duration: Long) -> Unit,
    onSaveScene: (StudioScene, String, String, String, String, String, Long) -> Unit,
    onDeleteScene: (StudioScene) -> Unit,
    onApplyScriptToTimeline: (String, Int) -> Unit,
    onAddShot: (sceneId: String, title: String, action: String, cameraMove: String, principle: AnimationPrinciple, startFrame: Long, duration: Long, characterName: String) -> Unit,
    onDeleteShot: (StoryboardShot) -> Unit,
    onJumpToStageFrame: (Int) -> Unit,
    onGoToProjects: () -> Unit
) {
    if (project == null) {
        Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioEmptyState(
                    icon = Icons.Outlined.MovieCreation,
                    title = "No Active Project",
                    subtitle = "Create or select a project to write scenes, scripts, and storyboard shots."
                )
                Button(
                    onClick = onGoToProjects,
                    colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
                ) { Text("Go to Studio Projects") }
            }
        }
        return
    }

    var showCreateSceneDialog by remember { mutableStateOf(false) }
    var showAddShotDialog by remember { mutableStateOf(false) }

    val scenes = (scenesState as? DataUiState.Success)?.data.orEmpty()
    val activeScene = remember(scenes, selectedSceneId) {
        scenes.firstOrNull { it.id == selectedSceneId } ?: scenes.firstOrNull()
    }
    val shots = (shotsState as? DataUiState.Success)?.data.orEmpty()
        .filter { activeScene != null && it.sceneId == activeScene.id }

    var title by remember(activeScene?.id, activeScene?.title) { mutableStateOf(activeScene?.title.orEmpty()) }
    var description by remember(activeScene?.id, activeScene?.description) { mutableStateOf(activeScene?.description.orEmpty()) }
    var scriptText by remember(activeScene?.id, activeScene?.scriptText) { mutableStateOf(activeScene?.scriptText.orEmpty()) }
    var cameraPreset by remember(activeScene?.id, activeScene?.cameraPreset) { mutableStateOf(activeScene?.cameraPreset ?: "Dynamic Low Angle") }
    var lightingMood by remember(activeScene?.id, activeScene?.lightingMood) { mutableStateOf(activeScene?.lightingMood ?: "Cinematic Rim Light") }
    var durationStr by remember(activeScene?.id, activeScene?.durationFrames) { mutableStateOf((activeScene?.durationFrames ?: project.totalFrames).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Scene Selector Strip
        item {
            Column(modifier = Modifier.widthIn(max = 880.dp)) {
                StudioSectionCard(
                    title = "Scenes in ${project.name}",
                    trailing = {
                        Button(
                            onClick = { showCreateSceneDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid),
                            modifier = Modifier.testTag("new_scene_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("New Scene")
                        }
                    }
                ) {
                    when (scenesState) {
                        is DataUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = MintEmerald, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Loading scenes...", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is DataUiState.Error -> {
                            Text(scenesState.message, color = RoseError, style = MaterialTheme.typography.bodySmall)
                        }
                        is DataUiState.Success -> {
                            if (scenes.isEmpty()) {
                                StudioEmptyState(
                                    icon = Icons.Outlined.MovieCreation,
                                    title = "No Scenes Yet",
                                    subtitle = "Create a scene to write scripts, tag animation principles, and build your storyboard."
                                )
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(scenes, key = { it.id }) { scene ->
                                        val selected = scene.id == activeScene?.id
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectScene(scene.id) },
                                            label = { Text(scene.title) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MintEmerald.copy(alpha = 0.2f),
                                                selectedLabelColor = MintEmerald
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeScene != null) {
            // Scene & Script Editor
            item {
                Column(modifier = Modifier.widthIn(max = 880.dp)) {
                    StudioSectionCard(
                        title = "Scene & Script Editor",
                        trailing = {
                            IconButton(onClick = { onDeleteScene(activeScene) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Scene", tint = RoseError)
                            }
                        }
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Scene Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("scene_title_input")
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Scene Description & Dramatic Intent") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth().testTag("scene_description_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = cameraPreset,
                                onValueChange = { cameraPreset = it },
                                label = { Text("Camera Setup") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = lightingMood,
                                onValueChange = { lightingMood = it },
                                label = { Text("Lighting / Mood") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = durationStr,
                                onValueChange = { durationStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Frames") },
                                singleLine = true,
                                modifier = Modifier.widthIn(min = 84.dp, max = 100.dp)
                            )
                        }

                        Text("Insert Animation Cue Tags", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AnimationPrinciple.entries) { p ->
                                val color = principleColor(p)
                                Surface(
                                    onClick = {
                                        val prefix = if (scriptText.isBlank() || scriptText.endsWith(" ") || scriptText.endsWith("\n")) "" else " "
                                        scriptText += "$prefix[${p.tagAlias}] "
                                    },
                                    color = color.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = "[${p.tagAlias}]",
                                        color = color,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = scriptText,
                            onValueChange = { scriptText = it },
                            label = { Text("Action Script (supports [ANTIC], [SQUASH], [FOLLOW], [ARC], [TIMING], [EXAG])") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth().testTag("scene_script_input")
                        )

                        if (activeScene.aiPlanSummary.isNotBlank()) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("GEMINI DIRECTOR SUMMARY", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                    Spacer(Modifier.height(2.dp))
                                    Text(activeScene.aiPlanSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onSaveScene(
                                        activeScene,
                                        title,
                                        description,
                                        scriptText,
                                        cameraPreset,
                                        lightingMood,
                                        (durationStr.toLongOrNull() ?: project.totalFrames).coerceIn(4L, 300L)
                                    )
                                },
                                enabled = !busy && title.isNotBlank(),
                                modifier = Modifier.weight(1f).testTag("save_scene_button")
                            ) {
                                Text("Save Scene")
                            }

                            Button(
                                onClick = {
                                    onSaveScene(
                                        activeScene,
                                        title,
                                        description,
                                        scriptText,
                                        cameraPreset,
                                        lightingMood,
                                        (durationStr.toLongOrNull() ?: project.totalFrames).coerceIn(4L, 300L)
                                    )
                                    onApplyScriptToTimeline(scriptText, project.totalFrames.toInt())
                                },
                                enabled = !busy && scriptText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid),
                                modifier = Modifier.weight(1f).testTag("generate_xsheet_from_script_button")
                            ) {
                                Icon(Icons.Outlined.Timeline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Generate X-Sheet")
                            }
                        }
                    }
                }
            }

            // Storyboard Workspace
            item {
                Column(modifier = Modifier.widthIn(max = 880.dp)) {
                    StudioSectionCard(
                        title = "Storyboard Workspace (${shots.size} Shots)",
                        trailing = {
                            Button(
                                onClick = { showAddShotDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioVoid),
                                modifier = Modifier.testTag("add_storyboard_shot_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Add Shot")
                            }
                        }
                    ) {
                        if (shots.isEmpty()) {
                            StudioEmptyState(
                                icon = Icons.Outlined.MovieCreation,
                                title = "No Storyboard Shots Yet",
                                subtitle = "Add storyboard shots manually or generate a structured scene plan in the AI Director tab."
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                shots.forEach { shot ->
                                    val prin = AnimationPrinciple.fromDisplayName(shot.principle)
                                    val pColor = principleColor(prin)
                                    Surface(
                                        color = StudioPanelElevated,
                                        border = BorderStroke(1.dp, StudioOutline),
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    StudioBadge("SHOT ${shot.shotNumber}", ElectricCyan)
                                                    Text(
                                                        text = shot.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                Row {
                                                    IconButton(onClick = { onJumpToStageFrame(shot.startFrame.toInt()) }) {
                                                        Icon(Icons.Outlined.PlayCircleOutline, contentDescription = "Preview Shot on Stage", tint = MintEmerald)
                                                    }
                                                    IconButton(onClick = { onDeleteShot(shot) }) {
                                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Shot", tint = RoseError)
                                                    }
                                                }
                                            }
                                            if (shot.actionNote.isNotBlank()) {
                                                Text(shot.actionNote, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                StudioBadge(shot.principle, pColor)
                                                StudioBadge("F${shot.startFrame} (+${shot.durationFrames}f)", MintEmerald)
                                                if (shot.cameraMove.isNotBlank()) {
                                                    StudioBadge(shot.cameraMove, TextSecondary)
                                                }
                                                if (shot.characterName.isNotBlank()) {
                                                    StudioBadge(shot.characterName, TextSecondary)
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
    }

    if (showCreateSceneDialog) {
        CreateSceneDialog(
            defaultFrames = project.totalFrames,
            onDismiss = { showCreateSceneDialog = false },
            onCreate = { t, d, s, cam, light, dur ->
                showCreateSceneDialog = false
                onCreateScene(t, d, s, cam, light, dur)
            }
        )
    }

    if (showAddShotDialog && activeScene != null) {
        AddShotDialog(
            characters = characters,
            maxFrame = project.totalFrames.toInt(),
            onDismiss = { showAddShotDialog = false },
            onAdd = { t, a, cam, prin, startF, durF, charName ->
                showAddShotDialog = false
                onAddShot(activeScene.id, t, a, cam, prin, startF, durF, charName)
            }
        )
    }
}

@Composable
private fun CreateSceneDialog(
    defaultFrames: Long,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var script by remember { mutableStateOf("[ANTIC] Character prepares; [ARCS] sweeps forward; [SQUASH] lands.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Scene") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Scene Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Scene Description") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = script, onValueChange = { script = it }, label = { Text("Initial Script") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, desc, script, "Dynamic Low Angle", "Cinematic Rim Light", defaultFrames) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
            ) { Text("Create Scene") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddShotDialog(
    characters: List<StudioCharacter>,
    maxFrame: Int,
    onDismiss: () -> Unit,
    onAdd: (String, String, String, AnimationPrinciple, Long, Long, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var action by remember { mutableStateOf("") }
    var cameraMove by remember { mutableStateOf("Push-In") }
    var principle by remember { mutableStateOf(AnimationPrinciple.ANTICIPATION) }
    var startFrame by remember { mutableStateOf("1") }
    var duration by remember { mutableStateOf("16") }
    var characterName by remember { mutableStateOf(characters.firstOrNull()?.name.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Storyboard Shot") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Shot Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = action, onValueChange = { action = it }, label = { Text("Action / Blocking Note") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cameraMove, onValueChange = { cameraMove = it }, label = { Text("Camera") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = characterName, onValueChange = { characterName = it }, label = { Text("Character") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startFrame, onValueChange = { startFrame = it.filter { c -> c.isDigit() } }, label = { Text("Start F") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = duration, onValueChange = { duration = it.filter { c -> c.isDigit() } }, label = { Text("Len F") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AnimationPrinciple.entries) { p ->
                        FilterChip(selected = p == principle, onClick = { principle = p }, label = { Text(p.displayName) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sf = (startFrame.toLongOrNull() ?: 1L).coerceIn(1L, maxFrame.toLong())
                    val df = (duration.toLongOrNull() ?: 16L).coerceIn(1L, maxFrame.toLong())
                    onAdd(title, action, cameraMove, principle, sf, df, characterName)
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
            ) { Text("Add Shot") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
