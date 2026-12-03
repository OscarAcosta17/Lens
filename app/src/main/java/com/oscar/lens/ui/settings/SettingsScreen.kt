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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val settings by viewModel.settings.collectAsState()
    val extras by viewModel.extras.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showTokenDialog by remember { mutableStateOf(false) }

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
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                                    Button(onClick = { viewModel.connectDrive(activity) }) {
                                        Text("Conectar")
                                    }
                                }
                            },
                        )

                        if (!settings.driveConnected) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "También puedes guardar PDFs directo en Drive desde cada documento sin configurar API.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(onClick = viewModel::openDriveSetupGuide) {
                                    Text("Guía OAuth y SHA-1")
                                }
                            }
                        }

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
                SectionHeader("Actualizaciones (GitHub Releases)")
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
                        val hasToken = !settings.githubToken.isNullOrBlank()
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                TintedIconBadge(icon = Icons.Outlined.Key, active = hasToken)
                            },
                            headlineContent = { Text("Token de GitHub (repo privado)") },
                            supportingContent = {
                                Text(
                                    if (hasToken) {
                                        "Configurado (solo lectura en OscarAcosta17/Lens)"
                                    } else {
                                        "Requerido para buscar y descargar desde repo privado"
                                    },
                                )
                            },
                            trailingContent = {
                                TextButton(onClick = { showTokenDialog = true }) {
                                    Text(if (hasToken) "Editar" else "Configurar")
                                }
                            },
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

    if (showTokenDialog) {
        var tokenInput by remember(settings.githubToken) {
            mutableStateOf(settings.githubToken.orEmpty())
        }
        val hasExisting = !settings.githubToken.isNullOrBlank()
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            title = { Text("Token de GitHub (solo lectura)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Crea un Fine-grained PAT en GitHub con permiso único 'Contents: Read-only' sobre OscarAcosta17/Lens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("github_pat_...") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setGithubToken(tokenInput)
                        showTokenDialog = false
                    },
                    enabled = tokenInput.isNotBlank(),
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                Row {
                    if (hasExisting) {
                        TextButton(
                            onClick = {
                                viewModel.setGithubToken(null)
                                showTokenDialog = false
                            },
                        ) {
                            Text("Quitar")
                        }
                    }
                    TextButton(onClick = { showTokenDialog = false }) {
                        Text("Cancelar")
                    }
                }
            },
        )
    }

    val driveSetupError = extras.driveSetupErrorMessage
    if (driveSetupError != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDriveSetupDialog,
            title = { Text("Configuración de Google Drive (drive.file)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    ) {
                        Text(
                            text = driveSetupError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }

                    Text(
                        text = "Paquete Android:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = viewModel.appPackageName,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )

                    Text(
                        text = "SHA-1 de firma de esta app:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = viewModel.signingSha1,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Lens SHA-1", viewModel.signingSha1))
                                    viewModel.showMessage("SHA-1 copiado al portapapeles")
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copiar SHA-1",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = "Pasos en Google Cloud Console:\n" +
                            "1. Habilita 'Google Drive API' en tu proyecto.\n" +
                            "2. En Pantalla de consentimiento OAuth, agrega tu Gmail en 'Usuarios de prueba'.\n" +
                            "3. En Credenciales → Crear ID de cliente OAuth → Android, pega el paquete y este SHA-1.\n" +
                            "4. Vuelve a Lens y toca 'Conectar'.\n\n" +
                            "Tip: sin configurar nada en Google Cloud ya puedes usar 'Guardar PDF en Google Drive / Nube' al exportar cualquier documento.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissDriveSetupDialog()
                        viewModel.connectDrive(activity)
                    },
                ) {
                    Text("Reintentar conexión")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDriveSetupDialog) {
                    Text("Cerrar")
                }
            },
        )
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
