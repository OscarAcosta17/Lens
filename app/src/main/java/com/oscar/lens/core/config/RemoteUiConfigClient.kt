package com.oscar.lens.core.config

import com.oscar.lens.BuildConfig
import com.oscar.lens.domain.model.RemoteUiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

sealed interface RemoteUiConfigFetchResult {
    data object NotModified : RemoteUiConfigFetchResult
    data class Updated(
        val rawJson: String,
        val config: RemoteUiConfig,
        val etag: String?,
    ) : RemoteUiConfigFetchResult
    data class Error(val message: String) : RemoteUiConfigFetchResult
}

object RemoteUiConfigClient {

    private const val TIMEOUT_MS = 10_000
    private const val MAX_BYTES = 128 * 1024

    suspend fun fetch(
        cachedEtag: String? = null,
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
        branch: String = "main",
    ): RemoteUiConfigFetchResult = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://raw.githubusercontent.com/$owner/$repo/$branch/ui-config.json")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "Lens-Android/${BuildConfig.VERSION_NAME}")
                if (!cachedEtag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", cachedEtag)
                }
            }
            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    return@withContext RemoteUiConfigFetchResult.NotModified
                }
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext RemoteUiConfigFetchResult.Error("No existe ui-config.json en el repositorio")
                }
                if (code !in 200..299) {
                    return@withContext RemoteUiConfigFetchResult.Error("GitHub respondió con código $code")
                }

                val rawBytes = conn.inputStream.use { input ->
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_BYTES) {
                            return@withContext RemoteUiConfigFetchResult.Error("ui-config.json excede el tamaño máximo permitido")
                        }
                        baos.write(buf, 0, read)
                    }
                    baos.toByteArray()
                }
                val rawJson = String(rawBytes, StandardCharsets.UTF_8)
                val parsed = UiConfigCodec.decode(rawJson)
                val responseEtag = conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }
                RemoteUiConfigFetchResult.Updated(
                    rawJson = rawJson,
                    config = parsed,
                    etag = responseEtag,
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            RemoteUiConfigFetchResult.Error(e.message ?: "Error al sincronizar diseño remoto")
        }
    }
}
