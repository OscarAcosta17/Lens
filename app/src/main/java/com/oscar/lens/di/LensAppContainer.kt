package com.oscar.lens.di

import android.content.Context
import com.oscar.lens.core.export.DocumentExporter
import com.oscar.lens.core.ocr.MlKitOcrEngine
import com.oscar.lens.core.ocr.OcrEngine
import com.oscar.lens.core.sync.DriveSyncScheduler
import com.oscar.lens.core.vision.DocumentDetector
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.core.vision.OpenCvDocumentDetector
import com.oscar.lens.data.config.UiConfigRepository
import com.oscar.lens.data.local.db.LensDatabase
import com.oscar.lens.data.local.storage.ScanFileStorage
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.data.repository.DocumentRepository
import com.oscar.lens.data.repository.DocumentRepositoryImpl
import com.oscar.lens.ui.ScanBatchStore

class LensAppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: LensDatabase by lazy { LensDatabase.create(appContext) }
    val storage: ScanFileStorage by lazy { ScanFileStorage(appContext) }
    val documentDetector: DocumentDetector by lazy { OpenCvDocumentDetector() }
    val imageFilterEngine: ImageFilterEngine by lazy { ImageFilterEngine() }
    val ocrEngine: OcrEngine by lazy { MlKitOcrEngine() }
    val batchStore: ScanBatchStore by lazy { ScanBatchStore() }
    val preferences: LensPreferences by lazy { LensPreferences(appContext) }
    val uiConfigRepository: UiConfigRepository by lazy { UiConfigRepository(preferences) }
    val documentExporter: DocumentExporter by lazy { DocumentExporter(appContext) }
    val driveSyncScheduler: DriveSyncScheduler by lazy { DriveSyncScheduler(appContext) }

    val documentRepository: DocumentRepository by lazy {
        DocumentRepositoryImpl(
            dao = database.lensDao(),
            storage = storage,
            filterEngine = imageFilterEngine,
            ocrEngine = ocrEngine,
        )
    }
}
