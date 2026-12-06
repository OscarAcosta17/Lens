package com.oscar.lens.core.sync

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

class DriveHttpException(val statusCode: Int, message: String) : IOException(message)

class DriveRestClient {

    companion object {
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val DRIVE_ABOUT_URL = "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val LENS_FOLDER_NAME = "Lens"
        private const val TIMEOUT_MS = 20_000
        private const val UPLOAD_READ_TIMEOUT_MS = 60_000
        private const val STREAM_BUFFER_BYTES = 16 * 1024

        internal fun buildMultipartFraming(
            boundary: String,
            metadataJson: String,
        ): Pair<ByteArray, ByteArray> {
            val header = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadataJson).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/pdf\r\n\r\n")
            }.toByteArray(StandardCharsets.UTF_8)
            val footer = "\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8)
            return header to footer
        }

        internal fun computeMultipartContentLength(
            headerBytes: ByteArray,
            fileLength: Long,
            footerBytes: ByteArray,
        ): Long = headerBytes.size.toLong() + fileLength + footerBytes.size.toLong()
    }

    fun fetchUserEmail(accessToken: String): String? {
        return runCatching {
            val url = URL(DRIVE_ABOUT_URL)
            val conn = openAuthorizedConnection(url, "GET", accessToken)
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body)
                    .optJSONObject("user")
                    ?.optString("emailAddress")
                    ?.takeIf { it.isNotBlank() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun ensureLensFolder(accessToken: String, cachedFolderId: String?): String {
        if (!cachedFolderId.isNullOrBlank() && folderExists(accessToken, cachedFolderId)) {
            return cachedFolderId
        }
        findLensFolderId(accessToken)?.let { return it }
        return createLensFolder(accessToken)
    }

    fun uploadOrUpdatePdf(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        fileName: String,
        pdfFile: File,
    ): String {
        val safeName = if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf"
        if (!existingFileId.isNullOrBlank()) {
            try {
                val updatedId = uploadMultipart(
                    accessToken = accessToken,
                    urlString = "$DRIVE_UPLOAD_URL/$existingFileId?uploadType=multipart&fields=id",
                    method = "PATCH",
                    metadataJson = JSONObject().apply {
                        put("name", safeName)
                    }.toString(),
                    pdfFile = pdfFile,
                )
                if (updatedId.isNotBlank()) return updatedId
            } catch (e: DriveHttpException) {
                if (e.statusCode != HttpURLConnection.HTTP_NOT_FOUND) {
                    throw e
                }
            }
        }

        val metadata = JSONObject().apply {
            put("name", safeName)
            put("parents", org.json.JSONArray().put(folderId))
        }.toString()

        return uploadMultipart(
            accessToken = accessToken,
            urlString = "$DRIVE_UPLOAD_URL?uploadType=multipart&fields=id",
            method = "POST",
            metadataJson = metadata,
            pdfFile = pdfFile,
        )
    }

    private fun folderExists(accessToken: String, folderId: String): Boolean {
        return runCatching {
            val url = URL("$DRIVE_FILES_URL/$folderId?fields=id,trashed")
            val conn = openAuthorizedConnection(url, "GET", accessToken)
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return false
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                !json.optBoolean("trashed", false)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun findLensFolderId(accessToken: String): String? {
        val query = "name='$LENS_FOLDER_NAME' and mimeType='$FOLDER_MIME' and trashed=false"
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val url = URL("$DRIVE_FILES_URL?q=$encoded&fields=files(id,name)&pageSize=1")
        val conn = openAuthorizedConnection(url, "GET", accessToken)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw DriveHttpException(conn.responseCode, "Error listando carpeta Drive (${conn.responseCode})")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val files = JSONObject(body).optJSONArray("files") ?: return null
            return if (files.length() > 0) files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() } else null
        } finally {
            conn.disconnect()
        }
    }

    private fun createLensFolder(accessToken: String): String {
        val url = URL("$DRIVE_FILES_URL?fields=id")
        val conn = openAuthorizedConnection(url, "POST", accessToken).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            val payload = JSONObject().apply {
                put("name", LENS_FOLDER_NAME)
                put("mimeType", FOLDER_MIME)
            }.toString()
            conn.outputStream.use { it.write(payload.toByteArray(StandardCharsets.UTF_8)) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw DriveHttpException(code, "No se pudo crear carpeta Lens en Drive ($code): $err")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body).getString("id")
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadMultipart(
        accessToken: String,
        urlString: String,
        method: String,
        metadataJson: String,
        pdfFile: File,
    ): String {
        val boundary = "lens_${UUID.randomUUID()}"
        val (headerBytes, footerBytes) = buildMultipartFraming(boundary, metadataJson)
        val totalLength = computeMultipartContentLength(headerBytes, pdfFile.length(), footerBytes)
        val url = URL(urlString)
        val conn = openAuthorizedConnection(url, method, accessToken).apply {
            readTimeout = UPLOAD_READ_TIMEOUT_MS
            doOutput = true
            setFixedLengthStreamingMode(totalLength)
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        try {
            conn.outputStream.use { out ->
                out.write(headerBytes)
                pdfFile.inputStream().use { input ->
                    input.copyTo(out, STREAM_BUFFER_BYTES)
                }
                out.write(footerBytes)
                out.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw DriveHttpException(code, "Error subiendo PDF a Drive ($code): $err")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body).getString("id")
        } finally {
            conn.disconnect()
        }
    }

    private fun openAuthorizedConnection(
        url: URL,
        method: String,
        accessToken: String,
    ): HttpURLConnection {
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
    }
}
