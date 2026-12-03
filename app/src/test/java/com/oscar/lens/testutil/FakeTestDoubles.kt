package com.oscar.lens.testutil

import com.oscar.lens.core.vision.DocumentDetector
import com.oscar.lens.data.local.storage.StagingStorage
import com.oscar.lens.data.repository.DocumentRepository
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentDetail
import com.oscar.lens.domain.model.DocumentSummary
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.PageOcrData
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.domain.model.ScanPage
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.domain.model.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.InputStream
import java.util.UUID

class FakeDocumentRepository : DocumentRepository {

    private val docsFlow = MutableStateFlow<List<DocumentDetail>>(emptyList())
    private val foldersFlow = MutableStateFlow<List<Folder>>(emptyList())
    private val tagsFlow = MutableStateFlow<List<Tag>>(emptyList())

    fun seedDocuments(docs: List<DocumentDetail>) {
        docsFlow.value = docs
    }

    fun seedFolders(folders: List<Folder>) {
        foldersFlow.value = folders
    }

    override fun observeActiveDocuments(): Flow<List<DocumentSummary>> {
        return docsFlow.map { list ->
            list.filter { it.deletedAt == null }.map { it.toSummary() }
        }
    }

    override fun observeTrashedDocuments(): Flow<List<DocumentSummary>> {
        return docsFlow.map { list ->
            list.filter { it.deletedAt != null }.map { it.toSummary() }
        }
    }

    override fun observeDocumentDetail(documentId: String): Flow<DocumentDetail?> {
        return docsFlow.map { list -> list.firstOrNull { it.id == documentId } }
    }

    override fun observeFolders(): Flow<List<Folder>> = foldersFlow
    override fun observeTags(): Flow<List<Tag>> = tagsFlow

    override suspend fun getPage(pageId: String): ScanPage? {
        return docsFlow.value.flatMap { it.pages }.firstOrNull { it.id == pageId }
    }

    override suspend fun getDocumentDetail(documentId: String): DocumentDetail? {
        return docsFlow.value.firstOrNull { it.id == documentId }
    }

    override suspend fun getDocumentsNeedingDriveSync(): List<String> {
        return docsFlow.value
            .filter { it.deletedAt == null && it.driveSyncStatus != DriveSyncStatus.SYNCED }
            .map { it.id }
    }

    override suspend fun updateDriveSyncStatus(
        documentId: String,
        status: DriveSyncStatus,
        driveFileId: String?,
    ) {
        docsFlow.value = docsFlow.value.map {
            if (it.id == documentId) {
                it.copy(driveSyncStatus = status, driveFileId = driveFileId ?: it.driveFileId)
            } else {
                it
            }
        }
    }

    override suspend fun createDocumentFromCaptures(
        title: String,
        folderId: String?,
        captureMode: CaptureMode,
        captures: List<StagedCapture>,
    ): String {
        val docId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val pages = captures.mapIndexed { idx, cap ->
            ScanPage(
                id = UUID.randomUUID().toString(),
                documentId = docId,
                pageIndex = idx,
                originalPath = cap.originalPath,
                renderedPath = cap.originalPath,
                thumbnailPath = cap.originalPath,
                recipe = cap.recipe,
                updatedAt = now,
            )
        }
        val detail = DocumentDetail(
            id = docId,
            title = title.ifBlank { "Documento" },
            folderId = folderId,
            captureMode = captureMode,
            driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
            driveFileId = null,
            pages = pages,
            tags = emptyList(),
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
        )
        docsFlow.value = listOf(detail) + docsFlow.value
        return docId
    }

    override suspend fun addPagesToDocument(documentId: String, captures: List<StagedCapture>) {
        val now = System.currentTimeMillis()
        docsFlow.value = docsFlow.value.map { doc ->
            if (doc.id != documentId) return@map doc
            val start = doc.pages.size
            val added = captures.mapIndexed { idx, cap ->
                ScanPage(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = start + idx,
                    originalPath = cap.originalPath,
                    renderedPath = cap.originalPath,
                    thumbnailPath = cap.originalPath,
                    recipe = cap.recipe,
                    updatedAt = now,
                )
            }
            doc.copy(pages = doc.pages + added, updatedAt = now)
        }
    }

    override suspend fun updatePageRecipe(pageId: String, newRecipe: EditRecipe) {
        val now = System.currentTimeMillis()
        docsFlow.value = docsFlow.value.map { doc ->
            if (doc.pages.none { it.id == pageId }) return@map doc
            doc.copy(
                pages = doc.pages.map { p ->
                    if (p.id == pageId) p.copy(recipe = newRecipe, updatedAt = now) else p
                },
                updatedAt = now,
            )
        }
    }

    override suspend fun updatePageOcr(pageId: String, ocrData: PageOcrData) {
        docsFlow.value = docsFlow.value.map { doc ->
            if (doc.pages.none { it.id == pageId }) return@map doc
            doc.copy(
                pages = doc.pages.map { p ->
                    if (p.id == pageId) {
                        p.copy(ocrText = ocrData.fullText.ifBlank { null }, ocrLines = ocrData.lines)
                    } else {
                        p
                    }
                },
            )
        }
    }

    override suspend fun reorderPages(documentId: String, orderedPageIds: List<String>) {
        docsFlow.value = docsFlow.value.map { doc ->
            if (doc.id != documentId) return@map doc
            val byId = doc.pages.associateBy { it.id }
            val reordered = orderedPageIds.mapIndexedNotNull { idx, id ->
                byId[id]?.copy(pageIndex = idx)
            }
            doc.copy(pages = reordered)
        }
    }

    override suspend fun deletePage(pageId: String) {
        docsFlow.value = docsFlow.value.map { doc ->
            doc.copy(pages = doc.pages.filterNot { it.id == pageId })
        }
    }

    override suspend fun renameDocument(documentId: String, newTitle: String) {
        docsFlow.value = docsFlow.value.map {
            if (it.id == documentId) it.copy(title = newTitle) else it
        }
    }

    override suspend fun moveDocumentToFolder(documentId: String, folderId: String?) {
        docsFlow.value = docsFlow.value.map {
            if (it.id == documentId) it.copy(folderId = folderId) else it
        }
    }

    override suspend fun setDocumentTags(documentId: String, tagNames: List<String>) {
        val tags = tagNames.map { Tag(UUID.randomUUID().toString(), it) }
        docsFlow.value = docsFlow.value.map {
            if (it.id == documentId) it.copy(tags = tags) else it
        }
    }

    override suspend fun createFolder(name: String, colorHex: String): Folder {
        val folder = Folder(UUID.randomUUID().toString(), name, colorHex, System.currentTimeMillis())
        foldersFlow.value = foldersFlow.value + folder
        return folder
    }

    override suspend fun deleteFolder(folderId: String) {
        foldersFlow.value = foldersFlow.value.filterNot { it.id == folderId }
        docsFlow.value = docsFlow.value.map {
            if (it.folderId == folderId) it.copy(folderId = null) else it
        }
    }

    override suspend fun moveToTrash(documentId: String) {
        val now = System.currentTimeMillis()
        docsFlow.value = docsFlow.value.map {
            if (it.id == documentId) it.copy(deletedAt = now) else it
        }
    }

    override suspend fun restoreFromTrash(documentId: String) {
        docsFlow.value = docsFlow.value.map {
            if (it.id == documentId) it.copy(deletedAt = null) else it
        }
    }

    override suspend fun deletePermanently(documentId: String) {
        docsFlow.value = docsFlow.value.filterNot { it.id == documentId }
    }

    override suspend fun emptyTrash() {
        docsFlow.value = docsFlow.value.filter { it.deletedAt == null }
    }

    override suspend fun purgeExpiredTrash(nowMillis: Long) = Unit

    private fun DocumentDetail.toSummary(): DocumentSummary {
        val folderName = foldersFlow.value.firstOrNull { it.id == folderId }?.name
        return DocumentSummary(
            id = id,
            title = title,
            folderId = folderId,
            folderName = folderName,
            captureMode = captureMode,
            driveSyncStatus = driveSyncStatus,
            pageCount = pages.size,
            coverThumbnailPath = pages.firstOrNull()?.thumbnailPath,
            tags = tags,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            ocrSearchableText = pages.mapNotNull { it.ocrText }
                .filter { it.isNotBlank() }
                .joinToString("\n"),
        )
    }
}

class FakeStagingStorage : StagingStorage {
    override fun createStagingFile(extension: String): File = File.createTempFile("lens_test_", ".$extension")
    override fun copyFileAtomic(sourceFile: File, targetFile: File) = Unit
    override fun copyStreamAtomic(input: InputStream, targetFile: File) = Unit
    override fun deleteStagingFile(path: String) = Unit
}

class FakeDocumentDetector(private val result: QuadPoints? = null) : DocumentDetector {
    override fun detect(bitmap: android.graphics.Bitmap): QuadPoints? = result
}
