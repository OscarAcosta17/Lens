package com.oscar.lens.core.export

enum class PdfQuality(
    val displayName: String,
    val description: String,
    val maxLongEdge: Int,
    val jpegQuality: Int,
    val estimatedBytesPerPage: Long,
) {
    NORMAL(
        displayName = "Normal (Alta calidad)",
        description = "Máxima nitidez para imprimir o archivar",
        maxLongEdge = 2200,
        jpegQuality = 86,
        estimatedBytesPerPage = 340_000L,
    ),
    COMPRESSED(
        displayName = "Comprimido (Ligero)",
        description = "Pesa mucho menos, ideal para WhatsApp o correo",
        maxLongEdge = 1350,
        jpegQuality = 60,
        estimatedBytesPerPage = 110_000L,
    ),
}
