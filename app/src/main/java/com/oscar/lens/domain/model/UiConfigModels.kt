package com.oscar.lens.domain.model

enum class LibraryViewMode(
    val key: String,
    val displayName: String,
) {
    GRID_2("grid_2", "Cuadrícula"),
    GRID_3("grid_3", "Cuadrícula compacta"),
    LIST("list", "Lista detallada"),
    COMPACT_LIST("compact_list", "Lista compacta");

    companion object {
        fun fromKey(key: String?): LibraryViewMode? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class LibrarySortOrder(
    val key: String,
    val displayName: String,
) {
    UPDATED_DESC("updated_desc", "Recientes primero"),
    UPDATED_ASC("updated_asc", "Más antiguos primero"),
    TITLE_ASC("title_asc", "Nombre A–Z"),
    TITLE_DESC("title_desc", "Nombre Z–A"),
    PAGES_DESC("pages_desc", "Más páginas"),
    CREATED_DESC("created_desc", "Fecha de creación");

    companion object {
        fun fromKey(key: String?): LibrarySortOrder? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class ThemeModeOption(
    val key: String,
    val displayName: String,
) {
    SYSTEM("system", "Sistema"),
    LIGHT("light", "Claro"),
    DARK("dark", "Oscuro");

    companion object {
        fun fromKey(key: String?): ThemeModeOption? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class DarkStyleOption(
    val key: String,
    val displayName: String,
) {
    STANDARD("standard", "Estándar"),
    MATTE_BLACK("matte_black", "Negro mate");

    companion object {
        fun fromKey(key: String?): DarkStyleOption? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

enum class TransitionStyle(val key: String) {
    NONE("none"),
    FADE("fade"),
    FADE_SCALE("fade_scale"),
    SLIDE("slide");

    companion object {
        fun fromKey(key: String?): TransitionStyle? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}

data class ThemeUiConfig(
    val themeMode: ThemeModeOption = ThemeModeOption.SYSTEM,
    val darkStyle: DarkStyleOption = DarkStyleOption.STANDARD,
    val useDynamicColor: Boolean = true,
    val primaryHex: String = "#0D9488",
    val primaryDarkHex: String = "#2DD4BF",
    val secondaryHex: String = "#475569",
    val lightBackgroundHex: String = "#F6F8FA",
    val darkBackgroundHex: String = "#0B0F14",
)

data class LibraryUiConfig(
    val appTitle: String = "Lens",
    val showSubtitle: Boolean = true,
    val searchBarHeightDp: Int = 44,
    val searchBarCornerRadiusDp: Int = 22,
    val searchPlaceholder: String = "Buscar por título, etiqueta o texto…",
    val showSearchBar: Boolean = true,
    val showFolderChips: Boolean = true,
    val showImportFab: Boolean = true,
    val extendedScanFab: Boolean = true,
    val defaultViewMode: LibraryViewMode = LibraryViewMode.GRID_2,
    val defaultSortOrder: LibrarySortOrder = LibrarySortOrder.UPDATED_DESC,
    val cardCornerRadiusDp: Int = 16,
    val cardAspectRatio: Float = 0.78f,
    val gridSpacingDp: Int = 10,
    val showDriveSyncBadge: Boolean = true,
    val showCaptureModeLabel: Boolean = true,
    val emptyTitle: String = "Tu biblioteca está vacía",
    val emptySubtitle: String = "Escanea apuntes, boletas o pizarras 100% local, sin anuncios ni marcas de agua.",
)

data class CameraUiConfig(
    val quadStrokeHex: String = "#2DD4BF",
    val quadFillHex: String = "#3314B8A6",
    val cropHandleHex: String = "#2DD4BF",
    val focusRingHex: String = "#FACC15",
)

data class AnimationUiConfig(
    val enabled: Boolean = true,
    val durationScale: Float = 1.0f,
    val listItemAnimations: Boolean = true,
    val selectionScaleEffect: Boolean = true,
    val viewTransition: TransitionStyle = TransitionStyle.FADE_SCALE,
    val screenTransition: TransitionStyle = TransitionStyle.NONE,
) {
    fun durationMillis(baseMs: Int): Int {
        if (!enabled) return 0
        return (baseMs * durationScale).toInt().coerceIn(80, 600)
    }
}

data class AnnouncementBannerConfig(
    val id: String,
    val message: String,
    val dismissible: Boolean = true,
    val enabled: Boolean = true,
)

data class RemoteUiConfig(
    val schemaVersion: Int = 1,
    val theme: ThemeUiConfig = ThemeUiConfig(),
    val library: LibraryUiConfig = LibraryUiConfig(),
    val camera: CameraUiConfig = CameraUiConfig(),
    val animations: AnimationUiConfig = AnimationUiConfig(),
    val announcement: AnnouncementBannerConfig? = null,
)
