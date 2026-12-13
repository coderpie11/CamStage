package com.camstage.core.storage.vault

import com.camstage.core.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordingDraftRepositoryTest {
    @get:Rule val temp = TemporaryFolder()
    private val repo get() = RecordingDraftRepository(temp.root)
    private val base = RecordingDraft("p", StageAspectRatio.PORTRAIT_9_16, RecordingConfig(),
        emptyList(), 0, 0, 1)

    @Test fun numberedAtomicAppendReloadAndProjectLocalDelete() {
        assertNull(repo.loadDraft("p"))
        var draft = base
        for (i in 1..2) {
            val file = repo.nextSegmentFile("p")
            assertEquals("seg_00$i.mp4", file.name)
            file.writeText("avc")
            draft = draft.append(RecordingDraftSegment(file.name, 2000, 1800, 2000), i, 100)
            repo.saveDraft(draft)
            assertEquals(draft, repo.loadDraft("p"))
            assertFalse(File(file.parent, "draft.json.tmp").exists())
        }
        val other = repo.nextSegmentFile("q").apply { writeText("other") }
        val media = File(temp.root, "p/project.json").apply { writeText("project") }
        repo.deleteDraft("p")
        assertFalse(File(temp.root, "p/recording_draft").exists())
        assertTrue(other.isFile && media.isFile)
    }

    @Test fun interruptedWriteOrMissingNewFileCannotReplaceLastManifest() {
        repo.nextSegmentFile("p").writeText("avc")
        val draft = base.append(RecordingDraftSegment("seg_001.mp4", 10, 10, 10), 1, 10)
        repo.saveDraft(draft)
        File(temp.root, "p/recording_draft/draft.json.tmp").writeText("{")
        assertThrows(IllegalStateException::class.java) {
            repo.saveDraft(draft.append(RecordingDraftSegment("seg_002.mp4", 10, 10, 10), 2, 11))
        }
        assertEquals(draft, repo.loadDraft("p"))
        assertThrows(IllegalArgumentException::class.java) { repo.deleteDraft("../p") }
    }
}
