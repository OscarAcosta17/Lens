package com.oscar.lens.core.config

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.AnimationUiConfig
import com.oscar.lens.domain.model.AnnouncementBannerConfig
import com.oscar.lens.domain.model.CameraUiConfig
import com.oscar.lens.domain.model.DarkStyleOption
import com.oscar.lens.domain.model.LibrarySortOrder
import com.oscar.lens.domain.model.LibraryUiConfig
import com.oscar.lens.domain.model.LibraryViewMode
import com.oscar.lens.domain.model.RemoteUiConfig
import com.oscar.lens.domain.model.ThemeModeOption
import com.oscar.lens.domain.model.ThemeUiConfig
import com.oscar.lens.domain.model.TransitionStyle
import org.junit.Test

class UiConfigCodecTest {

    @Test
    fun `encode and decode round-trip preserves all config fields`() {
        val original = RemoteUiConfig(
            schemaVersion = 2,
            theme = ThemeUiConfig(
                themeMode = ThemeModeOption.DARK,
                darkStyle = DarkStyleOption.MATTE_BLACK,
                useDynamicColor = false,
                primaryHex = "#4F46E5",
                primaryDarkHex = "#818CF8",
                secondaryHex = "#64748B",
                lightBackgroundHex = "#FFFFFF",
                darkBackgroundHex = "#090D16",
            ),
            library = LibraryUiConfig(
                appTitle = "Lens Pro",
                showSubtitle = false,
                searchBarHeightDp = 40,
                searchBarCornerRadiusDp = 16,
                searchPlaceholder = "Buscar…",
                showSearchBar = true,
                showFolderChips = false,
                showImportFab = false,
                extendedScanFab = false,
                defaultViewMode = LibraryViewMode.LIST,
                defaultSortOrder = LibrarySortOrder.TITLE_ASC,
                cardCornerRadiusDp = 12,
                cardAspectRatio = 0.85f,
                gridSpacingDp = 8,
                showDriveSyncBadge = false,
                showCaptureModeLabel = false,
                emptyTitle = "Vacío",
                emptySubtitle = "Escanea tu primer archivo",
            ),
            camera = CameraUiConfig(
                quadStrokeHex = "#38BDF8",
                quadFillHex = "#4038BDF8",
                cropHandleHex = "#38BDF8",
                focusRingHex = "#FDE047",
            ),
            animations = AnimationUiConfig(
                enabled = true,
                durationScale = 1.25f,
                listItemAnimations = false,
                selectionScaleEffect = true,
                viewTransition = TransitionStyle.SLIDE,
                screenTransition = TransitionStyle.FADE_SCALE,
            ),
            announcement = AnnouncementBannerConfig(
                id = "notice-1",
                message = "Nuevo diseño activo",
                dismissible = false,
                enabled = true,
            ),
        )

        val json = UiConfigCodec.encode(original)
        val decoded = UiConfigCodec.decode(json)

        assertThat(decoded).isEqualTo(original)
    }

    @Test
    fun `decode clamps out-of-range dimensions and ignores invalid hex colors`() {
        val raw = """
            {
              "theme": {
                "themeMode": "unknown_mode",
                "darkStyle": "unknown_dark",
                "primaryHex": "not-a-hex",
                "primaryDarkHex": "#123"
              },
              "library": {
                "searchBarHeightDp": 999,
                "searchBarCornerRadiusDp": 1,
                "cardCornerRadiusDp": 200,
                "cardAspectRatio": 0.1,
                "gridSpacingDp": 99,
                "defaultViewMode": "invalid",
                "defaultSortOrder": "invalid"
              },
              "animations": {
                "durationScale": 10.0,
                "viewTransition": "bogus",
                "screenTransition": "bogus"
              }
            }
        """.trimIndent()

        val decoded = UiConfigCodec.decode(raw)
        val defaults = RemoteUiConfig()

        assertThat(decoded.theme.themeMode).isEqualTo(defaults.theme.themeMode)
        assertThat(decoded.theme.darkStyle).isEqualTo(DarkStyleOption.STANDARD)
        assertThat(decoded.theme.primaryHex).isEqualTo(defaults.theme.primaryHex)
        assertThat(decoded.theme.primaryDarkHex).isEqualTo(defaults.theme.primaryDarkHex)
        assertThat(decoded.library.searchBarHeightDp).isEqualTo(56)
        assertThat(decoded.library.searchBarCornerRadiusDp).isEqualTo(8)
        assertThat(decoded.library.cardCornerRadiusDp).isEqualTo(28)
        assertThat(decoded.library.cardAspectRatio).isWithin(0.001f).of(0.62f)
        assertThat(decoded.library.gridSpacingDp).isEqualTo(20)
        assertThat(decoded.library.defaultViewMode).isEqualTo(LibraryViewMode.GRID_2)
        assertThat(decoded.library.defaultSortOrder).isEqualTo(LibrarySortOrder.UPDATED_DESC)
        assertThat(decoded.animations.durationScale).isWithin(0.001f).of(1.8f)
        assertThat(decoded.animations.viewTransition).isEqualTo(TransitionStyle.FADE_SCALE)
        assertThat(decoded.animations.screenTransition).isEqualTo(TransitionStyle.NONE)
    }

    @Test
    fun `decodeOrDefault returns defaults on malformed json and parseHexArgbOrNull handles 6 and 8 digit hex`() {
        assertThat(UiConfigCodec.decodeOrDefault("{invalid json")).isEqualTo(RemoteUiConfig())
        assertThat(UiConfigCodec.parseHexArgbOrNull("#0D9488")).isEqualTo(0xFF0D9488L)
        assertThat(UiConfigCodec.parseHexArgbOrNull("#3314B8A6")).isEqualTo(0x3314B8A6L)
        assertThat(UiConfigCodec.parseHexArgbOrNull("0D9488")).isNull()
        assertThat(UiConfigCodec.parseHexArgbOrNull("#GGGGGG")).isNull()
    }
}
