package com.oscar.lens.ui.settings

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oscar.lens.BuildConfig
import com.oscar.lens.core.config.UiConfigCodec
import com.oscar.lens.core.sync.DriveAuthManager
import com.oscar.lens.core.sync.DriveAuthOutcome
import com.oscar.lens.core.sync.DriveConsentResult
import com.oscar.lens.core.sync.DriveRestClient
import com.oscar.lens.core.sync.DriveSyncScheduler
import com.oscar.lens.core.updater.GitHubUpdater
import com.oscar.lens.core.updater.ReleaseAsset
import com.oscar.lens.core.updater.ReleaseInfo
import com.oscar.lens.core.updater.UpdateCheckResult
import com.oscar.lens.data.config.UiConfigRepository
import com.oscar.lens.data.config.UiConfigSyncResult
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.data.preferences.UserSettings
import com.oscar.lens.data.repository.DocumentRepository
import com.oscar.lens.domain.model.RemoteUiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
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
    val isSyncingUiConfig: Boolean = false,
)

class SettingsViewModel(
    private val appContext: Context,
    private val preferences: LensPreferences,
    private val repository: DocumentRepository,
    private val syncScheduler: DriveSyncScheduler,
    private val uiConfigRepository: UiConfigRepository? = null,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val uiConfig: StateFlow<RemoteUiConfig> = uiConfigRepository?.effectiveConfig
        ?: MutableStateFlow(RemoteUiConfig()).asStateFlow()

    val hasLocalUiOverride: StateFlow<Boolean> = uiConfigRepository?.hasLocalOverride
        ?: MutableStateFlow(false).asStateFlow()

    private val _extras = MutableStateFlow(SettingsScreenExtras())
    val extras: StateFlow<SettingsScreenExtras> = _extras.asStateFlow()

    init {
        refreshCacheSize()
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

    fun setRemoteUiSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setRemoteUiSyncEnabled(enabled)
        }
    }

    fun syncRemoteUiNow() {
        val repo = uiConfigRepository ?: return
        if (_extras.value.isSyncingUiConfig) return
        viewModelScope.launch {
            _extras.update { it.copy(isSyncingUiConfig = true) }
            val msg = when (val result = repo.syncIfStale(force = true)) {
                UiConfigSyncResult.Updated -> "Diseño actualizado desde GitHub"
                UiConfigSyncResult.UpToDate,
                UiConfigSyncResult.Skipped, -> "El diseño ya está al día"
                is UiConfigSyncResult.Error -> result.message
            }
            _extras.update { it.copy(isSyncingUiConfig = false, statusMessage = msg) }
        }
    }

    fun updateLocalUiConfig(transform: (RemoteUiConfig) -> RemoteUiConfig) {
        val repo = uiConfigRepository ?: return
        val updated = transform(uiConfig.value)
        viewModelScope.launch {
            repo.saveLocalOverride(updated)
        }
    }

    fun resetLocalUiOverride() {
        val repo = uiConfigRepository ?: return
        viewModelScope.launch {
            repo.clearLocalOverride()
            _extras.update { it.copy(statusMessage = "Diseño restablecido al perfil remoto") }
        }
    }

    fun exportUiConfigJson(): String {
        return uiConfigRepository?.exportCurrentJson() ?: UiConfigCodec.encode(uiConfig.value)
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
                    finalizeDriveConnection(outcome.accessToken)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _extras.update { it.copy(pendingDriveConsent = outcome.pendingIntent) }
                }
                is DriveAuthOutcome.Failed -> {
                    _extras.update { it.copy(statusMessage = outcome.message) }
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
                    finalizeDriveConnection(result.accessToken)
                }
                is DriveConsentResult.Cancelled -> {
                    _extras.update {
                        it.copy(statusMessage = "Vinculación cancelada")
                    }
                }
                is DriveConsentResult.Failed -> {
                    _extras.update { it.copy(statusMessage = result.message) }
                }
            }
        }
    }

    private suspend fun finalizeDriveConnection(accessToken: String) {
        preferences.setDriveConnected(true)
        val email = withContext(Dispatchers.IO) {
            DriveRestClient().fetchUserEmail(accessToken)
        }
        if (!email.isNullOrBlank()) {
            preferences.setDriveAccountEmail(email)
        }
        val msg = if (!email.isNullOrBlank()) {
            "Google Drive vinculado ($email)"
        } else {
            "Google Drive vinculado"
        }
        _extras.update { it.copy(statusMessage = msg) }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            preferences.setDriveConnected(false)
            _extras.update { it.copy(statusMessage = "Google Drive desvinculado") }
        }
    }

    fun syncPendingDocumentsNow() {
        viewModelScope.launch {
            val current = settings.value
            if (!current.driveConnected) {
                _extras.update { it.copy(statusMessage = "Vincula Google Drive primero") }
                return@launch
            }
            val ids = repository.getDocumentsNeedingDriveSync()
            if (ids.isEmpty()) {
                _extras.update { it.copy(statusMessage = "Todos tus documentos ya están en Drive") }
            } else {
                syncScheduler.enqueueAllPending(
                    documentIds = ids,
                    wifiOnly = current.driveWifiOnly,
                    requireBatteryNotLow = false,
                )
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
            when (val result = GitHubUpdater.checkForUpdate()) {
                is UpdateCheckResult.UpToDate -> {
                    runCatching { preferences.setLastUpdateCheckMillis(System.currentTimeMillis()) }
                    _extras.update {
                        it.copy(updateState = UpdateUiState.UpToDate(result.currentVersion))
                    }
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    runCatching { preferences.setLastUpdateCheckMillis(System.currentTimeMillis()) }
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
                var lastProgressUpdateMs = 0L
                val apkFile = GitHubUpdater.downloadApkStreaming(
                    context = appContext,
                    asset = asset,
                ) { downloaded, total ->
                    val effectiveTotal = if (total > 0L) total else asset.sizeBytes
                    val now = System.currentTimeMillis()
                    val finished = effectiveTotal > 0L && downloaded >= effectiveTotal
                    if (now - lastProgressUpdateMs >= 120L || finished) {
                        lastProgressUpdateMs = now
                        _extras.update {
                            it.copy(
                                updateState = UpdateUiState.Downloading(
                                    release = release,
                                    downloadedBytes = downloaded,
                                    totalBytes = effectiveTotal,
                                ),
                            )
                        }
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
