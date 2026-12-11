package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.StoryboardShot
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.StudioScene
import com.example.data.model.TimelineKeyframe
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun projectsRef(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun projectDoc(uid: String, projectId: String) =
        projectsRef(uid).document(projectId)

    private fun <T> observeSubcollection(
        uid: String,
        path: String,
        queryFlow: Flow<List<T>>
    ): Flow<List<T>> = flow {
        require(uid.isNotBlank()) { "Authenticated user ID required." }
        emitAll(
            queryFlow.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // ---- PROJECTS ----

    fun observeProjects(userId: String): Flow<List<StudioProject>> =
        observeSubcollection(
            uid = userId,
            path = "users/$userId/projects",
            queryFlow = projectsRef(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StudioProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
        )

    suspend fun createProject(
        name: String,
        description: String,
        fps: Long = 24L,
        totalFrames: Long = 48L,
        aspectRatio: String = "16:9"
    ): Result<String> {
        val cleanName = name.trim().take(80)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Project name cannot be empty."))
        val safeFps = if (fps in listOf(12L, 24L, 30L)) fps else 24L
        val safeFrames = totalFrames.coerceIn(12L, 300L)
        val safeAspect = if (aspectRatio in listOf("16:9", "1:1", "9:16", "2.39:1")) aspectRatio else "16:9"

        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects"
        return try {
            val uid = requireUserId()
            val ref = projectsRef(uid).document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "description" to description.trim().take(500),
                "fps" to safeFps,
                "totalFrames" to safeFrames,
                "aspectRatio" to safeAspect,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameProject(projectId: String, newName: String): Result<Unit> {
        val cleanName = newName.trim().take(80)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Project name cannot be empty."))
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "name" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectSettings(
        projectId: String,
        name: String,
        description: String,
        fps: Long,
        totalFrames: Long,
        aspectRatio: String
    ): Result<Unit> {
        val cleanName = name.trim().take(80)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Project name cannot be empty."))
        val safeFps = if (fps in listOf(12L, 24L, 30L)) fps else 24L
        val safeFrames = totalFrames.coerceIn(12L, 300L)
        val safeAspect = if (aspectRatio in listOf("16:9", "1:1", "9:16", "2.39:1")) aspectRatio else "16:9"
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(500),
                    "fps" to safeFps,
                    "totalFrames" to safeFrames,
                    "aspectRatio" to safeAspect,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val pRef = projectDoc(uid, projectId)
            docPath = pRef.path
            // Clean up subcollections before deleting parent project
            val subCollections = listOf("characters", "scenes", "shots", "keyframes")
            for (sub in subCollections) {
                val snap = pRef.collection(sub).get().await()
                if (!snap.isEmpty) {
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            pRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- CHARACTERS ----

    fun observeCharacters(userId: String, projectId: String): Flow<List<StudioCharacter>> =
        observeSubcollection(
            uid = userId,
            path = "users/$userId/projects/$projectId/characters",
            queryFlow = projectDoc(userId, projectId).collection("characters")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StudioCharacter::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun addCharacter(
        projectId: String,
        name: String,
        role: String,
        notes: String,
        localImagePath: String,
        thumbnailBase64: String,
        paletteHexes: List<String>
    ): Result<String> {
        val cleanName = name.trim().take(60)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Character name is required."))
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/characters"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("characters").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "name" to cleanName,
                "role" to role.trim().take(40),
                "notes" to notes.trim().take(500),
                "localImagePath" to localImagePath.take(300),
                "thumbnailBase64" to thumbnailBase64.take(150000),
                "paletteHexes" to paletteHexes.take(8),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCharacter(
        projectId: String,
        characterId: String,
        name: String,
        role: String,
        notes: String,
        localImagePath: String,
        thumbnailBase64: String,
        paletteHexes: List<String>
    ): Result<Unit> {
        val cleanName = name.trim().take(60)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Character name is required."))
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/characters/$characterId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("characters").document(characterId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "name" to cleanName,
                    "role" to role.trim().take(40),
                    "notes" to notes.trim().take(500),
                    "localImagePath" to localImagePath.take(300),
                    "thumbnailBase64" to thumbnailBase64.take(150000),
                    "paletteHexes" to paletteHexes.take(8),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCharacter(projectId: String, characterId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/characters/$characterId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("characters").document(characterId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- SCENES ----

    fun observeScenes(userId: String, projectId: String): Flow<List<StudioScene>> =
        observeSubcollection(
            uid = userId,
            path = "users/$userId/projects/$projectId/scenes",
            queryFlow = projectDoc(userId, projectId).collection("scenes")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StudioScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
        )

    suspend fun addScene(
        projectId: String,
        orderIndex: Long,
        title: String,
        description: String,
        scriptText: String,
        cameraPreset: String,
        lightingMood: String,
        durationFrames: Long,
        aiPlanSummary: String = ""
    ): Result<String> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Scene title is required."))
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("scenes").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "orderIndex" to orderIndex.coerceIn(0L, 500L),
                    "title" to cleanTitle,
                    "description" to description.trim().take(2000),
                    "scriptText" to scriptText.trim().take(5000),
                    "cameraPreset" to cameraPreset.trim().take(60),
                    "lightingMood" to lightingMood.trim().take(80),
                    "durationFrames" to durationFrames.coerceIn(4L, 300L),
                    "aiPlanSummary" to aiPlanSummary.trim().take(2000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateScene(
        projectId: String,
        sceneId: String,
        title: String,
        description: String,
        scriptText: String,
        cameraPreset: String,
        lightingMood: String,
        durationFrames: Long,
        aiPlanSummary: String
    ): Result<Unit> {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Scene title is required."))
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("scenes").document(sceneId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to description.trim().take(2000),
                    "scriptText" to scriptText.trim().take(5000),
                    "cameraPreset" to cameraPreset.trim().take(60),
                    "lightingMood" to lightingMood.trim().take(80),
                    "durationFrames" to durationFrames.coerceIn(4L, 300L),
                    "aiPlanSummary" to aiPlanSummary.trim().take(2000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val pRef = projectDoc(uid, projectId)
            val shotsSnap = pRef.collection("shots").whereEqualTo("sceneId", sceneId).get().await()
            if (!shotsSnap.isEmpty) {
                val batch = db.batch()
                shotsSnap.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            val sRef = pRef.collection("scenes").document(sceneId)
            docPath = sRef.path
            sRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- STORYBOARD SHOTS ----

    fun observeShots(userId: String, projectId: String): Flow<List<StoryboardShot>> =
        observeSubcollection(
            uid = userId,
            path = "users/$userId/projects/$projectId/shots",
            queryFlow = projectDoc(userId, projectId).collection("shots")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        StoryboardShot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.startFrame }, { it.shotNumber }))
                }
        )

    suspend fun addShot(shot: StoryboardShot): Result<String> {
        val cleanTitle = shot.title.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Shot title is required."))
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/${shot.projectId}/shots"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, shot.projectId).collection("shots").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to shot.projectId,
                    "sceneId" to shot.sceneId,
                    "shotNumber" to shot.shotNumber.coerceIn(1L, 500L),
                    "title" to cleanTitle,
                    "actionNote" to shot.actionNote.trim().take(500),
                    "cameraMove" to shot.cameraMove.trim().take(60),
                    "principle" to shot.principle,
                    "startFrame" to shot.startFrame.coerceIn(1L, 300L),
                    "durationFrames" to shot.durationFrames.coerceIn(1L, 300L),
                    "characterName" to shot.characterName.trim().take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replaceSceneShots(
        projectId: String,
        sceneId: String,
        newShots: List<StoryboardShot>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/shots"
        return try {
            val uid = requireUserId()
            val shotsCol = projectDoc(uid, projectId).collection("shots")
            val existing = shotsCol.whereEqualTo("sceneId", sceneId).get().await()
            val batch = db.batch()
            existing.documents.forEach { batch.delete(it.reference) }
            newShots.forEach { shot ->
                val ref = shotsCol.document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "sceneId" to sceneId,
                        "shotNumber" to shot.shotNumber.coerceIn(1L, 500L),
                        "title" to shot.title.trim().take(80).ifEmpty { "Shot ${shot.shotNumber}" },
                        "actionNote" to shot.actionNote.trim().take(500),
                        "cameraMove" to shot.cameraMove.trim().take(60),
                        "principle" to shot.principle,
                        "startFrame" to shot.startFrame.coerceIn(1L, 300L),
                        "durationFrames" to shot.durationFrames.coerceIn(1L, 300L),
                        "characterName" to shot.characterName.trim().take(60),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteShot(projectId: String, shotId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/shots/$shotId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("shots").document(shotId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- TIMELINE KEYFRAMES ----

    fun observeKeyframes(userId: String, projectId: String): Flow<List<TimelineKeyframe>> =
        observeSubcollection(
            uid = userId,
            path = "users/$userId/projects/$projectId/keyframes",
            queryFlow = projectDoc(userId, projectId).collection("keyframes")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TimelineKeyframe::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.frame }
                }
        )

    suspend fun upsertKeyframe(
        projectId: String,
        existingId: String?,
        frame: Long,
        layerId: String,
        beatType: String,
        principle: String,
        actionNote: String,
        viewAngle: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/keyframes"
        return try {
            val uid = requireUserId()
            val col = projectDoc(uid, projectId).collection("keyframes")
            val safeFrame = frame.coerceIn(1L, 300L)
            val safeLayer = if (layerId == "lyr_hair") "lyr_hair" else "lyr_body"
            if (!existingId.isNullOrBlank()) {
                val ref = col.document(existingId)
                docPath = ref.path
                ref.update(
                    mapOf(
                        "frame" to safeFrame,
                        "layerId" to safeLayer,
                        "beatType" to beatType,
                        "principle" to principle,
                        "actionNote" to actionNote.trim().take(120),
                        "viewAngle" to viewAngle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val ref = col.document()
                docPath = ref.path
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "frame" to safeFrame,
                        "layerId" to safeLayer,
                        "beatType" to beatType,
                        "principle" to principle,
                        "actionNote" to actionNote.trim().take(120),
                        "viewAngle" to viewAngle,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replaceProjectKeyframes(
        projectId: String,
        keyframes: List<TimelineKeyframe>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/keyframes"
        return try {
            val uid = requireUserId()
            val col = projectDoc(uid, projectId).collection("keyframes")
            val existing = col.get().await()
            val batch = db.batch()
            existing.documents.forEach { batch.delete(it.reference) }
            keyframes.forEach { kf ->
                val ref = col.document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "frame" to kf.frame.coerceIn(1L, 300L),
                        "layerId" to if (kf.layerId == "lyr_hair") "lyr_hair" else "lyr_body",
                        "beatType" to kf.beatType,
                        "principle" to kf.principle,
                        "actionNote" to kf.actionNote.trim().take(120),
                        "viewAngle" to kf.viewAngle,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteKeyframe(projectId: String, keyframeId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/keyframes/$keyframeId"
        return try {
            val uid = requireUserId()
            val ref = projectDoc(uid, projectId).collection("keyframes").document(keyframeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- JSON EXPORT / IMPORT ----

    fun serializeProjectBundle(
        project: StudioProject,
        characters: List<StudioCharacter>,
        scenes: List<StudioScene>,
        shots: List<StoryboardShot>,
        keyframes: List<TimelineKeyframe>
    ): String {
        val root = JSONObject()
        root.put("format", "mini_anime_studio_ai_v1")
        root.put(
            "project",
            JSONObject().apply {
                put("name", project.name)
                put("description", project.description)
                put("fps", project.fps)
                put("totalFrames", project.totalFrames)
                put("aspectRatio", project.aspectRatio)
            }
        )
        root.put(
            "characters",
            JSONArray().apply {
                characters.forEach { c ->
                    put(
                        JSONObject().apply {
                            put("name", c.name)
                            put("role", c.role)
                            put("notes", c.notes)
                            put("paletteHexes", JSONArray(c.paletteHexes))
                        }
                    )
                }
            }
        )
        root.put(
            "scenes",
            JSONArray().apply {
                scenes.forEach { s ->
                    put(
                        JSONObject().apply {
                            put("orderIndex", s.orderIndex)
                            put("title", s.title)
                            put("description", s.description)
                            put("scriptText", s.scriptText)
                            put("cameraPreset", s.cameraPreset)
                            put("lightingMood", s.lightingMood)
                            put("durationFrames", s.durationFrames)
                            put("aiPlanSummary", s.aiPlanSummary)
                        }
                    )
                }
            }
        )
        root.put(
            "shots",
            JSONArray().apply {
                shots.forEach { sh ->
                    put(
                        JSONObject().apply {
                            put("shotNumber", sh.shotNumber)
                            put("title", sh.title)
                            put("actionNote", sh.actionNote)
                            put("cameraMove", sh.cameraMove)
                            put("principle", sh.principle)
                            put("startFrame", sh.startFrame)
                            put("durationFrames", sh.durationFrames)
                            put("characterName", sh.characterName)
                        }
                    )
                }
            }
        )
        root.put(
            "keyframes",
            JSONArray().apply {
                keyframes.forEach { k ->
                    put(
                        JSONObject().apply {
                            put("frame", k.frame)
                            put("layerId", k.layerId)
                            put("beatType", k.beatType)
                            put("principle", k.principle)
                            put("actionNote", k.actionNote)
                            put("viewAngle", k.viewAngle)
                        }
                    )
                }
            }
        )
        return root.toString(2)
    }

    suspend fun importProjectFromJson(jsonString: String): Result<String> {
        return try {
            val uid = requireUserId()
            val root = JSONObject(jsonString)
            val pObj = root.getJSONObject("project")
            val projectId = createProject(
                name = pObj.optString("name", "Imported Project"),
                description = pObj.optString("description", ""),
                fps = pObj.optLong("fps", 24L),
                totalFrames = pObj.optLong("totalFrames", 48L),
                aspectRatio = pObj.optString("aspectRatio", "16:9")
            ).getOrThrow()

            val chars = root.optJSONArray("characters") ?: JSONArray()
            for (i in 0 until chars.length()) {
                val c = chars.getJSONObject(i)
                val palArr = c.optJSONArray("paletteHexes") ?: JSONArray()
                val palette = (0 until palArr.length()).map { palArr.getString(it) }
                addCharacter(
                    projectId = projectId,
                    name = c.optString("name", "Character ${i + 1}"),
                    role = c.optString("role", "Lead"),
                    notes = c.optString("notes", ""),
                    localImagePath = "",
                    thumbnailBase64 = "",
                    paletteHexes = palette
                )
            }

            var firstSceneId = ""
            val scenes = root.optJSONArray("scenes") ?: JSONArray()
            for (i in 0 until scenes.length()) {
                val s = scenes.getJSONObject(i)
                val sid = addScene(
                    projectId = projectId,
                    orderIndex = s.optLong("orderIndex", i.toLong()),
                    title = s.optString("title", "Scene ${i + 1}"),
                    description = s.optString("description", ""),
                    scriptText = s.optString("scriptText", ""),
                    cameraPreset = s.optString("cameraPreset", "Dynamic Low Angle"),
                    lightingMood = s.optString("lightingMood", "Cinematic Rim Light"),
                    durationFrames = s.optLong("durationFrames", 48L),
                    aiPlanSummary = s.optString("aiPlanSummary", "")
                ).getOrNull().orEmpty()
                if (firstSceneId.isEmpty() && sid.isNotEmpty()) firstSceneId = sid
            }

            if (firstSceneId.isNotEmpty()) {
                val shots = root.optJSONArray("shots") ?: JSONArray()
                for (i in 0 until shots.length()) {
                    val sh = shots.getJSONObject(i)
                    addShot(
                        StoryboardShot(
                            userId = uid,
                            projectId = projectId,
                            sceneId = firstSceneId,
                            shotNumber = sh.optLong("shotNumber", (i + 1).toLong()),
                            title = sh.optString("title", "Shot ${i + 1}"),
                            actionNote = sh.optString("actionNote", ""),
                            cameraMove = sh.optString("cameraMove", "Static"),
                            principle = sh.optString("principle", "Staging"),
                            startFrame = sh.optLong("startFrame", 1L),
                            durationFrames = sh.optLong("durationFrames", 16L),
                            characterName = sh.optString("characterName", "")
                        )
                    )
                }
            }

            val keyframes = root.optJSONArray("keyframes") ?: JSONArray()
            val kfList = mutableListOf<TimelineKeyframe>()
            for (i in 0 until keyframes.length()) {
                val k = keyframes.getJSONObject(i)
                kfList.add(
                    TimelineKeyframe(
                        userId = uid,
                        projectId = projectId,
                        frame = k.optLong("frame", 1L),
                        layerId = k.optString("layerId", "lyr_body"),
                        beatType = k.optString("beatType", "key"),
                        principle = k.optString("principle", "Solid Drawing"),
                        actionNote = k.optString("actionNote", ""),
                        viewAngle = k.optString("viewAngle", "3_4")
                    )
                )
            }
            if (kfList.isNotEmpty()) {
                replaceProjectKeyframes(projectId, kfList)
            }

            Result.success(projectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
