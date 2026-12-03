package com.oscar.lens.core.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome
    data class Failed(val message: String) : DriveAuthOutcome
}

object DriveAuthManager {

    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

    private fun buildRequest(): AuthorizationRequest {
        return AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()
    }

    suspend fun requestAuthorization(context: Context): DriveAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .authorize(buildRequest())
                .await()

            val pending = result.pendingIntent
            if (result.hasResolution() && pending != null) {
                DriveAuthOutcome.NeedsResolution(pending)
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveAuthOutcome.Authorized(token)
                } else {
                    DriveAuthOutcome.Failed("No se recibió token de acceso de Google Drive")
                }
            }
        } catch (e: Exception) {
            DriveAuthOutcome.Failed(e.message ?: "Error al autorizar Google Drive")
        }
    }

    fun parseAuthorizationResult(context: Context, intent: Intent?): String? {
        if (intent == null) return null
        return runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(intent)
                .accessToken
        }.getOrNull()
    }

    suspend fun getSilentAccessToken(context: Context): String? {
        return when (val outcome = requestAuthorization(context)) {
            is DriveAuthOutcome.Authorized -> outcome.accessToken
            else -> null
        }
    }
}
