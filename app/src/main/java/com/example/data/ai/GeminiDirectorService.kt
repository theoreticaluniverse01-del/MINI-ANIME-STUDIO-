package com.example.data.ai

import android.util.Log
import com.example.data.model.AnimationPrinciple
import com.example.data.model.GeneratedScenePlan
import com.example.data.model.GeneratedShotPlan
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

sealed interface AiStreamEvent {
    data object Loading : AiStreamEvent
    data class Streaming(val text: String) : AiStreamEvent
    data class Success(val text: String) : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

class GeminiDirectorService {

    companion object {
        private const val TAG = "GeminiDirectorService"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val scenePlanSchema = Schema.obj(
        properties = mapOf(
            "sceneTitle" to Schema.string(description = "Concise cinematic title for the scene"),
            "logline" to Schema.string(description = "One-sentence dramatic summary of the scene"),
            "visualMood" to Schema.string(description = "Lighting, color palette, and anime atmospheric direction"),
            "cameraDirection" to Schema.string(description = "Overall lens and camera movement language"),
            "recommendedFps" to Schema.integer(description = "Recommended frame rate: 12, 24, or 30"),
            "totalFrames" to Schema.integer(description = "Total frame count between 12 and 300"),
            "shots" to Schema.array(
                description = "Ordered list of 3 to 6 storyboard shots breaking down the scene",
                items = Schema.obj(
                    properties = mapOf(
                        "shotNumber" to Schema.integer(description = "1-based shot index"),
                        "title" to Schema.string(description = "Short shot headline"),
                        "actionNote" to Schema.string(description = "Specific anime character blocking and keyframe motion note"),
                        "cameraMove" to Schema.string(description = "e.g., Whip Pan, Low Push-In, Static, Dutch Tilt"),
                        "principle" to Schema.enumeration(
                            values = AnimationPrinciple.entries.map { it.displayName },
                            description = "Primary animation principle driving this shot"
                        ),
                        "startFrame" to Schema.integer(description = "Start frame number (>= 1)"),
                        "durationFrames" to Schema.integer(description = "Shot length in frames (>= 4)"),
                        "characterName" to Schema.string(description = "Featured character name or All")
                    )
                )
            )
        )
    )

    private val directorInstruction = content {
        text(
            "You are a veteran anime animation director and storyboard supervisor. " +
                "Provide actionable, production-grade direction covering layout framing, sakuga timing (1s/2s/3s), " +
                "anticipation, squash-and-stretch, arcs, follow-through, and camera choreography. " +
                "Be honest: you plan scenes, storyboards, and keyframes—never claim to render AI video."
        )
    }

    private fun scenePlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scenePlanSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = scenePlanConfig(ThinkingLevel.LOW),
            systemInstruction = directorInstruction
        )
    }

    private val fallbackPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = scenePlanConfig(ThinkingLevel.MINIMAL),
            systemInstruction = directorInstruction
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = directorInstruction
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = directorInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateStructuredScenePlan(
        projectName: String,
        sceneDescription: String,
        characterNames: List<String>,
        targetFrames: Int,
        targetFps: Int
    ): Result<GeneratedScenePlan> {
        val cleanPrompt = sceneDescription.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a scene description before generating a plan."))
        }
        val safeFrames = targetFrames.coerceIn(12, 300)
        val safeFps = if (targetFps in listOf(12, 24, 30)) targetFps else 24
        val cast = if (characterNames.isEmpty()) "Protagonist" else characterNames.joinToString(", ")

        val prompt = """
            Generate a structured anime storyboard and animation production plan for:
            Project: $projectName
            Available Cast: $cast
            Target Timeline: $safeFrames frames at $safeFps FPS
            Scene Brief: $cleanPrompt

            Break the scene into 3 to 5 sequential shots covering frames 1 through $safeFrames with no overlapping frame ranges.
        """.trimIndent()

        return try {
            val jsonString = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty scene plan."))
            }

            val root = JSONObject(jsonString)
            val shotsArray = root.getJSONArray("shots")
            val shots = (0 until shotsArray.length()).map { idx ->
                val obj = shotsArray.getJSONObject(idx)
                GeneratedShotPlan(
                    shotNumber = obj.optInt("shotNumber", idx + 1),
                    title = obj.optString("title", "Shot ${idx + 1}"),
                    actionNote = obj.optString("actionNote", ""),
                    cameraMove = obj.optString("cameraMove", "Static"),
                    principle = AnimationPrinciple.fromDisplayName(obj.optString("principle")).displayName,
                    startFrame = obj.optInt("startFrame", 1).coerceIn(1, safeFrames),
                    durationFrames = obj.optInt("durationFrames", 12).coerceIn(1, safeFrames),
                    characterName = obj.optString("characterName", cast.substringBefore(","))
                )
            }

            val plan = GeneratedScenePlan(
                sceneTitle = root.optString("sceneTitle", "Untitled Scene"),
                logline = root.optString("logline", ""),
                visualMood = root.optString("visualMood", ""),
                cameraDirection = root.optString("cameraDirection", ""),
                recommendedFps = root.optInt("recommendedFps", safeFps).let {
                    if (it in listOf(12, 24, 30)) it else safeFps
                },
                totalFrames = root.optInt("totalFrames", safeFrames).coerceIn(12, 300),
                shots = shots
            )
            Result.success(plan)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Scene plan generation timed out", e)
            Result.failure(IllegalStateException("Scene plan generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scene plan generation failed", e)
            Result.failure(e)
        }
    }

    fun streamDirectorAdvice(
        projectContext: String,
        question: String
    ): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Loading)
        try {
            val fullPrompt = """
                Current Studio Context:
                $projectContext

                Director Question:
                $question
            """.trimIndent()

            val fullText = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(AiStreamEvent.Streaming(accumulated.toString()))
                    }
                }
                accumulated.toString()
            }
            if (fullText.isNotBlank()) {
                emit(AiStreamEvent.Success(fullText))
            } else {
                emit(AiStreamEvent.Error("Gemini returned an empty response."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Director chat timed out", e)
            emit(AiStreamEvent.Error("Director assistant timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Director chat failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "Failed to reach Gemini Director."))
        }
    }
}
