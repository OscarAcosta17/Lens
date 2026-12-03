package com.oscar.lens.data.local.db

import com.oscar.lens.core.vision.QuadGeometry
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import java.util.Locale

object RecipeJsonCodec {

    private val numberRegex = Regex("""[-+]?\d*\.?\d+(?:[eE][-+]?\d+)?""")
    private val keyOrder = listOf("tl", "tr", "br", "bl")

    fun encodeQuad(quad: QuadPoints): String {
        val q = QuadGeometry.clampQuad(quad)
        return buildString {
            append('{')
            appendPoint("tl", q.topLeft)
            append(',')
            appendPoint("tr", q.topRight)
            append(',')
            appendPoint("br", q.bottomRight)
            append(',')
            appendPoint("bl", q.bottomLeft)
            append('}')
        }
    }

    fun decodeQuad(json: String?): QuadPoints {
        if (json.isNullOrBlank()) return QuadPoints.FULL
        return try {
            val points = keyOrder.map { key ->
                parsePoint(json, key) ?: return QuadPoints.FULL
            }
            QuadGeometry.clampQuad(
                QuadPoints(
                    topLeft = points[0],
                    topRight = points[1],
                    bottomRight = points[2],
                    bottomLeft = points[3],
                ),
            )
        } catch (_: Exception) {
            QuadPoints.FULL
        }
    }

    private fun StringBuilder.appendPoint(key: String, point: NormalizedPoint) {
        append('"').append(key).append("\":[")
        append(String.format(Locale.US, "%.5f", point.x))
        append(',')
        append(String.format(Locale.US, "%.5f", point.y))
        append(']')
    }

    private fun parsePoint(json: String, key: String): NormalizedPoint? {
        val pattern = Regex(""""$key"\s*:\s*\[([^\]]+)]""")
        val match = pattern.find(json) ?: return null
        val nums = numberRegex.findAll(match.groupValues[1])
            .mapNotNull { it.value.toFloatOrNull() }
            .toList()
        if (nums.size != 2) return null
        if (!nums[0].isFinite() || !nums[1].isFinite()) return null
        return NormalizedPoint(nums[0], nums[1])
    }
}
