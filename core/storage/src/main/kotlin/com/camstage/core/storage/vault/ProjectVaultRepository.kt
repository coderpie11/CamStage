package com.camstage.core.storage.vault

import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.ProjectDocument
import com.camstage.core.model.ProjectSummary
import com.camstage.core.model.SlideFillConfig
import com.camstage.core.model.SlideItem
import com.camstage.core.model.toSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

interface ProjectVaultRepository {
    val projects: StateFlow<List<ProjectSummary>>
    fun observeAllDocuments(): Flow<List<ProjectDocument>>
    fun observeProject(projectId: String): Flow<ProjectDocument?>
    suspend fun refresh()
    suspend fun getProject(projectId: String): ProjectDocument?
    suspend fun createProject(name: String, aspectRatio: AspectRatioPreset): ProjectDocument
    suspend fun renameProject(projectId: String, newName: String): ProjectDocument?
    suspend fun deleteProject(projectId: String): Boolean
    suspend fun appendSlides(projectId: String, newSlides: List<SlideItem>): ProjectDocument?
    suspend fun reorderSlides(projectId: String, fromIndex: Int, toIndex: Int): ProjectDocument?
    suspend fun deleteSlide(projectId: String, slideId: String): ProjectDocument?
    suspend fun updateSlideFillConfig(
        projectId: String,
        slideId: String,
        fillConfig: SlideFillConfig,
    ): ProjectDocument?
    fun projectMediaDir(projectId: String): File
    fun resolveProjectFile(projectId: String, relativePath: String): File
}

class LocalProjectVaultRepository(
    private val store: ProjectVaultStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ProjectVaultRepository {

    private val mutex = Mutex()
    private val documentsMap = MutableStateFlow<Map<String, ProjectDocument>>(emptyMap())
    private val _projects = MutableStateFlow<List<ProjectSummary>>(emptyList())
    override val projects: StateFlow<List<ProjectSummary>> = _projects.asStateFlow()

    init {
        val initial = store.listProjectDocuments()
        publishDocuments(initial)
    }

    override fun observeAllDocuments(): Flow<List<ProjectDocument>> =
        documentsMap.map { map -> map.values.sortedByDescending { it.updatedAtEpochMs } }

    override fun observeProject(projectId: String): Flow<ProjectDocument?> =
        documentsMap.map { it[projectId] }

    override suspend fun refresh() {
        withContext(ioDispatcher) {
            mutex.withLock {
                publishDocuments(store.listProjectDocuments())
            }
        }
    }

    override suspend fun getProject(projectId: String): ProjectDocument? =
        documentsMap.value[projectId] ?: withContext(ioDispatcher) {
            mutex.withLock {
                store.readProject(projectId)
            }
        }

    override suspend fun createProject(
        name: String,
        aspectRatio: AspectRatioPreset,
    ): ProjectDocument = withContext(ioDispatcher) {
        mutex.withLock {
            val created = store.createProject(name = name, aspectRatio = aspectRatio)
            publishDocuments(store.listProjectDocuments())
            created
        }
    }

    override suspend fun renameProject(
        projectId: String,
        newName: String,
    ): ProjectDocument? = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = store.renameProject(projectId, newName)
            publishDocuments(store.listProjectDocuments())
            updated
        }
    }

    override suspend fun deleteProject(projectId: String): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val deleted = store.deleteProject(projectId)
            publishDocuments(store.listProjectDocuments())
            deleted
        }
    }

    override suspend fun appendSlides(
        projectId: String,
        newSlides: List<SlideItem>,
    ): ProjectDocument? = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = store.appendSlides(projectId, newSlides)
            publishDocuments(store.listProjectDocuments())
            updated
        }
    }

    override suspend fun reorderSlides(
        projectId: String,
        fromIndex: Int,
        toIndex: Int,
    ): ProjectDocument? = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = store.reorderSlides(projectId, fromIndex, toIndex)
            publishDocuments(store.listProjectDocuments())
            updated
        }
    }

    override suspend fun deleteSlide(
        projectId: String,
        slideId: String,
    ): ProjectDocument? = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = store.deleteSlide(projectId, slideId)
            publishDocuments(store.listProjectDocuments())
            updated
        }
    }

    override suspend fun updateSlideFillConfig(
        projectId: String,
        slideId: String,
        fillConfig: SlideFillConfig,
    ): ProjectDocument? = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = store.updateSlideFillConfig(projectId, slideId, fillConfig)
            if (updated != null) {
                publishDocuments(store.listProjectDocuments())
            }
            updated
        }
    }

    override fun projectMediaDir(projectId: String): File = store.projectMediaDir(projectId)

    override fun resolveProjectFile(projectId: String, relativePath: String): File =
        store.resolveProjectFile(projectId, relativePath)

    private fun publishDocuments(documents: List<ProjectDocument>) {
        val sorted = documents.sortedByDescending { it.updatedAtEpochMs }
        documentsMap.value = sorted.associateBy { it.id }
        _projects.value = sorted.map { it.toSummary() }
    }
}
