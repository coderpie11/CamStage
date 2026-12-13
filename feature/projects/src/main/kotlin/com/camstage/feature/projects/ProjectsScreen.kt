package com.camstage.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.ProjectSummary
import com.camstage.core.storage.vault.GalleryRecordings
import com.camstage.core.storage.vault.ProjectVaultRepository
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun ProjectsScreen(
    repository: ProjectVaultRepository,
    gallery: GalleryRecordings,
    openMenu: () -> Unit,
    onOpenProject: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val projects by repository.projects.collectAsStateWithLifecycle()
    var retry by remember { mutableIntStateOf(0) }
    val recordings by remember(gallery, retry) {
        gallery.recordings.map { Result.success(it) }.catch { emit(Result.failure(it)) }
    }.collectAsStateWithLifecycle(initialValue = null, minActiveState = Lifecycle.State.RESUMED)
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableStateOf(StudioTab.PROJECTS) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectSummary?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { StudioHeader(openMenu) },
        floatingActionButton = {
            if (selectedTab == StudioTab.PROJECTS) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("New Project") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
            val columns = when {
                maxWidth >= 960.dp -> 3
                maxWidth >= 600.dp -> 2
                else -> 1
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                StudioTabs(selectedTab, projects.size, recordings?.getOrNull()?.size) { selectedTab = it }
                when (selectedTab) {
                    StudioTab.RECORDINGS -> RecordingsTab(gallery, recordings, columns) { retry++ }
                    StudioTab.PROJECTS -> if (projects.isEmpty()) {
                        EmptyVaultCard(Icons.Outlined.AddPhotoAlternate, "Create your first project",
                            "Choose a format, add photos or videos, then present your slides on Stage.",
                            "9:16 Portrait   •   16:9 Landscape")
                    } else {
                        LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(projects, key = { it.id }) { project ->
                                ProjectCard(project, { onOpenProject(project.id) },
                                    { renameTarget = project }, { deleteTarget = project })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, aspectRatio ->
                showCreateDialog = false
                scope.launch {
                    val created = repository.createProject(name, aspectRatio)
                    onOpenProject(created.id)
                }
            },
        )
    }

    renameTarget?.let { target ->
        RenameProjectDialog(
            currentName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                val projectId = target.id
                renameTarget = null
                scope.launch {
                    repository.renameProject(projectId, newName)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        DeleteProjectDialog(
            projectName = target.name,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                val projectId = target.id
                deleteTarget = null
                scope.launch {
                    repository.deleteProject(projectId)
                }
            },
        )
    }
}

@Composable
private fun ProjectCard(
    project: ProjectSummary,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    StudioCard(onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.primaryContainer,
                RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Icon(if (project.aspectRatio == AspectRatioPreset.PORTRAIT_9_16)
                    Icons.Outlined.CropPortrait else Icons.Outlined.CropLandscape, null,
                    Modifier.size(28.dp), MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    PillBadge(
                        text = project.aspectRatio.shortBadge,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val slideWord = if (project.slideCount == 1) "slide" else "slides"
                    Text(
                        text = "${project.slideCount} $slideWord",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (project.unresolvedFillCount > 0) {
                        PillBadge(
                            text = "${project.unresolvedFillCount} fill required",
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Project actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = {
                            Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Delete",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PillBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, aspectRatio: AspectRatioPreset) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var aspectRatio by remember { mutableStateOf(AspectRatioPreset.PORTRAIT_9_16) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showError && it.trim().isNotEmpty()) showError = false
                    },
                    label = { Text("Project name") },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("Please enter a project name") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Project format",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = aspectRatio == preset,
                            onClick = { aspectRatio = preset },
                            label = {
                                Text(
                                    text = preset.displayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        showError = true
                    } else {
                        onCreate(trimmed, aspectRatio)
                    }
                },
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun RenameProjectDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Project") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (showError && it.trim().isNotEmpty()) showError = false
                },
                label = { Text("Project name") },
                singleLine = true,
                isError = showError,
                supportingText = if (showError) {
                    { Text("Project name cannot be empty") }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        showError = true
                    } else {
                        onConfirm(trimmed)
                    }
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun DeleteProjectDialog(
    projectName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete \"$projectName\"?") },
        text = {
            Text(
                text = "This removes only CamStage's local project folder and copied slides. Your phone gallery originals will NOT be deleted.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
