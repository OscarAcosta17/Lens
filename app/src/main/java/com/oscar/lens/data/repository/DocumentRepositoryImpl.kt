package com.oscar.lens.data.repository

import com.oscar.lens.core.ocr.OcrEngine
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.data.local.db.DocumentEntity
import com.oscar.lens.data.local.db.DocumentTagCrossRef
import com.oscar.lens.data.local.db.DocumentWithRelations
import com.oscar.lens.data.local.db.FolderEntity
import com.oscar.lens.data.local.db.LensDao
import com.oscar.lens.data.local.db.OcrJsonCodec
import com.oscar.lens.data.local.db.PageEntity
import com.oscar.lens.data.local.db.RecipeJsonCodec
import com.oscar.lens.data.local.db.TagEntity
import com.oscar.lens.data.local.storage.ScanFileStorage
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentDetail
import com.oscar.lens.domain.model.DocumentSummary
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.FilterType
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.PageOcrData
import com.oscar.lens.domain.model.ScanPage
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.domain.model.Tag
import com.oscar.lens.domain.policy.TrashRetentionPolicy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class DocumentRepositoryImpl(
    private val dao: LensDao,
    private val storage: ScanFileStorage,
    private val filterEngine: ImageFilterEngine,
    private val ocrEngine: OcrEngine? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DocumentRepository {

    override fun observeActiveDocuments(): Flow<List<DocumentSummary>> {
        return dao.observeActiveDocuments().map { list -> list.map { it.toSummary() } }
    }

    override fun observeTrashedDocuments(): Flow<List<DocumentSummary>> {
        return dao.observeTrashedDocuments().map { list -> list.map { it.toSummary() } }
    }

    override fun observeDocumentDetail(documentId: String): Flow<DocumentDetail?> {
        return dao.observeDocumentById(documentId).map { it?.toDetail() }
    }

    override fun observeFolders(): Flow<List<Folder>> {
        return dao.observeFolders().map { list ->
            list.map { Folder(it.id, it.name, it.colorHex, it.createdAt) }
        }
    }

    override fun observeTags(): Flow<List<Tag>> {
        return dao.observeTags().map { list -> list.map { Tag(it.id, it.name) } }
    }

    override suspend fun getPage(pageId: String): ScanPage? = withContext(ioDispatcher) {
        dao.getPageById(pageId)?.toDomain()
    }

    override suspend fun getDocumentDetail(documentId: String): DocumentDetail? = withContext(ioDispatcher) {
        dao.getDocumentById(documentId)?.toDetail()
    }

    override suspend fun getDocumentsNeedingDriveSync(): List<String> = withContext(ioDispatcher) {
        dao.getDocumentsNeedingDriveSync()
    }

    override suspend fun updateDriveSyncStatus(
        documentId: String,
        status: DriveSyncStatus,
        driveFileId: String?,
    ) = withContext(ioDispatcher) {
        val current = dao.getDocumentById(documentId)?.document ?: return@withContext
        dao.updateDriveSyncStatus(
            documentId = documentId,
            status = status.name,
            driveFileId = driveFileId ?: current.driveFileId,
            updatedAt = current.updatedAt,
        )
    }

    override suspend fun createDocumentFromCaptures(
        title: String,
        folderId: String?,
        captureMode: CaptureMode,
        captures: List<StagedCapture>,
    ): String = withContext(ioDispatcher) {
        require(captures.isNotEmpty()) { "Debe haber al menos una captura para crear un documento" }
        val now = System.currentTimeMillis()
        val documentId = UUID.randomUUID().toString()
        val cleanTitle = title.trim().ifEmpty { "Documento" }

        val pages = captures.mapIndexed { index, capture ->
            materializePage(
                documentId = documentId,
                pageIndex = index,
                capture = capture,
                now = now,
            )
        }

        val docEntity = DocumentEntity(
            id = documentId,
            title = cleanTitle,
            folderId = folderId,
            captureMode = captureMode.name,
            driveFileId = null,
            driveSyncStatus = DriveSyncStatus.LOCAL_ONLY.name,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
        )

        dao.insertDocumentWithPages(docEntity, pages)
        captures.forEach { storage.deleteStagingFile(it.originalPath) }
        documentId
    }

    override suspend fun addPagesToDocument(
        documentId: String,
        captures: List<StagedCapture>,
    ) = withContext(ioDispatcher) {
        if (captures.isEmpty()) return@withContext
        val existingPages = dao.getPagesForDocument(documentId)
        val startIndex = (existingPages.maxOfOrNull { it.pageIndex } ?: -1) + 1
        val now = System.currentTimeMillis()

        val newPages = captures.mapIndexed { offset, capture ->
            materializePage(
                documentId = documentId,
                pageIndex = startIndex + offset,
                capture = capture,
                now = now,
            )
        }
        dao.insertPages(newPages)
        dao.touchDocument(documentId, now)
        captures.forEach { storage.deleteStagingFile(it.originalPath) }
    }

    override suspend fun updatePageRecipe(
        pageId: String,
        newRecipe: EditRecipe,
    ) = withContext(ioDispatcher) {
        val page = dao.getPageById(pageId) ?: return@withContext
        val now = System.currentTimeMillis()

        val renderedFile = File(page.renderedPath)
        val thumbFile = File(page.thumbnailPath)
        renderAndSaveOutputs(
            originalPath = page.originalPath,
            recipe = newRecipe,
            renderedFile = renderedFile,
            thumbFile = thumbFile,
        )
        val ocrData = extractOcrSafe(renderedFile.absolutePath)

        val updated = page.copy(
            quadJson = RecipeJsonCodec.encodeQuad(newRecipe.quad),
            rotationDegrees = newRecipe.normalizedRotation(),
            filterType = newRecipe.filterType.name,
            brightness = newRecipe.brightness.coerceIn(-1f, 1f),
            contrast = newRecipe.contrast.coerceIn(0.5f, 2.0f),
            updatedAt = now,
            ocrText = ocrData?.fullText?.ifBlank { null } ?: page.ocrText,
            ocrLinesJson = if (ocrData != null) OcrJsonCodec.encodeLines(ocrData.lines) else page.ocrLinesJson,
        )
        dao.updatePage(updated)
        dao.touchDocument(page.documentId, now)
    }

    override suspend fun updatePageOcr(
        pageId: String,
        ocrData: PageOcrData,
    ) = withContext(ioDispatcher) {
        dao.updatePageOcr(
            pageId = pageId,
            ocrText = ocrData.fullText.ifBlank { null },
            ocrLinesJson = OcrJsonCodec.encodeLines(ocrData.lines),
        )
    }

    override suspend fun reorderPages(
        documentId: String,
        orderedPageIds: List<String>,
    ) = withContext(ioDispatcher) {
        dao.reorderPages(documentId, orderedPageIds, System.currentTimeMillis())
    }

    override suspend fun deletePage(pageId: String) = withContext(ioDispatcher) {
        val page = dao.getPageById(pageId) ?: return@withContext
        val remaining = dao.getPagesForDocument(page.documentId).filterNot { it.id == pageId }
        val now = System.currentTimeMillis()
        if (remaining.isEmpty()) {
            dao.softDeleteDocument(page.documentId, now)
            return@withContext
        }
        dao.deletePageById(pageId)
        storage.deletePageFiles(page.documentId, page.id)
        dao.reorderPages(page.documentId, remaining.map { it.id }, now)
    }

    override suspend fun renameDocument(
        documentId: String,
        newTitle: String,
    ) = withContext(ioDispatcher) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            dao.renameDocument(documentId, trimmed, System.currentTimeMillis())
        }
    }

    override suspend fun moveDocumentToFolder(
        documentId: String,
        folderId: String?,
    ) = withContext(ioDispatcher) {
        dao.moveDocumentToFolder(documentId, folderId, System.currentTimeMillis())
    }

    override suspend fun setDocumentTags(
        documentId: String,
        tagNames: List<String>,
    ) = withContext(ioDispatcher) {
        val normalized = tagNames.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        val tagIds = normalized.map { name ->
            val existing = dao.findTagByName(name)
            if (existing != null) {
                existing.id
            } else {
                val created = TagEntity(id = UUID.randomUUID().toString(), name = name)
                dao.insertTag(created)
                created.id
            }
        }
        dao.clearTagsForDocument(documentId)
        if (tagIds.isNotEmpty()) {
            dao.insertDocumentTagRefs(tagIds.map { DocumentTagCrossRef(documentId, it) })
        }
        dao.touchDocument(documentId, System.currentTimeMillis())
    }

    override suspend fun createFolder(name: String, colorHex: String): Folder = withContext(ioDispatcher) {
        val cleanName = name.trim().ifEmpty { "Carpeta" }
        val entity = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            colorHex = colorHex,
            createdAt = System.currentTimeMillis(),
        )
        dao.insertFolder(entity)
        Folder(entity.id, entity.name, entity.colorHex, entity.createdAt)
    }

    override suspend fun deleteFolder(folderId: String) = withContext(ioDispatcher) {
        dao.deleteFolderById(folderId)
    }

    override suspend fun moveToTrash(documentId: String) = withContext(ioDispatcher) {
        dao.softDeleteDocument(documentId, System.currentTimeMillis())
    }

    override suspend fun restoreFromTrash(documentId: String) = withContext(ioDispatcher) {
        dao.restoreDocument(documentId, System.currentTimeMillis())
    }

    override suspend fun deletePermanently(documentId: String) = withContext(ioDispatcher) {
        dao.deleteDocumentPermanently(documentId)
        storage.deleteDocumentFiles(documentId)
    }

    override suspend fun emptyTrash() = withContext(ioDispatcher) {
        val ids = dao.getAllTrashedDocumentIds()
        ids.forEach { id ->
            dao.deleteDocumentPermanently(id)
            storage.deleteDocumentFiles(id)
        }
    }

    override suspend fun purgeExpiredTrash(nowMillis: Long) = withContext(ioDispatcher) {
        val cutoff = TrashRetentionPolicy.cutoffTimestamp(nowMillis)
        val expiredIds = dao.getExpiredTrashedDocumentIds(cutoff)
        expiredIds.forEach { id ->
            dao.deleteDocumentPermanently(id)
            storage.deleteDocumentFiles(id)
        }
    }

    private suspend fun materializePage(
        documentId: String,
        pageIndex: Int,
        capture: StagedCapture,
        now: Long,
    ): PageEntity {
        val pageId = UUID.randomUUID().toString()
        val originalDest = storage.getOriginalFile(documentId, pageId)
        val renderedDest = storage.getRenderedFile(documentId, pageId)
        val thumbDest = storage.getThumbnailFile(documentId, pageId)

        storage.copyFileAtomic(File(capture.originalPath), originalDest)
        renderAndSaveOutputs(
            originalPath = originalDest.absolutePath,
            recipe = capture.recipe,
            renderedFile = renderedDest,
            thumbFile = thumbDest,
        )
        val ocrData = extractOcrSafe(renderedDest.absolutePath)

        return PageEntity(
            id = pageId,
            documentId = documentId,
            pageIndex = pageIndex,
            originalPath = originalDest.absolutePath,
            renderedPath = renderedDest.absolutePath,
            thumbnailPath = thumbDest.absolutePath,
            quadJson = RecipeJsonCodec.encodeQuad(capture.recipe.quad),
            rotationDegrees = capture.recipe.normalizedRotation(),
            filterType = capture.recipe.filterType.name,
            brightness = capture.recipe.brightness.coerceIn(-1f, 1f),
            contrast = capture.recipe.contrast.coerceIn(0.5f, 2.0f),
            updatedAt = now,
            ocrText = ocrData?.fullText?.ifBlank { null },
            ocrLinesJson = ocrData?.let { OcrJsonCodec.encodeLines(it.lines) },
        )
    }

    private suspend fun extractOcrSafe(renderedPath: String): PageOcrData? {
        val engine = ocrEngine ?: return null
        return runCatching { engine.recognizeFile(renderedPath) }.getOrNull()
    }

    private fun renderAndSaveOutputs(
        originalPath: String,
        recipe: EditRecipe,
        renderedFile: File,
        thumbFile: File,
    ) {
        val rendered = filterEngine.renderPage(
            originalPath = originalPath,
            recipe = recipe,
            maxLongEdge = ImageFilterEngine.FINAL_MAX_EDGE,
        )
        try {
            storage.saveBitmapAtomic(renderedFile, rendered, quality = 95)
            val thumb = filterEngine.createThumbnail(rendered, ImageFilterEngine.THUMB_MAX_EDGE)
            try {
                storage.saveBitmapAtomic(thumbFile, thumb, quality = 85)
            } finally {
                if (!thumb.isRecycled) thumb.recycle()
            }
        } finally {
            if (!rendered.isRecycled) rendered.recycle()
        }
    }

    private fun DocumentWithRelations.toSummary(): DocumentSummary {
        val sortedPages = pages.sortedBy { it.pageIndex }
        return DocumentSummary(
            id = document.id,
            title = document.title,
            folderId = document.folderId,
            folderName = folder?.name,
            captureMode = runCatching { CaptureMode.valueOf(document.captureMode) }.getOrDefault(CaptureMode.DOCUMENT),
            driveSyncStatus = runCatching { DriveSyncStatus.valueOf(document.driveSyncStatus) }.getOrDefault(DriveSyncStatus.LOCAL_ONLY),
            pageCount = sortedPages.size,
            coverThumbnailPath = sortedPages.firstOrNull()?.thumbnailPath,
            tags = tags.map { Tag(it.id, it.name) },
            createdAt = document.createdAt,
            updatedAt = document.updatedAt,
            deletedAt = document.deletedAt,
            ocrSearchableText = sortedPages.mapNotNull { it.ocrText }
                .filter { it.isNotBlank() }
                .joinToString("\n"),
        )
    }

    private fun DocumentWithRelations.toDetail(): DocumentDetail {
        val sortedPages = pages.sortedBy { it.pageIndex }.map { it.toDomain() }
        return DocumentDetail(
            id = document.id,
            title = document.title,
            folderId = document.folderId,
            captureMode = runCatching { CaptureMode.valueOf(document.captureMode) }.getOrDefault(CaptureMode.DOCUMENT),
            driveSyncStatus = runCatching { DriveSyncStatus.valueOf(document.driveSyncStatus) }.getOrDefault(DriveSyncStatus.LOCAL_ONLY),
            driveFileId = document.driveFileId,
            pages = sortedPages,
            tags = tags.map { Tag(it.id, it.name) },
            createdAt = document.createdAt,
            updatedAt = document.updatedAt,
            deletedAt = document.deletedAt,
        )
    }

    private fun PageEntity.toDomain(): ScanPage {
        return ScanPage(
            id = id,
            documentId = documentId,
            pageIndex = pageIndex,
            originalPath = originalPath,
            renderedPath = renderedPath,
            thumbnailPath = thumbnailPath,
            recipe = EditRecipe(
                quad = RecipeJsonCodec.decodeQuad(quadJson),
                rotationDegrees = rotationDegrees,
                filterType = runCatching { FilterType.valueOf(filterType) }.getOrDefault(FilterType.MAGIC_COLOR),
                brightness = brightness,
                contrast = contrast,
            ),
            updatedAt = updatedAt,
            ocrText = ocrText,
            ocrLines = OcrJsonCodec.decodeLines(ocrLinesJson),
        )
    }
}
