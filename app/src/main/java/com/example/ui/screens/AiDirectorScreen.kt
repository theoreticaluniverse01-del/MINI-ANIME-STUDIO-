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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimationPrinciple
import com.example.data.model.GeneratedScenePlan
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.StudioScene
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.components.principleColor
import com.example.ui.theme.AmberExtreme
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AiChatUiState
import com.example.ui.viewmodel.AiPlanUiState

@Composable
fun AiDirectorScreen(
    project: StudioProject?,
    scenes: List<StudioScene>,
    characters: List<StudioCharacter>,
    aiPlanState: AiPlanUiState,
    aiChatState: AiChatUiState,
    busy: Boolean,
    onGenerateScenePlan: (StudioProject, String, List<StudioCharacter>) -> Unit,
    onApplyScenePlan: (StudioProject, GeneratedScenePlan, List<StudioScene>) -> Unit,
    onAskDirector: (StudioProject?, List<StudioScene>, List<StudioCharacter>, String) -> Unit,
    onGoToProjects: () -> Unit
) {
    if (project == null) {
        Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioEmptyState(
                    icon = Icons.Outlined.MovieCreation,
                    title = "No Active Project",
                    subtitle = "Create or select a project to generate structured Gemini scene plans and direction."
                )
                Button(
                    onClick = onGoToProjects,
                    colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid)
                ) { Text("Go to Studio Projects") }
            }
        }
        return
    }

    var sceneBrief by remember(project.id) {
        mutableStateOf(
            scenes.firstOrNull()?.description?.ifBlank { null }
                ?: "Rainy neon rooftop duel: hero coils low in anticipation, leaps across a gap with dynamic arc, lands with heavy squash, and cape/hair settles."
        )
    }
    var directorQuestion by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Honest Scope Notice
        item {
            Surface(
                color = ElectricCyan.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Powered by Firebase AI Logic (Gemini). Generates structured anime scene breakdowns, shot framing, and keyframe timing plans securely—no client API key exposed, and no AI video rendering claimed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Structured Scene Plan Generator
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp)) {
                StudioSectionCard(
                    title = "Structured Scene Plan Generator (Gemini)",
                    trailing = {
                        StudioBadge("${project.totalFrames}f @ ${project.fps}fps", MintEmerald)
                    }
                ) {
                    OutlinedTextField(
                        value = sceneBrief,
                        onValueChange = { sceneBrief = it },
                        label = { Text("Scene Description / Director Brief") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("ai_scene_brief_input")
                    )

                    if (characters.isNotEmpty()) {
                        Text(
                            text = "Active Cast: ${characters.joinToString { it.name }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    Button(
                        onClick = { onGenerateScenePlan(project, sceneBrief, characters) },
                        enabled = aiPlanState !is AiPlanUiState.Generating && sceneBrief.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = MintEmerald, contentColor = StudioVoid),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_ai_scene_plan_button")
                    ) {
                        if (aiPlanState is AiPlanUiState.Generating) {
                            CircularProgressIndicator(color = StudioVoid, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(8.dp))
                            Text("Generating Structured Scene Plan...")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Generate Scene Plan with Gemini")
                        }
                    }

                    when (aiPlanState) {
                        is AiPlanUiState.Idle -> {
                            Text(
                                text = "Produces a JSON-validated shot breakdown with animation principles, camera movement, and frame spans ready to import into your Storyboard & Dope Sheet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        is AiPlanUiState.Generating -> {
                            Text(
                                text = "Streaming structured JSON schema from Gemini...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MintEmerald
                            )
                        }
                        is AiPlanUiState.Error -> {
                            Surface(
                                color = RoseError.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, RoseError.copy(alpha = 0.5f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiPlanState.message,
                                    color = RoseError,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is AiPlanUiState.Ready -> {
                            val plan = aiPlanState.plan
                            Surface(
                                color = StudioPanelElevated,
                                border = BorderStroke(1.dp, MintEmerald.copy(alpha = 0.5f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(plan.sceneTitle, style = MaterialTheme.typography.titleMedium, color = MintEmerald)
                                    Text(plan.logline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Mood: ${plan.visualMood}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    Text("Camera: ${plan.cameraDirection}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)

                                    plan.shots.forEach { shot ->
                                        val pColor = principleColor(AnimationPrinciple.fromDisplayName(shot.principle))
                                        Surface(
                                            color = StudioVoid.copy(alpha = 0.6f),
                                            border = BorderStroke(1.dp, StudioOutline),
                                            shape = MaterialTheme.shapes.extraSmall,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    StudioBadge("S${shot.shotNumber}", ElectricCyan)
                                                    Text(shot.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                                }
                                                Text(shot.actionNote, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    StudioBadge(shot.principle, pColor)
                                                    StudioBadge("F${shot.startFrame} (+${shot.durationFrames}f)", AmberExtreme)
                                                    StudioBadge(shot.cameraMove, TextSecondary)
                                                }
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = { onApplyScenePlan(project, plan, scenes) },
                                        enabled = !busy,
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioVoid),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("apply_ai_plan_button")
                                    ) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Apply Plan to Scene, Storyboard & Timeline")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Director Assistant Streaming Panel
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp)) {
                StudioSectionCard(title = "Animation Director Notes & Q&A") {
                    OutlinedTextField(
                        value = directorQuestion,
                        onValueChange = { directorQuestion = it },
                        label = { Text("Ask about timing (1s/2s), sakuga smears, camera angles, or blocking...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("ai_director_question_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                directorQuestion = "How should I time the anticipation and impact frames at ${project.fps} FPS for maximum sakuga weight?"
                                onAskDirector(project, scenes, characters, directorQuestion)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Timing Tip")
                        }
                        Button(
                            onClick = { onAskDirector(project, scenes, characters, directorQuestion) },
                            enabled = aiChatState !is AiChatUiState.Loading && directorQuestion.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioVoid),
                            modifier = Modifier.weight(1f).testTag("ask_director_button")
                        ) {
                            Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Ask Gemini")
                        }
                    }

                    when (aiChatState) {
                        is AiChatUiState.Idle -> {}
                        is AiChatUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Consulting Gemini Director...", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                            }
                        }
                        is AiChatUiState.Streaming -> {
                            Surface(
                                color = StudioPanelElevated,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiChatState.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is AiChatUiState.Success -> {
                            Surface(
                                color = StudioPanelElevated,
                                border = BorderStroke(1.dp, MintEmerald.copy(alpha = 0.4f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiChatState.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is AiChatUiState.Error -> {
                            Surface(
                                color = RoseError.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, RoseError.copy(alpha = 0.5f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiChatState.message,
                                    color = RoseError,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
