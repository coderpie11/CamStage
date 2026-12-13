package com.camstage.core.storage.vault

import com.camstage.core.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VaultFaultTest {
    @get:Rule val temp = TemporaryFolder()
    private val store get() = ProjectVaultStore(temp.root)
    private val manifest get() = File(temp.root,"p/project.json")
    private val slide = SlideItem("s",MediaType.IMAGE,"media/s.jpg","s.jpg",100,100,fillConfig = SlideFillConfig())
    private fun create() = store.createProject("Demo",AspectRatioPreset.PORTRAIT_9_16,"p")

    @Test fun truncatedProjectDoesNotHideHealthyProjectsOrOverwriteOriginal() {
        create()
        store.createProject("Healthy",AspectRatioPreset.LANDSCAPE_16_9,"other")
        manifest.writeText("{")
        assertNull(store.renameProject("p","Changed"))
        assertEquals("{",manifest.readText())
        assertEquals("other",store.listProjectDocuments().single().id)
    }

    @Test fun rejectsAliasAndTraversalAndDuplicateKeys() {
        create()
        store.appendSlides("p", listOf(slide))
        val saved = manifest.readText()
        for (path in listOf("../other/media/s.jpg","media/../project.json","recording_draft/draft.json","media/a\\\\b")) {
            manifest.writeText(saved.replace("media/s.jpg",path))
            assertNull(store.readProject("p"))
        }
        manifest.writeText(saved.replace("\"p\"","\"other\""))
        assertNull(store.readProject("p"))
        manifest.writeText(saved)
        assertNull(store.appendSlides("p", listOf(slide)))
        assertEquals(saved, manifest.readText())
        assertEquals(slide.id, store.readProject("p")!!.slides.single().id)
        assertThrows(IllegalArgumentException::class.java) { store.resolveProjectFile("p","../project.json") }
    }

    @Test fun missingOrEmptyMediaCanBeRemovedWithoutLosingSequence() {
        create()
        store.appendSlides("p",listOf(slide,slide.copy(id="t",relativeMediaPath="media/t.jpg")))
        store.resolveProjectFile("p","media/t.jpg").createNewFile()
        assertEquals("t",store.deleteSlide("p","s")!!.slides.single().id)
        assertTrue(store.deleteSlide("p","t")!!.slides.isEmpty())
    }

    @Test fun deletingOneReferenceRetainsSharedAssets() {
        create()
        val first = slide.copy(overlayRelativePath = "overlays/a.png")
        store.appendSlides("p", listOf(first, first.copy(id = "t")))
        val assets = listOf("media/s.jpg", "overlays/a.png").map { store.resolveProjectFile("p", it) }
        assets.forEach { it.writeText("original") }
        store.deleteSlide("p", "s")
        assertTrue(assets.all { it.readText() == "original" })
        store.deleteSlide("p", "t")
        assertTrue(assets.none { it.exists() })
    }

    @Test fun unsupportedMimeAndUnknownExtensionsAreSkipped() {
        assertNull(importMediaType(null,"bin"))
        assertNull(importMediaType("application/pdf","jpg"))
        assertEquals(MediaType.VIDEO,importMediaType("application/octet-stream","mp4"))
        assertEquals(MediaType.IMAGE,importMediaType(null,"webp"))
    }

    @Test fun brokenDraftIsPreservedAndNextTakeIsUnblocked() {
        val repo = RecordingDraftRepository(temp.root)
        val segment = repo.nextSegmentFile("p").apply { writeText("original") }
        File(segment.parentFile,"draft.json").writeText("{")
        assertThrows(IllegalStateException::class.java) { repo.loadDraft("p") }
        assertNull(repo.loadDraft("p"))
        val backup = File(temp.root,"p").listFiles()!!.single()
        assertEquals("original", File(backup,segment.name).readText())
        assertFalse(repo.nextSegmentFile("p").exists())
    }

    @Test fun zeroByteSegmentCannotResumeOrEscapeProject() {
        val repo = RecordingDraftRepository(temp.root)
        val file = repo.nextSegmentFile("p").apply { writeText("sample") }
        repo.saveDraft(RecordingDraft("p",AspectRatioPreset.PORTRAIT_9_16,RecordingConfig(),
            listOf(RecordingDraftSegment(file.name,100,100,100)),0,0,1))
        file.writeBytes(byteArrayOf())
        assertThrows(IllegalStateException::class.java) { repo.loadDraft("p") }
        assertNull(repo.loadDraft("p"))
        assertThrows(IllegalArgumentException::class.java) { RecordingDraftSegment("../seg_001.mp4",1,1,1) }
    }
}
