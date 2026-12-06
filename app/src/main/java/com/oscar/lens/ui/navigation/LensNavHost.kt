package com.oscar.lens.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.oscar.lens.di.LensAppContainer
import com.oscar.lens.domain.model.TransitionStyle
import com.oscar.lens.ui.camera.CameraScreen
import com.oscar.lens.ui.camera.CameraViewModel
import com.oscar.lens.ui.detail.DocumentDetailScreen
import com.oscar.lens.ui.detail.DocumentDetailViewModel
import com.oscar.lens.ui.editor.EditorScreen
import com.oscar.lens.ui.editor.EditorViewModel
import com.oscar.lens.ui.library.LibraryScreen
import com.oscar.lens.ui.library.LibraryViewModel
import com.oscar.lens.ui.library.TrashScreen
import com.oscar.lens.ui.settings.SettingsScreen
import com.oscar.lens.ui.settings.SettingsViewModel
import com.oscar.lens.ui.theme.LocalLensUiConfig
import com.oscar.lens.ui.viewModelFactory

object LensRoutes {
    const val LIBRARY = "library"
    const val TRASH = "trash"
    const val SETTINGS = "settings"
    const val CAMERA = "camera"
    const val EDITOR_BATCH = "editor"
    const val EDITOR_PAGE = "editor?pageId={pageId}"
    const val DETAIL = "detail/{documentId}"

    fun editorForPage(pageId: String) = "editor?pageId=$pageId"
    fun detail(documentId: String) = "detail/$documentId"
}

@Composable
fun LensNavHost(
    container: LensAppContainer,
    openCameraOnStart: Boolean = false,
) {
    val navController = rememberNavController()
    var handledLaunchShortcut by rememberSaveable { mutableStateOf(false) }
    val animCfg = LocalLensUiConfig.current.animations
    val screenDur = animCfg.durationMillis(220)
    val screenStyle = if (!animCfg.enabled || screenDur == 0) TransitionStyle.NONE else animCfg.screenTransition

    LaunchedEffect(openCameraOnStart) {
        if (openCameraOnStart && !handledLaunchShortcut) {
            handledLaunchShortcut = true
            container.batchStore.startNewBatch()
            navController.navigate(LensRoutes.CAMERA)
        }
    }

    NavHost(
        navController = navController,
        startDestination = LensRoutes.LIBRARY,
        enterTransition = {
            when (screenStyle) {
                TransitionStyle.NONE -> EnterTransition.None
                TransitionStyle.FADE -> fadeIn(tween(screenDur))
                TransitionStyle.FADE_SCALE -> fadeIn(tween(screenDur)) + scaleIn(tween(screenDur), initialScale = 0.97f)
                TransitionStyle.SLIDE -> slideInHorizontally(tween(screenDur)) { it / 4 } + fadeIn(tween(screenDur))
            }
        },
        exitTransition = {
            when (screenStyle) {
                TransitionStyle.NONE -> ExitTransition.None
                TransitionStyle.FADE,
                TransitionStyle.FADE_SCALE, -> fadeOut(tween(screenDur))
                TransitionStyle.SLIDE -> slideOutHorizontally(tween(screenDur)) { -it / 6 } + fadeOut(tween(screenDur))
            }
        },
        popEnterTransition = {
            when (screenStyle) {
                TransitionStyle.NONE -> EnterTransition.None
                TransitionStyle.FADE,
                TransitionStyle.FADE_SCALE, -> fadeIn(tween(screenDur))
                TransitionStyle.SLIDE -> slideInHorizontally(tween(screenDur)) { -it / 6 } + fadeIn(tween(screenDur))
            }
        },
        popExitTransition = {
            when (screenStyle) {
                TransitionStyle.NONE -> ExitTransition.None
                TransitionStyle.FADE,
                TransitionStyle.FADE_SCALE, -> fadeOut(tween(screenDur))
                TransitionStyle.SLIDE -> slideOutHorizontally(tween(screenDur)) { it / 4 } + fadeOut(tween(screenDur))
            }
        },
    ) {
        composable(LensRoutes.LIBRARY) {
            val vm: LibraryViewModel = viewModel(
                factory = viewModelFactory {
                    LibraryViewModel(
                        repository = container.documentRepository,
                        storage = container.storage,
                        detector = container.documentDetector,
                        batchStore = container.batchStore,
                        preferences = container.preferences,
                        exporter = container.documentExporter,
                        uiConfigRepository = container.uiConfigRepository,
                    )
                },
            )
            LibraryScreen(
                viewModel = vm,
                onScanClick = { navController.navigate(LensRoutes.CAMERA) },
                onImportComplete = { navController.navigate(LensRoutes.EDITOR_BATCH) },
                onDocumentClick = { docId -> navController.navigate(LensRoutes.detail(docId)) },
                onTrashClick = { navController.navigate(LensRoutes.TRASH) },
                onSettingsClick = { navController.navigate(LensRoutes.SETTINGS) },
            )
        }

        composable(LensRoutes.TRASH) {
            val vm: LibraryViewModel = viewModel(
                factory = viewModelFactory {
                    LibraryViewModel(
                        repository = container.documentRepository,
                        storage = container.storage,
                        detector = container.documentDetector,
                        batchStore = container.batchStore,
                    )
                },
            )
            TrashScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
            )
        }

        composable(LensRoutes.SETTINGS) {
            val context = LocalContext.current.applicationContext
            val vm: SettingsViewModel = viewModel(
                factory = viewModelFactory {
                    SettingsViewModel(
                        appContext = context,
                        preferences = container.preferences,
                        repository = container.documentRepository,
                        syncScheduler = container.driveSyncScheduler,
                        uiConfigRepository = container.uiConfigRepository,
                    )
                },
            )
            SettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
            )
        }

        composable(LensRoutes.CAMERA) {
            val vm: CameraViewModel = viewModel(
                factory = viewModelFactory {
                    CameraViewModel(
                        storage = container.storage,
                        detector = container.documentDetector,
                        batchStore = container.batchStore,
                    )
                },
            )
            CameraScreen(
                viewModel = vm,
                onClose = {
                    container.batchStore.clear()
                    if (!navController.popBackStack()) {
                        navController.navigate(LensRoutes.LIBRARY) {
                            popUpTo(LensRoutes.CAMERA) { inclusive = true }
                        }
                    }
                },
                onProceedToEditor = {
                    navController.navigate(LensRoutes.EDITOR_BATCH)
                },
            )
        }

        composable(
            route = LensRoutes.EDITOR_PAGE,
            arguments = listOf(
                navArgument("pageId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val pageId = backStackEntry.arguments?.getString("pageId")
            val vm: EditorViewModel = viewModel(
                factory = viewModelFactory {
                    EditorViewModel(
                        repository = container.documentRepository,
                        detector = container.documentDetector,
                        filterEngine = container.imageFilterEngine,
                        batchStore = container.batchStore,
                        existingPageId = pageId,
                        preferences = container.preferences,
                        syncScheduler = container.driveSyncScheduler,
                    )
                },
            )
            EditorScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onSaved = { docId ->
                    if (pageId != null) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(LensRoutes.detail(docId)) {
                            popUpTo(LensRoutes.LIBRARY)
                        }
                    }
                },
            )
        }

        composable(
            route = LensRoutes.DETAIL,
            arguments = listOf(navArgument("documentId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val documentId = backStackEntry.arguments?.getString("documentId").orEmpty()
            val vm: DocumentDetailViewModel = viewModel(
                factory = viewModelFactory {
                    DocumentDetailViewModel(
                        documentId = documentId,
                        repository = container.documentRepository,
                        storage = container.storage,
                        detector = container.documentDetector,
                        batchStore = container.batchStore,
                        exporter = container.documentExporter,
                        preferences = container.preferences,
                        syncScheduler = container.driveSyncScheduler,
                        ocrEngine = container.ocrEngine,
                    )
                },
            )
            DocumentDetailScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onEditPage = { pageId -> navController.navigate(LensRoutes.editorForPage(pageId)) },
                onAddPageFromCamera = { navController.navigate(LensRoutes.CAMERA) },
                onAddPageToEditor = { navController.navigate(LensRoutes.EDITOR_BATCH) },
                onOpenSettings = { navController.navigate(LensRoutes.SETTINGS) },
            )
        }
    }
}
