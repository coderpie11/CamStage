package com.camstage.core.storage.vault

import com.camstage.core.model.MediaType

// Some local providers report generic binary data. Decoder dimensions
// are checked separately before any file becomes a slide.
internal fun importMediaType(mime: String?, extension: String): MediaType? = when {
    mime == "image/gif" -> MediaType.GIF
    mime?.startsWith("video/") == true -> MediaType.VIDEO
    mime?.startsWith("image/") == true -> MediaType.IMAGE
    mime != null && mime !in setOf("application/octet-stream", "*/*") -> null
    else -> when (extension) {
        "gif" -> MediaType.GIF
        "mp4", "mov", "m4v", "mkv", "webm", "3gp", "avi" -> MediaType.VIDEO
        "jpg", "jpeg", "png", "webp", "bmp", "heic", "heif" -> MediaType.IMAGE
        else -> null
    }
}
