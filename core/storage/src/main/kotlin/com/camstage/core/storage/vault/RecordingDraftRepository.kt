package com.camstage.core.storage.vault

import com.camstage.core.model.RecordingDraft
import com.camstage.core.model.RecordingDraftSegment
import com.camstage.core.model.RecordingDraftStore
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*

class RecordingDraftRepository(private val projectsRoot: File) : RecordingDraftStore {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun folder(projectId: String) =
        File(VaultPaths.projectRoot(projectsRoot, projectId), "recording_draft")

    override fun segmentFile(projectId: String, segment: RecordingDraftSegment) =
        File(folder(projectId), segment.fileName)

    override fun loadDraft(projectId: String): RecordingDraft? {
        val manifest = File(folder(projectId), "draft.json")
        if (!manifest.exists()) return null
        val draft = try {
            json.decodeFromString(RecordingDraft.serializer(), manifest.readText())
        } catch (_: IllegalArgumentException) {
            null
        }
        if (draft != null && draft.projectId == projectId && valid(draft)) return draft
        // Preserve every original byte, including salvageable MP4s. A failed
        // move propagates so recording cannot overwrite the damaged manifest.
        val dir = folder(projectId)
        Files.move(dir.toPath(), File(dir.parentFile, "damaged-draft-${java.util.UUID.randomUUID()}").toPath(), ATOMIC_MOVE)
        throw IllegalStateException("Damaged draft set aside. Tap Record again to start a new take.")
    }

    private fun valid(draft: RecordingDraft) =
        draft.segments.isNotEmpty() && draft.segments.all {
            val file = segmentFile(draft.projectId, it)
            file.isFile && file.length() > 0
        }

    override fun saveDraft(draft: RecordingDraft) {
        check(valid(draft)) { "An unfinished recording segment is missing" }
        val dir = folder(draft.projectId)
        val temp = File(dir, "draft.json.tmp")
        val data = json.encodeToString(RecordingDraft.serializer(), draft).toByteArray()
        temp.outputStream().use { it.write(data); it.fd.sync() }
        Files.move(temp.toPath(), File(dir, "draft.json").toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    override fun nextSegmentFile(projectId: String): File {
        val dir = folder(projectId)
        check(dir.isDirectory || dir.mkdirs())
        var number = 1
        while (true) {
            val file = File(dir, "seg_" + number.toString().padStart(3, '0') + ".mp4")
            if (!file.exists()) return file
            number++
        }
    }

    override fun deleteDraft(projectId: String) {
        val dir = folder(projectId)
        if (dir.exists()) check(dir.deleteRecursively()) { "Could not clear recording draft" }
    }
}
