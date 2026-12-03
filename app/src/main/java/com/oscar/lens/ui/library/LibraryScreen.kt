package com.oscar.lens.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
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
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.oscar.lens.domain.model.DocumentSummary
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.Folder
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
    val state by viewModel.uiState.collectAsState()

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
) {
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DocumentSummary?>(null) }
    var moveTarget by remember { mutableStateOf<DocumentSummary?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lens") },
                actions = {
                    IconButton(onClick = onImportClick) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = "Importar desde fotos",
                        )
                    }
                    IconButton(onClick = { showCreateFolderDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = "Nueva carpeta",
                        )
                    }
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
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScanClick,
                icon = { Icon(Icons.Outlined.DocumentScanner, contentDescription = null) },
                text = { Text("Escanear") },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.availableUpdateTag != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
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
                                    imageVector = Icons.Outlined.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Actualización ${state.availableUpdateTag} disponible",
                                    style = MaterialTheme.typography.labelLarge,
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

                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Buscar por título o etiqueta…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )

                // Folder chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                }

                if (state.documents.isEmpty()) {
                    EmptyLibraryPlaceholder(
                        hasFilter = state.searchQuery.isNotBlank() || state.selectedFolderId != null,
                        onScanClick = onScanClick,
                        onImportClick = onImportClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        val columns = when {
                            maxWidth >= 840.dp -> 4
                            maxWidth >= 600.dp -> 3
                            else -> 2
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.documents, key = { it.id }) { doc ->
                                DocumentCard(
                                    doc = doc,
                                    onClick = { onDocumentClick(doc.id) },
                                    onRenameClick = { renameTarget = doc },
                                    onMoveClick = { moveTarget = doc },
                                    onTrashClick = { onMoveToTrash(doc.id) },
                                )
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
                onCreateFolder(name, "#1A73E8")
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
}

@Composable
private fun DocumentCard(
    doc: DocumentSummary,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onMoveClick: () -> Unit,
    onTrashClick: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateLabel = remember(doc.updatedAt) {
        SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(doc.updatedAt))
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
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
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "${doc.pageCount} pág${if (doc.pageCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Más opciones",
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Renombrar") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRenameClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Mover a carpeta") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMoveClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Enviar a papelera") },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onTrashClick()
                            },
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$dateLabel · ${doc.captureMode.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val driveIcon = when (doc.driveSyncStatus) {
                        DriveSyncStatus.SYNCED -> Icons.Outlined.CloudDone
                        DriveSyncStatus.SYNCING -> Icons.Outlined.CloudSync
                        DriveSyncStatus.PENDING -> Icons.Outlined.CloudQueue
                        DriveSyncStatus.FAILED -> Icons.Outlined.ErrorOutline
                        DriveSyncStatus.LOCAL_ONLY -> Icons.Outlined.CloudOff
                    }
                    val driveTint = when (doc.driveSyncStatus) {
                        DriveSyncStatus.SYNCED -> MaterialTheme.colorScheme.primary
                        DriveSyncStatus.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(
                        imageVector = driveIcon,
                        contentDescription = doc.driveSyncStatus.label,
                        tint = driveTint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    hasFilter: Boolean,
    onScanClick: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.DocumentScanner,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (hasFilter) "Sin resultados" else "Tu biblioteca está vacía",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasFilter) {
                "Prueba otro término de búsqueda o cambia de carpeta."
            } else {
                "Escanea apuntes, documentos o pizarras 100% offline y sin anuncios."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!hasFilter) {
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onScanClick) {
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
