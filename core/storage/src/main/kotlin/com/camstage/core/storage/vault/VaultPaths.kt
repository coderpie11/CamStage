package com.camstage.core.storage.vault

import java.io.File

/**
 * Defines the non-destructive local project vault structure under `filesDir/Projects/<projectId>/`.
 */
object VaultPaths {
    const val PROJECTS_DIR_NAME = "Projects"
    const val PROJECT_JSON_NAME = "project.json"
    const val PROJECT_JSON_TMP_NAME = "project.json.tmp"
    const val MEDIA_DIR_NAME = "media"
    const val OVERLAYS_DIR_NAME = "overlays"
    const val RECORDINGS_DIR_NAME = "recordings"

    fun projectsRoot(filesDir: File): File = File(filesDir, PROJECTS_DIR_NAME)

    fun projectRoot(projectsRootDir: File, projectId: String): File {
        require(isSafeSegment(projectId)) { "Invalid projectId: $projectId" }
        val root = projectsRootDir.canonicalFile
        return File(root, projectId).also { require(it.canonicalFile == it) }
    }

    fun projectJson(projectDir: File): File = File(projectDir, PROJECT_JSON_NAME)

    fun projectJsonTmp(projectDir: File): File = File(projectDir, PROJECT_JSON_TMP_NAME)

    fun mediaDir(projectDir: File): File = File(projectDir, MEDIA_DIR_NAME)

    fun overlaysDir(projectDir: File): File = File(projectDir, OVERLAYS_DIR_NAME)

    fun recordingsDir(projectDir: File): File = File(projectDir, RECORDINGS_DIR_NAME)

    fun resolveRelativeFile(projectDir: File, relativePath: String): File {
        require(relativePath.split('/').all(::isSafeSegment)) { "Invalid relative path" }
        val canonicalRoot = projectDir.canonicalFile
        val resolved = File(canonicalRoot, relativePath).canonicalFile
        require(resolved.path.startsWith(canonicalRoot.path + File.separator)) {
            "Path escapes project directory: $relativePath"
        }
        return resolved
    }

    private fun isSafeSegment(value: String): Boolean =
        value.isNotBlank() && ':' !in value && '\u0000' !in value &&
            !value.contains('/') &&
            !value.contains('\\') &&
            value != "." &&
            value != ".."
}
