package com.oscar.lens.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.oscar.lens.domain.model.FilterType
import com.oscar.lens.ui.theme.LensColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    onSaved: (documentId: String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSaveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        containerColor = LensColors.CameraSurface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.pages.size > 1) {
                            "Página ${uiState.currentIndex + 1} de ${uiState.pages.size}"
                        } else if (uiState.isExistingPageEdit) {
                            "Re-editar página"
                        } else {
                            "Editar escaneo"
                        },
                        color = Color.White,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Volver",
                            tint = Color.White,
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            if (uiState.isExistingPageEdit || uiState.targetDocumentId != null) {
                                viewModel.saveAll(onSaved)
                            } else {
                                showSaveDialog = true
                            }
                        },
                        enabled = !uiState.isSaving && uiState.pages.isNotEmpty(),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Guardar")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LensColors.CameraControlsScrim,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            // Mode tabs
            PrimaryTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                containerColor = LensColors.CameraControlsScrim,
                contentColor = Color.White,
            ) {
                Tab(
                    selected = uiState.activeTab == EditorTab.CROP,
                    onClick = { viewModel.selectTab(EditorTab.CROP) },
                    text = { Text("Recorte") },
                    icon = { Icon(Icons.Outlined.Crop, contentDescription = null) },
                )
                Tab(
                    selected = uiState.activeTab == EditorTab.FILTERS,
                    onClick = { viewModel.selectTab(EditorTab.FILTERS) },
                    text = { Text("Filtros y Mejora") },
                    icon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                )
            }

            // Multi-page switcher
            if (uiState.pages.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LensColors.CameraControlsScrim)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.pages.forEachIndexed { idx, _ ->
                        FilterChip(
                            selected = idx == uiState.currentIndex,
                            onClick = { viewModel.selectPage(idx) },
                            label = { Text("Pág ${idx + 1}") },
                        )
                    }
                }
            }

            // Main Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(LensColors.CameraSurface),
                contentAlignment = Alignment.Center,
            ) {
                val page = uiState.currentPage
                if (page != null) {
                    when (uiState.activeTab) {
                        EditorTab.CROP -> {
                            val orig = uiState.originalBitmap
                            if (orig != null) {
                                CropOverlayWithLoupe(
                                    bitmap = orig,
                                    quad = page.recipe.quad,
                                    rotationDegrees = page.recipe.rotationDegrees,
                                    onQuadChange = viewModel::updateQuad,
                                )
                            } else {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }

                        EditorTab.FILTERS -> {
                            val preview = uiState.previewBitmap
                            if (preview != null) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Vista previa filtrada",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                )
                            }
                            if (uiState.isRenderingPreview) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }
                    }
                }
            }

            // Bottom tool deck
            Surface(
                color = LensColors.CameraControlsScrim,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
            ) {
                when (uiState.activeTab) {
                    EditorTab.CROP -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            ToolActionButton(
                                icon = Icons.Outlined.AutoFixHigh,
                                label = "Auto",
                                onClick = viewModel::autoDetectCurrentQuad,
                            )
                            ToolActionButton(
                                icon = Icons.Outlined.CropFree,
                                label = "Completo",
                                onClick = viewModel::setFullQuad,
                            )
                            ToolActionButton(
                                icon = Icons.AutoMirrored.Outlined.RotateRight,
                                label = "Rotar 90°",
                                onClick = viewModel::rotate90,
                            )
                        }
                    }

                    EditorTab.FILTERS -> {
                        val recipe = uiState.currentPage?.recipe
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            if (uiState.pages.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = viewModel::applyCurrentFilterToAllPages) {
                                        Icon(
                                            imageVector = Icons.Outlined.DoneAll,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Aplicar a todas (${uiState.pages.size})",
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterType.entries.forEach { filter ->
                                    FilterChip(
                                        selected = recipe?.filterType == filter,
                                        onClick = { viewModel.selectFilter(filter) },
                                        label = { Text(filter.displayName) },
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            if (recipe != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Brillo", modifier = Modifier.width(72.dp), color = Color.White)
                                    Slider(
                                        value = recipe.brightness,
                                        onValueChange = viewModel::setBrightness,
                                        valueRange = -0.8f..0.8f,
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Contraste", modifier = Modifier.width(72.dp), color = Color.White)
                                    Slider(
                                        value = recipe.contrast,
                                        onValueChange = viewModel::setContrast,
                                        valueRange = 0.6f..1.8f,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = viewModel::resetAdjustments) {
                                        Icon(
                                            imageVector = Icons.Outlined.RestartAlt,
                                            contentDescription = "Restablecer ajustes",
                                            tint = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Guardar escaneo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = uiState.documentTitle,
                        onValueChange = viewModel::setDocumentTitle,
                        label = { Text("Nombre del documento") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (folders.isNotEmpty()) {
                        Text(
                            text = "Carpeta (opcional)",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = uiState.selectedFolderId == null,
                                onClick = { viewModel.setSelectedFolderId(null) },
                                label = { Text("Sin carpeta") },
                            )
                            folders.forEach { folder ->
                                FilterChip(
                                    selected = uiState.selectedFolderId == folder.id,
                                    onClick = { viewModel.setSelectedFolderId(folder.id) },
                                    label = { Text(folder.name) },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveDialog = false
                        viewModel.saveAll(onSaved)
                    },
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun ToolActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White)
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
