package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.GeminiDirectorService
import com.example.data.firebase.StudioRepository
import com.example.data.model.AnimationPrinciple
import com.example.data.model.BeatType
import com.example.data.model.GeneratedScenePlan
import com.example.data.model.RigLayer
import com.example.data.model.StoryboardShot
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.StudioScene
import com.example.data.model.TimelineKeyframe
import com.example.data.model.ViewAngle
import com.example.engine.ImageSheetProcessor
import com.example.engine.RigRenderer
import com.example.engine.ScriptBeatParser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AiPlanUiState {
    data object Idle : AiPlanUiState
    data object Generating : AiPlanUiState
    data class Ready(val plan: GeneratedScenePlan) : AiPlanUiState
    data class Error(val message: String) : AiPlanUiState
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data object Loading : AiChatUiState
    data class Streaming(val text: String) : AiChatUiState
    data class Success(val text: String) : AiChatUiState
    data class Error(val message: String) : AiChatUiState
}

enum class StudioTab(val label: String) {
    STAGE("Stage"),
    CHARACTERS("Characters"),
    SCENES("Scenes"),
    AI_DIRECTOR("AI Director"),
    STUDIO("Studio")
}

class StudioViewModel(
    private val repository: StudioRepository,
    private val aiService: GeminiDirectorService,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "StudioViewModel"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _selectedSceneId = MutableStateFlow<String?>(null)
    val selectedSceneId: StateFlow<String?> = _selectedSceneId.asStateFlow()

    private val _selectedCharacterId = MutableStateFlow<String?>(null)
    val selectedCharacterId: StateFlow<String?> = _selectedCharacterId.asStateFlow()

    private val _activeTab = MutableStateFlow(StudioTab.STUDIO)
    val activeTab: StateFlow<StudioTab> = _activeTab.asStateFlow()

    // Stage & Timeline Controls
    private val _currentFrame = MutableStateFlow(1)
    val currentFrame: StateFlow<Int> = _currentFrame.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activePrinciple = MutableStateFlow(AnimationPrinciple.ANTICIPATION)
    val activePrinciple: StateFlow<AnimationPrinciple> = _activePrinciple.asStateFlow()

    private val _viewAngle = MutableStateFlow(ViewAngle.THREE_QUARTER)
    val viewAngle: StateFlow<ViewAngle> = _viewAngle.asStateFlow()

    private val _onionPrev = MutableStateFlow(true)
    val onionPrev: StateFlow<Boolean> = _onionPrev.asStateFlow()

    private val _onionNext = MutableStateFlow(true)
    val onionNext: StateFlow<Boolean> = _onionNext.asStateFlow()

    private val _showReferenceOverlay = MutableStateFlow(true)
    val showReferenceOverlay: StateFlow<Boolean> = _showReferenceOverlay.asStateFlow()

    private val _layers = MutableStateFlow(RigRenderer.defaultLayers(emptyList()))
    val layers: StateFlow<List<RigLayer>> = _layers.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _busyAction = MutableStateFlow(false)
    val busyAction: StateFlow<Boolean> = _busyAction.asStateFlow()

    private val _aiPlanState = MutableStateFlow<AiPlanUiState>(AiPlanUiState.Idle)
    val aiPlanState: StateFlow<AiPlanUiState> = _aiPlanState.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    private val undoStack = ArrayDeque<List<TimelineKeyframe>>()
    private var playJob: Job? = null

    private fun <T> Flow<List<T>>.asDataUiState(label: String): StateFlow<DataUiState<List<T>>> =
        this.map<List<T>, DataUiState<List<T>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(DataUiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataUiState.Loading
            )

    val projectsState: StateFlow<DataUiState<List<StudioProject>>> =
        repository.observeProjects(currentUserId).asDataUiState("projects")

    @Suppress("OPT_IN_USAGE")
    val charactersState: StateFlow<DataUiState<List<StudioCharacter>>> =
        _selectedProjectId.flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeCharacters(currentUserId, pid)
        }.asDataUiState("characters")

    @Suppress("OPT_IN_USAGE")
    val scenesState: StateFlow<DataUiState<List<StudioScene>>> =
        _selectedProjectId.flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeScenes(currentUserId, pid)
        }.asDataUiState("scenes")

    @Suppress("OPT_IN_USAGE")
    val shotsState: StateFlow<DataUiState<List<StoryboardShot>>> =
        _selectedProjectId.flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeShots(currentUserId, pid)
        }.asDataUiState("storyboard shots")

    @Suppress("OPT_IN_USAGE")
    val keyframesState: StateFlow<DataUiState<List<TimelineKeyframe>>> =
        _selectedProjectId.flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeKeyframes(currentUserId, pid)
        }.asDataUiState("timeline keyframes")

    fun selectTab(tab: StudioTab) {
        _activeTab.value = tab
    }

    fun selectProject(projectId: String) {
        if (_selectedProjectId.value != projectId) {
            stopPlayback()
            _selectedProjectId.value = projectId
            _selectedSceneId.value = null
            _selectedCharacterId.value = null
            _currentFrame.value = 1
            undoStack.clear()
        }
    }

    fun ensureActiveProject(projects: List<StudioProject>): StudioProject? {
        val current = _selectedProjectId.value?.let { id -> projects.firstOrNull { it.id == id } }
        if (current != null) return current
        val first = projects.firstOrNull()
        if (first != null) {
            _selectedProjectId.value = first.id
        }
        return first
    }

    fun selectScene(sceneId: String?) {
        _selectedSceneId.value = sceneId
    }

    fun selectCharacter(characterId: String?) {
        _selectedCharacterId.value = characterId
        val chars = (charactersState.value as? DataUiState.Success)?.data.orEmpty()
        val palette = chars.firstOrNull { it.id == characterId }?.paletteHexes.orEmpty()
        _layers.value = RigRenderer.defaultLayers(palette)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun postStatus(msg: String) {
        _statusMessage.value = msg
    }

    // ---- PROJECT CRUD ----

    fun createProject(
        name: String,
        description: String,
        fps: Long,
        totalFrames: Long,
        aspectRatio: String,
        openAfterCreate: Boolean = true
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.createProject(name, description, fps, totalFrames, aspectRatio)
            _busyAction.value = false
            res.onSuccess { newId ->
                _selectedProjectId.value = newId
                // Seed initial starter scene so user can immediately animate or plan
                repository.addScene(
                    projectId = newId,
                    orderIndex = 0L,
                    title = "Scene 01 — Opening Cut",
                    description = description.ifBlank { "Establish hero silhouette and primary action beat." },
                    scriptText = "[ANTIC] Hero coils low; [ARCS] leaps across frame; [SQUASH] lands heavy; [FOLLOW] hair settles.",
                    cameraPreset = "Dynamic Low Angle",
                    lightingMood = "Neon Rim Light",
                    durationFrames = totalFrames.coerceIn(12L, 300L)
                )
                if (openAfterCreate) {
                    _activeTab.value = StudioTab.STAGE
                }
                postStatus("Created project \"$name\"")
            }.onFailure { err ->
                postStatus(err.localizedMessage ?: "Failed to create project")
            }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.renameProject(projectId, newName)
            _busyAction.value = false
            res.onSuccess { postStatus("Renamed project to \"$newName\"") }
                .onFailure { postStatus(it.localizedMessage ?: "Failed to rename project") }
        }
    }

    fun updateProjectSettings(
        projectId: String,
        name: String,
        description: String,
        fps: Long,
        totalFrames: Long,
        aspectRatio: String
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.updateProjectSettings(projectId, name, description, fps, totalFrames, aspectRatio)
            _busyAction.value = false
            res.onSuccess {
                _currentFrame.value = _currentFrame.value.coerceAtMost(totalFrames.toInt())
                postStatus("Project settings saved")
            }.onFailure {
                postStatus(it.localizedMessage ?: "Failed to save settings")
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            stopPlayback()
            _busyAction.value = true
            val res = repository.deleteProject(projectId)
            _busyAction.value = false
            res.onSuccess {
                if (_selectedProjectId.value == projectId) {
                    _selectedProjectId.value = null
                    _selectedSceneId.value = null
                    _selectedCharacterId.value = null
                }
                postStatus("Project deleted")
            }.onFailure {
                postStatus(it.localizedMessage ?: "Failed to delete project")
            }
        }
    }

    // ---- CHARACTER SHEET UPLOAD & CRUD ----

    fun uploadCharacterSheet(
        context: Context,
        uri: Uri,
        name: String,
        role: String,
        notes: String
    ) {
        val projectId = _selectedProjectId.value ?: run {
            postStatus("Select or create a project first.")
            return
        }
        viewModelScope.launch {
            _busyAction.value = true
            val processed = ImageSheetProcessor.processPickedImage(context, uri)
            processed.onSuccess { sheet ->
                val res = repository.addCharacter(
                    projectId = projectId,
                    name = name,
                    role = role,
                    notes = notes,
                    localImagePath = sheet.localImagePath,
                    thumbnailBase64 = sheet.thumbnailBase64,
                    paletteHexes = sheet.paletteHexes
                )
                res.onSuccess { newCharId ->
                    _selectedCharacterId.value = newCharId
                    _layers.value = RigRenderer.defaultLayers(sheet.paletteHexes)
                    postStatus("Uploaded character sheet \"$name\" (${sheet.paletteHexes.size} colors extracted)")
                }.onFailure { err ->
                    postStatus(err.localizedMessage ?: "Failed to save character")
                }
            }.onFailure { err ->
                postStatus(err.localizedMessage ?: "Failed to process image")
            }
            _busyAction.value = false
        }
    }

    fun updateCharacterSheetImage(
        context: Context,
        character: StudioCharacter,
        uri: Uri
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val processed = ImageSheetProcessor.processPickedImage(context, uri)
            processed.onSuccess { sheet ->
                val res = repository.updateCharacter(
                    projectId = character.projectId,
                    characterId = character.id,
                    name = character.name,
                    role = character.role,
                    notes = character.notes,
                    localImagePath = sheet.localImagePath,
                    thumbnailBase64 = sheet.thumbnailBase64,
                    paletteHexes = sheet.paletteHexes
                )
                res.onSuccess {
                    if (_selectedCharacterId.value == character.id) {
                        _layers.value = RigRenderer.defaultLayers(sheet.paletteHexes)
                    }
                    postStatus("Updated reference sheet for ${character.name}")
                }.onFailure { err ->
                    postStatus(err.localizedMessage ?: "Failed to update character sheet")
                }
            }.onFailure { err ->
                postStatus(err.localizedMessage ?: "Failed to process image")
            }
            _busyAction.value = false
        }
    }

    fun updateCharacterDetails(
        character: StudioCharacter,
        name: String,
        role: String,
        notes: String
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.updateCharacter(
                projectId = character.projectId,
                characterId = character.id,
                name = name,
                role = role,
                notes = notes,
                localImagePath = character.localImagePath,
                thumbnailBase64 = character.thumbnailBase64,
                paletteHexes = character.paletteHexes
            )
            _busyAction.value = false
            res.onSuccess { postStatus("Updated ${name.trim()}") }
                .onFailure { postStatus(it.localizedMessage ?: "Failed to update character") }
        }
    }

    fun deleteCharacter(character: StudioCharacter) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.deleteCharacter(character.projectId, character.id)
            _busyAction.value = false
            res.onSuccess {
                if (_selectedCharacterId.value == character.id) _selectedCharacterId.value = null
                postStatus("Removed character ${character.name}")
            }.onFailure {
                postStatus(it.localizedMessage ?: "Failed to remove character")
            }
        }
    }

    // ---- SCENES & STORYBOARD ----

    fun createScene(
        title: String,
        description: String,
        scriptText: String,
        cameraPreset: String,
        lightingMood: String,
        durationFrames: Long
    ) {
        val projectId = _selectedProjectId.value ?: run {
            postStatus("Select or create a project first.")
            return
        }
        val existingCount = (scenesState.value as? DataUiState.Success)?.data?.size ?: 0
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.addScene(
                projectId = projectId,
                orderIndex = existingCount.toLong(),
                title = title,
                description = description,
                scriptText = scriptText,
                cameraPreset = cameraPreset,
                lightingMood = lightingMood,
                durationFrames = durationFrames
            )
            _busyAction.value = false
            res.onSuccess { sid ->
                _selectedSceneId.value = sid
                postStatus("Added scene \"$title\"")
            }.onFailure {
                postStatus(it.localizedMessage ?: "Failed to create scene")
            }
        }
    }

    fun saveSceneEdits(
        scene: StudioScene,
        title: String,
        description: String,
        scriptText: String,
        cameraPreset: String,
        lightingMood: String,
        durationFrames: Long
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.updateScene(
                projectId = scene.projectId,
                sceneId = scene.id,
                title = title,
                description = description,
                scriptText = scriptText,
                cameraPreset = cameraPreset,
                lightingMood = lightingMood,
                durationFrames = durationFrames,
                aiPlanSummary = scene.aiPlanSummary
            )
            _busyAction.value = false
            res.onSuccess { postStatus("Scene saved") }
                .onFailure { postStatus(it.localizedMessage ?: "Failed to save scene") }
        }
    }

    fun deleteScene(scene: StudioScene) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.deleteScene(scene.projectId, scene.id)
            _busyAction.value = false
            res.onSuccess {
                if (_selectedSceneId.value == scene.id) _selectedSceneId.value = null
                postStatus("Deleted scene \"${scene.title}\"")
            }.onFailure {
                postStatus(it.localizedMessage ?: "Failed to delete scene")
            }
        }
    }

    fun applyScriptToTimeline(scriptText: String, totalFrames: Int) {
        val projectId = _selectedProjectId.value ?: return
        val beats = ScriptBeatParser.parseScriptToBeats(scriptText, totalFrames)
        if (beats.isEmpty()) {
            postStatus("Add script text or [ANTIC]/[SQUASH]/[FOLLOW] tags first.")
            return
        }
        val currentKeyframes = (keyframesState.value as? DataUiState.Success)?.data.orEmpty()
        pushUndo(currentKeyframes)

        val newKeyframes = ScriptBeatParser.toKeyframes(
            beats = beats,
            userId = currentUserId,
            projectId = projectId,
            viewAngle = _viewAngle.value
        )
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.replaceProjectKeyframes(projectId, newKeyframes)
            _busyAction.value = false
            res.onSuccess {
                postStatus("Generated ${newKeyframes.size} dope-sheet beats from script")
                _activeTab.value = StudioTab.STAGE
            }.onFailure {
                postStatus(it.localizedMessage ?: "Failed to apply script beats")
            }
        }
    }

    fun addStoryboardShot(
        sceneId: String,
        title: String,
        actionNote: String,
        cameraMove: String,
        principle: AnimationPrinciple,
        startFrame: Long,
        durationFrames: Long,
        characterName: String
    ) {
        val projectId = _selectedProjectId.value ?: return
        val existing = (shotsState.value as? DataUiState.Success)?.data
            ?.filter { it.sceneId == sceneId }
            .orEmpty()
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.addShot(
                StoryboardShot(
                    userId = currentUserId,
                    projectId = projectId,
                    sceneId = sceneId,
                    shotNumber = (existing.size + 1).toLong(),
                    title = title,
                    actionNote = actionNote,
                    cameraMove = cameraMove,
                    principle = principle.displayName,
                    startFrame = startFrame,
                    durationFrames = durationFrames,
                    characterName = characterName
                )
            )
            _busyAction.value = false
            res.onSuccess { postStatus("Added storyboard shot") }
                .onFailure { postStatus(it.localizedMessage ?: "Failed to add shot") }
        }
    }

    fun deleteShot(shot: StoryboardShot) {
        viewModelScope.launch {
            val res = repository.deleteShot(shot.projectId, shot.id)
            res.onFailure { postStatus(it.localizedMessage ?: "Failed to delete shot") }
        }
    }

    // ---- STAGE & TIMELINE / DOPE SHEET ----

    fun setFrame(frame: Int, totalFrames: Int) {
        _currentFrame.value = frame.coerceIn(1, totalFrames.coerceAtLeast(1))
    }

    fun togglePlay(fps: Int, totalFrames: Int) {
        if (_isPlaying.value) {
            stopPlayback()
            return
        }
        val safeFps = fps.coerceIn(12, 30)
        val safeTotal = totalFrames.coerceAtLeast(1)
        _isPlaying.value = true
        playJob = viewModelScope.launch {
            val intervalMs = (1000L / safeFps).coerceAtLeast(16L)
            while (isActive) {
                delay(intervalMs)
                val next = if (_currentFrame.value >= safeTotal) 1 else _currentFrame.value + 1
                _currentFrame.value = next
            }
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        _isPlaying.value = false
    }

    fun setActivePrinciple(principle: AnimationPrinciple) {
        _activePrinciple.value = principle
    }

    fun setViewAngle(angle: ViewAngle) {
        _viewAngle.value = angle
    }

    fun toggleOnionPrev(enabled: Boolean) {
        _onionPrev.value = enabled
    }

    fun toggleOnionNext(enabled: Boolean) {
        _onionNext.value = enabled
    }

    fun toggleReferenceOverlay(enabled: Boolean) {
        _showReferenceOverlay.value = enabled
    }

    fun toggleLayerVisibility(layerId: String) {
        _layers.value = _layers.value.map { layer ->
            if (layer.id == layerId) layer.copy(visible = !layer.visible) else layer
        }
    }

    private fun pushUndo(snapshot: List<TimelineKeyframe>) {
        undoStack.addLast(snapshot)
        if (undoStack.size > 30) undoStack.removeFirst()
    }

    fun addOrUpdateKeyframeAtCurrentFrame(layerId: String = "lyr_body") {
        val projectId = _selectedProjectId.value ?: return
        val frame = _currentFrame.value.toLong()
        val prin = _activePrinciple.value
        val beatType = when (prin) {
            AnimationPrinciple.SQUASH_STRETCH -> BeatType.EXTREME
            AnimationPrinciple.FOLLOW_THROUGH -> BeatType.BREAKDOWN
            else -> BeatType.KEY
        }
        val currentList = (keyframesState.value as? DataUiState.Success)?.data.orEmpty()
        pushUndo(currentList)
        val existing = currentList.firstOrNull { it.frame == frame && it.layerId == layerId }

        viewModelScope.launch {
            val res = repository.upsertKeyframe(
                projectId = projectId,
                existingId = existing?.id,
                frame = frame,
                layerId = layerId,
                beatType = beatType.wireValue,
                principle = prin.displayName,
                actionNote = existing?.actionNote?.ifBlank { "Manual key" } ?: "Manual key",
                viewAngle = _viewAngle.value.wireValue
            )
            res.onFailure { postStatus(it.localizedMessage ?: "Failed to save keyframe") }
        }
    }

    fun editKeyframe(
        keyframe: TimelineKeyframe,
        principle: AnimationPrinciple,
        beatType: BeatType,
        actionNote: String
    ) {
        val projectId = _selectedProjectId.value ?: return
        val currentList = (keyframesState.value as? DataUiState.Success)?.data.orEmpty()
        pushUndo(currentList)

        viewModelScope.launch {
            val res = repository.upsertKeyframe(
                projectId = projectId,
                existingId = keyframe.id,
                frame = keyframe.frame,
                layerId = keyframe.layerId,
                beatType = beatType.wireValue,
                principle = principle.displayName,
                actionNote = actionNote,
                viewAngle = keyframe.viewAngle
            )
            res.onSuccess { postStatus("Updated frame ${keyframe.frame}") }
                .onFailure { postStatus(it.localizedMessage ?: "Failed to update keyframe") }
        }
    }

    fun deleteKeyframe(keyframe: TimelineKeyframe) {
        val currentList = (keyframesState.value as? DataUiState.Success)?.data.orEmpty()
        pushUndo(currentList)
        viewModelScope.launch {
            val res = repository.deleteKeyframe(keyframe.projectId, keyframe.id)
            res.onFailure { postStatus(it.localizedMessage ?: "Failed to delete keyframe") }
        }
    }

    fun clearAllKeyframes() {
        val projectId = _selectedProjectId.value ?: return
        val currentList = (keyframesState.value as? DataUiState.Success)?.data.orEmpty()
        pushUndo(currentList)
        viewModelScope.launch {
            val res = repository.replaceProjectKeyframes(projectId, emptyList())
            res.onSuccess { postStatus("Cleared timeline keyframes (Undo available)") }
                .onFailure { postStatus(it.localizedMessage ?: "Failed to clear keyframes") }
        }
    }

    fun undoTimeline() {
        val projectId = _selectedProjectId.value ?: return
        val previous = undoStack.removeLastOrNull() ?: run {
            postStatus("Nothing to undo")
            return
        }
        viewModelScope.launch {
            val res = repository.replaceProjectKeyframes(projectId, previous)
            res.onSuccess { postStatus("Undid last timeline change") }
                .onFailure { postStatus(it.localizedMessage ?: "Undo failed") }
        }
    }

    // ---- GEMINI AI DIRECTOR ----

    fun generateScenePlan(
        project: StudioProject,
        sceneBrief: String,
        characters: List<StudioCharacter>
    ) {
        viewModelScope.launch {
            _aiPlanState.value = AiPlanUiState.Generating
            val res = aiService.generateStructuredScenePlan(
                projectName = project.name,
                sceneDescription = sceneBrief,
                characterNames = characters.map { it.name },
                targetFrames = project.totalFrames.toInt(),
                targetFps = project.fps.toInt()
            )
            res.onSuccess { plan ->
                _aiPlanState.value = AiPlanUiState.Ready(plan)
            }.onFailure { err ->
                _aiPlanState.value = AiPlanUiState.Error(
                    err.localizedMessage ?: "Gemini scene planning failed."
                )
            }
        }
    }

    fun applyGeneratedPlanToProject(
        project: StudioProject,
        plan: GeneratedScenePlan,
        existingScenes: List<StudioScene>
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val currentList = (keyframesState.value as? DataUiState.Success)?.data.orEmpty()
            pushUndo(currentList)

            // Create or update scene
            val targetScene = _selectedSceneId.value?.let { id -> existingScenes.firstOrNull { it.id == id } }
            val summaryText = "${plan.logline} | Mood: ${plan.visualMood} | Camera: ${plan.cameraDirection}"
            val scriptGenerated = plan.shots.joinToString("\n") { shot ->
                val p = AnimationPrinciple.fromDisplayName(shot.principle)
                "[${p.tagAlias}] (${shot.characterName}) ${shot.title}: ${shot.actionNote}"
            }

            val sceneId = if (targetScene != null) {
                repository.updateScene(
                    projectId = project.id,
                    sceneId = targetScene.id,
                    title = plan.sceneTitle,
                    description = plan.logline,
                    scriptText = scriptGenerated,
                    cameraPreset = plan.cameraDirection.take(60),
                    lightingMood = plan.visualMood.take(80),
                    durationFrames = plan.totalFrames.toLong(),
                    aiPlanSummary = summaryText
                )
                targetScene.id
            } else {
                repository.addScene(
                    projectId = project.id,
                    orderIndex = existingScenes.size.toLong(),
                    title = plan.sceneTitle,
                    description = plan.logline,
                    scriptText = scriptGenerated,
                    cameraPreset = plan.cameraDirection.take(60),
                    lightingMood = plan.visualMood.take(80),
                    durationFrames = plan.totalFrames.toLong(),
                    aiPlanSummary = summaryText
                ).getOrNull().orEmpty()
            }

            if (sceneId.isNotEmpty()) {
                _selectedSceneId.value = sceneId
                val shots = plan.shots.map { s ->
                    StoryboardShot(
                        userId = currentUserId,
                        projectId = project.id,
                        sceneId = sceneId,
                        shotNumber = s.shotNumber.toLong(),
                        title = s.title,
                        actionNote = s.actionNote,
                        cameraMove = s.cameraMove,
                        principle = s.principle,
                        startFrame = s.startFrame.toLong(),
                        durationFrames = s.durationFrames.toLong(),
                        characterName = s.characterName
                    )
                }
                repository.replaceSceneShots(project.id, sceneId, shots)

                val keyframes = plan.shots.map { s ->
                    val prin = AnimationPrinciple.fromDisplayName(s.principle)
                    val beat = when (prin) {
                        AnimationPrinciple.SQUASH_STRETCH -> BeatType.EXTREME
                        AnimationPrinciple.FOLLOW_THROUGH -> BeatType.BREAKDOWN
                        else -> BeatType.KEY
                    }
                    TimelineKeyframe(
                        userId = currentUserId,
                        projectId = project.id,
                        frame = s.startFrame.toLong().coerceIn(1L, project.totalFrames),
                        layerId = if (prin == AnimationPrinciple.FOLLOW_THROUGH) "lyr_hair" else "lyr_body",
                        beatType = beat.wireValue,
                        principle = prin.displayName,
                        actionNote = s.title.take(120),
                        viewAngle = _viewAngle.value.wireValue
                    )
                }
                repository.replaceProjectKeyframes(project.id, keyframes)
            }

            _busyAction.value = false
            postStatus("Applied Gemini scene plan (${plan.shots.size} shots) to storyboard & timeline")
            _activeTab.value = StudioTab.SCENES
        }
    }

    fun askDirectorAssistant(
        project: StudioProject?,
        scenes: List<StudioScene>,
        characters: List<StudioCharacter>,
        question: String
    ) {
        val cleanQ = question.trim()
        if (cleanQ.isEmpty()) return
        val contextSummary = buildString {
            appendLine("Project: ${project?.name ?: "None"} (${project?.fps ?: 24} FPS, ${project?.totalFrames ?: 48} frames)")
            if (characters.isNotEmpty()) {
                appendLine("Characters: ${characters.joinToString { "${it.name} (${it.role})" }}")
            }
            if (scenes.isNotEmpty()) {
                appendLine("Active Scenes: ${scenes.joinToString { it.title }}")
            }
        }
        viewModelScope.launch {
            aiService.streamDirectorAdvice(contextSummary, cleanQ).collect { event ->
                _aiChatState.value = when (event) {
                    is AiStreamEvent.Loading -> AiChatUiState.Loading
                    is AiStreamEvent.Streaming -> AiChatUiState.Streaming(event.text)
                    is AiStreamEvent.Success -> AiChatUiState.Success(event.text)
                    is AiStreamEvent.Error -> AiChatUiState.Error(event.message)
                }
            }
        }
    }

    // ---- EXPORT / IMPORT ----

    fun buildExportJson(
        project: StudioProject,
        characters: List<StudioCharacter>,
        scenes: List<StudioScene>,
        shots: List<StoryboardShot>,
        keyframes: List<TimelineKeyframe>
    ): String = repository.serializeProjectBundle(project, characters, scenes, shots, keyframes)

    fun importProjectJson(jsonString: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.importProjectFromJson(jsonString)
            _busyAction.value = false
            res.onSuccess { pid ->
                _selectedProjectId.value = pid
                postStatus("Imported project backup successfully")
            }.onFailure { err ->
                postStatus(err.localizedMessage ?: "Invalid project JSON file")
            }
        }
    }

    suspend fun buildPngSequenceZip(
        project: StudioProject,
        keyframes: List<TimelineKeyframe>
    ): ByteArray = withContext(Dispatchers.Default) {
        val bodyColor = _layers.value.firstOrNull { it.id == "lyr_body" }?.colorHex ?: "#00E5A0"
        RigRenderer.exportPngSequenceZip(
            totalFrames = project.totalFrames.toInt(),
            keyframes = keyframes,
            layers = _layers.value,
            viewAngle = _viewAngle.value,
            rigColorHex = bodyColor
        )
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
    }
}
