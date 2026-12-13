package com.camstage.core.storage.vault

import android.content.Context
import com.camstage.core.model.hasGifHeader
import com.camstage.core.model.hasAnimatedWebP
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.camstage.core.model.AspectRatioMatcher
import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.FillMode
import com.camstage.core.model.MediaType
import com.camstage.core.model.SlideFillConfig
import com.camstage.core.model.SlideItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class MediaImportResult(
    val importedSlides: List<SlideItem>,
    val skippedCount: Int,
)

/**
 * Copies user-selected or shared URIs bit-for-bit into `Projects/<projectId>/media/`
 * without ever modifying, moving, or deleting external user gallery/storage files.
 */
class NonDestructiveMediaImporter(
    context: Context,
    private val repository: ProjectVaultRepository,
    private val edgeColorExtractor: SlideEdgeColorExtractor = SlideEdgeColorExtractor(context.applicationContext),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val appContext = context.applicationContext

    suspend fun importUris(
        projectId: String,
        uris: List<Uri>,
    ): MediaImportResult = withContext(ioDispatcher) {
        if (uris.isEmpty()) return@withContext MediaImportResult(emptyList(), 0)
        val project = repository.getProject(projectId)
            ?: return@withContext MediaImportResult(emptyList(), uris.size)

        val mediaDir = repository.projectMediaDir(projectId)
        val imported = mutableListOf<SlideItem>()
        var skipped = 0

        for (uri in uris) {
            val slide = copyAndInspectSingle(
                uri = uri,
                mediaDir = mediaDir,
                targetAspectRatio = project.aspectRatio,
            )
            if (slide != null) {
                imported += slide
            } else {
                skipped += 1
            }
        }

        if (imported.isNotEmpty()) {
            repository.appendSlides(projectId, imported)
        }

        MediaImportResult(importedSlides = imported, skippedCount = skipped)
    }

    private fun copyAndInspectSingle(
        uri: Uri,
        mediaDir: File,
        targetAspectRatio: AspectRatioPreset,
    ): SlideItem? {
        val contentResolver = appContext.contentResolver
        if (uri.scheme != "content") return null
        val mimeType = try { contentResolver.getType(uri)?.lowercase(Locale.ROOT) }
            catch (_: SecurityException) { return null }
            catch (_: IllegalArgumentException) { return null }
        val originalName = queryDisplayName(uri)
        val extension = resolveExtension(originalName, mimeType)


        val slideId = UUID.randomUUID().toString()
        val fileName = "$slideId.$extension"
        val destFile = File(mediaDir, fileName)

        val copiedOk = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val copiedBytes = input.copyTo(output, bufferSize = DEFAULT_BUFFER_SIZE)
                    output.fd.sync()
                    copiedBytes > 0L
                }
            } ?: false
        }.getOrDefault(false)

        if (!copiedOk || !destFile.isFile || destFile.length() == 0L) {
            destFile.delete()
            return null
        }

        return try {
            inspect(destFile, slideId, originalName ?: fileName, mimeType, extension, targetAspectRatio)
                .also { if (it == null) destFile.delete() }
        } catch (_: Exception) {
            destFile.delete()
            null
        }
    }

    private fun inspect(destFile: File, slideId: String, originalName: String, mimeType: String?,
                        extension: String, targetAspectRatio: AspectRatioPreset): SlideItem? {
        val fileName = destFile.name
        val mediaType = if (destFile.hasGifHeader() || destFile.hasAnimatedWebP()) MediaType.GIF else
            importMediaType(mimeType, extension) ?: return null
        val metadata = extractMetadata(destFile, mediaType)
        if (metadata.widthPx <= 0 || metadata.heightPx <= 0) return null
        val edgeColors = edgeColorExtractor.extract(destFile, mediaType)
        val needsFill = AspectRatioMatcher.needsFillConfiguration(
            mediaWidthPx = metadata.widthPx,
            mediaHeightPx = metadata.heightPx,
            target = targetAspectRatio,
        )
        val fillConfig = SlideFillConfig(
            mode = if (needsFill) FillMode.UNRESOLVED else FillMode.MATCHED_FULL,
            edgeTopColorArgb = edgeColors.topArgb,
            edgeBottomColorArgb = edgeColors.bottomArgb,
            edgeLeftColorArgb = edgeColors.leftArgb,
            edgeRightColorArgb = edgeColors.rightArgb,
        )

        return SlideItem(
            id = slideId,
            mediaType = mediaType,
            relativeMediaPath = "${VaultPaths.MEDIA_DIR_NAME}/$fileName",
            originalFileName = originalName,
            widthPx = metadata.widthPx,
            heightPx = metadata.heightPx,
            durationMs = metadata.durationMs,
            fillConfig = fillConfig,
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            runCatching {
                appContext.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            return cursor.getString(idx)
                        }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun resolveExtension(displayName: String?, mimeType: String?): String {
        val nameExt = displayName?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() && it.length <= 8 && it.all(Char::isLetterOrDigit) }
        if (nameExt != null) return nameExt

        val mimeExt = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() }
        if (mimeExt != null) return mimeExt

        return when {
            mimeType == "image/gif" -> "gif"
            mimeType?.startsWith("video/") == true -> "mp4"
            else -> "bin"
        }
    }

    private fun extractMetadata(file: File, mediaType: MediaType): MediaMetadata {
        return when (mediaType) {
            MediaType.IMAGE, MediaType.GIF -> extractImageMetadata(file, readExif = mediaType == MediaType.IMAGE)
            MediaType.VIDEO -> extractVideoMetadata(file)
        }
    }

    private fun extractImageMetadata(file: File, readExif: Boolean): MediaMetadata {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        var width = options.outWidth.coerceAtLeast(0)
        var height = options.outHeight.coerceAtLeast(0)

        if (readExif && width > 0 && height > 0) {
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                orientation == ExifInterface.ORIENTATION_TRANSVERSE
            ) {
                val tmp = width
                width = height
                height = tmp
            }
        }
        return MediaMetadata(widthPx = width, heightPx = height, durationMs = 0L)
    }

    private fun extractVideoMetadata(file: File): MediaMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            var width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            var height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            if (rotation == 90 || rotation == 270) {
                val tmp = width
                width = height
                height = tmp
            }
            MediaMetadata(widthPx = width, heightPx = height, durationMs = durationMs)
        } catch (_: Exception) {
            MediaMetadata(widthPx = 0, heightPx = 0, durationMs = 0L)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private data class MediaMetadata(
        val widthPx: Int,
        val heightPx: Int,
        val durationMs: Long,
    )
}
