package com.oscar.lens.ui.library

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentDetail
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.LibrarySortOrder
import com.oscar.lens.domain.model.LibraryViewMode
import com.oscar.lens.domain.model.PageOcrData
import com.oscar.lens.domain.model.ScanPage
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.Tag
import com.oscar.lens.testutil.FakeDocumentDetector
import com.oscar.lens.testutil.FakeDocumentRepository
import com.oscar.lens.testutil.FakeStagingStorage
import com.oscar.lens.ui.ScanBatchStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: FakeDocumentRepository
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeDocumentRepository()
        val folder = Folder("f1", "Universidad", "#1A73E8", 100L)
        repository.seedFolders(listOf(folder))
        repository.seedDocuments(
            listOf(
                DocumentDetail(
                    id = "d1",
                    title = "Apuntes Física",
                    folderId = "f1",
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = emptyList(),
                    tags = listOf(Tag("t1", "parcial")),
                    createdAt = 100L,
                    updatedAt = 200L,
                    deletedAt = null,
                ),
                DocumentDetail(
                    id = "d2",
                    title = "Boleta Internet",
                    folderId = null,
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = emptyList(),
                    tags = listOf(Tag("t2", "hogar")),
                    createdAt = 150L,
                    updatedAt = 250L,
                    deletedAt = null,
                ),
            ),
        )
        viewModel = LibraryViewModel(
            repository = repository,
            storage = FakeStagingStorage(),
            detector = FakeDocumentDetector(),
            batchStore = ScanBatchStore(),
            defaultDispatcher = testDispatcher,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `search filters by title and tag`() = runTest {
        val job = launch(testDispatcher) { viewModel.uiState.collect() }

        viewModel.setSearchQuery("parcial")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d1")

        viewModel.setSearchQuery("boleta")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d2")

        viewModel.setSearchQuery("")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d1", "d2")
        job.cancel()
    }

    @Test
    fun `folder selection and trash restore work end to end`() = runTest {
        val job = launch(testDispatcher) { viewModel.uiState.collect() }

        viewModel.selectFolder("f1")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d1")

        viewModel.selectFolder(null)
        viewModel.moveToTrash("d1")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d2")
        assertThat(viewModel.uiState.value.trashedCount).isEqualTo(1)

        viewModel.restoreFromTrash("d1")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d1", "d2")
        assertThat(viewModel.uiState.value.trashedCount).isEqualTo(0)
        job.cancel()
    }

    @Test
    fun `multi-select allows bulk move and bulk trash`() = runTest {
        val job = launch(testDispatcher) { viewModel.uiState.collect() }

        viewModel.startSelection("d1")
        assertThat(viewModel.uiState.value.isSelectionMode).isTrue()
        assertThat(viewModel.uiState.value.selectedDocumentIds).containsExactly("d1")

        viewModel.toggleDocumentSelection("d2")
        assertThat(viewModel.uiState.value.selectedDocumentIds).containsExactly("d1", "d2")

        viewModel.moveSelectedToFolder("f1")
        assertThat(viewModel.uiState.value.isSelectionMode).isFalse()
        assertThat(viewModel.uiState.value.documents.all { it.folderId == "f1" }).isTrue()

        viewModel.selectAllVisible()
        assertThat(viewModel.uiState.value.selectedDocumentIds).containsExactly("d1", "d2")

        viewModel.moveSelectedToTrash()
        assertThat(viewModel.uiState.value.documents).isEmpty()
        assertThat(viewModel.uiState.value.trashedCount).isEqualTo(2)
        assertThat(viewModel.uiState.value.isSelectionMode).isFalse()
        job.cancel()
    }

    @Test
    fun `search filters by internal OCR text`() = runTest {
        repository.seedDocuments(
            listOf(
                DocumentDetail(
                    id = "d_ocr",
                    title = "Escaneo 01",
                    folderId = null,
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = listOf(
                        ScanPage(
                            id = "p_ocr",
                            documentId = "d_ocr",
                            pageIndex = 0,
                            originalPath = "/orig.jpg",
                            renderedPath = "/rend.jpg",
                            thumbnailPath = "/thumb.jpg",
                            recipe = EditRecipe(),
                            updatedAt = 100L,
                        ),
                    ),
                    tags = emptyList(),
                    createdAt = 100L,
                    updatedAt = 100L,
                    deletedAt = null,
                ),
            ),
        )
        repository.updatePageOcr(
            pageId = "p_ocr",
            ocrData = PageOcrData(fullText = "Factura eléctrica folio 9842"),
        )

        val job = launch(testDispatcher) { viewModel.uiState.collect() }

        viewModel.setSearchQuery("9842")
        assertThat(viewModel.uiState.value.documents.map { it.id }).containsExactly("d_ocr")

        viewModel.setSearchQuery("inexistente")
        assertThat(viewModel.uiState.value.documents).isEmpty()
        job.cancel()
    }

    @Test
    fun `sorting orders and view modes update library uiState`() = runTest {
        val pageStub = ScanPage(
            id = "px",
            documentId = "d3",
            pageIndex = 0,
            originalPath = "/o.jpg",
            renderedPath = "/r.jpg",
            thumbnailPath = "/t.jpg",
            recipe = EditRecipe(),
            updatedAt = 300L,
        )
        repository.seedDocuments(
            listOf(
                DocumentDetail(
                    id = "d1",
                    title = "Apuntes Física",
                    folderId = "f1",
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = emptyList(),
                    tags = listOf(Tag("t1", "parcial")),
                    createdAt = 100L,
                    updatedAt = 200L,
                    deletedAt = null,
                ),
                DocumentDetail(
                    id = "d2",
                    title = "Boleta Internet",
                    folderId = null,
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = emptyList(),
                    tags = listOf(Tag("t2", "hogar")),
                    createdAt = 150L,
                    updatedAt = 250L,
                    deletedAt = null,
                ),
                DocumentDetail(
                    id = "d3",
                    title = "Contrato Zeta",
                    folderId = null,
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = listOf(pageStub, pageStub.copy(id = "py", pageIndex = 1)),
                    tags = emptyList(),
                    createdAt = 50L,
                    updatedAt = 300L,
                    deletedAt = null,
                ),
            ),
        )

        val job = launch(testDispatcher) { viewModel.uiState.collect() }

        // Default: UPDATED_DESC -> d3 (300), d2 (250), d1 (200)
        assertThat(viewModel.uiState.value.documents.map { it.id })
            .containsExactly("d3", "d2", "d1").inOrder()

        viewModel.setSortOrder(LibrarySortOrder.UPDATED_ASC)
        assertThat(viewModel.uiState.value.documents.map { it.id })
            .containsExactly("d1", "d2", "d3").inOrder()

        viewModel.setSortOrder(LibrarySortOrder.TITLE_ASC)
        assertThat(viewModel.uiState.value.documents.map { it.id })
            .containsExactly("d1", "d2", "d3").inOrder()

        viewModel.setSortOrder(LibrarySortOrder.TITLE_DESC)
        assertThat(viewModel.uiState.value.documents.map { it.id })
            .containsExactly("d3", "d2", "d1").inOrder()

        viewModel.setSortOrder(LibrarySortOrder.PAGES_DESC)
        assertThat(viewModel.uiState.value.documents.first().id).isEqualTo("d3")

        viewModel.setSortOrder(LibrarySortOrder.CREATED_DESC)
        assertThat(viewModel.uiState.value.documents.map { it.id })
            .containsExactly("d2", "d1", "d3").inOrder()

        viewModel.setViewMode(LibraryViewMode.COMPACT_LIST)
        assertThat(viewModel.uiState.value.viewMode).isEqualTo(LibraryViewMode.COMPACT_LIST)

        job.cancel()
    }
}
