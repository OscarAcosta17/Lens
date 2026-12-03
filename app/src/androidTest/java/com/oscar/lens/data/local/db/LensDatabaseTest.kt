package com.oscar.lens.data.local.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.policy.TrashRetentionPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LensDatabaseTest {

    private lateinit var db: LensDatabase
    private lateinit var dao: LensDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LensDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.lensDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertReorderTagsAndTrashCascadeWorkProperly() = runTest {
        val folder = FolderEntity("f1", "Estudios", "#1A73E8", 100L)
        dao.insertFolder(folder)

        val doc = DocumentEntity(
            id = "d1",
            title = "Guía Cálculo",
            folderId = "f1",
            captureMode = "DOCUMENT",
            driveFileId = null,
            driveSyncStatus = "LOCAL_ONLY",
            createdAt = 100L,
            updatedAt = 100L,
            deletedAt = null,
        )
        val p1 = PageEntity("p1", "d1", 0, "o1", "r1", "t1", "{}", 0, "MAGIC_COLOR", 0f, 1f, 100L)
        val p2 = PageEntity("p2", "d1", 1, "o2", "r2", "t2", "{}", 0, "BW_CRISP", 0f, 1f, 100L)

        dao.insertDocumentWithPages(doc, listOf(p1, p2))
        dao.insertTag(TagEntity("tag1", "matematica"))
        dao.insertDocumentTagRefs(listOf(DocumentTagCrossRef("d1", "tag1")))

        val loaded = dao.getDocumentById("d1")!!
        assertThat(loaded.folder?.name).isEqualTo("Estudios")
        assertThat(loaded.pages).hasSize(2)
        assertThat(loaded.tags.map { it.name }).containsExactly("matematica")

        dao.updatePageOcr("p1", "Texto prueba", "[]")
        val updatedPage = dao.getPageById("p1")!!
        assertThat(updatedPage.ocrText).isEqualTo("Texto prueba")
        assertThat(updatedPage.ocrLinesJson).isEqualTo("[]")

        dao.reorderPages("d1", listOf("p2", "p1"), 200L)
        val reordered = dao.getPagesForDocument("d1")
        assertThat(reordered.map { it.id }).containsExactly("p2", "p1").inOrder()

        // Deleting folder sets folderId to NULL without deleting document
        dao.deleteFolderById("f1")
        val afterFolderDelete = dao.getDocumentById("d1")!!
        assertThat(afterFolderDelete.document.folderId).isNull()

        // Soft delete & expired query
        val oldDeletedAt = 1_000L
        dao.softDeleteDocument("d1", oldDeletedAt)
        assertThat(dao.observeActiveDocuments().first()).isEmpty()
        assertThat(dao.observeTrashedDocuments().first()).hasSize(1)

        val cutoff = TrashRetentionPolicy.cutoffTimestamp(oldDeletedAt + TrashRetentionPolicy.TRASH_RETENTION_MILLIS)
        assertThat(dao.getExpiredTrashedDocumentIds(cutoff)).containsExactly("d1")

        // Permanent delete cascades to pages
        dao.deleteDocumentPermanently("d1")
        assertThat(dao.getPagesForDocument("d1")).isEmpty()
    }
}
