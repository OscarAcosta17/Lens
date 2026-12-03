package com.oscar.lens.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LensDao {

    @Transaction
    @Query("SELECT * FROM documents WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    fun observeActiveDocuments(): Flow<List<DocumentWithRelations>>

    @Transaction
    @Query("SELECT * FROM documents WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashedDocuments(): Flow<List<DocumentWithRelations>>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :documentId")
    fun observeDocumentById(documentId: String): Flow<DocumentWithRelations?>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :documentId")
    suspend fun getDocumentById(documentId: String): DocumentWithRelations?

    @Query("SELECT * FROM pages WHERE id = :pageId")
    suspend fun getPageById(pageId: String): PageEntity?

    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY pageIndex ASC")
    suspend fun getPagesForDocument(documentId: String): List<PageEntity>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<PageEntity>)

    @Update
    suspend fun updatePage(page: PageEntity)

    @Transaction
    suspend fun insertDocumentWithPages(document: DocumentEntity, pages: List<PageEntity>) {
        insertDocument(document)
        if (pages.isNotEmpty()) {
            insertPages(pages)
        }
    }

    @Query("UPDATE documents SET title = :title, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun renameDocument(documentId: String, title: String, updatedAt: Long)

    @Query("UPDATE documents SET folderId = :folderId, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun moveDocumentToFolder(documentId: String, folderId: String?, updatedAt: Long)

    @Query("UPDATE documents SET updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun touchDocument(documentId: String, updatedAt: Long)

    @Query(
        "UPDATE documents SET driveSyncStatus = :status, driveFileId = :driveFileId, updatedAt = :updatedAt WHERE id = :documentId",
    )
    suspend fun updateDriveSyncStatus(
        documentId: String,
        status: String,
        driveFileId: String?,
        updatedAt: Long,
    )

    @Query(
        "SELECT id FROM documents WHERE deletedAt IS NULL AND driveSyncStatus IN ('LOCAL_ONLY', 'PENDING', 'FAILED')",
    )
    suspend fun getDocumentsNeedingDriveSync(): List<String>

    @Query("UPDATE documents SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :documentId")
    suspend fun softDeleteDocument(documentId: String, deletedAt: Long)

    @Query("UPDATE documents SET deletedAt = NULL, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun restoreDocument(documentId: String, updatedAt: Long)

    @Query("DELETE FROM documents WHERE id = :documentId")
    suspend fun deleteDocumentPermanently(documentId: String)

    @Query("SELECT id FROM documents WHERE deletedAt IS NOT NULL")
    suspend fun getAllTrashedDocumentIds(): List<String>

    @Query("SELECT id FROM documents WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoffMillis")
    suspend fun getExpiredTrashedDocumentIds(cutoffMillis: Long): List<String>

    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deletePageById(pageId: String)

    @Query("UPDATE pages SET pageIndex = :newIndex, updatedAt = :updatedAt WHERE id = :pageId")
    suspend fun updatePageIndex(pageId: String, newIndex: Int, updatedAt: Long)

    @Query("UPDATE pages SET ocrText = :ocrText, ocrLinesJson = :ocrLinesJson WHERE id = :pageId")
    suspend fun updatePageOcr(pageId: String, ocrText: String?, ocrLinesJson: String?)

    @Transaction
    suspend fun reorderPages(documentId: String, orderedPageIds: List<String>, updatedAt: Long) {
        orderedPageIds.forEachIndexed { index, pageId ->
            updatePageIndex(pageId, index, updatedAt)
        }
        touchDocument(documentId, updatedAt)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity)

    @Query("SELECT * FROM tags WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findTagByName(name: String): TagEntity?

    @Query("DELETE FROM document_tag_cross_ref WHERE documentId = :documentId")
    suspend fun clearTagsForDocument(documentId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocumentTagRefs(refs: List<DocumentTagCrossRef>)
}
