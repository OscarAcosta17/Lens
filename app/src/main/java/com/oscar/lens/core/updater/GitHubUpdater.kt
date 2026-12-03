package com.oscar.lens.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.oscar.lens.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val release: ReleaseInfo,
        val apkAsset: ReleaseAsset?,
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object GitHubUpdater {

    private const val TIMEOUT_MS = 15_000
    private const val STREAM_BUFFER_BYTES = 16 * 1024

    suspend fun checkForUpdate(
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME,
        githubToken: String? = null,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/repos/$owner/$repo/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Lens-Android/$currentVersion")
                if (!githubToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${githubToken.trim()}")
                }
            }
            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                    return@withContext UpdateCheckResult.Error(
                        "Token de GitHub inválido o sin permiso de lectura en Contents.",
                    )
                }
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext if (githubToken.isNullOrBlank()) {
                        UpdateCheckResult.Error(
                            "Repositorio privado: configura tu token de GitHub en Ajustes para buscar actualizaciones.",
                        )
                    } else {
                        UpdateCheckResult.UpToDate(currentVersion)
                    }
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("GitHub respondió con código $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val release = GitHubReleaseParser.parseReleaseJson(body)
                    ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)

                if (!VersionComparator.isNewer(release.tagName, currentVersion)) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }

                val asset = GitHubReleaseParser.selectBestApkAsset(
                    assets = release.assets,
                    supportedAbis = Build.SUPPORTED_ABIS.toList(),
                )
                UpdateCheckResult.UpdateAvailable(release = release, apkAsset = asset)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "No se pudo consultar GitHub Releases")
        }
    }

    suspend fun downloadApkStreaming(
        context: Context,
        asset: ReleaseAsset,
        githubToken: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val finalFile = File(updatesDir, "lens-update.apk")
        val tempFile = File(updatesDir, "lens-update.apk.tmp")
        if (tempFile.exists()) tempFile.delete()

        val conn = openAssetStreamConnection(asset = asset, githubToken = githubToken)

        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("Error descargando APK ($code)")
            }
            val totalBytes = conn.contentLengthLong
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, totalBytes)
                    }
                    output.flush()
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            finalFile
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Private GitHub releases require querying the asset's API URL with Authorization and
     * Accept: application/octet-stream, then following the 302 redirect WITHOUT Authorization
     * (signed CDN/S3 URLs reject extra Authorization headers).
     */
    private fun openAssetStreamConnection(
        asset: ReleaseAsset,
        githubToken: String?,
    ): HttpURLConnection {
        val cleanToken = githubToken?.trim().orEmpty()
        if (cleanToken.isNotEmpty() && asset.apiUrl.isNotBlank()) {
            val apiConn = (URL(asset.apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = TIMEOUT_MS
                readTimeout = 30_000
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Authorization", "Bearer $cleanToken")
                setRequestProperty("User-Agent", "Lens-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = apiConn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val redirectUrl = apiConn.getHeaderField("Location")
                apiConn.disconnect()
                if (redirectUrl.isNullOrBlank()) {
                    throw IOException("Redirección sin URL al descargar asset privado")
                }
                return (URL(redirectUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = TIMEOUT_MS
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "Lens-Android/${BuildConfig.VERSION_NAME}")
                }
            }
            return apiConn
        }

        return (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = TIMEOUT_MS
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Lens-Android/${BuildConfig.VERSION_NAME}")
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun calculateTemporaryCacheBytes(context: Context): Long {
        val updates = File(context.cacheDir, "updates")
        val exports = File(context.cacheDir, "exports")
        return dirSize(updates) + dirSize(exports)
    }

    fun clearTemporaryCache(context: Context) {
        File(context.cacheDir, "updates").deleteRecursively()
        File(context.cacheDir, "exports").deleteRecursively()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
