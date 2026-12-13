package com.camstage.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.graphics.Color
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.camstage.app.di.AppContainer
import com.camstage.core.model.FillTransformMath
import com.camstage.core.model.ThemeMode
import com.camstage.feature.editor.EditorScreen
import com.camstage.feature.editor.SlideFillEditorScreen
import com.camstage.feature.projects.AddToProjectSheet
import com.camstage.feature.projects.ProjectsScreen
import com.camstage.feature.settings.*
import com.camstage.feature.stage.StageScreen
import kotlinx.coroutines.launch

object CamStageRoutes {
    const val PROJECTS = "projects"
    const val EDITOR = "editor/{projectId}"
    const val FILL_EDITOR_QUEUE = "fill_editor_queue/{projectId}"
    const val FILL_EDITOR_SLIDE = "fill_editor_slide/{projectId}/{slideId}"
    const val STAGE = "stage/{projectId}"

    fun editor(projectId: String): String = "editor/$projectId"
    fun fillEditorQueue(projectId: String): String = "fill_editor_queue/$projectId"
    fun fillEditorSlide(projectId: String, slideId: String): String = "fill_editor_slide/$projectId/$slideId"
    fun stage(projectId: String): String = "stage/$projectId"
}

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
    val destination by navController.currentBackStackEntryAsState()
    val settings = appContainer.stagePreferences
    val projects by appContainer.projectVaultRepository.projects.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var isShareImporting by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = if (destination?.destination?.route == CamStageRoutes.STAGE) Color.Black else MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CamStageRoutes.PROJECTS,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            composable(CamStageRoutes.PROJECTS) {
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val drawerScope = rememberCoroutineScope()
                val prefs by settings.preferences.collectAsStateWithLifecycle(initialValue = null)
                ModalNavigationDrawer(drawerState = drawer, drawerContent = {
                    ModalDrawerSheet(drawerState = drawer, drawerContainerColor = MaterialTheme.colorScheme.background,
                        drawerContentColor = MaterialTheme.colorScheme.onSurface) {
                        prefs?.let { saved ->
                            StudioMenu(themeMode, onToggleTheme, saved,
                                saveQuality = { scope.launch { settings.recording(it) } },
                                open = { page ->
                                    drawerScope.launch {
                                        drawer.close()
                                        navController.navigate("studio/${page.name}") { launchSingleTop = true }
                                    }
                                })
                        }
                    }
                }) {
                    ProjectsScreen(
                        gallery = appContainer.gallery,
                        repository = appContainer.projectVaultRepository,
                        openMenu = { drawerScope.launch { drawer.open() } },
                        onOpenProject = { navController.navigate(CamStageRoutes.editor(it)) },
                    )
                }
            }
            StudioPage.entries.forEach { page ->
                composable("studio/${page.name}") {
                    val prefs by settings.preferences.collectAsStateWithLifecycle(initialValue = null)
                    val back: () -> Unit = { navController.popBackStack() }
                    StudioPageLayout(page, back) {
                        val saved = prefs ?: return@StudioPageLayout
                        when (page) {
                            StudioPage.CONTROLS -> StageControlSettings(saved,
                                edgeTap = { scope.launch { settings.edgeTap(it) } },
                                volumeKeys = { scope.launch { settings.volumeKeys(it) } })
                            StudioPage.CAMERA -> CameraSettings(saved.cameraConfig) {
                                scope.launch { settings.camera(it) }
                            }
                            StudioPage.AUDIO -> AudioSettings(saved.audioConfig) {
                                scope.launch { settings.audio(it) }
                            }
                            StudioPage.TRANSITIONS -> TransitionSettings(saved.selectedTransition,
                                save = settings::transition, done = back) { slides, frame ->
                                TransitionSurface(appContainer, slides, frame)
                            }
                            StudioPage.ABOUT -> AboutCamStage(com.camstage.app.R.drawable.ic_launcher_foreground)
                        }
                    }
                }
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
