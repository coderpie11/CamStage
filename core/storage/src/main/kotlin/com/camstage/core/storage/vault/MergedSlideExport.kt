package com.camstage.core.storage.vault

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Matrix
import android.provider.MediaStore

/** Takes ownership of the bottom-up GL readback. Called only on explicit export. */
fun exportMergedSlide(resolver: ContentResolver, image: Bitmap) {
    try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "CamStage-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CamStage")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            val upright = Bitmap.createBitmap(image, 0, 0, image.width, image.height,
                Matrix().apply { setScale(1f, -1f) }, false)
            try {
                checkNotNull(resolver.openOutputStream(uri)).use {
                    check(upright.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { upright.recycle() }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
        } catch (failure: Exception) {
            resolver.delete(uri, null, null)
            throw failure
        }
    } finally { image.recycle() }
}
