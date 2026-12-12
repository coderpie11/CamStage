package com.camstage.core.storage.vault

import java.io.File

/**
 * Defines the non-destructive local project vault structure under `filesDir/Projects/<projectId>/`.
 * Full vault CRUD and import operations will be implemented in Phase 2.
 */
object VaultPaths {
    const val PROJECTS_DIR_NAME = "Projects"
    const val PROJECT_JSON_NAME = "project.json"
    const val MEDIA_DIR_NAME = "media"
    const val OVERLAYS_DIR_NAME = "overlays"
    const val RECORDINGS_DIR_NAME = "recordings"

    fun projectsRoot(filesDir: File): File = File(filesDir, PROJECTS_DIR_NAME)

    fun projectRoot(filesDir: File, projectId: String): File =
        File(projectsRoot(filesDir), projectId)
}
