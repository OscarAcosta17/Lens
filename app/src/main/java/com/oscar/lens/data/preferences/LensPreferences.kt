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
}
