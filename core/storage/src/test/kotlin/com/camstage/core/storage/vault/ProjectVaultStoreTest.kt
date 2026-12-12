package com.camstage.core.storage.vault

import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.FillMode
import com.camstage.core.model.MediaType
import com.camstage.core.model.SlideFillConfig
import com.camstage.core.model.SlideItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProjectVaultStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createStore(startTimeMs: Long = 1_700_000_000_000L): ProjectVaultStore {
        var currentTime = startTimeMs
        return ProjectVaultStore(
            projectsRootDir = tempFolder.newFolder("Projects"),
            clock = {
                currentTime += 100L
                currentTime
            },
        )
    }

    @Test
    fun `createProject creates expected vault subdirectories and atomic project json`() {
        val root = tempFolder.newFolder("ProjectsRoot")
        val store = ProjectVaultStore(projectsRootDir = root, clock = { 1000L })

        val created = store.createProject(
            name = "  My Presentation  ",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            projectId = "proj-1",
        )

        assertEquals("My Presentation", created.name)
        assertEquals(AspectRatioPreset.PORTRAIT_9_16, created.aspectRatio)

        val projectDir = File(root, "proj-1")
        assertTrue(File(projectDir, "project.json").isFile)
        assertFalse(File(projectDir, "project.json.tmp").exists())
        assertTrue(File(projectDir, "media").isDirectory)
        assertTrue(File(projectDir, "overlays").isDirectory)
        assertTrue(File(projectDir, "recordings").isDirectory)

        val loaded = store.readProject("proj-1")
        assertEquals(created, loaded)
    }

    @Test
    fun `renameProject updates name and updatedAt atomically`() {
        val store = createStore()
        val created = store.createProject("Draft", AspectRatioPreset.LANDSCAPE_16_9, projectId = "proj-2")

        val renamed = store.renameProject("proj-2", "Final Talk")
        assertNotNull(renamed)
        assertEquals("Final Talk", renamed?.name)
        assertTrue((renamed?.updatedAtEpochMs ?: 0L) > created.updatedAtEpochMs)
        assertEquals("Final Talk", store.readProject("proj-2")?.name)
    }

    @Test
    fun `appendSlides and reorderSlides persist exact sequence order`() {
        val store = createStore()
        store.createProject("Slides", AspectRatioPreset.PORTRAIT_9_16, projectId = "proj-3")

        val s0 = SlideItem(
            id = "s0",
            mediaType = MediaType.IMAGE,
            relativeMediaPath = "media/s0.png",
            originalFileName = "s0.png",
            widthPx = 1080,
            heightPx = 1920,
            fillConfig = SlideFillConfig(mode = FillMode.MATCHED_FULL),
        )
        val s1 = s0.copy(id = "s1", relativeMediaPath = "media/s1.png", originalFileName = "s1.png")
        val s2 = s0.copy(id = "s2", relativeMediaPath = "media/s2.png", originalFileName = "s2.png")

        store.appendSlides("proj-3", listOf(s0, s1, s2))
        val reordered = store.reorderSlides("proj-3", fromIndex = 2, toIndex = 0)

        assertEquals(listOf("s2", "s0", "s1"), reordered?.slides?.map { it.id })
        assertEquals(listOf("s2", "s0", "s1"), store.readProject("proj-3")?.slides?.map { it.id })
    }

    @Test
    fun `deleteSlide deletes internal media and overlay files only`() {
        val store = createStore()
        store.createProject("Cleanup", AspectRatioPreset.PORTRAIT_9_16, projectId = "proj-4")

        val mediaFile = store.resolveProjectFile("proj-4", "media/s0.png").apply {
            parentFile?.mkdirs()
            writeText("fake-image")
        }
        val overlayFile = store.resolveProjectFile("proj-4", "overlays/s0.png").apply {
            parentFile?.mkdirs()
            writeText("fake-overlay")
        }
        val otherFile = store.resolveProjectFile("proj-4", "media/s1.png").apply {
            parentFile?.mkdirs()
            writeText("other-image")
        }
        // External file outside vault must never be touched
        val externalFile = tempFolder.newFile("external_gallery_photo.jpg").apply {
            writeText("gallery-original")
        }

        val s0 = SlideItem(
            id = "s0",
            mediaType = MediaType.IMAGE,
            relativeMediaPath = "media/s0.png",
            originalFileName = "external_gallery_photo.jpg",
            widthPx = 1080,
            heightPx = 1920,
            fillConfig = SlideFillConfig(mode = FillMode.MATCHED_FULL),
            hasSavedOverlay = true,
            overlayRelativePath = "overlays/s0.png",
        )
        val s1 = s0.copy(
            id = "s1",
            relativeMediaPath = "media/s1.png",
            hasSavedOverlay = false,
            overlayRelativePath = null,
        )

        store.appendSlides("proj-4", listOf(s0, s1))
        val afterDelete = store.deleteSlide("proj-4", "s0")

        assertEquals(listOf("s1"), afterDelete?.slides?.map { it.id })
        assertFalse(mediaFile.exists())
        assertFalse(overlayFile.exists())
        assertTrue(otherFile.exists())
        assertTrue(externalFile.exists())
    }

    @Test
    fun `deleteProject deletes only target project folder`() {
        val store = createStore()
        store.createProject("First", AspectRatioPreset.PORTRAIT_9_16, projectId = "p1")
        store.createProject("Second", AspectRatioPreset.LANDSCAPE_16_9, projectId = "p2")

        assertTrue(store.deleteProject("p1"))
        assertNull(store.readProject("p1"))
        assertNotNull(store.readProject("p2"))
        assertEquals(listOf("p2"), store.listProjectSummaries().map { it.id })
    }

    @Test
    fun `updateSlideFillConfig persists clamped config and rejects missing slide or project`() {
        val store = createStore()
        val created = store.createProject("FillTest", AspectRatioPreset.PORTRAIT_9_16, projectId = "p-fill")

        val slide = SlideItem(
            id = "s-fill",
            mediaType = MediaType.IMAGE,
            relativeMediaPath = "media/s-fill.png",
            originalFileName = "photo.png",
            widthPx = 1920,
            heightPx = 1080,
            fillConfig = SlideFillConfig(
                mode = FillMode.UNRESOLVED,
                edgeTopColorArgb = 0xFF112233,
                edgeBottomColorArgb = 0xFF445566,
                edgeLeftColorArgb = 0xFF778899,
                edgeRightColorArgb = 0xFFAABBCC,
            ),
        )
        store.appendSlides("p-fill", listOf(slide))

        val newConfig = SlideFillConfig(
            mode = FillMode.ZOOM_PAN_FILL,
            solidColorArgb = 0xFF4F46E5,
            zoomScale = 8.0f, // should clamp to 4.0f
            panX = -3.0f,     // should clamp to -1.0f
            panY = 2.0f,      // should clamp to 1.0f
            edgeTopColorArgb = 0xFF112233,
            edgeBottomColorArgb = 0xFF445566,
            edgeLeftColorArgb = 0xFF778899,
            edgeRightColorArgb = 0xFFAABBCC,
        )

        val updated = store.updateSlideFillConfig("p-fill", "s-fill", newConfig)
        assertNotNull(updated)
        assertTrue((updated?.updatedAtEpochMs ?: 0L) > created.updatedAtEpochMs)

        val reloaded = store.readProject("p-fill")
        val reloadedConfig = reloaded?.slides?.firstOrNull()?.fillConfig
        assertNotNull(reloadedConfig)
        assertEquals(FillMode.ZOOM_PAN_FILL, reloadedConfig?.mode)
        assertEquals(4.0f, reloadedConfig?.zoomScale ?: 0f, 0.0001f)
        assertEquals(-1.0f, reloadedConfig?.panX ?: 0f, 0.0001f)
        assertEquals(1.0f, reloadedConfig?.panY ?: 0f, 0.0001f)
        assertEquals(0xFF112233L, reloadedConfig?.edgeTopColorArgb)

        // Missing slideId or missing projectId returns null without mutating
        assertNull(store.updateSlideFillConfig("p-fill", "nonexistent-slide", newConfig))
        assertNull(store.updateSlideFillConfig("nonexistent-project", "s-fill", newConfig))
    }
}
