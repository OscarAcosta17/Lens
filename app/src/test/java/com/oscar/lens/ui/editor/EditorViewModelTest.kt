package com.oscar.lens.ui.editor

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentDetail
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.FilterType
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.domain.model.ScanPage
import com.oscar.lens.testutil.FakeDocumentDetector
import com.oscar.lens.testutil.FakeDocumentRepository
import com.oscar.lens.ui.ScanBatchStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: FakeDocumentRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeDocumentRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `re-editing existing page updates recipe non-destructively`() = runTest {
        val originalPage = ScanPage(
            id = "p1",
            documentId = "d1",
            pageIndex = 0,
            originalPath = "/nonexistent/original.jpg",
            renderedPath = "/nonexistent/rendered.jpg",
            thumbnailPath = "/nonexistent/thumb.jpg",
            recipe = EditRecipe(
                quad = QuadPoints.FULL,
                rotationDegrees = 0,
                filterType = FilterType.BW_CRISP,
                brightness = 0f,
                contrast = 1f,
            ),
            updatedAt = 100L,
        )
        repository.seedDocuments(
            listOf(
                DocumentDetail(
                    id = "d1",
                    title = "Contrato",
                    folderId = null,
                    captureMode = CaptureMode.DOCUMENT,
                    driveSyncStatus = DriveSyncStatus.LOCAL_ONLY,
                    driveFileId = null,
                    pages = listOf(originalPage),
                    tags = emptyList(),
                    createdAt = 100L,
                    updatedAt = 100L,
                    deletedAt = null,
                ),
            ),
        )

        val vm = EditorViewModel(
            repository = repository,
            detector = FakeDocumentDetector(),
            filterEngine = ImageFilterEngine(),
            batchStore = ScanBatchStore(),
            existingPageId = "p1",
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )

        val customQuad = QuadPoints(
            topLeft = NormalizedPoint(0.1f, 0.1f),
            topRight = NormalizedPoint(0.9f, 0.1f),
            bottomRight = NormalizedPoint(0.9f, 0.9f),
            bottomLeft = NormalizedPoint(0.1f, 0.9f),
        )
        vm.updateQuad(customQuad)
        vm.rotate90()
        vm.selectFilter(FilterType.MAGIC_COLOR)
        vm.setBrightness(0.25f)
        vm.setContrast(1.4f)

        var savedDocId = ""
        vm.saveAll { savedDocId = it }

        assertThat(savedDocId).isEqualTo("d1")
        val updated = repository.getPage("p1")!!
        assertThat(updated.originalPath).isEqualTo("/nonexistent/original.jpg")
        assertThat(updated.recipe.filterType).isEqualTo(FilterType.MAGIC_COLOR)
        assertThat(updated.recipe.rotationDegrees).isEqualTo(90)
        assertThat(updated.recipe.quad).isEqualTo(customQuad)
        assertThat(updated.recipe.brightness).isWithin(0.001f).of(0.25f)
        assertThat(updated.recipe.contrast).isWithin(0.001f).of(1.4f)
    }

    @Test
    fun `applyCurrentFilterToAllPages copies tone settings while preserving each quad`() = runTest {
        val batchStore = ScanBatchStore()
        val quad1 = QuadPoints(
            topLeft = NormalizedPoint(0.05f, 0.05f),
            topRight = NormalizedPoint(0.45f, 0.05f),
            bottomRight = NormalizedPoint(0.45f, 0.95f),
            bottomLeft = NormalizedPoint(0.05f, 0.95f),
        )
        val quad2 = QuadPoints(
            topLeft = NormalizedPoint(0.55f, 0.05f),
            topRight = NormalizedPoint(0.95f, 0.05f),
            bottomRight = NormalizedPoint(0.95f, 0.95f),
            bottomLeft = NormalizedPoint(0.55f, 0.95f),
        )
        batchStore.startNewBatch(mode = CaptureMode.BOOK)
        batchStore.addCaptures(
            listOf(
                com.oscar.lens.domain.model.StagedCapture(
                    id = "c1",
                    originalPath = "/tmp/p1.jpg",
                    recipe = EditRecipe(quad = quad1, rotationDegrees = 0, filterType = FilterType.ORIGINAL),
                ),
                com.oscar.lens.domain.model.StagedCapture(
                    id = "c2",
                    originalPath = "/tmp/p2.jpg",
                    recipe = EditRecipe(quad = quad2, rotationDegrees = 90, filterType = FilterType.ORIGINAL),
                ),
            ),
        )

        val vm = EditorViewModel(
            repository = repository,
            detector = FakeDocumentDetector(),
            filterEngine = ImageFilterEngine(),
            batchStore = batchStore,
            existingPageId = null,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )

        vm.selectFilter(FilterType.BW_CRISP)
        vm.setBrightness(0.2f)
        vm.setContrast(1.3f)
        vm.applyCurrentFilterToAllPages()

        val pages = vm.uiState.value.pages
        assertThat(pages).hasSize(2)
        assertThat(pages[0].recipe.filterType).isEqualTo(FilterType.BW_CRISP)
        assertThat(pages[1].recipe.filterType).isEqualTo(FilterType.BW_CRISP)
        assertThat(pages[1].recipe.brightness).isWithin(0.001f).of(0.2f)
        assertThat(pages[1].recipe.contrast).isWithin(0.001f).of(1.3f)
        assertThat(pages[1].recipe.quad).isEqualTo(quad2)
        assertThat(pages[1].recipe.rotationDegrees).isEqualTo(90)
        assertThat(batchStore.batch.value.captures[1].recipe.filterType).isEqualTo(FilterType.BW_CRISP)
    }
}
