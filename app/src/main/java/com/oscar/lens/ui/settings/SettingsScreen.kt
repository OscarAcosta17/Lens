package com.oscar.lens.ui.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val extras by viewModel.extras.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onDriveConsentResult(result.data)
        } else {
            viewModel.onDriveConsentResult(null)
        }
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
                Card {
                    Column {
                        ToggleRow(
                            icon = Icons.Outlined.Fingerprint,
                            title = "Bloqueo biométrico / PIN",
                            subtitle = if (viewModel.canUseBiometrics) {
                                "Solicita huella, rostro o PIN al abrir la app"
                            } else {
                                "Sin bloqueo de pantalla configurado en el dispositivo"
                            },
                            checked = settings.biometricLockEnabled,
                            enabled = viewModel.canUseBiometrics || settings.biometricLockEnabled,
                            onCheckedChange = viewModel::setBiometricLock,
                        )
                        HorizontalDivider()
                        ToggleRow(
                            icon = Icons.Outlined.ScreenshotMonitor,
                            title = "Bloquear capturas de pantalla",
                            subtitle = "Activa FLAG_SECURE y oculta la vista previa en recientes",
                            checked = settings.flagSecureEnabled,
                            onCheckedChange = viewModel::setFlagSecure,
                        )
                    }
                }
            }

            item {
                SectionHeader("Google Drive (Permiso mínimo drive.file)")
                Card {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ListItem(
                            leadingContent = {
                                Icon(
                                    imageVector = if (settings.driveConnected) {
                                        Icons.Outlined.CloudDone
                                    } else {
                                        Icons.Outlined.CloudOff
                                    },
                                    contentDescription = null,
                                    tint = if (settings.driveConnected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            },
                            headlineContent = {
                                Text(if (settings.driveConnected) "Cuenta conectada" else "No conectado")
                            },
                            supportingContent = {
                                Text("Acceso aislado únicamente a la carpeta Lens/ creada por la app")
                            },
                            trailingContent = {
                                if (settings.driveConnected) {
                                    TextButton(onClick = viewModel::disconnectDrive) {
                                        Text("Desconectar")
                                    }
                                } else {
                                    Button(onClick = viewModel::connectDrive) {
                                        Text("Conectar")
                                    }
                                }
                            },
                        )

                        if (settings.driveConnected) {
                            HorizontalDivider()
                            ToggleRow(
                                icon = Icons.Outlined.CloudSync,
                                title = "Subida automática al guardar",
                                subtitle = "Respalda el PDF automáticamente al crear o re-editar",
                                checked = settings.driveAutoSyncEnabled,
                                onCheckedChange = viewModel::setDriveAutoSync,
                            )
                            HorizontalDivider()
                            ToggleRow(
                                icon = Icons.Outlined.CloudSync,
                                title = "Solo con Wi-Fi",
                                subtitle = "Evita consumo de datos móviles",
                                checked = settings.driveWifiOnly,
                                onCheckedChange = viewModel::setDriveWifiOnly,
                            )
                            HorizontalDivider()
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
                Card {
                    ListItem(
                        leadingContent = {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null)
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
                SectionHeader("Actualizaciones (GitHub Releases)")
                Card {
                    Column {
                        ToggleRow(
                            icon = Icons.Outlined.SystemUpdate,
                            title = "Buscar actualizaciones al abrir",
                            subtitle = "Comprueba silenciosamente nuevas versiones en GitHub",
                            checked = settings.checkUpdatesOnLaunch,
                            onCheckedChange = viewModel::setCheckUpdatesOnLaunch,
                        )
                        HorizontalDivider()
                        ListItem(
                            headlineContent = { Text("Versión instalada: ${viewModel.currentVersionLabel()}") },
                            supportingContent = {
                                when (val st = extras.updateState) {
                                    UpdateUiState.Checking -> Text("Buscando en GitHub Releases…")
                                    is UpdateUiState.UpToDate -> Text("Ya tienes la última versión (${st.version})")
                                    is UpdateUiState.Error -> Text("Error: ${st.message}")
                                    is UpdateUiState.Available -> Text("Disponible: ${st.release.tagName}")
                                    else -> Text("Repositorio: OscarAcosta17/Lens")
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

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp, start = 4.dp),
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
        leadingContent = { Icon(icon, contentDescription = null) },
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
