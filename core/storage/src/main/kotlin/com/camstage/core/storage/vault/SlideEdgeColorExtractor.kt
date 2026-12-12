package com.camstage.core.storage.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import com.camstage.core.model.EdgeColorMath
import com.camstage.core.model.MediaType
import java.io.File
import kotlin.math.max
import kotlin.math.min

data class ExtractedEdgeColors(
    val topArgb: Long = 0xFF000000L,
    val bottomArgb: Long = 0xFF000000L,
    val leftArgb: Long = 0xFF000000L,
    val rightArgb: Long = 0xFF000000L,
)

/**
 * Decodes lightweight downsampled frames/thumbnails from local media files
 * and samples thin border strips to pre-populate Auto Edge-Color Extend values.
 */
class SlideEdgeColorExtractor(
    @Suppress("unused") private val context: Context,
) {
    fun extract(file: File, mediaType: MediaType): ExtractedEdgeColors {
        if (!file.isFile) return ExtractedEdgeColors()

        val bitmap = when (mediaType) {
            MediaType.IMAGE -> decodeSampledImage(file, applyExif = true)
            MediaType.GIF -> decodeSampledImage(file, applyExif = false)
            MediaType.VIDEO -> decodeVideoFirstFrame(file)
        } ?: return ExtractedEdgeColors()

        return try {
            sampleBitmapEdges(bitmap)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun decodeSampledImage(file: File, applyExif: Boolean): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(rawW, rawH, TARGET_SAMPLE_SIZE_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        if (!applyExif) return decoded

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        var needsTransform = true
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> needsTransform = false
        }

        if (!needsTransform) return decoded

        return try {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            rotated
        } catch (_: Exception) {
            decoded
        }
    }

    private fun decodeVideoFirstFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getScaledFrameAtTime(
                0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                TARGET_SAMPLE_SIZE_PX,
                TARGET_SAMPLE_SIZE_PX,
            ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun sampleBitmapEdges(bitmap: Bitmap): ExtractedEdgeColors {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return ExtractedEdgeColors()

        val stripH = max(1, min(6, h / 12))
        val stripW = max(1, min(6, w / 12))

        val topPixels = IntArray(w * stripH)
        bitmap.getPixels(topPixels, 0, w, 0, 0, w, stripH)

        val bottomPixels = IntArray(w * stripH)
        bitmap.getPixels(bottomPixels, 0, w, 0, h - stripH, w, stripH)

        val leftPixels = IntArray(stripW * h)
        bitmap.getPixels(leftPixels, 0, stripW, 0, 0, stripW, h)

        val rightPixels = IntArray(stripW * h)
        bitmap.getPixels(rightPixels, 0, stripW, w - stripW, 0, stripW, h)

        return ExtractedEdgeColors(
            topArgb = EdgeColorMath.averageArgb(topPixels),
            bottomArgb = EdgeColorMath.averageArgb(bottomPixels),
            leftArgb = EdgeColorMath.averageArgb(leftPixels),
            rightArgb = EdgeColorMath.averageArgb(rightPixels),
        )
    }

    private fun computeSampleSize(width: Int, height: Int, targetMaxDim: Int): Int {
        var sampleSize = 1
        val maxDim = max(width, height)
        while ((maxDim / sampleSize) > targetMaxDim * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private companion object {
        const val TARGET_SAMPLE_SIZE_PX = 128
    }
}
