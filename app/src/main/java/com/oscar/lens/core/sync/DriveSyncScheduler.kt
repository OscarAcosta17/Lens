package com.oscar.lens.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class DriveSyncScheduler(private val context: Context) {

    fun enqueueDocumentUpload(
        documentId: String,
        wifiOnly: Boolean,
        requireBatteryNotLow: Boolean = true,
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(requireBatteryNotLow)
            .build()

        val request = OneTimeWorkRequestBuilder<DriveUploadWorker>()
            .setInputData(workDataOf(DriveUploadWorker.KEY_DOCUMENT_ID to documentId))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag("drive_sync_$documentId")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "drive_upload_$documentId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun enqueueAllPending(
        documentIds: List<String>,
        wifiOnly: Boolean,
        requireBatteryNotLow: Boolean = true,
    ) {
        documentIds.forEach { docId ->
            enqueueDocumentUpload(docId, wifiOnly, requireBatteryNotLow)
        }
    }
}
