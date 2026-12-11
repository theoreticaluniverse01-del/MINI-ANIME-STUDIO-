package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AnimationPrinciple(
    val displayName: String,
    val tagAlias: String,
    val shortCode: String,
    val keywords: List<String>
) {
    SQUASH_STRETCH(
        "Squash & Stretch",
        "SQUASH",
        "SQ",
        listOf("squash", "stretch", "impact", "land", "bounce", "flex", "squish")
    ),
    ANTICIPATION(
        "Anticipation",
        "ANTIC",
        "AN",
        listOf("anticipat", "prepar", "windup", "wind-up", "crouch", "gather", "prep", "coil")
    ),
    FOLLOW_THROUGH(
        "Follow Through",
        "FOLLOW",
        "FT",
        listOf("follow", "drag", "overlap", "settle", "hair", "cloth", "tail", "overshoot")
    ),
    ARCS(
        "Arcs",
        "ARC",
        "AR",
        listOf("arc", "path", "curve", "trajector", "swing", "circular", "parabola", "leap")
    ),
    SLOW_IN_OUT(
        "Slow In/Out",
        "TIMING",
        "TM",
        listOf("slow", "ease", "cushion", "accelerat", "decelerat", "spacing", "hold")
    ),
    STAGING(
        "Staging",
        "STAGE",
        "ST",
        listOf("stage", "silhouette", "pose", "clear", "readable", "presentation", "enter")
    ),
    EXAGGERATION(
        "Exaggeration",
        "EXAG",
        "EX",
        listOf("exaggerat", "push", "caricatur", "extreme", "amplify", "smear")
    ),
    SOLID_DRAWING(
        "Solid Drawing",
        "SOLID",
        "SD",
        listOf("solid", "weight", "volume", "balance", "anatomy", "perspective", "form")
    ),
    APPEAL(
        "Appeal",
        "APPEAL",
        "AP",
        listOf("appeal", "charm", "charisma", "design", "hero", "close-up")
    );

    companion object {
        fun fromDisplayName(raw: String?): AnimationPrinciple =
            entries.firstOrNull { it.displayName.equals(raw, ignoreCase = true) } ?: SOLID_DRAWING

        fun fromTag(tag: String?): AnimationPrinciple? {
            if (tag.isNullOrBlank()) return null
            val norm = tag.trim().uppercase()
            return entries.firstOrNull {
                it.tagAlias == norm ||
                    it.shortCode == norm ||
                    it.displayName.startsWith(tag.trim(), ignoreCase = true)
            }
        }
    }
}

enum class BeatType(val wireValue: String, val label: String, val badgeLetter: String) {
    KEY("key", "Key", "K"),
    EXTREME("extreme", "Extreme", "E"),
    BREAKDOWN("breakdown", "Breakdown", "B"),
    HOLD("hold", "Hold", "H");

    companion object {
        fun fromWire(raw: String?): BeatType =
            entries.firstOrNull { it.wireValue == raw } ?: KEY
    }
}

enum class ViewAngle(val wireValue: String, val label: String) {
    THREE_QUARTER("3_4", "3/4 View"),
    FRONT("front", "Front"),
    SIDE("side", "Side"),
    BACK("back", "Back");

    companion object {
        fun fromWire(raw: String?): ViewAngle =
            entries.firstOrNull { it.wireValue == raw } ?: THREE_QUARTER
    }
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val fps: Long = 24L,
    val totalFrames: Long = 48L,
    val aspectRatio: String = "16:9",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudioCharacter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val role: String = "Lead",
    val notes: String = "",
    val localImagePath: String = "",
    val thumbnailBase64: String = "",
    val paletteHexes: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudioScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val title: String = "",
    val description: String = "",
    val scriptText: String = "",
    val cameraPreset: String = "Dynamic Low Angle",
    val lightingMood: String = "Cinematic Rim Light",
    val durationFrames: Long = 48L,
    val aiPlanSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryboardShot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val sceneId: String = "",
    val shotNumber: Long = 1L,
    val title: String = "",
    val actionNote: String = "",
    val cameraMove: String = "Static",
    val principle: String = AnimationPrinciple.STAGING.displayName,
    val startFrame: Long = 1L,
    val durationFrames: Long = 16L,
    val characterName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimelineKeyframe(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val frame: Long = 1L,
    val layerId: String = "lyr_body",
    val beatType: String = BeatType.KEY.wireValue,
    val principle: String = AnimationPrinciple.SOLID_DRAWING.displayName,
    val actionNote: String = "",
    val viewAngle: String = ViewAngle.THREE_QUARTER.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GeneratedShotPlan(
    val shotNumber: Int,
    val title: String,
    val actionNote: String,
    val cameraMove: String,
    val principle: String,
    val startFrame: Int,
    val durationFrames: Int,
    val characterName: String
)

data class GeneratedScenePlan(
    val sceneTitle: String,
    val logline: String,
    val visualMood: String,
    val cameraDirection: String,
    val recommendedFps: Int,
    val totalFrames: Int,
    val shots: List<GeneratedShotPlan>
)

data class RigBone(
    val id: String,
    val parentId: String?,
    val x: Float,
    val y: Float
)

data class RigLayer(
    val id: String,
    val name: String,
    val boneIds: List<String>,
    val colorHex: String,
    val visible: Boolean = true
)

data class BonePose(
    val x: Float,
    val y: Float,
    val angleRad: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f
)
