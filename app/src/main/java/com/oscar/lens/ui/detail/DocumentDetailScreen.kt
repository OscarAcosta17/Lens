package com.oscar.lens.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.oscar.lens.core.export.DocumentExporter
import com.oscar.lens.core.export.PdfQuality
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.ScanPage
import com.oscar.lens.ui.components.PdfQualityPickerDialog
import java.io.File

private enum class PendingPdfAction {
    SHARE,
    DOWNLOADS,
    DRIVE_SAF,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    viewModel: DocumentDetailViewModel,
    onBack: () -> Unit,
    onEditPage: (pageId: String) -> Unit,
    onAddPageFromCamera: () -> Unit,
    onAddPageToEditor: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val isDriveConnected by viewModel.isDriveConnected.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val isRunningOcr by viewModel.isRunningOcr.collectAsStateWithLifecycle()
    val ocrDialog by viewModel.ocrDialog.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var menuOpen by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showDriveChoiceDialog by remember { mutableStateOf(false) }
    var pendingPdfAction by remember { mutableStateOf<PendingPdfAction?>(null) }
    var pendingSafQuality by remember { mutableStateOf(PdfQuality.NORMAL) }
    var showRename by remember { mutableStateOf(false) }
    var showFolder by remember { mutableStateOf(false) }
    var showTags by remember { mutableStateOf(false) }
    var zoomedPage by remember { mutableStateOf<ScanPage?>(null) }

    val saveToCloudLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            viewModel.savePdfToUri(uri, pendingSafQuality)
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
    ) { uris ->
        val mode = detail?.captureMode ?: CaptureMode.DOCUMENT
        if (uris.isNotEmpty()) {
            viewModel.importPagesToEditor(context.contentResolver, uris, mode, onAddPageToEditor)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(detail?.title ?: "Documento") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (isExporting || isRunningOcr) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        IconButton(onClick = { showExportSheet = true }) {
                            Icon(Icons.Outlined.Download, contentDescription = "Exportar y respaldar")
                        }
                    }
                    IconButton(
                        onClick = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Añadir desde fotos")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Más acciones")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Exportar / Drive") },
                                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showExportSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Extraer texto completo (OCR)") },
                                leadingIcon = { Icon(Icons.Outlined.TextSnippet, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.extractAllPagesOcr()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Renombrar") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showRename = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Mover a carpeta") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showFolder = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Etiquetas") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    showTags = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Enviar a papelera") },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.moveToTrash(onBack)
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (detail != null) {
                BottomAppBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    actions = {
                        TextButton(
                            onClick = { pendingPdfAction = PendingPdfAction.SHARE },
                            enabled = !isExporting,
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Compartir PDF")
                        }
                        TextButton(
                            onClick = { pendingPdfAction = PendingPdfAction.DOWNLOADS },
                            enabled = !isExporting,
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        TextButton(
                            onClick = {
                                if (isDriveConnected) {
                                    viewModel.uploadToDrive(onRequireDriveSetup = onOpenSettings)
                                } else {
                                    showDriveChoiceDialog = true
                                }
                            },
                            enabled = !isExporting,
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Drive")
                        }
                    },
                    floatingActionButton = {
                        val mode = detail?.captureMode ?: CaptureMode.DOCUMENT
                        FloatingActionButton(
                            onClick = {
                                viewModel.prepareAddFromCamera(mode)
                                onAddPageFromCamera()
                            },
                        ) {
                            Icon(Icons.Outlined.AddAPhoto, contentDescription = "Añadir página con cámara")
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        val doc = detail
        if (doc == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Cargando documento…")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = {},
                                label = { Text("${doc.pages.size} página(s)") },
                            )
                            AssistChip(
                                onClick = {},
                                label = { Text(doc.captureMode.displayName) },
                            )
                            AssistChip(
                                onClick = { showExportSheet = true },
                                label = { Text("${doc.driveSyncStatus.label} · Exportar") },
                            )
                        }
                        if (doc.tags.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                doc.tags.forEach { tag ->
                                    AssistChip(onClick = { showTags = true }, label = { Text("#${tag.name}") })
                                }
                            }
                        }
                    }
                }

                itemsIndexed(doc.pages, key = { _, page -> page.id }) { index, page ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        tonalElevation = 1.dp,
                    ) {
                        Column {
                            val pageCacheKey = "${page.id}_${page.updatedAt}"
                            val pageImageRequest = remember(page.renderedPath, pageCacheKey) {
                                ImageRequest.Builder(context)
                                    .data(File(page.renderedPath))
                                    .memoryCacheKey(pageCacheKey)
                                    .diskCacheKey(pageCacheKey)
                                    .build()
                            }
                            AsyncImage(
                                model = pageImageRequest,
                                contentDescription = "Página ${index + 1}",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                                    .pointerInput(page.id) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.changes.size >= 2) {
                                                    zoomedPage = page
                                                }
                                            }
                                        }
                                    },
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column {
                                        Text(
                                            text = "Página ${index + 1}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Filtro: ${page.recipe.filterType.displayName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (doc.pages.size > 1) {
                                            IconButton(
                                                onClick = { viewModel.movePage(index, -1) },
                                                enabled = index > 0,
                                            ) {
                                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Subir página")
                                            }
                                            IconButton(
                                                onClick = { viewModel.movePage(index, +1) },
                                                enabled = index < doc.pages.lastIndex,
                                            ) {
                                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Bajar página")
                                            }
                                        }
                                        IconButton(onClick = { viewModel.deletePage(page.id) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Eliminar página",
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = { viewModel.openOrExtractPageOcr(page.id) },
                                        enabled = !isRunningOcr,
                                    ) {
                                        Icon(Icons.Outlined.TextSnippet, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Texto (OCR)")
                                    }
                                    TextButton(onClick = { onEditPage(page.id) }) {
                                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Re-editar")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    zoomedPage?.let { page ->
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Surface(
            color = Color.Black.copy(alpha = 0.95f),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val zoomCacheKey = "${page.id}_${page.updatedAt}"
                val zoomImageRequest = remember(page.renderedPath, zoomCacheKey) {
                    ImageRequest.Builder(context)
                        .data(File(page.renderedPath))
                        .memoryCacheKey(zoomCacheKey)
                        .diskCacheKey(zoomCacheKey)
                        .build()
                }
                AsyncImage(
                    model = zoomImageRequest,
                    contentDescription = "Zoom de página",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
                TextButton(
                    onClick = { zoomedPage = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp),
                ) {
                    Text("Cerrar", color = Color.White)
                }
            }
        }
    }

    val currentDoc = detail
    if (showRename && currentDoc != null) {
        var title by remember(currentDoc.title) { mutableStateOf(currentDoc.title) }
        AlertDialog(
            onDismissRequest = { showRename = false },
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
                    onClick = {
                        viewModel.rename(title)
                        showRename = false
                    },
                    enabled = title.isNotBlank(),
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancelar") } },
        )
    }

    if (showFolder && currentDoc != null) {
        AlertDialog(
            onDismissRequest = { showFolder = false },
            title = { Text("Mover a carpeta") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = currentDoc.folderId == null,
                        onClick = {
                            viewModel.moveToFolder(null)
                            showFolder = false
                        },
                        label = { Text("Sin carpeta") },
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = currentDoc.folderId == folder.id,
                            onClick = {
                                viewModel.moveToFolder(folder.id)
                                showFolder = false
                            },
                            label = { Text(folder.name) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showFolder = false }) { Text("Cerrar") } },
        )
    }

    if (showTags && currentDoc != null) {
        var rawTags by remember(currentDoc.tags) {
            mutableStateOf(currentDoc.tags.joinToString(", ") { it.name })
        }
        AlertDialog(
            onDismissRequest = { showTags = false },
            title = { Text("Etiquetas (separadas por coma)") },
            text = {
                OutlinedTextField(
                    value = rawTags,
                    onValueChange = { rawTags = it },
                    label = { Text("ej: universidad, boleta, 2026") },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setTags(rawTags)
                        showTags = false
                    },
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showTags = false }) { Text("Cancelar") } },
        )
    }

    if (showDriveChoiceDialog && currentDoc != null) {
        AlertDialog(
            onDismissRequest = { showDriveChoiceDialog = false },
            title = { Text("Guardar en Google Drive") },
            text = {
                Text(
                    text = "Puedes guardar el PDF directamente en tu carpeta de Google Drive mediante el selector del sistema (sin configuración), o vincular tu cuenta para sincronización automática.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDriveChoiceDialog = false
                        pendingPdfAction = PendingPdfAction.DRIVE_SAF
                    },
                ) {
                    Text("Guardar ahora")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showDriveChoiceDialog = false
                            onOpenSettings()
                        },
                    ) {
                        Text("Configurar auto-sync")
                    }
                    TextButton(onClick = { showDriveChoiceDialog = false }) {
                        Text("Cancelar")
                    }
                }
            },
        )
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = "Exportar y Respaldar",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                    headlineContent = { Text("Guardar PDF en Google Drive / Nube") },
                    supportingContent = { Text("Elige cualquier carpeta en Google Drive sin configurar API") },
                    modifier = Modifier.clickableOnce {
                        showExportSheet = false
                        pendingPdfAction = PendingPdfAction.DRIVE_SAF
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.PictureAsPdf, contentDescription = null) },
                    headlineContent = { Text("Guardar PDF en Descargas") },
                    supportingContent = { Text("Carpeta Descargas/Lens sin permisos invasivos") },
                    modifier = Modifier.clickableOnce {
                        showExportSheet = false
                        pendingPdfAction = PendingPdfAction.DOWNLOADS
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Image, contentDescription = null) },
                    headlineContent = { Text("Guardar JPG en Galería (sin EXIF)") },
                    supportingContent = { Text("Elimina ubicación GPS y datos de cámara") },
                    modifier = Modifier.clickableOnce {
                        showExportSheet = false
                        viewModel.saveJpgsToGallery()
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Share, contentDescription = null) },
                    headlineContent = { Text("Compartir como PDF") },
                    modifier = Modifier.clickableOnce {
                        showExportSheet = false
                        pendingPdfAction = PendingPdfAction.SHARE
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                    headlineContent = { Text("Compartir como JPG (sin EXIF)") },
                    modifier = Modifier.clickableOnce {
                        showExportSheet = false
                        viewModel.shareJpgs(context)
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                    headlineContent = { Text("Subir a Google Drive (carpeta Lens/)") },
                    supportingContent = { Text("Usa permiso mínimo drive.file") },
                    modifier = Modifier.clickableOnce {
                        showExportSheet = false
                        viewModel.uploadToDrive(onRequireDriveSetup = onOpenSettings)
                    },
                )
            }
        }
    }

    val pdfAction = pendingPdfAction
    if (pdfAction != null) {
        PdfQualityPickerDialog(
            normalSizeLabel = viewModel.estimatePdfSizeLabel(PdfQuality.NORMAL),
            compressedSizeLabel = viewModel.estimatePdfSizeLabel(PdfQuality.COMPRESSED),
            onSelect = { quality ->
                pendingPdfAction = null
                when (pdfAction) {
                    PendingPdfAction.SHARE -> viewModel.sharePdf(context, quality)
                    PendingPdfAction.DOWNLOADS -> viewModel.savePdfToDownloads(quality)
                    PendingPdfAction.DRIVE_SAF -> {
                        pendingSafQuality = quality
                        val title = currentDoc?.title ?: "Documento_Lens"
                        saveToCloudLauncher.launch("${DocumentExporter.sanitizeFilename(title)}.pdf")
                    }
                }
            },
            onDismiss = { pendingPdfAction = null },
        )
    }

    val activeOcr = ocrDialog
    if (activeOcr != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissOcrDialog,
            title = { Text(activeOcr.title) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SelectionContainer {
                        Text(
                            text = activeOcr.text,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText(activeOcr.title, activeOcr.text))
                        viewModel.showStatus("Texto copiado al portapapeles")
                    },
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copiar")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (activeOcr.pageId != null) {
                        IconButton(
                            onClick = { viewModel.openOrExtractPageOcr(activeOcr.pageId, forceRefresh = true) },
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Re-escanear OCR")
                        }
                    }
                    TextButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, activeOcr.title)
                                putExtra(Intent.EXTRA_TEXT, activeOcr.text)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Compartir texto"))
                        },
                    ) {
                        Text("Compartir")
                    }
                    TextButton(onClick = viewModel::dismissOcrDialog) {
                        Text("Cerrar")
                    }
                }
            },
        )
    }
}

private fun Modifier.clickableOnce(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
