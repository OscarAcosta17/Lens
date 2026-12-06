package com.oscar.lens.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lensDataStore: DataStore<Preferences> by preferencesDataStore(name = "lens_settings")

data class UserSettings(
    val flagSecureEnabled: Boolean = false,
    val driveConnected: Boolean = false,
    val driveAutoSyncEnabled: Boolean = false,
    val driveWifiOnly: Boolean = true,
    val driveFolderId: String? = null,
    val driveAccountEmail: String? = null,
    val checkUpdatesOnLaunch: Boolean = true,
    val lastUpdateCheckMillis: Long = 0L,
    val remoteUiSyncEnabled: Boolean = true,
    val cachedRemoteUiJson: String? = null,
    val cachedRemoteUiEtag: String? = null,
    val lastUiConfigSyncMillis: Long = 0L,
    val localUiOverrideJson: String? = null,
    val userLibraryViewMode: String? = null,
    val userLibrarySortOrder: String? = null,
    val dismissedAnnouncementId: String? = null,
    val userThemeMode: String? = null,
    val userDarkStyle: String? = null,
    val userUseDynamicColor: Boolean? = null,
    val userPrimaryHex: String? = null,
    val userPrimaryDarkHex: String? = null,
)

class LensPreferences(private val context: Context) {

    private object Keys {
        val FLAG_SECURE = booleanPreferencesKey("flag_secure_enabled")
        val DRIVE_CONNECTED = booleanPreferencesKey("drive_connected")
        val DRIVE_AUTO_SYNC = booleanPreferencesKey("drive_auto_sync_enabled")
        val DRIVE_WIFI_ONLY = booleanPreferencesKey("drive_wifi_only")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val CHECK_UPDATES_ON_LAUNCH = booleanPreferencesKey("check_updates_on_launch")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val REMOTE_UI_SYNC_ENABLED = booleanPreferencesKey("remote_ui_sync_enabled")
        val CACHED_REMOTE_UI_JSON = stringPreferencesKey("cached_remote_ui_json")
        val CACHED_REMOTE_UI_ETAG = stringPreferencesKey("cached_remote_ui_etag")
        val LAST_UI_CONFIG_SYNC_MS = longPreferencesKey("last_ui_config_sync_ms")
        val LOCAL_UI_OVERRIDE_JSON = stringPreferencesKey("local_ui_override_json")
        val USER_LIBRARY_VIEW_MODE = stringPreferencesKey("user_library_view_mode")
        val USER_LIBRARY_SORT_ORDER = stringPreferencesKey("user_library_sort_order")
        val DISMISSED_ANNOUNCEMENT_ID = stringPreferencesKey("dismissed_announcement_id")
        val USER_THEME_MODE = stringPreferencesKey("user_theme_mode")
        val USER_DARK_STYLE = stringPreferencesKey("user_dark_style")
        val USER_USE_DYNAMIC_COLOR = booleanPreferencesKey("user_use_dynamic_color")
        val USER_PRIMARY_HEX = stringPreferencesKey("user_primary_hex")
        val USER_PRIMARY_DARK_HEX = stringPreferencesKey("user_primary_dark_hex")
        val LEGACY_GITHUB_TOKEN = stringPreferencesKey("github_token")
    }

    val settings: Flow<UserSettings> = context.lensDataStore.data.map { prefs ->
        UserSettings(
            flagSecureEnabled = prefs[Keys.FLAG_SECURE] ?: false,
            driveConnected = prefs[Keys.DRIVE_CONNECTED] ?: false,
            driveAutoSyncEnabled = prefs[Keys.DRIVE_AUTO_SYNC] ?: false,
            driveWifiOnly = prefs[Keys.DRIVE_WIFI_ONLY] ?: true,
            driveFolderId = prefs[Keys.DRIVE_FOLDER_ID],
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL],
            checkUpdatesOnLaunch = prefs[Keys.CHECK_UPDATES_ON_LAUNCH] ?: true,
            lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            remoteUiSyncEnabled = prefs[Keys.REMOTE_UI_SYNC_ENABLED] ?: true,
            cachedRemoteUiJson = prefs[Keys.CACHED_REMOTE_UI_JSON],
            cachedRemoteUiEtag = prefs[Keys.CACHED_REMOTE_UI_ETAG],
            lastUiConfigSyncMillis = prefs[Keys.LAST_UI_CONFIG_SYNC_MS] ?: 0L,
            localUiOverrideJson = prefs[Keys.LOCAL_UI_OVERRIDE_JSON],
            userLibraryViewMode = prefs[Keys.USER_LIBRARY_VIEW_MODE],
            userLibrarySortOrder = prefs[Keys.USER_LIBRARY_SORT_ORDER],
            dismissedAnnouncementId = prefs[Keys.DISMISSED_ANNOUNCEMENT_ID],
            userThemeMode = prefs[Keys.USER_THEME_MODE],
            userDarkStyle = prefs[Keys.USER_DARK_STYLE],
            userUseDynamicColor = prefs[Keys.USER_USE_DYNAMIC_COLOR],
            userPrimaryHex = prefs[Keys.USER_PRIMARY_HEX],
            userPrimaryDarkHex = prefs[Keys.USER_PRIMARY_DARK_HEX],
        )
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean) {
        context.lensDataStore.edit { it[Keys.FLAG_SECURE] = enabled }
    }

    suspend fun setDriveConnected(connected: Boolean) {
        context.lensDataStore.edit {
            it[Keys.DRIVE_CONNECTED] = connected
            if (!connected) {
                it[Keys.DRIVE_AUTO_SYNC] = false
                it.remove(Keys.DRIVE_FOLDER_ID)
                it.remove(Keys.DRIVE_ACCOUNT_EMAIL)
            }
        }
    }

    suspend fun setDriveAutoSyncEnabled(enabled: Boolean) {
        context.lensDataStore.edit { it[Keys.DRIVE_AUTO_SYNC] = enabled }
    }

    suspend fun setDriveWifiOnly(wifiOnly: Boolean) {
        context.lensDataStore.edit { it[Keys.DRIVE_WIFI_ONLY] = wifiOnly }
    }

    suspend fun setDriveFolderId(folderId: String?) {
        context.lensDataStore.edit {
            if (folderId == null) {
                it.remove(Keys.DRIVE_FOLDER_ID)
            } else {
                it[Keys.DRIVE_FOLDER_ID] = folderId
            }
        }
    }

    suspend fun setDriveAccountEmail(email: String?) {
        val cleaned = email?.trim().orEmpty()
        context.lensDataStore.edit {
            if (cleaned.isEmpty()) {
                it.remove(Keys.DRIVE_ACCOUNT_EMAIL)
            } else {
                it[Keys.DRIVE_ACCOUNT_EMAIL] = cleaned
            }
        }
    }

    suspend fun setCheckUpdatesOnLaunch(enabled: Boolean) {
        context.lensDataStore.edit { it[Keys.CHECK_UPDATES_ON_LAUNCH] = enabled }
    }

    suspend fun setLastUpdateCheckMillis(timestampMillis: Long) {
        context.lensDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = timestampMillis }
    }

    suspend fun clearLegacyGithubToken() {
        val current = context.lensDataStore.data.first()
        if (current.contains(Keys.LEGACY_GITHUB_TOKEN)) {
            context.lensDataStore.edit { it.remove(Keys.LEGACY_GITHUB_TOKEN) }
        }
    }

    suspend fun setRemoteUiSyncEnabled(enabled: Boolean) {
        context.lensDataStore.edit { it[Keys.REMOTE_UI_SYNC_ENABLED] = enabled }
    }

    suspend fun saveCachedRemoteUi(rawJson: String, etag: String?, syncedAtMillis: Long) {
        context.lensDataStore.edit {
            it[Keys.CACHED_REMOTE_UI_JSON] = rawJson
            if (etag.isNullOrBlank()) {
                it.remove(Keys.CACHED_REMOTE_UI_ETAG)
            } else {
                it[Keys.CACHED_REMOTE_UI_ETAG] = etag
            }
            it[Keys.LAST_UI_CONFIG_SYNC_MS] = syncedAtMillis
        }
    }

    suspend fun touchRemoteUiSyncMillis(syncedAtMillis: Long) {
        context.lensDataStore.edit { it[Keys.LAST_UI_CONFIG_SYNC_MS] = syncedAtMillis }
    }

    suspend fun setLocalUiOverrideJson(rawJson: String?) {
        context.lensDataStore.edit {
            if (rawJson.isNullOrBlank()) {
                it.remove(Keys.LOCAL_UI_OVERRIDE_JSON)
            } else {
                it[Keys.LOCAL_UI_OVERRIDE_JSON] = rawJson
            }
        }
    }

    suspend fun setUserLibraryViewMode(modeKey: String?) {
        context.lensDataStore.edit {
            if (modeKey.isNullOrBlank()) {
                it.remove(Keys.USER_LIBRARY_VIEW_MODE)
            } else {
                it[Keys.USER_LIBRARY_VIEW_MODE] = modeKey
            }
        }
    }

    suspend fun setUserLibrarySortOrder(orderKey: String?) {
        context.lensDataStore.edit {
            if (orderKey.isNullOrBlank()) {
                it.remove(Keys.USER_LIBRARY_SORT_ORDER)
            } else {
                it[Keys.USER_LIBRARY_SORT_ORDER] = orderKey
            }
        }
    }

    suspend fun setDismissedAnnouncementId(id: String?) {
        context.lensDataStore.edit {
            if (id.isNullOrBlank()) {
                it.remove(Keys.DISMISSED_ANNOUNCEMENT_ID)
            } else {
                it[Keys.DISMISSED_ANNOUNCEMENT_ID] = id
            }
        }
    }

    suspend fun setUserThemeMode(modeKey: String?) {
        context.lensDataStore.edit {
            if (modeKey.isNullOrBlank()) {
                it.remove(Keys.USER_THEME_MODE)
            } else {
                it[Keys.USER_THEME_MODE] = modeKey
            }
        }
    }

    suspend fun setUserDarkStyle(styleKey: String?) {
        context.lensDataStore.edit {
            if (styleKey.isNullOrBlank()) {
                it.remove(Keys.USER_DARK_STYLE)
            } else {
                it[Keys.USER_DARK_STYLE] = styleKey
            }
        }
    }

    suspend fun setUserUseDynamicColor(enabled: Boolean) {
        context.lensDataStore.edit { it[Keys.USER_USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setUserAccentPalette(lightHex: String, darkHex: String) {
        context.lensDataStore.edit {
            it[Keys.USER_PRIMARY_HEX] = lightHex
            it[Keys.USER_PRIMARY_DARK_HEX] = darkHex
        }
    }
}
