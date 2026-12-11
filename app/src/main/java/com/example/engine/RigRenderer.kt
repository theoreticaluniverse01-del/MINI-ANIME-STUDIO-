package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.data.model.AnimationPrinciple
import com.example.data.model.BeatType
import com.example.data.model.BonePose
import com.example.data.model.RigBone
import com.example.data.model.RigLayer
import com.example.data.model.TimelineKeyframe
import com.example.data.model.ViewAngle
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object RigRenderer {

    val defaultBones: List<RigBone> = listOf(
        RigBone("root", null, 0f, 0f),
        RigBone("hips", "root", 0f, -10f),
        RigBone("spine", "hips", 0f, -35f),
        RigBone("chest", "spine", 0f, -30f),
        RigBone("neck", "chest", 0f, -20f),
        RigBone("head", "neck", 0f, -25f),
        RigBone("L_clav", "chest", -12f, -5f),
        RigBone("L_upArm", "L_clav", -28f, 10f),
        RigBone("L_loArm", "L_upArm", -25f, 5f),
        RigBone("L_hand", "L_loArm", -10f, 0f),
        RigBone("R_clav", "chest", 12f, -5f),
        RigBone("R_upArm", "R_clav", 28f, 10f),
        RigBone("R_loArm", "R_upArm", 25f, 5f),
        RigBone("R_hand", "R_loArm", 10f, 0f),
        RigBone("L_thigh", "hips", -10f, 15f),
        RigBone("L_shin", "L_thigh", 0f, 40f),
        RigBone("L_foot", "L_shin", 0f, 20f),
        RigBone("R_thigh", "hips", 10f, 15f),
        RigBone("R_shin", "R_thigh", 0f, 40f),
        RigBone("R_foot", "R_shin", 0f, 20f),
        RigBone("hair_b", "head", 0f, -30f),
        RigBone("hair_t", "hair_b", 5f, -20f)
    )

    fun defaultLayers(palette: List<String>): List<RigLayer> = listOf(
        RigLayer(
            id = "lyr_body",
            name = "Body Rig",
            boneIds = listOf(
                "root", "hips", "spine", "chest", "neck", "head",
                "L_clav", "L_upArm", "L_loArm", "L_hand",
                "R_clav", "R_upArm", "R_loArm", "R_hand",
                "L_thigh", "L_shin", "L_foot",
                "R_thigh", "R_shin", "R_foot"
            ),
            colorHex = palette.getOrElse(0) { "#00E5A0" },
            visible = true
        ),
        RigLayer(
            id = "lyr_hair",
            name = "Hair & FX",
            boneIds = listOf("hair_b", "hair_t"),
            colorHex = palette.getOrElse(1) { "#B88CFF" },
            visible = true
        )
    )

    private fun basePose(viewAngle: ViewAngle): Map<String, BonePose> {
        val xFactor = when (viewAngle) {
            ViewAngle.THREE_QUARTER -> 1f
            ViewAngle.FRONT -> 1.15f
            ViewAngle.SIDE -> 0.45f
            ViewAngle.BACK -> -1f
        }
        return defaultBones.associate { bone ->
            bone.id to BonePose(x = bone.x * xFactor, y = bone.y)
        }
    }

    private fun principleOffsets(principle: AnimationPrinciple?): Map<String, BonePose> = when (principle) {
        AnimationPrinciple.SQUASH_STRETCH -> mapOf(
            "spine" to BonePose(0f, 0f, scaleX = 1.3f, scaleY = 0.7f),
            "chest" to BonePose(0f, 0f, scaleY = 0.8f),
            "head" to BonePose(0f, -10f),
            "L_thigh" to BonePose(0f, 0f, angleRad = 0.3f),
            "R_thigh" to BonePose(0f, 0f, angleRad = -0.3f),
            "L_shin" to BonePose(0f, 0f, angleRad = -0.5f),
            "R_shin" to BonePose(0f, 0f, angleRad = 0.5f)
        )
        AnimationPrinciple.ANTICIPATION -> mapOf(
            "spine" to BonePose(0f, 0f, angleRad = -0.4f),
            "chest" to BonePose(0f, 0f, angleRad = -0.3f),
            "L_upArm" to BonePose(0f, 0f, angleRad = 1.2f),
            "R_upArm" to BonePose(0f, 0f, angleRad = -1.2f),
            "hips" to BonePose(0f, 15f)
        )
        AnimationPrinciple.FOLLOW_THROUGH -> mapOf(
            "hair_b" to BonePose(0f, 0f, angleRad = 0.55f),
            "hair_t" to BonePose(0f, 0f, angleRad = 0.85f),
            "L_loArm" to BonePose(0f, 0f, angleRad = -0.3f),
            "R_loArm" to BonePose(0f, 0f, angleRad = 0.3f)
        )
        AnimationPrinciple.ARCS -> mapOf(
            "hips" to BonePose(0f, -18f),
            "L_upArm" to BonePose(0f, 0f, angleRad = -0.7f),
            "R_upArm" to BonePose(0f, 0f, angleRad = 0.6f),
            "L_thigh" to BonePose(0f, 0f, angleRad = -0.35f),
            "R_thigh" to BonePose(0f, 0f, angleRad = 0.45f)
        )
        AnimationPrinciple.EXAGGERATION -> mapOf(
            "head" to BonePose(0f, -15f, scaleX = 1.2f, scaleY = 0.8f),
            "chest" to BonePose(0f, 0f, angleRad = 0.25f)
        )
        AnimationPrinciple.STAGING -> mapOf(
            "L_upArm" to BonePose(0f, 0f, angleRad = -0.45f),
            "R_upArm" to BonePose(0f, 0f, angleRad = 0.45f)
        )
        else -> emptyMap()
    }

    private fun easeIn(t: Float): Float = t * t
    private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t)
    private fun easeInOut(t: Float): Float =
        if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2f) / 2f

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun computePose(
        frame: Int,
        keyframes: List<TimelineKeyframe>,
        viewAngle: ViewAngle
    ): Map<String, BonePose> {
        val base = basePose(viewAngle)
        val activeKeys = keyframes
            .filter { BeatType.fromWire(it.beatType) != BeatType.HOLD }
            .sortedBy { it.frame }
        if (activeKeys.isEmpty()) return base

        var prevKey = activeKeys.first()
        var nextKey = activeKeys.last()
        for (k in activeKeys) {
            if (k.frame <= frame) prevKey = k
            if (k.frame >= frame) {
                nextKey = k
                break
            }
        }
        val holdBlocks = keyframes.any {
            BeatType.fromWire(it.beatType) == BeatType.HOLD &&
                it.frame > prevKey.frame &&
                it.frame <= frame
        }
        if (holdBlocks) nextKey = prevKey

        var t = if (nextKey.frame != prevKey.frame) {
            ((frame - prevKey.frame).toFloat() / (nextKey.frame - prevKey.frame).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val prevPrin = AnimationPrinciple.fromDisplayName(prevKey.principle)
        val nextPrin = AnimationPrinciple.fromDisplayName(nextKey.principle)
        t = when {
            prevPrin == AnimationPrinciple.SLOW_IN_OUT || nextPrin == AnimationPrinciple.SLOW_IN_OUT -> easeInOut(t)
            prevPrin == AnimationPrinciple.ANTICIPATION -> easeOut(t)
            nextPrin == AnimationPrinciple.SQUASH_STRETCH -> easeIn(t)
            else -> t
        }

        val off1 = principleOffsets(prevPrin)
        val off2 = principleOffsets(nextPrin)

        return base.mapValues { (id, b) ->
            val o1 = off1[id]
            val o2 = off2[id]
            BonePose(
                x = b.x + lerp(o1?.x ?: 0f, o2?.x ?: 0f, t),
                y = b.y + lerp(o1?.y ?: 0f, o2?.y ?: 0f, t),
                angleRad = b.angleRad + lerp(o1?.angleRad ?: 0f, o2?.angleRad ?: 0f, t),
                scaleX = b.scaleX * lerp(o1?.scaleX ?: 1f, o2?.scaleX ?: 1f, t),
                scaleY = b.scaleY * lerp(o1?.scaleY ?: 1f, o2?.scaleY ?: 1f, t)
            )
        }
    }

    private data class WorldBone(
        val x: Float,
        val y: Float,
        val angle: Float,
        val scaleX: Float,
        val scaleY: Float
    )

    private fun resolveWorldBones(
        cx: Float,
        cy: Float,
        scale: Float,
        pose: Map<String, BonePose>
    ): Map<String, WorldBone> {
        val map = LinkedHashMap<String, WorldBone>(defaultBones.size)
        for (bone in defaultBones) {
            val parent = bone.parentId?.let { map[it] } ?: WorldBone(cx, cy, 0f, 1f, 1f)
            val p = pose[bone.id] ?: BonePose(0f, 0f)
            val cosA = cos(parent.angle)
            val sinA = sin(parent.angle)
            val wx = parent.x + (p.x * cosA - p.y * sinA) * parent.scaleX * scale
            val wy = parent.y + (p.x * sinA + p.y * cosA) * parent.scaleY * scale
            map[bone.id] = WorldBone(
                x = wx,
                y = wy,
                angle = parent.angle + p.angleRad,
                scaleX = parent.scaleX * p.scaleX,
                scaleY = parent.scaleY * p.scaleY
            )
        }
        return map
    }

    fun DrawScope.drawStageFrame(
        frame: Int,
        totalFrames: Int,
        keyframes: List<TimelineKeyframe>,
        layers: List<RigLayer>,
        viewAngle: ViewAngle,
        panOffset: Offset,
        zoom: Float,
        onionPrev: Boolean,
        onionNext: Boolean,
        referenceSheet: ImageBitmap?,
        showReferenceOverlay: Boolean,
        primaryRigColor: Color,
        hairRigColor: Color
    ) {
        val w = size.width
        val h = size.height
        val baseScale = (minOf(w, h) / 360f) * zoom
        val cx = w / 2f + panOffset.x
        val cy = h * 0.78f + panOffset.y

        // Studio stage grid & ground baseline
        val gridPaintColor = Color(0xFF1A2030)
        val gridStep = 48f * zoom
        if (gridStep >= 12f) {
            var gx = (cx % gridStep)
            while (gx < w) {
                drawLine(gridPaintColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = (cy % gridStep)
            while (gy < h) {
                drawLine(gridPaintColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += gridStep
            }
        }
        drawLine(
            color = Color(0xFF334155),
            start = Offset(0f, cy),
            end = Offset(w, cy),
            strokeWidth = 2.5f
        )

        // Ghosted character sheet reference overlay
        if (showReferenceOverlay && referenceSheet != null) {
            val targetH = (h * 0.62f * zoom).roundToInt().coerceAtLeast(1)
            val targetW = ((targetH.toFloat() * referenceSheet.width) / referenceSheet.height.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)
            drawImage(
                image = referenceSheet,
                dstOffset = IntOffset((cx - targetW / 2f).roundToInt(), (cy - targetH).roundToInt()),
                dstSize = IntSize(targetW, targetH),
                alpha = 0.22f
            )
        }

        // Onion Skin: Previous Frame
        if (onionPrev && frame > 1) {
            drawRigCompose(
                cx = cx,
                cy = cy,
                scale = baseScale,
                pose = computePose(frame - 1, keyframes, viewAngle),
                layers = layers,
                colorOverride = Color(0xFF6BFF9A),
                hairColorOverride = Color(0xFF6BFF9A),
                alpha = 0.28f
            )
        }

        // Onion Skin: Next Frame
        if (onionNext && frame < totalFrames) {
            drawRigCompose(
                cx = cx,
                cy = cy,
                scale = baseScale,
                pose = computePose(frame + 1, keyframes, viewAngle),
                layers = layers,
                colorOverride = Color(0xFFFF6B6B),
                hairColorOverride = Color(0xFFFF6B6B),
                alpha = 0.28f
            )
        }

        // Active Frame Rig
        drawRigCompose(
            cx = cx,
            cy = cy,
            scale = baseScale,
            pose = computePose(frame, keyframes, viewAngle),
            layers = layers,
            colorOverride = primaryRigColor,
            hairColorOverride = hairRigColor,
            alpha = 1f
        )
    }

    private fun DrawScope.drawRigCompose(
        cx: Float,
        cy: Float,
        scale: Float,
        pose: Map<String, BonePose>,
        layers: List<RigLayer>,
        colorOverride: Color,
        hairColorOverride: Color,
        alpha: Float
    ) {
        val world = resolveWorldBones(cx, cy, scale, pose)
        val byId = defaultBones.associateBy { it.id }

        for (layer in layers) {
            if (!layer.visible) continue
            val layerColor = if (layer.id == "lyr_hair") hairColorOverride else colorOverride
            val strokeColor = layerColor.copy(alpha = alpha)

            for (boneId in layer.boneIds) {
                val bone = byId[boneId] ?: continue
                val childPos = world[boneId] ?: continue
                val parentPos = bone.parentId?.let { world[it] }
                if (parentPos != null) {
                    drawLine(
                        color = strokeColor,
                        start = Offset(parentPos.x, parentPos.y),
                        end = Offset(childPos.x, childPos.y),
                        strokeWidth = 3.5f * scale,
                        cap = StrokeCap.Round
                    )
                }
                if (boneId == "head") {
                    drawCircle(
                        color = strokeColor,
                        radius = 15f * scale * childPos.scaleX,
                        center = Offset(childPos.x, childPos.y - 4f * scale),
                        style = Stroke(width = 3f * scale, join = StrokeJoin.Round)
                    )
                } else {
                    drawCircle(
                        color = strokeColor,
                        radius = 4.2f * scale,
                        center = Offset(childPos.x, childPos.y)
                    )
                }
            }
        }
    }

    fun exportPngSequenceZip(
        totalFrames: Int,
        keyframes: List<TimelineKeyframe>,
        layers: List<RigLayer>,
        viewAngle: ViewAngle,
        rigColorHex: String
    ): ByteArray {
        val sizePx = 512
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint().apply { color = AndroidColor.parseColor("#080A0F") }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = try { AndroidColor.parseColor(rigColorHex) } catch (_: Exception) { AndroidColor.parseColor("#00E5A0") }
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = linePaint.color
            style = Paint.Style.FILL
        }

        val outZip = ByteArrayOutputStream()
        ZipOutputStream(outZip).use { zos ->
            val byId = defaultBones.associateBy { it.id }
            val safeFrames = totalFrames.coerceIn(1, 300)
            for (f in 1..safeFrames) {
                canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)
                val pose = computePose(f, keyframes, viewAngle)
                val world = resolveWorldBones(sizePx / 2f, sizePx * 0.78f, 1.45f, pose)
                for (layer in layers) {
                    if (!layer.visible) continue
                    for (boneId in layer.boneIds) {
                        val bone = byId[boneId] ?: continue
                        val c = world[boneId] ?: continue
                        val p = bone.parentId?.let { world[it] }
                        if (p != null) {
                            canvas.drawLine(p.x, p.y, c.x, c.y, linePaint)
                        }
                        if (boneId == "head") {
                            canvas.drawCircle(c.x, c.y - 6f, 20f * c.scaleX, linePaint)
                        } else {
                            canvas.drawCircle(c.x, c.y, 5.5f, jointPaint)
                        }
                    }
                }

                val pngBytes = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, pngBytes)
                val entryName = "frame_%04d.png".format(f)
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(pngBytes.toByteArray())
                zos.closeEntry()
            }
        }
        bmp.recycle()
        return outZip.toByteArray()
    }
}
