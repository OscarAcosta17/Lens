package com.oscar.lens.core.sync

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome
    data class Failed(
        val message: String,
        val statusCode: Int? = null,
    ) : DriveAuthOutcome
}

sealed interface DriveConsentResult {
    data class Success(val accessToken: String) : DriveConsentResult
    data object Cancelled : DriveConsentResult
    data class Failed(
        val message: String,
        val statusCode: Int? = null,
    ) : DriveConsentResult
}

object DriveAuthManager {

    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

    private fun buildRequest(): AuthorizationRequest {
        return AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()
    }

    private fun clientFor(context: Context): AuthorizationClient {
        return if (context is Activity) {
            Identity.getAuthorizationClient(context)
        } else {
            Identity.getAuthorizationClient(context)
        }
    }

    suspend fun requestAuthorization(context: Context): DriveAuthOutcome {
        return try {
            val result = clientFor(context)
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
        } catch (e: ApiException) {
            DriveAuthOutcome.Failed(
                message = describeApiException(e),
                statusCode = e.statusCode,
            )
        } catch (e: Exception) {
            DriveAuthOutcome.Failed(e.message ?: "Error al autorizar Google Drive")
        }
    }

    fun parseAuthorizationResult(
        context: Context,
        resultCode: Int,
        intent: Intent?,
    ): DriveConsentResult {
        if (intent == null) {
            return if (resultCode == Activity.RESULT_CANCELED) {
                DriveConsentResult.Cancelled
            } else {
                DriveConsentResult.Failed("Google no devolvió respuesta de autorización")
            }
        }
        return try {
            val result = clientFor(context).getAuthorizationResultFromIntent(intent)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveConsentResult.Success(token)
            } else if (resultCode == Activity.RESULT_CANCELED) {
                DriveConsentResult.Cancelled
            } else {
                DriveConsentResult.Failed("No se recibió token de acceso de Google Drive")
            }
        } catch (e: ApiException) {
            if (e.statusCode == CommonStatusCodes.CANCELED) {
                DriveConsentResult.Cancelled
            } else {
                DriveConsentResult.Failed(
                    message = describeApiException(e),
                    statusCode = e.statusCode,
                )
            }
        } catch (e: Exception) {
            DriveConsentResult.Failed(e.message ?: "Error procesando autorización de Google")
        }
    }

    suspend fun getSilentAccessToken(context: Context): String? {
        return when (val outcome = requestAuthorization(context)) {
            is DriveAuthOutcome.Authorized -> outcome.accessToken
            else -> null
        }
    }

    private fun describeApiException(e: ApiException): String {
        val code = e.statusCode
        val rawMsg = e.message.orEmpty()
        val looksLikeMissingClient = code == CommonStatusCodes.DEVELOPER_ERROR ||
            (code == CommonStatusCodes.CANCELED && rawMsg.contains("client", ignoreCase = true)) ||
            (code == 16 && (rawMsg.contains("credential", ignoreCase = true) ||
                rawMsg.contains("client", ignoreCase = true) ||
                rawMsg.contains("caller", ignoreCase = true) ||
                rawMsg.contains("28444", ignoreCase = true) ||
                rawMsg.contains("cannot find", ignoreCase = true))) ||
            rawMsg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            rawMsg.contains("28444", ignoreCase = true) ||
            rawMsg.contains("10:", ignoreCase = true)

        return when {
            looksLikeMissingClient || code == CommonStatusCodes.SIGN_IN_REQUIRED -> {
                "No se pudo iniciar sesión con Google Drive. Asegúrate de usar la versión oficial de Lens."
            }
            code == CommonStatusCodes.NETWORK_ERROR -> {
                "Sin conexión a internet para conectar con Google."
            }
            code == CommonStatusCodes.API_NOT_CONNECTED ||
                code == CommonStatusCodes.SERVICE_VERSION_UPDATE_REQUIRED ||
                code == CommonStatusCodes.SERVICE_DISABLED -> {
                "Google Play Services no está disponible o necesita actualizarse en este dispositivo."
            }
            else -> {
                "No se pudo conectar con Google Drive en este momento. Intenta de nuevo."
            }
        }
    }
}
