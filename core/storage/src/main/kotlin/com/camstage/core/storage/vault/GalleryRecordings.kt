package com.camstage.core.storage.vault

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media
import android.util.Size
import com.camstage.core.model.GalleryRecording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

class GalleryRecordings(private val resolver: ContentResolver) {
    private val collection = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    // Each new lifecycle collection immediately queries, including returns from Gallery.
    // Some providers notify the aggregate volume used by the recorder's insert.
    val recordings: Flow<List<GalleryRecording>> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(collection, true, observer)
        try {
            resolver.registerContentObserver(Media.EXTERNAL_CONTENT_URI, true, observer)
            trySend(Unit)
            awaitClose()
        } finally {
            resolver.unregisterContentObserver(observer)
        }
    }.conflate().map { query() }.flowOn(Dispatchers.IO)

    private fun query(): List<GalleryRecording> {
        val columns = arrayOf(Media._ID, Media.DISPLAY_NAME, Media.DATE_ADDED, Media.DURATION,
            Media.WIDTH, Media.HEIGHT, Media.SIZE, Media.RELATIVE_PATH)
        val where = "${Media.RELATIVE_PATH} LIKE ? AND ${Media.MIME_TYPE} = ? AND ${Media.IS_PENDING} = 0"
        val args = arrayOf("Movies/CamStage%", "video/mp4")
        val order = "${Media.DATE_ADDED} DESC, ${Media._ID} DESC"
        return checkNotNull(resolver.query(collection, columns, where, args, order)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    // Avoid similarly named sibling directories and partially published files.
                    if (cursor.getString(7)?.trimEnd('/') != "Movies/CamStage" || cursor.getLong(6) <= 0) continue
                    add(GalleryRecording(
                        contentUri = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString(),
                        fileName = cursor.getString(1) ?: "CamStage.mp4",
                        addedSeconds = cursor.getLong(2),
                        durationMs = cursor.getLong(3),
                        widthPx = cursor.getInt(4),
                        heightPx = cursor.getInt(5),
                        sizeBytes = cursor.getLong(6),
                    ))
                }
            }
        }
    }

    suspend fun thumbnail(clip: GalleryRecording): Bitmap? = withContext(Dispatchers.IO) {
        try {
            resolver.loadThumbnail(Uri.parse(clip.contentUri), Size(480, 320), null)
        } catch (_: java.io.IOException) {
            null
        } catch (_: RuntimeException) {
            // Deleted or unavailable between the query and composition.
            null
        }
    }
}
