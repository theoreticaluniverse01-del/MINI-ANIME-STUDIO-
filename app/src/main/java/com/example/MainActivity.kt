package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.GeminiDirectorService
import com.example.data.firebase.StudioRepository
import com.example.security.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.StudioBadge
import com.example.ui.screens.AiDirectorScreen
import com.example.ui.screens.AnimationStageScreen
import com.example.ui.screens.CharacterLibraryScreen
import com.example.ui.screens.SceneStoryboardScreen
import com.example.ui.screens.StudioProjectsScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MiniAnimeStudioTheme
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.DataUiState
import com.example.ui.viewmodel.StudioTab
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MiniAnimeStudioTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            StudioWorkspaceShell(
                currentUserId = uid,
                userDisplayName = user.displayName ?: user.email ?: "Studio Creator"
            )
        }
    }
}

@Composable
private fun StudioWorkspaceShell(
    currentUserId: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StudioViewModel(
                    repository = StudioRepository(db),
                    aiService = GeminiDirectorService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val charactersState by viewModel.charactersState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val shotsState by viewModel.shotsState.collectAsStateWithLifecycle()
    val keyframesState by viewModel.keyframesState.collectAsStateWithLifecycle()

    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val selectedSceneId by viewModel.selectedSceneId.collectAsStateWithLifecycle()
    val selectedCharacterId by viewModel.selectedCharacterId.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val currentFrame by viewModel.currentFrame.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val activePrinciple by viewModel.activePrinciple.collectAsStateWithLifecycle()
    val viewAngle by viewModel.viewAngle.collectAsStateWithLifecycle()
    val onionPrev by viewModel.onionPrev.collectAsStateWithLifecycle()
    val onionNext by viewModel.onionNext.collectAsStateWithLifecycle()
    val showReferenceOverlay by viewModel.showReferenceOverlay.collectAsStateWithLifecycle()
    val layers by viewModel.layers.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val busy by viewModel.busyAction.collectAsStateWithLifecycle()
    val aiPlanState by viewModel.aiPlanState.collectAsStateWithLifecycle()
    val aiChatState by viewModel.aiChatState.collectAsStateWithLifecycle()

    val projects = (projectsState as? DataUiState.Success)?.data.orEmpty()
    val activeProject = remember(projects, selectedProjectId) {
        viewModel.ensureActiveProject(projects)
    }
    val characters = (charactersState as? DataUiState.Success)?.data.orEmpty()
    val activeCharacter = remember(characters, selectedCharacterId) {
        characters.firstOrNull { it.id == selectedCharacterId } ?: characters.firstOrNull()
    }
    val scenes = (scenesState as? DataUiState.Success)?.data.orEmpty()
    val shots = (shotsState as? DataUiState.Success)?.data.orEmpty()
    val keyframes = (keyframesState as? DataUiState.Success)?.data.orEmpty()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    var projectMenuExpanded by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = StudioVoid,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                Surface(
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "MINI ANIME STUDIO",
                                style = MaterialTheme.typography.titleSmall,
                                color = MintEmerald,
                                fontWeight = FontWeight.Bold
                            )
                            Box {
                                Surface(
                                    onClick = { projectMenuExpanded = true },
                                    color = StudioPanel,
                                    border = BorderStroke(1.dp, StudioOutline),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("project_selector_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = activeProject?.name ?: "No Project",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (activeProject != null) {
                                            StudioBadge("${activeProject.fps}fps", ElectricCyan)
                                        }
                                    }
                                }
                                DropdownMenu(
                                    expanded = projectMenuExpanded,
                                    onDismissRequest = { projectMenuExpanded = false }
                                ) {
                                    projects.forEach { p ->
                                        DropdownMenuItem(
                                            text = { Text(p.name) },
                                            onClick = {
                                                viewModel.selectProject(p.id)
                                                projectMenuExpanded = false
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Manage Projects...") },
                                        onClick = {
                                            projectMenuExpanded = false
                                            viewModel.selectTab(StudioTab.STUDIO)
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = userDisplayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1
                            )
                            IconButton(
                                onClick = {
                                    viewModel.stopPlayback()
                                    signOut(credentialManager, scope)
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = "Sign Out",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MintEmerald,
                                    selectedTextColor = MintEmerald,
                                    indicatorColor = MintEmerald.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.size(12.dp))
                        StudioTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MintEmerald,
                                    selectedTextColor = MintEmerald,
                                    indicatorColor = MintEmerald.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        StudioTab.STAGE -> AnimationStageScreen(
                            project = activeProject,
                            activeCharacter = activeCharacter,
                            keyframes = keyframes,
                            layers = layers,
                            currentFrame = currentFrame,
                            isPlaying = isPlaying,
                            activePrinciple = activePrinciple,
                            viewAngle = viewAngle,
                            onionPrev = onionPrev,
                            onionNext = onionNext,
                            showReferenceOverlay = showReferenceOverlay,
                            onFrameChange = { f ->
                                viewModel.setFrame(f, activeProject?.totalFrames?.toInt() ?: 48)
                            },
                            onTogglePlay = {
                                viewModel.togglePlay(
                                    fps = activeProject?.fps?.toInt() ?: 24,
                                    totalFrames = activeProject?.totalFrames?.toInt() ?: 48
                                )
                            },
                            onSelectPrinciple = viewModel::setActivePrinciple,
                            onSelectViewAngle = viewModel::setViewAngle,
                            onToggleOnionPrev = viewModel::toggleOnionPrev,
                            onToggleOnionNext = viewModel::toggleOnionNext,
                            onToggleReferenceOverlay = viewModel::toggleReferenceOverlay,
                            onToggleLayer = viewModel::toggleLayerVisibility,
                            onAddKeyAtFrame = viewModel::addOrUpdateKeyframeAtCurrentFrame,
                            onEditKeyframe = viewModel::editKeyframe,
                            onDeleteKeyframe = viewModel::deleteKeyframe,
                            onUndo = viewModel::undoTimeline,
                            onClearAll = viewModel::clearAllKeyframes,
                            onGoToProjects = { viewModel.selectTab(StudioTab.STUDIO) }
                        )

                        StudioTab.CHARACTERS -> CharacterLibraryScreen(
                            project = activeProject,
                            charactersState = charactersState,
                            activeCharacterId = activeCharacter?.id,
                            busy = busy,
                            onSelectCharacter = viewModel::selectCharacter,
                            onUploadCharacterSheet = { uri, name, role, notes ->
                                viewModel.uploadCharacterSheet(context, uri, name, role, notes)
                            },
                            onReplaceCharacterImage = { ch, uri ->
                                viewModel.updateCharacterSheetImage(context, ch, uri)
                            },
                            onUpdateCharacter = viewModel::updateCharacterDetails,
                            onDeleteCharacter = viewModel::deleteCharacter,
                            onGoToProjects = { viewModel.selectTab(StudioTab.STUDIO) }
                        )

                        StudioTab.SCENES -> SceneStoryboardScreen(
                            project = activeProject,
                            scenesState = scenesState,
                            shotsState = shotsState,
                            characters = characters,
                            selectedSceneId = selectedSceneId,
                            busy = busy,
                            onSelectScene = viewModel::selectScene,
                            onCreateScene = viewModel::createScene,
                            onSaveScene = viewModel::saveSceneEdits,
                            onDeleteScene = viewModel::deleteScene,
                            onApplyScriptToTimeline = viewModel::applyScriptToTimeline,
                            onAddShot = viewModel::addStoryboardShot,
                            onDeleteShot = viewModel::deleteShot,
                            onJumpToStageFrame = { frame ->
                                viewModel.setFrame(frame, activeProject?.totalFrames?.toInt() ?: 48)
                                viewModel.selectTab(StudioTab.STAGE)
                            },
                            onGoToProjects = { viewModel.selectTab(StudioTab.STUDIO) }
                        )

                        StudioTab.AI_DIRECTOR -> AiDirectorScreen(
                            project = activeProject,
                            scenes = scenes,
                            characters = characters,
                            aiPlanState = aiPlanState,
                            aiChatState = aiChatState,
                            busy = busy,
                            onGenerateScenePlan = viewModel::generateScenePlan,
                            onApplyScenePlan = viewModel::applyGeneratedPlanToProject,
                            onAskDirector = viewModel::askDirectorAssistant,
                            onGoToProjects = { viewModel.selectTab(StudioTab.STUDIO) }
                        )

                        StudioTab.STUDIO -> StudioProjectsScreen(
                            projectsState = projectsState,
                            activeProject = activeProject,
                            characters = characters,
                            scenes = scenes,
                            shots = shots,
                            keyframes = keyframes,
                            busy = busy,
                            onCreateProject = { name, desc, fps, frames, aspect ->
                                viewModel.createProject(name, desc, fps, frames, aspect)
                            },
                            onSelectProject = viewModel::selectProject,
                            onRenameProject = viewModel::renameProject,
                            onDeleteProject = viewModel::deleteProject,
                            onSaveProjectSettings = viewModel::updateProjectSettings,
                            onBuildExportJson = viewModel::buildExportJson,
                            onImportJson = viewModel::importProjectJson,
                            onBuildPngZip = viewModel::buildPngSequenceZip,
                            onOpenStage = { viewModel.selectTab(StudioTab.STAGE) },
                            onNotify = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.STAGE -> if (selected) Icons.Filled.PlayCircle else Icons.Outlined.PlayCircleOutline
    StudioTab.CHARACTERS -> if (selected) Icons.Filled.People else Icons.Outlined.PeopleOutline
    StudioTab.SCENES -> if (selected) Icons.Filled.MovieCreation else Icons.Outlined.MovieCreation
    StudioTab.AI_DIRECTOR -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    StudioTab.STUDIO -> if (selected) Icons.Filled.FolderSpecial else Icons.Outlined.FolderSpecial
}
