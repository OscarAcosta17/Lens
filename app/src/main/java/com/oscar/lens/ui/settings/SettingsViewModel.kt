package com.oscar.lens.ui.settings

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oscar.lens.BuildConfig
import com.oscar.lens.core.security.BiometricLockHelper
import com.oscar.lens.core.security.SigningInfoHelper
import com.oscar.lens.core.sync.DriveAuthManager
import com.oscar.lens.core.sync.DriveAuthOutcome
import com.oscar.lens.core.sync.DriveConsentResult
import com.oscar.lens.core.sync.DriveSyncScheduler
import com.oscar.lens.core.updater.GitHubUpdater
import com.oscar.lens.core.updater.ReleaseAsset
import com.oscar.lens.core.updater.ReleaseInfo
import com.oscar.lens.core.updater.UpdateCheckResult
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.data.preferences.UserSettings
import com.oscar.lens.data.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Available(val release: ReleaseInfo, val asset: ReleaseAsset?) : UpdateUiState
    data class Downloading(
        val release: ReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

data class SettingsScreenExtras(
    val cacheBytes: Long = 0L,
    val updateState: UpdateUiState = UpdateUiState.Idle,
    val statusMessage: String? = null,
    val pendingDriveConsent: PendingIntent? = null,
    val driveSetupErrorMessage: String? = null,
)

class SettingsViewModel(
    private val appContext: Context,
    private val preferences: LensPreferences,
    private val repository: DocumentRepository,
    private val syncScheduler: DriveSyncScheduler,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _extras = MutableStateFlow(SettingsScreenExtras())
    val extras: StateFlow<SettingsScreenExtras> = _extras.asStateFlow()

    val canUseBiometrics: Boolean
        get() = BiometricLockHelper.canAuthenticate(appContext)

    val appPackageName: String
        get() = appContext.packageName

    val signingSha1: String by lazy {
        SigningInfoHelper.getSigningSha1(appContext)
    }

    init {
        refreshCacheSize()
    }

    fun setBiometricLock(enabled: Boolean) {
        if (enabled && !canUseBiometrics) {
            _extras.update {
                it.copy(statusMessage = "Configura huella, rostro o PIN en los Ajustes de Android primero.")
            }
            return
        }
        viewModelScope.launch {
            preferences.setBiometricLockEnabled(enabled)
        }
    }

    fun setFlagSecure(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setFlagSecureEnabled(enabled)
        }
    }

    fun setCheckUpdatesOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setCheckUpdatesOnLaunch(enabled)
        }
    }

    fun setGithubToken(token: String?) {
        viewModelScope.launch {
            preferences.setGithubToken(token)
            val msg = if (token.isNullOrBlank()) {
                "Token de GitHub eliminado"
            } else {
                "Token de GitHub guardado"
            }
            _extras.update { it.copy(statusMessage = msg) }
        }
    }

    fun setDriveAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDriveAutoSyncEnabled(enabled)
        }
    }

    fun setDriveWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            preferences.setDriveWifiOnly(wifiOnly)
        }
    }

    fun connectDrive(activity: Activity? = null) {
        viewModelScope.launch {
            val authContext: Context = activity ?: appContext
            when (val outcome = DriveAuthManager.requestAuthorization(authContext)) {
                is DriveAuthOutcome.Authorized -> {
                    preferences.setDriveConnected(true)
                    _extras.update {
                        it.copy(
                            statusMessage = "Google Drive conectado (scope drive.file)",
                            driveSetupErrorMessage = null,
                        )
                    }
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _extras.update { it.copy(pendingDriveConsent = outcome.pendingIntent) }
                }
                is DriveAuthOutcome.Failed -> {
                    if (outcome.isOAuthConfigError) {
                        _extras.update { it.copy(driveSetupErrorMessage = outcome.message) }
                    } else {
                        _extras.update { it.copy(statusMessage = outcome.message) }
                    }
                }
            }
        }
    }

    fun consumePendingDriveConsent() {
        _extras.update { it.copy(pendingDriveConsent = null) }
    }

    fun onDriveConsentResult(activity: Activity?, resultCode: Int, intent: Intent?) {
        val authContext: Context = activity ?: appContext
        val result = DriveAuthManager.parseAuthorizationResult(authContext, resultCode, intent)
        viewModelScope.launch {
            when (result) {
                is DriveConsentResult.Success -> {
                    preferences.setDriveConnected(true)
                    _extras.update {
                        it.copy(
                            statusMessage = "Google Drive autorizado correctamente",
                            driveSetupErrorMessage = null,
                        )
                    }
                }
                is DriveConsentResult.Cancelled -> {
                    _extras.update {
                        it.copy(
                            statusMessage = "Autorización cancelada (si no apareció el selector de cuentas, revisa la guía OAuth/SHA-1)",
                        )
                    }
                }
                is DriveConsentResult.Failed -> {
                    if (result.isOAuthConfigError) {
                        _extras.update { it.copy(driveSetupErrorMessage = result.message) }
                    } else {
                        _extras.update { it.copy(statusMessage = result.message) }
                    }
                }
            }
        }
    }

    fun openDriveSetupGuide() {
        _extras.update {
            it.copy(
                driveSetupErrorMessage = "Para activar la subida automática a Drive (drive.file), registra esta app en Google Cloud Console con los datos de abajo.",
            )
        }
    }

    fun dismissDriveSetupDialog() {
        _extras.update { it.copy(driveSetupErrorMessage = null) }
    }

    fun showMessage(message: String) {
        _extras.update { it.copy(statusMessage = message) }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            preferences.setDriveConnected(false)
            _extras.update { it.copy(statusMessage = "Google Drive desconectado") }
        }
    }

    fun syncPendingDocumentsNow() {
        viewModelScope.launch {
            val current = settings.value
            if (!current.driveConnected) {
                _extras.update { it.copy(statusMessage = "Conecta Google Drive primero") }
                return@launch
            }
            val ids = repository.getDocumentsNeedingDriveSync()
            if (ids.isEmpty()) {
                _extras.update { it.copy(statusMessage = "Todos tus documentos ya están en Drive") }
            } else {
                syncScheduler.enqueueAllPending(ids, current.driveWifiOnly)
                _extras.update {
                    it.copy(statusMessage = "Encolados ${ids.size} documento(s) para subir a Drive")
                }
            }
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val size = withContext(Dispatchers.IO) {
                GitHubUpdater.calculateTemporaryCacheBytes(appContext)
            }
            _extras.update { it.copy(cacheBytes = size) }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                GitHubUpdater.clearTemporaryCache(appContext)
            }
            refreshCacheSize()
            _extras.update { it.copy(statusMessage = "Caché temporal eliminada") }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _extras.update { it.copy(updateState = UpdateUiState.Checking) }
            val token = settings.value.githubToken
            when (val result = GitHubUpdater.checkForUpdate(githubToken = token)) {
                is UpdateCheckResult.UpToDate -> {
                    _extras.update {
                        it.copy(updateState = UpdateUiState.UpToDate(result.currentVersion))
                    }
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    _extras.update {
                        it.copy(updateState = UpdateUiState.Available(result.release, result.apkAsset))
                    }
                }
                is UpdateCheckResult.Error -> {
                    _extras.update {
                        it.copy(updateState = UpdateUiState.Error(result.message))
                    }
                }
            }
        }
    }

    fun downloadUpdate(release: ReleaseInfo, asset: ReleaseAsset) {
        viewModelScope.launch {
            _extras.update {
                it.copy(updateState = UpdateUiState.Downloading(release, 0L, asset.sizeBytes))
            }
            try {
                val apkFile = GitHubUpdater.downloadApkStreaming(
                    context = appContext,
                    asset = asset,
                    githubToken = settings.value.githubToken,
                ) { downloaded, total ->
                    _extras.update {
                        it.copy(
                            updateState = UpdateUiState.Downloading(
                                release = release,
                                downloadedBytes = downloaded,
                                totalBytes = if (total > 0) total else asset.sizeBytes,
                            ),
                        )
                    }
                }
                refreshCacheSize()
                _extras.update {
                    it.copy(updateState = UpdateUiState.ReadyToInstall(release, apkFile))
                }
            } catch (e: Exception) {
                _extras.update {
                    it.copy(updateState = UpdateUiState.Error(e.message ?: "Error descargando APK"))
                }
            }
        }
    }

    fun installDownloadedApk(apkFile: File) {
        if (!GitHubUpdater.canInstallPackages(appContext)) {
            GitHubUpdater.openInstallPermissionSettings(appContext)
            _extras.update {
                it.copy(
                    statusMessage = "Habilita 'Instalar apps desconocidas' para Lens y vuelve a tocar Instalar.",
                )
            }
            return
        }
        GitHubUpdater.launchApkInstaller(appContext, apkFile)
    }

    fun dismissUpdateDialog() {
        _extras.update { it.copy(updateState = UpdateUiState.Idle) }
    }

    fun clearStatusMessage() {
        _extras.update { it.copy(statusMessage = null) }
    }

    fun currentVersionLabel(): String = "v${BuildConfig.VERSION_NAME}"
}
