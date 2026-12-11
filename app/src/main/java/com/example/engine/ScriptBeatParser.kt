package com.example.engine

import com.example.data.model.AnimationPrinciple
import com.example.data.model.BeatType
import com.example.data.model.TimelineKeyframe
import com.example.data.model.ViewAngle
import kotlin.math.roundToInt

object ScriptBeatParser {

    data class ParsedBeat(
        val frame: Int,
        val principle: AnimationPrinciple,
        val beatType: BeatType,
        val actionNote: String
    )

    private val tagRegex = Regex("\\[(\\w+)\\]")

    fun parseScriptToBeats(scriptText: String, totalFrames: Int): List<ParsedBeat> {
        val trimmed = scriptText.trim()
        if (trimmed.isEmpty()) return emptyList()
        val safeTotal = totalFrames.coerceIn(12, 300)

        data class Chunk(val tag: String?, val text: String)

        val chunks = mutableListOf<Chunk>()
        var lastIndex = 0
        var activeTag: String? = null

        for (match in tagRegex.findAll(trimmed)) {
            val before = trimmed.substring(lastIndex, match.range.first).trim()
            if (before.isNotEmpty() || activeTag != null) {
                chunks.add(Chunk(activeTag, before))
            }
            activeTag = match.groupValues[1]
            lastIndex = match.range.last + 1
        }
        val tail = trimmed.substring(lastIndex).trim()
        if (tail.isNotEmpty() || activeTag != null) {
            chunks.add(Chunk(activeTag, tail))
        }

        val finalChunks = if (chunks.none { it.tag != null }) {
            trimmed.split(Regex("[\\n\\r.;,]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { Chunk(null, it) }
        } else {
            chunks
        }

        if (finalChunks.isEmpty()) return emptyList()

        val beats = mutableListOf<ParsedBeat>()
        val usedFrames = mutableSetOf<Int>()

        finalChunks.forEachIndexed { index, chunk ->
            val fromTag = AnimationPrinciple.fromTag(chunk.tag)
            val fromKeywords = AnimationPrinciple.entries.firstOrNull { principle ->
                principle.keywords.any { kw ->
                    chunk.text.contains(kw, ignoreCase = true)
                }
            }
            val principle = fromTag ?: fromKeywords ?: if (index == 0) {
                AnimationPrinciple.SOLID_DRAWING
            } else {
                AnimationPrinciple.SLOW_IN_OUT
            }

            val beatType = when {
                index == 0 -> BeatType.KEY
                principle == AnimationPrinciple.SQUASH_STRETCH -> BeatType.EXTREME
                principle == AnimationPrinciple.FOLLOW_THROUGH -> BeatType.BREAKDOWN
                else -> BeatType.KEY
            }

            val rawFrame = 1 + ((index.toFloat() * (safeTotal - 1)) / finalChunks.size).roundToInt()
            val frame = rawFrame.coerceIn(1, safeTotal)
            if (usedFrames.add(frame)) {
                val note = (chunk.text.ifBlank { chunk.tag ?: "Beat" }).take(100)
                beats.add(
                    ParsedBeat(
                        frame = frame,
                        principle = principle,
                        beatType = beatType,
                        actionNote = note
                    )
                )
            }
        }

        if (!usedFrames.contains(safeTotal)) {
            beats.add(
                ParsedBeat(
                    frame = safeTotal,
                    principle = AnimationPrinciple.SLOW_IN_OUT,
                    beatType = BeatType.KEY,
                    actionNote = "Final settle"
                )
            )
        }

        return beats.sortedBy { it.frame }
    }

    fun toKeyframes(
        beats: List<ParsedBeat>,
        userId: String,
        projectId: String,
        viewAngle: ViewAngle = ViewAngle.THREE_QUARTER
    ): List<TimelineKeyframe> = beats.map { beat ->
        TimelineKeyframe(
            userId = userId,
            projectId = projectId,
            frame = beat.frame.toLong(),
            layerId = if (beat.principle == AnimationPrinciple.FOLLOW_THROUGH) "lyr_hair" else "lyr_body",
            beatType = beat.beatType.wireValue,
            principle = beat.principle.displayName,
            actionNote = beat.actionNote.take(120),
            viewAngle = viewAngle.wireValue
        )
    }
}
