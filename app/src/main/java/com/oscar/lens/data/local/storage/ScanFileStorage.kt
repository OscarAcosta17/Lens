package com.oscar.lens.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID

interface StagingStorage {
    fun createStagingFile(extension: String = "jpg"): File
    fun copyFileAtomic(sourceFile: File, targetFile: File)
    fun copyStreamAtomic(input: InputStream, targetFile: File)
    fun deleteStagingFile(path: String)
}

class ScanFileStorage(context: Context) : StagingStorage {

    private val rootDir = File(context.filesDir, "scans").apply { mkdirs() }
    private val stagingDir = File(context.filesDir, "staging").apply { mkdirs() }

    override fun createStagingFile(extension: String): File {
        stagingDir.mkdirs()
        return File(stagingDir, "${UUID.randomUUID()}.$extension")
    }

    fun getOriginalFile(documentId: String, pageId: String): File {
        return pageDir(documentId, pageId).let { File(it, "original.jpg") }
    }

    fun getRenderedFile(documentId: String, pageId: String): File {
        return pageDir(documentId, pageId).let { File(it, "rendered.jpg") }
    }

    fun getThumbnailFile(documentId: String, pageId: String): File {
        return pageDir(documentId, pageId).let { File(it, "thumb.jpg") }
    }

    fun saveBitmapAtomic(targetFile: File, bitmap: Bitmap, quality: Int = 90) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tempFile).use { out ->
                val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (!compressed) {
                    throw IOException("No se pudo comprimir bitmap en ${targetFile.name}")
                }
                out.flush()
            }
            if (targetFile.exists() && !targetFile.delete()) {
                throw IOException("No se pudo reemplazar ${targetFile.absolutePath}")
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    override fun copyFileAtomic(sourceFile: File, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            sourceFile.inputStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            if (targetFile.exists() && !targetFile.delete()) {
                throw IOException("No se pudo reemplazar ${targetFile.absolutePath}")
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    override fun copyStreamAtomic(input: InputStream, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
                output.flush()
            }
            if (targetFile.exists() && !targetFile.delete()) {
                throw IOException("No se pudo reemplazar ${targetFile.absolutePath}")
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    fun deletePageFiles(documentId: String, pageId: String) {
        pageDir(documentId, pageId).deleteRecursively()
    }

    fun deleteDocumentFiles(documentId: String) {
        File(rootDir, documentId).deleteRecursively()
    }

    override fun deleteStagingFile(path: String) {
        val file = File(path)
        if (file.parentFile?.canonicalPath == stagingDir.canonicalPath) {
            file.delete()
        }
    }

    fun clearStaging() {
        stagingDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun pageDir(documentId: String, pageId: String): File {
        return File(File(File(rootDir, documentId), "pages"), pageId).apply { mkdirs() }
    }
}
