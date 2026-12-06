package com.oscar.lens.data.config

import com.oscar.lens.core.config.RemoteUiConfigClient
import com.oscar.lens.core.config.RemoteUiConfigFetchResult
import com.oscar.lens.core.config.UiConfigCodec
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.domain.model.DarkStyleOption
import com.oscar.lens.domain.model.RemoteUiConfig
import com.oscar.lens.domain.model.ThemeModeOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface UiConfigSyncResult {
    data object Skipped : UiConfigSyncResult
    data object UpToDate : UiConfigSyncResult
    data object Updated : UiConfigSyncResult
    data class Error(val message: String) : UiConfigSyncResult
}

class UiConfigRepository(
    private val preferences: LensPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val syncMutex = Mutex()

    val effectiveConfig: StateFlow<RemoteUiConfig> = preferences.settings
        .map { settings ->
            val base = when {
                !settings.cachedRemoteUiJson.isNullOrBlank() -> UiConfigCodec.decodeOrDefault(settings.cachedRemoteUiJson)
                else -> RemoteUiConfig()
            }
            val resolvedThemeMode = ThemeModeOption.fromKey(settings.userThemeMode) ?: base.theme.themeMode
            val resolvedDarkStyle = DarkStyleOption.fromKey(settings.userDarkStyle) ?: base.theme.darkStyle
            val resolvedDynamic = settings.userUseDynamicColor ?: base.theme.useDynamicColor
            val resolvedPrimary = settings.userPrimaryHex?.takeIf { UiConfigCodec.isValidHexColor(it) }
                ?: base.theme.primaryHex
            val resolvedPrimaryDark = settings.userPrimaryDarkHex?.takeIf { UiConfigCodec.isValidHexColor(it) }
                ?: base.theme.primaryDarkHex
            base.copy(
                theme = base.theme.copy(
                    themeMode = resolvedThemeMode,
                    darkStyle = resolvedDarkStyle,
                    useDynamicColor = resolvedDynamic,
                    primaryHex = resolvedPrimary,
                    primaryDarkHex = resolvedPrimaryDark,
                ),
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, RemoteUiConfig())

    val hasLocalOverride: StateFlow<Boolean> = preferences.settings
        .map { !it.localUiOverrideJson.isNullOrBlank() }
        .stateIn(scope, SharingStarted.Eagerly, false)

    suspend fun syncIfStale(
        minIntervalMs: Long = 5L * 60L * 1000L,
        force: Boolean = false,
    ): UiConfigSyncResult = syncMutex.withLock {
        val settings = preferences.settings.first()
        val now = System.currentTimeMillis()
        if (!force && (!settings.remoteUiSyncEnabled || now - settings.lastUiConfigSyncMillis < minIntervalMs)) {
            return UiConfigSyncResult.Skipped
        }

        val etagToSend = if (force) null else settings.cachedRemoteUiEtag
        return when (val result = RemoteUiConfigClient.fetch(cachedEtag = etagToSend)) {
            RemoteUiConfigFetchResult.NotModified -> {
                preferences.touchRemoteUiSyncMillis(now)
                UiConfigSyncResult.UpToDate
            }
            is RemoteUiConfigFetchResult.Updated -> {
                val previous = settings.cachedRemoteUiJson?.trim()
                preferences.saveCachedRemoteUi(
                    rawJson = result.rawJson,
                    etag = result.etag,
                    syncedAtMillis = now,
                )
                if (previous == result.rawJson.trim()) {
                    UiConfigSyncResult.UpToDate
                } else {
                    UiConfigSyncResult.Updated
                }
            }
            is RemoteUiConfigFetchResult.Error -> {
                UiConfigSyncResult.Error(result.message)
            }
        }
    }

    suspend fun saveLocalOverride(config: RemoteUiConfig) {
        preferences.setLocalUiOverrideJson(UiConfigCodec.encode(config))
    }

    suspend fun clearLocalOverride() {
        preferences.setLocalUiOverrideJson(null)
    }

    fun exportCurrentJson(): String = UiConfigCodec.encode(effectiveConfig.value)
}
