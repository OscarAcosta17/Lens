package com.oscar.lens.core.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.oscar.lens.LensApplication
import com.oscar.lens.core.export.DocumentExporter
import com.oscar.lens.domain.model.DriveSyncStatus
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.IOException

class DriveUploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_DOCUMENT_ID = "document_id"
        const val MAX_RETRY_ATTEMPTS = 4
    }

    override suspend fun doWork(): Result {
        val documentId = inputData.getString(KEY_DOCUMENT_ID) ?: return Result.failure()
        val app = applicationContext as? LensApplication ?: return Result.failure()
        val container = app.container
        val repository = container.documentRepository

        val detail = repository.getDocumentDetail(documentId) ?: return Result.failure()
        if (detail.deletedAt != null || detail.pages.isEmpty()) {
            return Result.success()
        }

        repository.updateDriveSyncStatus(documentId, DriveSyncStatus.SYNCING)

        val accessToken = DriveAuthManager.getSilentAccessToken(applicationContext)
        if (accessToken.isNullOrBlank()) {
            repository.updateDriveSyncStatus(documentId, DriveSyncStatus.FAILED)
            return Result.failure()
        }

        val tempPdf = File(applicationContext.cacheDir, "exports/drive_${documentId}.pdf")
        return try {
            container.documentExporter.exportPdfToFile(detail, tempPdf)
            val settings = container.preferences.settings.first()
            val restClient = DriveRestClient()
            val folderId = restClient.ensureLensFolder(accessToken, settings.driveFolderId)
            if (folderId != settings.driveFolderId) {
                container.preferences.setDriveFolderId(folderId)
            }
            val safeName = DocumentExporter.sanitizeFilename(detail.title)
            val remoteId = restClient.uploadOrUpdatePdf(
                accessToken = accessToken,
                folderId = folderId,
                existingFileId = detail.driveFileId,
                fileName = safeName,
                pdfFile = tempPdf,
            )
            repository.updateDriveSyncStatus(documentId, DriveSyncStatus.SYNCED, remoteId)
            Result.success()
        } catch (e: DriveHttpException) {
            if (e.statusCode in 500..599 || e.statusCode == 429) {
                if (runAttemptCount >= MAX_RETRY_ATTEMPTS) {
                    repository.updateDriveSyncStatus(documentId, DriveSyncStatus.FAILED)
                    Result.failure()
                } else {
                    repository.updateDriveSyncStatus(documentId, DriveSyncStatus.PENDING)
                    Result.retry()
                }
            } else {
                repository.updateDriveSyncStatus(documentId, DriveSyncStatus.FAILED)
                Result.failure()
            }
        } catch (_: IOException) {
            if (runAttemptCount >= MAX_RETRY_ATTEMPTS) {
                repository.updateDriveSyncStatus(documentId, DriveSyncStatus.FAILED)
                Result.failure()
            } else {
                repository.updateDriveSyncStatus(documentId, DriveSyncStatus.PENDING)
                Result.retry()
            }
        } catch (_: Exception) {
            repository.updateDriveSyncStatus(documentId, DriveSyncStatus.FAILED)
            Result.failure()
        } finally {
            tempPdf.delete()
        }
    }
}
