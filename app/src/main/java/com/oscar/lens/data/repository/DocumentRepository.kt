package com.oscar.lens.data.repository

import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentDetail
import com.oscar.lens.domain.model.DocumentSummary
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.PageOcrData
import com.oscar.lens.domain.model.ScanPage
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.domain.model.Tag
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun observeActiveDocuments(): Flow<List<DocumentSummary>>
    fun observeTrashedDocuments(): Flow<List<DocumentSummary>>
    fun observeDocumentDetail(documentId: String): Flow<DocumentDetail?>
    fun observeFolders(): Flow<List<Folder>>
    fun observeTags(): Flow<List<Tag>>

    suspend fun getPage(pageId: String): ScanPage?
    suspend fun getDocumentDetail(documentId: String): DocumentDetail?
    suspend fun getDocumentsNeedingDriveSync(): List<String>
    suspend fun updateDriveSyncStatus(
        documentId: String,
        status: DriveSyncStatus,
        driveFileId: String? = null,
    )

    suspend fun createDocumentFromCaptures(
        title: String,
        folderId: String?,
        captureMode: CaptureMode,
        captures: List<StagedCapture>,
    ): String

    suspend fun addPagesToDocument(
        documentId: String,
        captures: List<StagedCapture>,
    )

    suspend fun updatePageRecipe(pageId: String, newRecipe: EditRecipe)
    suspend fun updatePageOcr(pageId: String, ocrData: PageOcrData)
    suspend fun reorderPages(documentId: String, orderedPageIds: List<String>)
    suspend fun deletePage(pageId: String)

    suspend fun renameDocument(documentId: String, newTitle: String)
    suspend fun moveDocumentToFolder(documentId: String, folderId: String?)
    suspend fun setDocumentTags(documentId: String, tagNames: List<String>)

    suspend fun createFolder(name: String, colorHex: String): Folder
    suspend fun deleteFolder(folderId: String)

    suspend fun moveToTrash(documentId: String)
    suspend fun restoreFromTrash(documentId: String)
    suspend fun deletePermanently(documentId: String)
    suspend fun emptyTrash()
    suspend fun purgeExpiredTrash(nowMillis: Long = System.currentTimeMillis())
}
