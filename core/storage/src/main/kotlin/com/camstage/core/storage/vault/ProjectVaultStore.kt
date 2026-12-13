package com.camstage.core.storage.vault

import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.FillTransformMath
import com.camstage.core.model.ProjectDocument
import com.camstage.core.model.ProjectSummary
import com.camstage.core.model.SlideArrayOps
import com.camstage.core.model.SlideFillConfig
import com.camstage.core.model.SlideItem
import com.camstage.core.model.toSummary
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Pure filesystem JSON vault persistence under `Projects/<projectId>/`.
 * Uses atomic temp-file writes and rename so `project.json` is never half-written.
 */
class ProjectVaultStore(
    private val projectsRootDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun ensureRootExists() {
        if (!projectsRootDir.exists()) {
            projectsRootDir.mkdirs()
        }
    }

    fun listProjectDocuments(): List<ProjectDocument> {
        if (!projectsRootDir.exists()) return emptyList()
        val dirs = projectsRootDir.listFiles { file -> file.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir -> runCatching { readProject(dir.name) }.getOrNull() }
            .sortedByDescending { it.updatedAtEpochMs }
    }

    fun listProjectSummaries(): List<ProjectSummary> =
        listProjectDocuments().map { it.toSummary() }

    fun readProject(projectId: String): ProjectDocument? {
        val projectDir = VaultPaths.projectRoot(projectsRootDir, projectId)
        val jsonFile = VaultPaths.projectJson(projectDir)
        if (!jsonFile.isFile) return null
        return runCatching {
            json.decodeFromString(ProjectDocument.serializer(), jsonFile.readText(Charsets.UTF_8)).also { doc ->
                require(doc.id == projectId && doc.slides.distinctBy { it.id }.size == doc.slides.size)
                fun checkPath(path: String, folder: String) {
                    require(path.startsWith("$folder/"))
                    val file = VaultPaths.resolveRelativeFile(projectDir, path)
                    require(file.parentFile == File(projectDir, folder))
                }
                for (slide in doc.slides) {
                    require(slide.id.isNotBlank() && slide.id.none { it in "/?#\\" })
                    checkPath(slide.relativeMediaPath, VaultPaths.MEDIA_DIR_NAME)
                    slide.overlayRelativePath?.let { checkPath(it, VaultPaths.OVERLAYS_DIR_NAME) }
                }
            }
        }.getOrNull()
    }

    fun createProject(
        name: String,
        aspectRatio: AspectRatioPreset,
        projectId: String = UUID.randomUUID().toString(),
    ): ProjectDocument {
        val trimmedName = name.trim().ifEmpty { "Untitled Project" }
        ensureRootExists()
        val projectDir = VaultPaths.projectRoot(projectsRootDir, projectId)
        ensureProjectSubdirs(projectDir)

        val now = clock()
        val document = ProjectDocument(
            id = projectId,
            name = trimmedName,
            aspectRatio = aspectRatio,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        writeProjectAtomic(projectDir, document)
        return document
    }

    fun renameProject(projectId: String, newName: String): ProjectDocument? {
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) return readProject(projectId)
        val existing = readProject(projectId) ?: return null
        val updated = existing.copy(
            name = trimmedName,
            updatedAtEpochMs = clock(),
        )
        writeProjectAtomic(VaultPaths.projectRoot(projectsRootDir, projectId), updated)
        return updated
    }

    fun deleteProject(projectId: String): Boolean {
        val projectDir = VaultPaths.projectRoot(projectsRootDir, projectId)
        if (!projectDir.exists()) return false
        return projectDir.deleteRecursively()
    }

    fun appendSlides(projectId: String, newSlides: List<SlideItem>): ProjectDocument? {
        val existing = readProject(projectId) ?: return null
        if (newSlides.isEmpty()) return existing
        val ids = existing.slides.mapTo(mutableSetOf()) { it.id }
        if (newSlides.any { !ids.add(it.id) }) return null
        val updated = existing.copy(
            slides = SlideArrayOps.appendAll(existing.slides, newSlides),
            updatedAtEpochMs = clock(),
        )
        writeProjectAtomic(VaultPaths.projectRoot(projectsRootDir, projectId), updated)
        return updated
    }

    fun reorderSlides(
        projectId: String,
        fromIndex: Int,
        toIndex: Int,
    ): ProjectDocument? {
        val existing = readProject(projectId) ?: return null
        val reordered = SlideArrayOps.reorder(existing.slides, fromIndex, toIndex)
        if (reordered == existing.slides) return existing
        val updated = existing.copy(
            slides = reordered,
            updatedAtEpochMs = clock(),
        )
        writeProjectAtomic(VaultPaths.projectRoot(projectsRootDir, projectId), updated)
        return updated
    }

    fun deleteSlide(projectId: String, slideId: String): ProjectDocument? {
        val projectDir = VaultPaths.projectRoot(projectsRootDir, projectId)
        val existing = readProject(projectId) ?: return null
        val targetSlide = existing.slides.firstOrNull { it.id == slideId } ?: return existing

        val updated = existing.copy(
            slides = SlideArrayOps.removeById(existing.slides, slideId),
            updatedAtEpochMs = clock(),
        )
        writeProjectAtomic(projectDir, updated)
        // Commit first so a failed write cannot orphan a referenced slide.
        if (updated.slides.none { it.relativeMediaPath == targetSlide.relativeMediaPath })
            deleteInternalProjectFile(projectDir, targetSlide.relativeMediaPath)
        targetSlide.overlayRelativePath?.let { path ->
            if (updated.slides.none { it.overlayRelativePath == path }) deleteInternalProjectFile(projectDir, path)
        }
        return updated
    }

    fun updateSlideFillConfig(
        projectId: String,
        slideId: String,
        fillConfig: SlideFillConfig,
    ): ProjectDocument? {
        val existing = readProject(projectId) ?: return null
        if (existing.slides.none { it.id == slideId }) return null

        val clampedConfig = FillTransformMath.clampConfig(fillConfig)
        val updatedSlides = existing.slides.map { slide ->
            if (slide.id == slideId) slide.copy(fillConfig = clampedConfig) else slide
        }
        val updated = existing.copy(
            slides = updatedSlides,
            updatedAtEpochMs = clock(),
        )
        writeProjectAtomic(VaultPaths.projectRoot(projectsRootDir, projectId), updated)
        return updated
    }

    fun projectMediaDir(projectId: String): File {
        val projectDir = VaultPaths.projectRoot(projectsRootDir, projectId)
        ensureProjectSubdirs(projectDir)
        return VaultPaths.mediaDir(projectDir)
    }

    fun resolveProjectFile(projectId: String, relativePath: String): File {
        val projectDir = VaultPaths.projectRoot(projectsRootDir, projectId)
        return VaultPaths.resolveRelativeFile(projectDir, relativePath)
    }

    private fun deleteInternalProjectFile(projectDir: File, relativePath: String) {
        runCatching {
            val file = VaultPaths.resolveRelativeFile(projectDir, relativePath)
            if (file.isFile) {
                file.delete()
            }
        }
    }

    private fun ensureProjectSubdirs(projectDir: File) {
        projectDir.mkdirs()
        VaultPaths.mediaDir(projectDir).mkdirs()
        VaultPaths.overlaysDir(projectDir).mkdirs()
        VaultPaths.recordingsDir(projectDir).mkdirs()
    }

    private fun writeProjectAtomic(projectDir: File, document: ProjectDocument) {
        ensureProjectSubdirs(projectDir)
        val encoded = json.encodeToString(ProjectDocument.serializer(), document)
        val tmpFile = VaultPaths.projectJsonTmp(projectDir)
        val targetFile = VaultPaths.projectJson(projectDir)

        FileOutputStream(tmpFile).use { stream ->
            stream.write(encoded.toByteArray(Charsets.UTF_8))
            stream.fd.sync()
        }

        try {
            Files.move(
                tmpFile.toPath(),
                targetFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(
                tmpFile.toPath(),
                targetFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }
}
