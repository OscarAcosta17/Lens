package com.oscar.lens.data.local.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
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

    @Test
    fun migration1To2PreservesExistingDocumentsAndPages() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_1_2.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        dbFile.delete()

        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `folders` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `documents` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `folderId` TEXT, `captureMode` TEXT NOT NULL, `driveFileId` TEXT, `driveSyncStatus` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
            legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_folderId` ON `documents` (`folderId`)")
            legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_deletedAt` ON `documents` (`deletedAt`)")
            legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_updatedAt` ON `documents` (`updatedAt`)")
            legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `pages` (`id` TEXT NOT NULL, `documentId` TEXT NOT NULL, `pageIndex` INTEGER NOT NULL, `originalPath` TEXT NOT NULL, `renderedPath` TEXT NOT NULL, `thumbnailPath` TEXT NOT NULL, `quadJson` TEXT NOT NULL, `rotationDegrees` INTEGER NOT NULL, `filterType` TEXT NOT NULL, `brightness` REAL NOT NULL, `contrast` REAL NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_documentId_pageIndex` ON `pages` (`documentId`, `pageIndex`)")
            legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`id`))")
            legacyDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
            legacyDb.execSQL("CREATE TABLE IF NOT EXISTS `document_tag_cross_ref` (`documentId` TEXT NOT NULL, `tagId` TEXT NOT NULL, PRIMARY KEY(`documentId`, `tagId`), FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_document_tag_cross_ref_documentId` ON `document_tag_cross_ref` (`documentId`)")
            legacyDb.execSQL("CREATE INDEX IF NOT EXISTS `index_document_tag_cross_ref_tagId` ON `document_tag_cross_ref` (`tagId`)")
            legacyDb.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            legacyDb.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '7307b9410f88deb8d3d86517cd718f50')")

            legacyDb.execSQL("INSERT INTO documents (id, title, folderId, captureMode, driveFileId, driveSyncStatus, createdAt, updatedAt, deletedAt) VALUES ('leg1', 'Boleta Antigua', NULL, 'DOCUMENT', NULL, 'LOCAL_ONLY', 1000, 1000, NULL)")
            legacyDb.execSQL("INSERT INTO pages (id, documentId, pageIndex, originalPath, renderedPath, thumbnailPath, quadJson, rotationDegrees, filterType, brightness, contrast, updatedAt) VALUES ('leg_p1', 'leg1', 0, '/orig.jpg', '/rend.jpg', '/thumb.jpg', '{}', 0, 'MAGIC_COLOR', 0.0, 1.0, 1000)")
            legacyDb.version = 1
        } finally {
            legacyDb.close()
        }

        val migratedDb = Room.databaseBuilder(context, LensDatabase::class.java, dbName)
            .addMigrations(LensDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val migratedDao = migratedDb.lensDao()
            val doc = migratedDao.getDocumentById("leg1")
            assertThat(doc).isNotNull()
            assertThat(doc!!.document.title).isEqualTo("Boleta Antigua")
            assertThat(doc.pages).hasSize(1)
            assertThat(doc.pages.first().ocrText).isNull()

            migratedDao.updatePageOcr("leg_p1", "Texto migrado", "[]")
            assertThat(migratedDao.getPageById("leg_p1")?.ocrText).isEqualTo("Texto migrado")
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }
}
