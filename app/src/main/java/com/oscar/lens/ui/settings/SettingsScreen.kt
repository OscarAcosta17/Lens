package com.oscar.lens.ui.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oscar.lens.domain.model.ThemeModeOption
import com.oscar.lens.ui.theme.parseConfigColor
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val uiConfig by viewModel.uiConfig.collectAsStateWithLifecycle()
    val hasLocalUiOverride by viewModel.hasLocalUiOverride.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onDriveConsentResult(activity, result.resultCode, result.data)
    }

    LaunchedEffect(extras.pendingDriveConsent) {
        val pending = extras.pendingDriveConsent ?: return@LaunchedEffect
        viewModel.consumePendingDriveConsent()
        driveAuthLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
    }

    LaunchedEffect(extras.statusMessage) {
        val msg = extras.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Configuración") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionHeader("Seguridad y Privacidad")
                SettingsGroupCard {
                    ToggleRow(
                        icon = Icons.Outlined.ScreenshotMonitor,
                        title = "Bloquear capturas de pantalla",
                        subtitle = "Activa FLAG_SECURE y oculta la vista previa en recientes",
                        checked = settings.flagSecureEnabled,
                        onCheckedChange = viewModel::setFlagSecure,
                    )
                }
            }

            item {
                SectionHeader("Apariencia y Diseño")
                SettingsGroupCard {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ToggleRow(
                            icon = Icons.Outlined.Sync,
                            title = "Diseño remoto automático (GitHub)",
                            subtitle = "Aplica ajustes visuales de ui-config.json sin reinstalar",
                            checked = settings.remoteUiSyncEnabled,
                            onCheckedChange = viewModel::setRemoteUiSyncEnabled,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                TintedIconBadge(icon = Icons.Outlined.Palette, active = hasLocalUiOverride)
                            },
                            headlineContent = { Text("Perfil visual activo") },
                            supportingContent = {
                                Text(
                                    when {
                                        hasLocalUiOverride -> "Personalizado localmente en este dispositivo"
                                        !settings.cachedRemoteUiJson.isNullOrBlank() -> "Sincronizado con ui-config.json"
                                        else -> "Diseño integrado por defecto"
                                    },
                                )
                            },
                            trailingContent = {
                                if (extras.isSyncingUiConfig) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    OutlinedButton(onClick = viewModel::syncRemoteUiNow) {
                                        Text("Sincronizar")
                                    }
                                }
                            },
                        )

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Tema",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ThemeModeOption.entries.forEach { option ->
                                    FilterChip(
                                        selected = uiConfig.theme.themeMode == option,
                                        onClick = {
                                            viewModel.updateLocalUiConfig { cfg ->
                                                cfg.copy(theme = cfg.theme.copy(themeMode = option))
                                            }
                                        },
                                        label = { Text(option.displayName) },
                                    )
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleRow(
                            icon = Icons.Outlined.Palette,
                            title = "Colores dinámicos (Material You)",
                            subtitle = "Usa la paleta del sistema o elige un color de acento abajo",
                            checked = uiConfig.theme.useDynamicColor,
                            onCheckedChange = { enabled ->
                                viewModel.updateLocalUiConfig { cfg ->
                                    cfg.copy(theme = cfg.theme.copy(useDynamicColor = enabled))
                                }
                            },
                        )

                        if (!uiConfig.theme.useDynamicColor) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val paletteSwatches = listOf(
                                    "#0D9488" to "#2DD4BF",
                                    "#4F46E5" to "#818CF8",
                                    "#2563EB" to "#60A5FA",
                                    "#059669" to "#34D399",
                                    "#E11D48" to "#FB7185",
                                    "#D97706" to "#FBBF24",
                                    "#334155" to "#94A3B8",
                                )
                                paletteSwatches.forEach { (lightHex, darkHex) ->
                                    val selected = uiConfig.theme.primaryHex.equals(lightHex, ignoreCase = true)
                                    val swatchColor = parseConfigColor(lightHex, MaterialTheme.colorScheme.primary)
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                                shape = CircleShape,
                                            )
                                            .clickable {
                                                viewModel.updateLocalUiConfig { cfg ->
                                                    cfg.copy(
                                                        theme = cfg.theme.copy(
                                                            primaryHex = lightHex,
                                                            primaryDarkHex = darkHex,
                                                        ),
                                                    )
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Altura barra de búsqueda", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${uiConfig.library.searchBarHeightDp} dp",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = uiConfig.library.searchBarHeightDp.toFloat(),
                                onValueChange = { raw ->
                                    val dp = raw.roundToInt().coerceIn(38, 56)
                                    viewModel.updateLocalUiConfig { cfg ->
                                        cfg.copy(
                                            library = cfg.library.copy(
                                                searchBarHeightDp = dp,
                                                searchBarCornerRadiusDp = (dp / 2).coerceIn(8, 28),
                                            ),
                                        )
                                    }
                                },
                                valueRange = 38f..56f,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Redondeo de tarjetas", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${uiConfig.library.cardCornerRadiusDp} dp",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = uiConfig.library.cardCornerRadiusDp.toFloat(),
                                onValueChange = { raw ->
                                    val dp = raw.roundToInt().coerceIn(6, 26)
                                    viewModel.updateLocalUiConfig { cfg ->
                                        cfg.copy(library = cfg.library.copy(cardCornerRadiusDp = dp))
                                    }
                                },
                                valueRange = 6f..26f,
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ToggleRow(
                            icon = Icons.Outlined.Animation,
                            title = "Animaciones fluidas",
                            subtitle = "Transiciones suaves al cambiar vista o seleccionar",
                            checked = uiConfig.animations.enabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateLocalUiConfig { cfg ->
                                    cfg.copy(animations = cfg.animations.copy(enabled = enabled))
                                }
                            },
                        )

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            TextButton(
                                onClick = viewModel::resetLocalUiOverride,
                                enabled = hasLocalUiOverride,
                            ) {
                                Text("Restablecer")
                            }
                            OutlinedButton(
                                onClick = {
                                    val json = viewModel.exportUiConfigJson()
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Lens UI Config", json))
                                    uiScope.launch {
                                        snackbarHostState.showSnackbar("JSON copiado (pégalo en ui-config.json)")
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copiar JSON")
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader("Google Drive")
                SettingsGroupCard {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                TintedIconBadge(
                                    icon = if (settings.driveConnected) {
                                        Icons.Outlined.CloudDone
                                    } else {
                                        Icons.Outlined.CloudOff
                                    },
                                    active = settings.driveConnected,
                                )
                            },
                            headlineContent = {
                                Text(
                                    if (settings.driveConnected) {
                                        settings.driveAccountEmail ?: "Cuenta vinculada"
                                    } else {
                                        "Sin vincular"
                                    },
                                )
                            },
                            supportingContent = {
                                Text(
                                    if (settings.driveConnected) {
                                        "Respaldo automático en tu carpeta Lens/ de Google Drive"
                                    } else {
                                        "Vincula tu cuenta para respaldar tus PDFs en tu carpeta Lens/"
                                    },
                                )
                            },
                            trailingContent = {
                                if (settings.driveConnected) {
                                    TextButton(onClick = viewModel::disconnectDrive) {
                                        Text("Desvincular")
                                    }
                                } else {
                                    Button(onClick = { viewModel.connectDrive(activity) }) {
                                        Text("Vincular")
                                    }
                                }
                            },
                        )

                        if (settings.driveConnected) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ToggleRow(
                                icon = Icons.Outlined.CloudSync,
                                title = "Subida automática al guardar",
                                subtitle = "Respalda el PDF automáticamente al crear o re-editar",
                                checked = settings.driveAutoSyncEnabled,
                                onCheckedChange = viewModel::setDriveAutoSync,
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ToggleRow(
                                icon = Icons.Outlined.CloudSync,
                                title = "Solo con Wi-Fi",
                                subtitle = "Evita consumo de datos móviles",
                                checked = settings.driveWifiOnly,
                                onCheckedChange = viewModel::setDriveWifiOnly,
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                OutlinedButton(onClick = viewModel::syncPendingDocumentsNow) {
                                    Text("Sincronizar pendientes ahora")
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader("Almacenamiento Temporal")
                SettingsGroupCard {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            TintedIconBadge(icon = Icons.Outlined.CleaningServices, active = false)
                        },
                        headlineContent = { Text("Caché de exportaciones y APKs") },
                        supportingContent = { Text(formatBytes(extras.cacheBytes)) },
                        trailingContent = {
                            TextButton(
                                onClick = viewModel::clearCache,
                                enabled = extras.cacheBytes > 0L,
                            ) {
                                Text("Limpiar")
                            }
                        },
                    )
                }
            }

            item {
                SectionHeader("Actualizaciones")
                SettingsGroupCard {
                    Column {
                        ToggleRow(
                            icon = Icons.Outlined.SystemUpdate,
                            title = "Buscar actualizaciones al abrir",
                            subtitle = "Comprueba silenciosamente nuevas versiones en GitHub",
                            checked = settings.checkUpdatesOnLaunch,
                            onCheckedChange = viewModel::setCheckUpdatesOnLaunch,
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("Versión instalada: ${viewModel.currentVersionLabel()}") },
                            supportingContent = {
                                when (val st = extras.updateState) {
                                    UpdateUiState.Checking -> Text("Buscando en GitHub Releases…")
                                    is UpdateUiState.UpToDate -> Text("Ya tienes la última versión (${st.version})")
                                    is UpdateUiState.Error -> Text("Error: ${st.message}")
                                    is UpdateUiState.Available -> Text("Disponible: ${st.release.tagName}")
                                    else -> Text("Repositorio público: OscarAcosta17/Lens")
                                }
                            },
                            trailingContent = {
                                if (extras.updateState is UpdateUiState.Checking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Button(onClick = viewModel::checkForUpdates) {
                                        Text("Buscar")
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    when (val update = extras.updateState) {
        is UpdateUiState.Available -> {
            AlertDialog(
                onDismissRequest = viewModel::dismissUpdateDialog,
                title = { Text("Nueva versión ${update.release.tagName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (update.release.notes.isNotBlank()) {
                            Text(
                                text = update.release.notes.take(600),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (update.asset != null) {
                            Text(
                                text = "Archivo: ${update.asset.name} (${formatBytes(update.asset.sizeBytes)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                text = "Esta versión aún no tiene un APK adjunto en GitHub.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                confirmButton = {
                    if (update.asset != null) {
                        Button(onClick = { viewModel.downloadUpdate(update.release, update.asset) }) {
                            Text("Descargar e instalar")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissUpdateDialog) { Text("Después") }
                },
            )
        }

        is UpdateUiState.Downloading -> {
            val progress = if (update.totalBytes > 0L) {
                (update.downloadedBytes.toFloat() / update.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Descargando ${update.release.tagName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "${(progress * 100).toInt()}% · ${formatBytes(update.downloadedBytes)} / ${formatBytes(update.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = formatBytes(update.downloadedBytes),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                },
                confirmButton = {},
            )
        }

        is UpdateUiState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = viewModel::dismissUpdateDialog,
                title = { Text("Descarga completa") },
                text = {
                    Text("La versión ${update.release.tagName} está lista para instalarse en tu dispositivo.")
                },
                confirmButton = {
                    Button(onClick = { viewModel.installDownloadedApk(update.apkFile) }) {
                        Text("Instalar ahora")
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissUpdateDialog) { Text("Cerrar") }
                },
            )
        }

        else -> Unit
    }
}

private tailrec fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun TintedIconBadge(
    icon: ImageVector,
    active: Boolean = true,
) {
    Surface(
        shape = CircleShape,
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
    )
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { TintedIconBadge(icon = icon, active = checked) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
