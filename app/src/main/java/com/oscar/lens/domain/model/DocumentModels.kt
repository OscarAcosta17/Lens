package com.oscar.lens.domain.model

enum class CaptureMode(
    val displayName: String,
    val defaultFilter: FilterType,
) {
    DOCUMENT("Documento", FilterType.MAGIC_COLOR),
    BOOK("Libro (2 pág)", FilterType.MAGIC_COLOR),
    WHITEBOARD("Pizarra", FilterType.WHITEBOARD_CLEAN),
    PHOTO("Foto", FilterType.ORIGINAL),
    ID_CARD("ID / Credencial", FilterType.MAGIC_COLOR),
}

data class OcrLine(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class PageOcrData(
    val fullText: String,
    val lines: List<OcrLine> = emptyList(),
)

enum class FilterType(val displayName: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Color Mágico"),
    BW_CRISP("B/N Nítido"),
    GRAYSCALE("Grises"),
    SHADOW_REMOVAL("Sin Sombras"),
    WHITEBOARD_CLEAN("Pizarra"),
}

enum class DriveSyncStatus(val label: String) {
    LOCAL_ONLY("Solo local"),
    PENDING("Pendiente"),
    SYNCING("Subiendo"),
    SYNCED("En Drive"),
    FAILED("Error Drive"),
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class QuadPoints(
    val topLeft: NormalizedPoint,
    val topRight: NormalizedPoint,
    val bottomRight: NormalizedPoint,
    val bottomLeft: NormalizedPoint,
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    companion object {
        val FULL = QuadPoints(
            topLeft = NormalizedPoint(0f, 0f),
            topRight = NormalizedPoint(1f, 0f),
            bottomRight = NormalizedPoint(1f, 1f),
            bottomLeft = NormalizedPoint(0f, 1f),
        )
    }
}

data class EditRecipe(
    val quad: QuadPoints = QuadPoints.FULL,
    val rotationDegrees: Int = 0,
    val filterType: FilterType = FilterType.MAGIC_COLOR,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
) {
    fun normalizedRotation(): Int {
        val mod = ((rotationDegrees % 360) + 360) % 360
        return when (mod) {
            90, 180, 270 -> mod
            else -> 0
        }
    }
}

data class Folder(
    val id: String,
    val name: String,
    val colorHex: String,
    val createdAt: Long,
)

data class Tag(
    val id: String,
    val name: String,
)

data class ScanPage(
    val id: String,
    val documentId: String,
    val pageIndex: Int,
    val originalPath: String,
    val renderedPath: String,
    val thumbnailPath: String,
    val recipe: EditRecipe,
    val updatedAt: Long,
    val ocrText: String? = null,
    val ocrLines: List<OcrLine> = emptyList(),
)

data class DocumentSummary(
    val id: String,
    val title: String,
    val folderId: String?,
    val folderName: String?,
    val captureMode: CaptureMode,
    val driveSyncStatus: DriveSyncStatus,
    val pageCount: Int,
    val coverThumbnailPath: String?,
    val tags: List<Tag>,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val ocrSearchableText: String = "",
)

data class DocumentDetail(
    val id: String,
    val title: String,
    val folderId: String?,
    val captureMode: CaptureMode,
    val driveSyncStatus: DriveSyncStatus,
    val driveFileId: String?,
    val pages: List<ScanPage>,
    val tags: List<Tag>,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
)

data class StagedCapture(
    val id: String,
    val originalPath: String,
    val recipe: EditRecipe,
)
