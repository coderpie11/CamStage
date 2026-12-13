package com.camstage.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.camstage.app.di.AppContainer
import com.camstage.core.model.FillTransformMath
import com.camstage.core.model.ThemeMode
import com.camstage.feature.editor.EditorScreen
import com.camstage.feature.editor.SlideFillEditorScreen
import com.camstage.feature.projects.AddToProjectSheet
import com.camstage.feature.projects.ProjectsScreen
import com.camstage.feature.settings.SettingsScreen
import com.camstage.feature.stage.StageScreen
import kotlinx.coroutines.launch

object CamStageRoutes {
    const val PROJECTS = "projects"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{projectId}"
    const val FILL_EDITOR_QUEUE = "fill_editor_queue/{projectId}"
    const val FILL_EDITOR_SLIDE = "fill_editor_slide/{projectId}/{slideId}"
    const val STAGE = "stage/{projectId}"

    fun editor(projectId: String): String = "editor/$projectId"
    fun fillEditorQueue(projectId: String): String = "fill_editor_queue/$projectId"
    fun fillEditorSlide(projectId: String, slideId: String): String = "fill_editor_slide/$projectId/$slideId"
    fun stage(projectId: String): String = "stage/$projectId"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        route = CamStageRoutes.PROJECTS,
        label = "Projects",
        icon = Icons.Outlined.Folder,
    ),
    TopLevelDestination(
        route = CamStageRoutes.SETTINGS,
        label = "Settings",
        icon = Icons.Outlined.Settings,
    ),
)

@Composable
fun CamStageAppShell(
    registerVolume: (((Boolean)->Unit)?) -> Unit,
    appContainer: AppContainer,
    themeMode: ThemeMode,
    pendingSharedUris: List<Uri>,
    onClearSharedUris: () -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = topLevelDestinations.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    val projects by appContainer.projectVaultRepository.projects.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var isShareImporting by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    topLevelDestinations.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == destination.route
                        } == true

                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label,
                                )
                            },
                            label = {
                                Text(
                                    text = destination.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CamStageRoutes.PROJECTS,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(CamStageRoutes.PROJECTS) {
                ProjectsScreen(
                    repository = appContainer.projectVaultRepository,
                    onOpenProject = { projectId ->
                        navController.navigate(CamStageRoutes.editor(projectId))
                    },
                )
            }
            composable(CamStageRoutes.SETTINGS) {
                SettingsScreen(
                    stageRepository = appContainer.stagePreferences,
                    themeMode = themeMode,
                    onToggleTheme = onToggleTheme,
                )
            }
            composable(
                route = CamStageRoutes.EDITOR,
                arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
                EditorScreen(
                    projectId = projectId,
                    repository = appContainer.projectVaultRepository,
                    mediaImporter = appContainer.nonDestructiveMediaImporter,
                    onBack = { navController.popBackStack() },
                    onEditSlideFill = { slideId ->
                        navController.navigate(CamStageRoutes.fillEditorSlide(projectId, slideId))
                    },
                    onConfigureUnresolvedSlides = {
                        navController.navigate(CamStageRoutes.fillEditorQueue(projectId))
                    },
                    onOpenStage = { id ->
                        scope.launch {
                            val doc = appContainer.projectVaultRepository.getProject(id)
                            if (doc != null && FillTransformMath.hasUnresolvedSlides(doc.slides)) {
                                navController.navigate(CamStageRoutes.fillEditorQueue(id))
                            } else {
                                navController.navigate(CamStageRoutes.stage(id))
                            }
                        }
                    },
                )
            }
            composable(
                route = CamStageRoutes.FILL_EDITOR_QUEUE,
                arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
                SlideFillEditorScreen(
                    projectId = projectId,
                    initialSlideId = null,
                    queueUnresolvedOnly = true,
                    repository = appContainer.projectVaultRepository,
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = CamStageRoutes.FILL_EDITOR_SLIDE,
                arguments = listOf(
                    navArgument("projectId") { type = NavType.StringType },
                    navArgument("slideId") { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
                val slideId = backStackEntry.arguments?.getString("slideId")
                SlideFillEditorScreen(
                    projectId = projectId,
                    initialSlideId = slideId,
                    queueUnresolvedOnly = false,
                    repository = appContainer.projectVaultRepository,
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = CamStageRoutes.STAGE,
                arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
                val project by remember(projectId) { appContainer.projectVaultRepository.observeProject(projectId) }
                    .collectAsStateWithLifecycle(initialValue = null)
                val prefs by appContainer.stagePreferences.preferences.collectAsStateWithLifecycle(initialValue = null)
                val doc = project
                val preferences = prefs
                if (doc != null && preferences != null) StageScreen(doc, preferences, appContainer::downloadSlide,
                    { config -> scope.launch { appContainer.stagePreferences.camera(config) } },
                    { config -> scope.launch { appContainer.stagePreferences.audio(config) } },
                    appContainer::createMixer, appContainer::createRenderer, appContainer::createRecorder, { appContainer.projectVaultRepository.resolveProjectFile(projectId,it) },
                    registerVolume, { navController.popBackStack() })
            }
        }
    }

    if (pendingSharedUris.isNotEmpty()) {
        AddToProjectSheet(
            sharedCount = pendingSharedUris.size,
            projects = projects,
            isImporting = isShareImporting,
            onSelectExistingProject = { projectId ->
                scope.launch {
                    isShareImporting = true
                    try {
                        val result = appContainer.nonDestructiveMediaImporter.importUris(
                            projectId = projectId,
                            uris = pendingSharedUris,
                        )
                        onClearSharedUris()
                        navController.navigate(CamStageRoutes.editor(projectId)) {
                            launchSingleTop = true
                        }
                        if (FillTransformMath.hasUnresolvedSlides(result.importedSlides)) {
                            navController.navigate(CamStageRoutes.fillEditorQueue(projectId)) {
                                launchSingleTop = true
                            }
                        }
                    } finally {
                        isShareImporting = false
                    }
                }
            },
            onCreateNewProjectAndImport = { name, aspectRatio ->
                scope.launch {
                    isShareImporting = true
                    try {
                        val created = appContainer.projectVaultRepository.createProject(name, aspectRatio)
                        val result = appContainer.nonDestructiveMediaImporter.importUris(
                            projectId = created.id,
                            uris = pendingSharedUris,
                        )
                        onClearSharedUris()
                        navController.navigate(CamStageRoutes.editor(created.id)) {
                            launchSingleTop = true
                        }
                        if (FillTransformMath.hasUnresolvedSlides(result.importedSlides)) {
                            navController.navigate(CamStageRoutes.fillEditorQueue(created.id)) {
                                launchSingleTop = true
                            }
                        }
                    } finally {
                        isShareImporting = false
                    }
                }
            },
            onDismiss = onClearSharedUris,
        )
    }
}
