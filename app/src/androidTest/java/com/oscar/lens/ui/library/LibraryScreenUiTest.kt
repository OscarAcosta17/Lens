package com.oscar.lens.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oscar.lens.ui.theme.LensTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyLibraryDisplaysScanFabSearchAndFolderDialog() {
        composeRule.setContent {
            LensTheme(dynamicColor = false) {
                LibraryScreenContent(
                    state = LibraryUiState(),
                    onSearchQueryChange = {},
                    onSelectFolder = {},
                    onCreateFolder = { _, _ -> },
                    onDeleteFolder = {},
                    onScanClick = {},
                    onImportClick = {},
                    onDocumentClick = {},
                    onRenameDocument = { _, _ -> },
                    onMoveDocument = { _, _ -> },
                    onMoveToTrash = {},
                    onTrashClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Lens").assertIsDisplayed()
        composeRule.onNodeWithText("Tu biblioteca está vacía").assertIsDisplayed()
        composeRule.onNodeWithText("Escanear ahora").assertIsDisplayed()
        composeRule.onNodeWithText("Buscar por título, etiqueta o texto…").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Nueva carpeta").performClick()
        composeRule.onNodeWithText("Nueva carpeta").assertIsDisplayed()
    }
}
