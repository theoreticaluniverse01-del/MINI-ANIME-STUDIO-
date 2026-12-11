package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

data class ProcessedCharacterSheet(
    val localImagePath: String,
    val thumbnailBase64: String,
    val paletteHexes: List<String>,
    val width: Int,
    val height: Int
)

object ImageSheetProcessor {

    suspend fun processPickedImage(
        context: Context,
        uri: Uri
    ): Result<ProcessedCharacterSheet> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.applicationContext.contentResolver
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected image."))

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Selected file is not a valid image."))
            }

            // Downsample gracefully if huge (max 1600px on longest side)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1600) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@withContext Result.failure(IllegalStateException("Failed to decode character sheet image."))

            // 1. Save high-quality local preview file inside app internal storage
            val charDir = File(context.applicationContext.filesDir, "characters").apply { mkdirs() }
            val outFile = File(charDir, "sheet_${UUID.randomUUID()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }

            // 2. Extract dominant palette (up to 6 vibrant colors)
            val palette = extractPalette(bitmap)

            // 3. Create compact thumbnail (< 50KB base64) for Firestore persistence
            val thumbBitmap = scaleDown(bitmap, 220)
            val thumbStream = ByteArrayOutputStream()
            var quality = 72
            thumbBitmap.compress(Bitmap.CompressFormat.JPEG, quality, thumbStream)
            while (thumbStream.size() > 70_000 && quality > 30) {
                thumbStream.reset()
                quality -= 12
                thumbBitmap.compress(Bitmap.CompressFormat.JPEG, quality, thumbStream)
            }
            val base64 = Base64.encodeToString(thumbStream.toByteArray(), Base64.NO_WRAP)

            val w = bitmap.width
            val h = bitmap.height
            if (thumbBitmap != bitmap) thumbBitmap.recycle()
            bitmap.recycle()

            Result.success(
                ProcessedCharacterSheet(
                    localImagePath = outFile.absolutePath,
                    thumbnailBase64 = base64,
                    paletteHexes = palette,
                    width = w,
                    height = h
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun loadBitmap(localImagePath: String, thumbnailBase64: String): Bitmap? {
        if (localImagePath.isNotBlank()) {
            val file = File(localImagePath)
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.let { return it }
            }
        }
        if (thumbnailBase64.isNotBlank()) {
            return try {
                val bytes = Base64.decode(thumbnailBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val ratio = maxEdge.toFloat() / max(src.width, src.height).toFloat()
        if (ratio >= 1f) return src
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun extractPalette(src: Bitmap): List<String> {
        val sample = scaleDown(src, 96)
        val counts = HashMap<Int, Int>()
        val w = sample.width
        val h = sample.height
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)
        for (px in pixels) {
            val a = Color.alpha(px)
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            if (a < 128) continue
            // Skip near-pure white & near-pure black backgrounds
            if (r > 235 && g > 235 && b > 235) continue
            if (r < 18 && g < 18 && b < 18) continue
            val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            counts[bucket] = (counts[bucket] ?: 0) + 1
        }
        if (sample != src) sample.recycle()

        return counts.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (bucket, _) ->
                val r = ((bucket shr 8) and 0xF) * 17
                val g = ((bucket shr 4) and 0xF) * 17
                val b = (bucket and 0xF) * 17
                String.format("#%02X%02X%02X", r, g, b)
            }
    }
}
