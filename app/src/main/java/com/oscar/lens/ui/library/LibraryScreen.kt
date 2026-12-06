package com.oscar.lens.ui.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.oscar.lens.core.export.DocumentExporter
import com.oscar.lens.core.export.PdfQuality
import com.oscar.lens.domain.model.AnimationUiConfig
import com.oscar.lens.domain.model.DocumentSummary
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.LibrarySortOrder
import com.oscar.lens.domain.model.LibraryUiConfig
import com.oscar.lens.domain.model.LibraryViewMode
import com.oscar.lens.domain.model.TransitionStyle
import com.oscar.lens.ui.components.PdfQualityPickerDialog
import com.oscar.lens.ui.theme.LocalLensUiConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onScanClick: () -> Unit,
    onImportComplete: () -> Unit,
    onDocumentClick: (String) -> Unit,
    onTrashClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importImagesToEditor(context.contentResolver, uris, onImportComplete)
        }
    }

    LibraryScreenContent(
        state = state,
        onSearchQueryChange = viewModel::setSearchQuery,
        onSelectFolder = viewModel::selectFolder,
        onCreateFolder = viewModel::createFolder,
        onDeleteFolder = viewModel::deleteFolder,
        onScanClick = {
            viewModel.prepareNewCameraBatch()
            onScanClick()
        },
        onImportClick = {
            pickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onDocumentClick = onDocumentClick,
        onRenameDocument = viewModel::renameDocument,
        onMoveDocument = viewModel::moveDocumentToFolder,
        onMoveToTrash = viewModel::moveToTrash,
        onTrashClick = onTrashClick,
        onSettingsClick = onSettingsClick,
        onDismissUpdateBanner = viewModel::dismissUpdateBanner,
        onStartSelection = viewModel::startSelection,
        onToggleSelection = viewModel::toggleDocumentSelection,
        onSelectAll = viewModel::selectAllVisible,
        onClearSelection = viewModel::clearSelection,
        onMoveSelectedToTrash = viewModel::moveSelectedToTrash,
        onMoveSelectedToFolder = viewModel::moveSelectedToFolder,
        onSharePdf = { docId, quality -> viewModel.shareDocumentPdf(context, docId, quality) },
        onSelectViewMode = viewModel::setViewMode,
        onSelectSortOrder = viewModel::setSortOrder,
        onDismissAnnouncement = viewModel::dismissAnnouncement,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreenContent(
    state: LibraryUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onScanClick: () -> Unit,
    onImportClick: () -> Unit,
    onDocumentClick: (String) -> Unit,
    onRenameDocument: (String, String) -> Unit,
    onMoveDocument: (String, String?) -> Unit,
    onMoveToTrash: (String) -> Unit,
    onTrashClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    onStartSelection: (String) -> Unit = {},
    onToggleSelection: (String) -> Unit = {},
    onSelectAll: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onMoveSelectedToTrash: () -> Unit = {},
    onMoveSelectedToFolder: (String?) -> Unit = {},
    onSharePdf: (String, PdfQuality) -> Unit = { _, _ -> },
    onSelectViewMode: (LibraryViewMode) -> Unit = {},
    onSelectSortOrder: (LibrarySortOrder) -> Unit = {},
    onDismissAnnouncement: (String) -> Unit = {},
) {
    val uiConfig = LocalLensUiConfig.current
    val libCfg = uiConfig.library
    val animCfg = uiConfig.animations

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DocumentSummary?>(null) }
    var moveTarget by remember { mutableStateOf<DocumentSummary?>(null) }
    var sharePdfTarget by remember { mutableStateOf<DocumentSummary?>(null) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = state.isSelectionMode) {
        onClearSelection()
    }

    Scaffold(
        topBar = {
            AnimatedContent(
                targetState = state.isSelectionMode,
                transitionSpec = {
                    val dur = animCfg.durationMillis(180)
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "LibraryTopBar",
            ) { selectionMode ->
                if (selectionMode) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        navigationIcon = {
                            IconButton(onClick = onClearSelection) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancelar selección")
                            }
                        },
                        title = {
                            Text(
                                text = "${state.selectedDocumentIds.size} seleccionado(s)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        actions = {
                            IconButton(onClick = onSelectAll) {
                                Icon(Icons.Outlined.SelectAll, contentDescription = "Seleccionar todo")
                            }
                            IconButton(onClick = { showBulkMoveDialog = true }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.DriveFileMove,
                                    contentDescription = "Mover seleccionados",
                                )
                            }
                            IconButton(onClick = { showBulkDeleteConfirm = true }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Eliminar seleccionados",
                                )
                            }
                        },
                    )
                } else {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = libCfg.appTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (libCfg.showSubtitle) {
                                    Text(
                                        text = if (state.documents.isEmpty()) {
                                            "Escáner local privado"
                                        } else {
                                            "${state.documents.size} documento(s)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = onTrashClick) {
                                BadgedBox(
                                    badge = {
                                        if (state.trashedCount > 0) {
                                            Badge { Text("${state.trashedCount}") }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Papelera",
                                    )
                                }
                            }
                            IconButton(onClick = onSettingsClick) {
                                BadgedBox(
                                    badge = {
                                        if (state.availableUpdateTag != null) {
                                            Badge()
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Configuración",
                                    )
                                }
                            }
                        },
                    )
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !state.isSelectionMode,
                enter = fadeIn(tween(animCfg.durationMillis(180))) + scaleIn(tween(animCfg.durationMillis(180))),
                exit = fadeOut(tween(animCfg.durationMillis(140))) + scaleOut(tween(animCfg.durationMillis(140))),
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (libCfg.showImportFab) {
                        SmallFloatingActionButton(
                            onClick = onImportClick,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = "Importar desde fotos",
                            )
                        }
                    }
                    if (libCfg.extendedScanFab) {
                        ExtendedFloatingActionButton(
                            onClick = onScanClick,
                            icon = { Icon(Icons.Outlined.DocumentScanner, contentDescription = null) },
                            text = { Text("Escanear", fontWeight = FontWeight.SemiBold) },
                        )
                    } else {
                        FloatingActionButton(onClick = onScanClick) {
                            Icon(Icons.Outlined.DocumentScanner, contentDescription = "Escanear")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val announcement = state.announcement
                AnimatedVisibility(
                    visible = announcement != null && !state.isSelectionMode,
                    enter = fadeIn(tween(animCfg.durationMillis(200))) + expandVertically(tween(animCfg.durationMillis(200))),
                    exit = fadeOut(tween(animCfg.durationMillis(160))) + shrinkVertically(tween(animCfg.durationMillis(160))),
                ) {
                    if (announcement != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Campaign,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = announcement.message,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                                if (announcement.dismissible) {
                                    IconButton(
                                        onClick = { onDismissAnnouncement(announcement.id) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Cerrar aviso",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.availableUpdateTag != null && !state.isSelectionMode,
                    enter = fadeIn(tween(animCfg.durationMillis(200))) + expandVertically(tween(animCfg.durationMillis(200))),
                    exit = fadeOut(tween(animCfg.durationMillis(160))) + shrinkVertically(tween(animCfg.durationMillis(160))),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Actualización ${state.availableUpdateTag} disponible",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            TextButton(onClick = onSettingsClick) {
                                Text("Actualizar")
                            }
                            TextButton(onClick = onDismissUpdateBanner) {
                                Text("Omitir")
                            }
                        }
                    }
                }

                // Compact search + sort + view mode bar
                SearchAndControlsBar(
                    query = state.searchQuery,
                    onQueryChange = onSearchQueryChange,
                    libCfg = libCfg,
                    animCfg = animCfg,
                    viewMode = state.viewMode,
                    sortOrder = state.sortOrder,
                    onSelectViewMode = onSelectViewMode,
                    onSelectSortOrder = onSelectSortOrder,
                )

                // Folder chips + inline "+ Carpeta"
                if (libCfg.showFolderChips) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = state.selectedFolderId == null,
                            onClick = { onSelectFolder(null) },
                            label = { Text("Todos") },
                        )
                        state.folders.forEach { folder ->
                            var folderMenuOpen by remember { mutableStateOf(false) }
                            Box {
                                FilterChip(
                                    selected = state.selectedFolderId == folder.id,
                                    onClick = { onSelectFolder(folder.id) },
                                    label = { Text(folder.name) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.MoreVert,
                                            contentDescription = "Opciones de carpeta",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { folderMenuOpen = true },
                                        )
                                    },
                                )
                                DropdownMenu(
                                    expanded = folderMenuOpen,
                                    onDismissRequest = { folderMenuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Eliminar carpeta") },
                                        onClick = {
                                            folderMenuOpen = false
                                            onDeleteFolder(folder.id)
                                        },
                                    )
                                }
                            }
                        }
                        AssistChip(
                            onClick = { showCreateFolderDialog = true },
                            label = { Text("Carpeta") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CreateNewFolder,
                                    contentDescription = "Nueva carpeta",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }

                if (state.documents.isEmpty()) {
                    EmptyLibraryPlaceholder(
                        hasFilter = state.searchQuery.isNotBlank() || state.selectedFolderId != null,
                        emptyTitle = libCfg.emptyTitle,
                        emptySubtitle = libCfg.emptySubtitle,
                        onScanClick = onScanClick,
                        onImportClick = onImportClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    val onDocClick: (DocumentSummary) -> Unit = { doc ->
                        if (state.isSelectionMode) {
                            onToggleSelection(doc.id)
                        } else {
                            onDocumentClick(doc.id)
                        }
                    }
                    val onDocLongClick: (DocumentSummary) -> Unit = { doc ->
                        if (state.isSelectionMode) {
                            onToggleSelection(doc.id)
                        } else {
                            onStartSelection(doc.id)
                        }
                    }

                    AnimatedContent(
                        targetState = state.viewMode,
                        transitionSpec = {
                            val dur = animCfg.durationMillis(220)
                            if (!animCfg.enabled || dur == 0) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                when (animCfg.viewTransition) {
                                    TransitionStyle.NONE -> EnterTransition.None togetherWith ExitTransition.None
                                    TransitionStyle.FADE -> fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                                    TransitionStyle.FADE_SCALE ->
                                        (fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.97f)) togetherWith
                                            fadeOut(tween(dur))
                                    TransitionStyle.SLIDE ->
                                        (slideInHorizontally(tween(dur)) { it / 8 } + fadeIn(tween(dur))) togetherWith
                                            (slideOutHorizontally(tween(dur)) { -it / 8 } + fadeOut(tween(dur)))
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        label = "LibraryViewMode",
                    ) { activeViewMode ->
                        when (activeViewMode) {
                            LibraryViewMode.GRID_2,
                            LibraryViewMode.GRID_3, -> {
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val columns = if (activeViewMode == LibraryViewMode.GRID_3) {
                                        when {
                                            maxWidth >= 840.dp -> 5
                                            maxWidth >= 600.dp -> 4
                                            else -> 3
                                        }
                                    } else {
                                        when {
                                            maxWidth >= 840.dp -> 4
                                            maxWidth >= 600.dp -> 3
                                            else -> 2
                                        }
                                    }
                                    val spacing = if (activeViewMode == LibraryViewMode.GRID_3) {
                                        (libCfg.gridSpacingDp - 2).coerceAtLeast(4).dp
                                    } else {
                                        libCfg.gridSpacingDp.dp
                                    }
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = 8.dp,
                                            bottom = 128.dp,
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(spacing),
                                        verticalArrangement = Arrangement.spacedBy(spacing),
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        items(state.documents, key = { it.id }) { doc ->
                                            val isSelected = doc.id in state.selectedDocumentIds
                                            val itemModifier = if (animCfg.listItemAnimations) {
                                                Modifier.animateItem()
                                            } else {
                                                Modifier
                                            }
                                            DocumentCard(
                                                doc = doc,
                                                compact = activeViewMode == LibraryViewMode.GRID_3,
                                                libCfg = libCfg,
                                                animCfg = animCfg,
                                                isSelectionMode = state.isSelectionMode,
                                                isSelected = isSelected,
                                                onClick = { onDocClick(doc) },
                                                onLongClick = { onDocLongClick(doc) },
                                                onRenameClick = { renameTarget = doc },
                                                onMoveClick = { moveTarget = doc },
                                                onTrashClick = { onMoveToTrash(doc.id) },
                                                onSharePdfClick = { sharePdfTarget = doc },
                                                modifier = itemModifier,
                                            )
                                        }
                                    }
                                }
                            }

                            LibraryViewMode.LIST,
                            LibraryViewMode.COMPACT_LIST, -> {
                                val compactList = activeViewMode == LibraryViewMode.COMPACT_LIST
                                val verticalGap = if (compactList) 6.dp else 10.dp
                                LazyColumn(
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 8.dp,
                                        bottom = 128.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(verticalGap),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(state.documents, key = { it.id }) { doc ->
                                        val isSelected = doc.id in state.selectedDocumentIds
                                        val itemModifier = if (animCfg.listItemAnimations) {
                                            Modifier.animateItem()
                                        } else {
                                            Modifier
                                        }
                                        DocumentListRow(
                                            doc = doc,
                                            compact = compactList,
                                            libCfg = libCfg,
                                            animCfg = animCfg,
                                            isSelectionMode = state.isSelectionMode,
                                            isSelected = isSelected,
                                            onClick = { onDocClick(doc) },
                                            onLongClick = { onDocLongClick(doc) },
                                            onRenameClick = { renameTarget = doc },
                                            onMoveClick = { moveTarget = doc },
                                            onTrashClick = { onMoveToTrash(doc.id) },
                                            onSharePdfClick = { sharePdfTarget = doc },
                                            modifier = itemModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.isImporting) {
                Surface(
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                onCreateFolder(name, "#0D9488")
                showCreateFolderDialog = false
            },
        )
    }

    renameTarget?.let { doc ->
        RenameDocumentDialog(
            currentTitle = doc.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                onRenameDocument(doc.id, newTitle)
                renameTarget = null
            },
        )
    }

    moveTarget?.let { doc ->
        MoveToFolderDialog(
            folders = state.folders,
            currentFolderId = doc.folderId,
            onDismiss = { moveTarget = null },
            onSelect = { folderId ->
                onMoveDocument(doc.id, folderId)
                moveTarget = null
            },
        )
    }

    if (showBulkMoveDialog) {
        MoveToFolderDialog(
            folders = state.folders,
            currentFolderId = null,
            onDismiss = { showBulkMoveDialog = false },
            onSelect = { folderId ->
                showBulkMoveDialog = false
                onMoveSelectedToFolder(folderId)
            },
        )
    }

    if (showBulkDeleteConfirm) {
        val count = state.selectedDocumentIds.size
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Mover a papelera") },
            text = {
                Text("¿Deseas enviar $count documento(s) a la papelera? Podrás restaurarlos durante 30 días.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        showBulkDeleteConfirm = false
                        onMoveSelectedToTrash()
                    },
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            },
        )
    }

    sharePdfTarget?.let { doc ->
        val normalBytes = DocumentExporter.estimateBytesForPageCount(doc.pageCount, PdfQuality.NORMAL)
        val compressedBytes = DocumentExporter.estimateBytesForPageCount(doc.pageCount, PdfQuality.COMPRESSED)
        PdfQualityPickerDialog(
            title = "Compartir PDF · ${doc.title}",
            normalSizeLabel = DocumentExporter.formatSizeEstimate(normalBytes),
            compressedSizeLabel = DocumentExporter.formatSizeEstimate(compressedBytes),
            onSelect = { quality ->
                sharePdfTarget = null
                onSharePdf(doc.id, quality)
            },
            onDismiss = { sharePdfTarget = null },
        )
    }
}

@Composable
private fun SearchAndControlsBar(
    query: String,
    onQueryChange: (String) -> Unit,
    libCfg: LibraryUiConfig,
    animCfg: AnimationUiConfig,
    viewMode: LibraryViewMode,
    sortOrder: LibrarySortOrder,
    onSelectViewMode: (LibraryViewMode) -> Unit,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }

    val controlShape = RoundedCornerShape(libCfg.searchBarCornerRadiusDp.dp)
    val controlHeight = libCfg.searchBarHeightDp.dp
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (libCfg.showSearchBar) Arrangement.spacedBy(8.dp) else Arrangement.End,
    ) {
        if (libCfg.showSearchBar) {
            Surface(
                shape = controlShape,
                color = containerColor,
                modifier = Modifier
                    .weight(1f)
                    .height(controlHeight),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { innerTextField ->
                                if (query.isEmpty()) {
                                    Text(
                                        text = libCfg.searchPlaceholder,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                innerTextField()
                            },
                        )
                    }
                    AnimatedVisibility(
                        visible = query.isNotEmpty(),
                        enter = fadeIn(tween(animCfg.durationMillis(140))),
                        exit = fadeOut(tween(animCfg.durationMillis(120))),
                    ) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Limpiar búsqueda",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Sort picker button
        Box {
            Surface(
                shape = controlShape,
                color = containerColor,
                modifier = Modifier
                    .height(controlHeight)
                    .width(controlHeight)
                    .clip(controlShape)
                    .clickable { sortMenuExpanded = true },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Sort,
                        contentDescription = "Ordenar documentos",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
            ) {
                LibrarySortOrder.entries.forEach { order ->
                    val active = order == sortOrder
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = order.displayName,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        leadingIcon = {
                            if (active) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSortOrder(order)
                        },
                    )
                }
            }
        }

        // View mode picker button
        Box {
            val viewIcon = when (viewMode) {
                LibraryViewMode.GRID_2 -> Icons.Outlined.GridView
                LibraryViewMode.GRID_3 -> Icons.Outlined.Apps
                LibraryViewMode.LIST -> Icons.Outlined.ViewAgenda
                LibraryViewMode.COMPACT_LIST -> Icons.AutoMirrored.Outlined.FormatListBulleted
            }
            Surface(
                shape = controlShape,
                color = containerColor,
                modifier = Modifier
                    .height(controlHeight)
                    .width(controlHeight)
                    .clip(controlShape)
                    .clickable { viewMenuExpanded = true },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = viewIcon,
                        contentDescription = "Cambiar vista",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = viewMenuExpanded,
                onDismissRequest = { viewMenuExpanded = false },
            ) {
                LibraryViewMode.entries.forEach { mode ->
                    val active = mode == viewMode
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = mode.displayName,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        leadingIcon = {
                            if (active) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        onClick = {
                            viewMenuExpanded = false
                            onSelectViewMode(mode)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentCard(
    doc: DocumentSummary,
    compact: Boolean,
    libCfg: LibraryUiConfig,
    animCfg: AnimationUiConfig,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRenameClick: () -> Unit,
    onMoveClick: () -> Unit,
    onTrashClick: () -> Unit,
    onSharePdfClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val dateLabel = remember(doc.updatedAt) {
        SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(doc.updatedAt))
    }

    val radius = if (compact) (libCfg.cardCornerRadiusDp - 2).coerceAtLeast(6).dp else libCfg.cardCornerRadiusDp.dp
    val shape = RoundedCornerShape(radius)
    val animDur = animCfg.durationMillis(180)
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(animDur),
        label = "CardContainerColor",
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected && animCfg.selectionScaleEffect) 0.965f else 1f,
        animationSpec = tween(animDur),
        label = "CardScale",
    )
    val border = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    Surface(
        shape = shape,
        color = containerColor,
        border = border,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(libCfg.cardAspectRatio)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                DocumentThumbnail(
                    doc = doc,
                    modifier = Modifier.fillMaxSize(),
                )

                // Bottom gradient scrim for crisp badge contrast
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 36.dp else 48.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                            ),
                        ),
                )

                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(if (compact) 6.dp else 8.dp),
                ) {
                    Text(
                        text = if (compact) {
                            "${doc.pageCount}p"
                        } else {
                            "${doc.pageCount} pág${if (doc.pageCount == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = if (compact) 5.dp else 7.dp, vertical = 2.dp),
                    )
                }

                if (isSelectionMode) {
                    SelectionCheckBadge(
                        isSelected = isSelected,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(if (compact) 6.dp else 8.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(if (compact) 4.dp else 6.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.38f),
                            modifier = Modifier.size(if (compact) 28.dp else 32.dp),
                        ) {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Más opciones",
                                    tint = Color.White,
                                    modifier = Modifier.size(if (compact) 16.dp else 18.dp),
                                )
                            }
                        }
                        DocumentOverflowMenu(
                            expanded = menuExpanded,
                            onDismiss = { menuExpanded = false },
                            onSharePdfClick = onSharePdfClick,
                            onSelectClick = onLongClick,
                            onRenameClick = onRenameClick,
                            onMoveClick = onMoveClick,
                            onTrashClick = onTrashClick,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(
                    horizontal = if (compact) 8.dp else 12.dp,
                    vertical = if (compact) 7.dp else 10.dp,
                ),
            ) {
                Text(
                    text = doc.title,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val subtitle = if (!compact && libCfg.showCaptureModeLabel) {
                        "$dateLabel · ${doc.captureMode.displayName}"
                    } else {
                        dateLabel
                    }
                    Text(
                        text = subtitle,
                        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (libCfg.showDriveSyncBadge) {
                        DriveSyncIcon(status = doc.driveSyncStatus)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentListRow(
    doc: DocumentSummary,
    compact: Boolean,
    libCfg: LibraryUiConfig,
    animCfg: AnimationUiConfig,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRenameClick: () -> Unit,
    onMoveClick: () -> Unit,
    onTrashClick: () -> Unit,
    onSharePdfClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val dateLabel = remember(doc.updatedAt) {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(doc.updatedAt))
    }

    val shape = RoundedCornerShape(libCfg.cardCornerRadiusDp.dp)
    val animDur = animCfg.durationMillis(180)
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(animDur),
        label = "RowContainerColor",
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected && animCfg.selectionScaleEffect) 0.98f else 1f,
        animationSpec = tween(animDur),
        label = "RowScale",
    )
    val border = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    Surface(
        shape = shape,
        color = containerColor,
        border = border,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(
                        width = if (compact) 40.dp else 56.dp,
                        height = if (compact) 48.dp else 70.dp,
                    )
                    .clip(RoundedCornerShape(if (compact) 8.dp else 10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                DocumentThumbnail(
                    doc = doc,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = doc.title,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val metaParts = buildList {
                    add(dateLabel)
                    add("${doc.pageCount} pág${if (doc.pageCount == 1) "" else "s"}")
                    if (!compact && libCfg.showCaptureModeLabel) {
                        add(doc.captureMode.displayName)
                    }
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact && (doc.folderName != null || doc.tags.isNotEmpty())) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (doc.folderName != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = doc.folderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        doc.tags.take(2).forEach { tag ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "#${tag.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (libCfg.showDriveSyncBadge) {
                Spacer(modifier = Modifier.width(6.dp))
                DriveSyncIcon(status = doc.driveSyncStatus)
            }

            if (isSelectionMode) {
                Spacer(modifier = Modifier.width(8.dp))
                SelectionCheckBadge(isSelected = isSelected)
            } else {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Más opciones",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DocumentOverflowMenu(
                        expanded = menuExpanded,
                        onDismiss = { menuExpanded = false },
                        onSharePdfClick = onSharePdfClick,
                        onSelectClick = onLongClick,
                        onRenameClick = onRenameClick,
                        onMoveClick = onMoveClick,
                        onTrashClick = onTrashClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentThumbnail(
    doc: DocumentSummary,
    modifier: Modifier = Modifier,
) {
    if (doc.coverThumbnailPath != null) {
        val context = LocalContext.current
        val cacheKey = "${doc.id}_${doc.updatedAt}"
        val imageRequest = remember(doc.coverThumbnailPath, cacheKey) {
            ImageRequest.Builder(context)
                .data(File(doc.coverThumbnailPath))
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = doc.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

@Composable
private fun SelectionCheckBadge(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Black.copy(alpha = 0.45f)
        },
        modifier = modifier.size(28.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isSelected) {
                    Icons.Outlined.CheckCircle
                } else {
                    Icons.Outlined.RadioButtonUnchecked
                },
                contentDescription = if (isSelected) "Seleccionado" else "No seleccionado",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DriveSyncIcon(status: DriveSyncStatus) {
    val driveIcon = when (status) {
        DriveSyncStatus.SYNCED -> Icons.Outlined.CloudDone
        DriveSyncStatus.SYNCING -> Icons.Outlined.CloudSync
        DriveSyncStatus.PENDING -> Icons.Outlined.CloudQueue
        DriveSyncStatus.FAILED -> Icons.Outlined.ErrorOutline
        DriveSyncStatus.LOCAL_ONLY -> Icons.Outlined.CloudOff
    }
    val driveTint = when (status) {
        DriveSyncStatus.SYNCED -> MaterialTheme.colorScheme.primary
        DriveSyncStatus.FAILED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(
        imageVector = driveIcon,
        contentDescription = status.label,
        tint = driveTint,
        modifier = Modifier.size(16.dp),
    )
}

@Composable
private fun DocumentOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSharePdfClick: () -> Unit,
    onSelectClick: () -> Unit,
    onRenameClick: () -> Unit,
    onMoveClick: () -> Unit,
    onTrashClick: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(
            text = { Text("Compartir PDF") },
            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
            onClick = {
                onDismiss()
                onSharePdfClick()
            },
        )
        DropdownMenuItem(
            text = { Text("Seleccionar") },
            leadingIcon = { Icon(Icons.Outlined.CheckCircle, contentDescription = null) },
            onClick = {
                onDismiss()
                onSelectClick()
            },
        )
        DropdownMenuItem(
            text = { Text("Renombrar") },
            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            onClick = {
                onDismiss()
                onRenameClick()
            },
        )
        DropdownMenuItem(
            text = { Text("Mover a carpeta") },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
            onClick = {
                onDismiss()
                onMoveClick()
            },
        )
        DropdownMenuItem(
            text = { Text("Enviar a papelera") },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            onClick = {
                onDismiss()
                onTrashClick()
            },
        )
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    hasFilter: Boolean,
    emptyTitle: String,
    emptySubtitle: String,
    onScanClick: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.size(88.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.DocumentScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = if (hasFilter) "Sin resultados" else emptyTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (hasFilter) {
                "Prueba otro término de búsqueda o cambia de carpeta."
            } else {
                emptySubtitle
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!hasFilter) {
            Spacer(modifier = Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onScanClick) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Escanear ahora")
                }
                AssistChip(
                    onClick = onImportClick,
                    label = { Text("Importar fotos") },
                )
            }
        }
    }
}

@Composable
private fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva carpeta") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nombre") },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) {
                Text("Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun RenameDocumentDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renombrar documento") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Título") },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun MoveToFolderDialog(
    folders: List<Folder>,
    currentFolderId: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mover a carpeta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = currentFolderId == null,
                    onClick = { onSelect(null) },
                    label = { Text("Sin carpeta") },
                )
                folders.forEach { folder ->
                    FilterChip(
                        selected = currentFolderId == folder.id,
                        onClick = { onSelect(folder.id) },
                        label = { Text(folder.name) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        },
    )
}
