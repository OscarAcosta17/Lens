package com.oscar.lens.core.config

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
import org.json.JSONObject

object UiConfigCodec {

    private val HEX_COLOR_REGEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    fun isValidHexColor(hex: String?): Boolean {
        return hex != null && HEX_COLOR_REGEX.matches(hex.trim())
    }

    fun parseHexArgbOrNull(hex: String?): Long? {
        if (!isValidHexColor(hex)) return null
        val raw = hex!!.trim().removePrefix("#")
        val argbHex = if (raw.length == 6) "FF$raw" else raw
        return argbHex.toLongOrNull(16)
    }

    fun decodeOrDefault(rawJson: String?): RemoteUiConfig {
        if (rawJson.isNullOrBlank()) return RemoteUiConfig()
        return runCatching { decode(rawJson) }.getOrDefault(RemoteUiConfig())
    }

    fun decode(rawJson: String): RemoteUiConfig {
        val root = JSONObject(rawJson)
        val defaults = RemoteUiConfig()

        val schemaVersion = root.optInt("schemaVersion", defaults.schemaVersion).coerceAtLeast(1)

        val themeObj = root.optJSONObject("theme")
        val theme = if (themeObj != null) {
            val d = defaults.theme
            ThemeUiConfig(
                themeMode = ThemeModeOption.fromKey(themeObj.optString("themeMode")) ?: d.themeMode,
                darkStyle = DarkStyleOption.fromKey(themeObj.optString("darkStyle")) ?: d.darkStyle,
                useDynamicColor = themeObj.optBoolean("useDynamicColor", d.useDynamicColor),
                primaryHex = validHexOr(themeObj.optString("primaryHex"), d.primaryHex),
                primaryDarkHex = validHexOr(themeObj.optString("primaryDarkHex"), d.primaryDarkHex),
                secondaryHex = validHexOr(themeObj.optString("secondaryHex"), d.secondaryHex),
                lightBackgroundHex = validHexOr(themeObj.optString("lightBackgroundHex"), d.lightBackgroundHex),
                darkBackgroundHex = validHexOr(themeObj.optString("darkBackgroundHex"), d.darkBackgroundHex),
            )
        } else {
            defaults.theme
        }

        val libObj = root.optJSONObject("library")
        val library = if (libObj != null) {
            val d = defaults.library
            LibraryUiConfig(
                appTitle = nonBlankOr(libObj, "appTitle", d.appTitle),
                showSubtitle = libObj.optBoolean("showSubtitle", d.showSubtitle),
                searchBarHeightDp = libObj.optInt("searchBarHeightDp", d.searchBarHeightDp).coerceIn(38, 56),
                searchBarCornerRadiusDp = libObj.optInt("searchBarCornerRadiusDp", d.searchBarCornerRadiusDp).coerceIn(8, 28),
                searchPlaceholder = nonBlankOr(libObj, "searchPlaceholder", d.searchPlaceholder),
                showSearchBar = libObj.optBoolean("showSearchBar", d.showSearchBar),
                showFolderChips = libObj.optBoolean("showFolderChips", d.showFolderChips),
                showImportFab = libObj.optBoolean("showImportFab", d.showImportFab),
                extendedScanFab = libObj.optBoolean("extendedScanFab", d.extendedScanFab),
                defaultViewMode = LibraryViewMode.fromKey(libObj.optString("defaultViewMode")) ?: d.defaultViewMode,
                defaultSortOrder = LibrarySortOrder.fromKey(libObj.optString("defaultSortOrder")) ?: d.defaultSortOrder,
                cardCornerRadiusDp = libObj.optInt("cardCornerRadiusDp", d.cardCornerRadiusDp).coerceIn(6, 28),
                cardAspectRatio = libObj.optDouble("cardAspectRatio", d.cardAspectRatio.toDouble())
                    .toFloat()
                    .coerceIn(0.62f, 1.15f),
                gridSpacingDp = libObj.optInt("gridSpacingDp", d.gridSpacingDp).coerceIn(4, 20),
                showDriveSyncBadge = libObj.optBoolean("showDriveSyncBadge", d.showDriveSyncBadge),
                showCaptureModeLabel = libObj.optBoolean("showCaptureModeLabel", d.showCaptureModeLabel),
                emptyTitle = nonBlankOr(libObj, "emptyTitle", d.emptyTitle),
                emptySubtitle = nonBlankOr(libObj, "emptySubtitle", d.emptySubtitle),
            )
        } else {
            defaults.library
        }

        val camObj = root.optJSONObject("camera")
        val camera = if (camObj != null) {
            val d = defaults.camera
            CameraUiConfig(
                quadStrokeHex = validHexOr(camObj.optString("quadStrokeHex"), d.quadStrokeHex),
                quadFillHex = validHexOr(camObj.optString("quadFillHex"), d.quadFillHex),
                cropHandleHex = validHexOr(camObj.optString("cropHandleHex"), d.cropHandleHex),
                focusRingHex = validHexOr(camObj.optString("focusRingHex"), d.focusRingHex),
            )
        } else {
            defaults.camera
        }

        val animObj = root.optJSONObject("animations")
        val animations = if (animObj != null) {
            val d = defaults.animations
            AnimationUiConfig(
                enabled = animObj.optBoolean("enabled", d.enabled),
                durationScale = animObj.optDouble("durationScale", d.durationScale.toDouble())
                    .toFloat()
                    .coerceIn(0.5f, 1.8f),
                listItemAnimations = animObj.optBoolean("listItemAnimations", d.listItemAnimations),
                selectionScaleEffect = animObj.optBoolean("selectionScaleEffect", d.selectionScaleEffect),
                viewTransition = TransitionStyle.fromKey(animObj.optString("viewTransition")) ?: d.viewTransition,
                screenTransition = TransitionStyle.fromKey(animObj.optString("screenTransition")) ?: d.screenTransition,
            )
        } else {
            defaults.animations
        }

        val annObj = root.optJSONObject("announcement")
        val announcement = if (annObj != null) {
            val id = annObj.optString("id").trim()
            val message = annObj.optString("message").trim()
            if (id.isNotEmpty() && message.isNotEmpty()) {
                AnnouncementBannerConfig(
                    id = id,
                    message = message,
                    dismissible = annObj.optBoolean("dismissible", true),
                    enabled = annObj.optBoolean("enabled", true),
                )
            } else {
                null
            }
        } else {
            null
        }

        return RemoteUiConfig(
            schemaVersion = schemaVersion,
            theme = theme,
            library = library,
            camera = camera,
            animations = animations,
            announcement = announcement,
        )
    }

    fun encode(config: RemoteUiConfig): String {
        val root = JSONObject()
        root.put("schemaVersion", config.schemaVersion)

        root.put(
            "theme",
            JSONObject().apply {
                put("themeMode", config.theme.themeMode.key)
                put("darkStyle", config.theme.darkStyle.key)
                put("useDynamicColor", config.theme.useDynamicColor)
                put("primaryHex", config.theme.primaryHex)
                put("primaryDarkHex", config.theme.primaryDarkHex)
                put("secondaryHex", config.theme.secondaryHex)
                put("lightBackgroundHex", config.theme.lightBackgroundHex)
                put("darkBackgroundHex", config.theme.darkBackgroundHex)
            },
        )

        root.put(
            "library",
            JSONObject().apply {
                put("appTitle", config.library.appTitle)
                put("showSubtitle", config.library.showSubtitle)
                put("searchBarHeightDp", config.library.searchBarHeightDp)
                put("searchBarCornerRadiusDp", config.library.searchBarCornerRadiusDp)
                put("searchPlaceholder", config.library.searchPlaceholder)
                put("showSearchBar", config.library.showSearchBar)
                put("showFolderChips", config.library.showFolderChips)
                put("showImportFab", config.library.showImportFab)
                put("extendedScanFab", config.library.extendedScanFab)
                put("defaultViewMode", config.library.defaultViewMode.key)
                put("defaultSortOrder", config.library.defaultSortOrder.key)
                put("cardCornerRadiusDp", config.library.cardCornerRadiusDp)
                put("cardAspectRatio", config.library.cardAspectRatio.toDouble())
                put("gridSpacingDp", config.library.gridSpacingDp)
                put("showDriveSyncBadge", config.library.showDriveSyncBadge)
                put("showCaptureModeLabel", config.library.showCaptureModeLabel)
                put("emptyTitle", config.library.emptyTitle)
                put("emptySubtitle", config.library.emptySubtitle)
            },
        )

        root.put(
            "camera",
            JSONObject().apply {
                put("quadStrokeHex", config.camera.quadStrokeHex)
                put("quadFillHex", config.camera.quadFillHex)
                put("cropHandleHex", config.camera.cropHandleHex)
                put("focusRingHex", config.camera.focusRingHex)
            },
        )

        root.put(
            "animations",
            JSONObject().apply {
                put("enabled", config.animations.enabled)
                put("durationScale", config.animations.durationScale.toDouble())
                put("listItemAnimations", config.animations.listItemAnimations)
                put("selectionScaleEffect", config.animations.selectionScaleEffect)
                put("viewTransition", config.animations.viewTransition.key)
                put("screenTransition", config.animations.screenTransition.key)
            },
        )

        config.announcement?.let { ann ->
            root.put(
                "announcement",
                JSONObject().apply {
                    put("id", ann.id)
                    put("message", ann.message)
                    put("dismissible", ann.dismissible)
                    put("enabled", ann.enabled)
                },
            )
        }

        return root.toString(2)
    }

    private fun validHexOr(candidate: String?, fallback: String): String {
        val trimmed = candidate?.trim().orEmpty()
        return if (isValidHexColor(trimmed)) trimmed.uppercase() else fallback
    }

    private fun nonBlankOr(obj: JSONObject, key: String, fallback: String): String {
        if (!obj.has(key) || obj.isNull(key)) return fallback
        val value = obj.optString(key).trim()
        return value.ifEmpty { fallback }
    }
}
