package com.camstage.feature.projects

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.camstage.core.model.GalleryRecording
import com.camstage.core.storage.vault.GalleryRecordings

@Composable
internal fun RecordingsTab(gallery: GalleryRecordings, result: Result<List<GalleryRecording>>?, columns: Int, retry: () -> Unit) {
    val clips = result?.getOrNull()
    when {
        result == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        clips == null -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Couldn’t load recordings")
            TextButton(retry) { Text("Try again") }
        }
        clips.isEmpty() -> EmptyVaultCard(Icons.Outlined.Movie, "No recordings yet",
            "Stop a recording on Stage to save it here and in your phone’s Gallery.", "Movies/CamStage")
        else -> LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(clips, key = { it.contentUri }) { RecordingCard(it, gallery) }
        }
    }
}

@Composable
private fun RecordingCard(clip: GalleryRecording, gallery: GalleryRecordings) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val preview by produceState<Bitmap?>(null, clip) { value = gallery.thumbnail(clip) }
    StudioCard(onClick = { openRecording(context, clip) }) {
        Box(Modifier.fillMaxWidth().heightIn(max = 260.dp).aspectRatio(16f / 9f)
            .background(Color(0xFF16171D)), contentAlignment = Alignment.Center) {
            preview?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            Icon(if (preview == null) Icons.Outlined.VideoLibrary else Icons.Outlined.PlayArrow, "Play recording",
                Modifier.size(44.dp).background(Color.Black.copy(.6f), CircleShape).padding(8.dp), Color.White)
            Text(clip.duration, Modifier.align(Alignment.BottomEnd).padding(10.dp)
                .clip(RoundedCornerShape(7.dp)).background(Color.Black.copy(.78f)).padding(8.dp, 4.dp),
                color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(clip.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(clip.timestamp(), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Text("${clip.resolution}   •   ${clip.fileSize}", style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant)
            }
            IconButton({ openRecording(context, clip, share = true) }) {
                Icon(Icons.Outlined.Share, "Share ${clip.fileName}", tint = colors.primary)
            }
        }
    }
}

private fun openRecording(context: Context, clip: GalleryRecording, share: Boolean = false) {
    val uri = Uri.parse(clip.contentUri)
    val intent = if (share) Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(clip.fileName, uri)
    } else Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        if (share) context.startActivity(Intent.createChooser(intent, "Share recording"))
        else try {
            // Android displays its resolver automatically when several players have no default.
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent.createChooser(intent, "Play recording"))
        }
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No compatible app found", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "Recording unavailable", Toast.LENGTH_SHORT).show()
    }
}
