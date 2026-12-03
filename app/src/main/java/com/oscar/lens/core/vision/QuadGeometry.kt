package com.oscar.lens.core.vision

import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

object QuadGeometry {

    fun clampPoint(x: Float, y: Float): NormalizedPoint {
        return NormalizedPoint(
            x = x.coerceIn(0f, 1f),
            y = y.coerceIn(0f, 1f),
        )
    }

    fun clampQuad(quad: QuadPoints): QuadPoints {
        return QuadPoints(
            topLeft = clampPoint(quad.topLeft.x, quad.topLeft.y),
            topRight = clampPoint(quad.topRight.x, quad.topRight.y),
            bottomRight = clampPoint(quad.bottomRight.x, quad.bottomRight.y),
            bottomLeft = clampPoint(quad.bottomLeft.x, quad.bottomLeft.y),
        )
    }

    /**
     * Orders 4 arbitrary points into canonical [topLeft, topRight, bottomRight, bottomLeft] order.
     */
    fun orderCorners(points: List<NormalizedPoint>): QuadPoints {
        require(points.size == 4) { "Se requieren exactamente 4 puntos, se recibieron ${points.size}" }
        val clamped = points.map { clampPoint(it.x, it.y) }

        val topLeft = clamped.minBy { it.x + it.y }
        val bottomRight = clamped.maxBy { it.x + it.y }

        val remaining = clamped.toMutableList().apply {
            remove(topLeft)
            remove(bottomRight)
        }

        // Top-right has larger (x - y) than bottom-left
        val topRight = remaining.maxBy { it.x - it.y }
        val bottomLeft = remaining.minBy { it.x - it.y }

        return QuadPoints(
            topLeft = topLeft,
            topRight = topRight,
            bottomRight = bottomRight,
            bottomLeft = bottomLeft,
        )
    }

    /**
     * Computes polygon area in normalized [0..1]x[0..1] space using Shoelace formula.
     */
    fun normalizedArea(quad: QuadPoints): Float {
        val pts = quad.asList()
        var sum = 0f
        for (i in pts.indices) {
            val curr = pts[i]
            val next = pts[(i + 1) % pts.size]
            sum += (curr.x * next.y) - (next.x * curr.y)
        }
        return abs(sum) * 0.5f
    }

    fun isConvex(quad: QuadPoints): Boolean {
        val pts = quad.asList()
        var sign = 0
        for (i in pts.indices) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val p2 = pts[(i + 2) % 4]
            val dx1 = p1.x - p0.x
            val dy1 = p1.y - p0.y
            val dx2 = p2.x - p1.x
            val dy2 = p2.y - p1.y
            val cross = dx1 * dy2 - dy1 * dx2
            if (abs(cross) < 1e-6f) return false
            val currSign = if (cross > 0f) 1 else -1
            if (sign == 0) {
                sign = currSign
            } else if (sign != currSign) {
                return false
            }
        }
        return true
    }

    fun isValidDocumentQuad(
        quad: QuadPoints,
        minAreaRatio: Float = 0.08f,
    ): Boolean {
        val ordered = clampQuad(quad)
        if (!isConvex(ordered)) return false
        return normalizedArea(ordered) >= minAreaRatio
    }

    /**
     * Computes target output dimensions preserving document aspect ratio,
     * capped at [maxLongEdge] to prevent OOM on Android 17.
     */
    fun computeTargetSize(
        quad: QuadPoints,
        srcWidth: Int,
        srcHeight: Int,
        maxLongEdge: Int,
    ): Pair<Int, Int> {
        require(srcWidth > 0 && srcHeight > 0) { "Dimensiones de origen inválidas" }
        require(maxLongEdge > 0) { "maxLongEdge debe ser positivo" }

        val tlX = quad.topLeft.x * srcWidth
        val tlY = quad.topLeft.y * srcHeight
        val trX = quad.topRight.x * srcWidth
        val trY = quad.topRight.y * srcHeight
        val brX = quad.bottomRight.x * srcWidth
        val brY = quad.bottomRight.y * srcHeight
        val blX = quad.bottomLeft.x * srcWidth
        val blY = quad.bottomLeft.y * srcHeight

        val topWidth = hypot((trX - tlX).toDouble(), (trY - tlY).toDouble())
        val bottomWidth = hypot((brX - blX).toDouble(), (brY - blY).toDouble())
        val leftHeight = hypot((blX - tlX).toDouble(), (blY - tlY).toDouble())
        val rightHeight = hypot((brX - trX).toDouble(), (brY - trY).toDouble())

        val rawWidth = max(topWidth, bottomWidth).coerceAtLeast(1.0)
        val rawHeight = max(leftHeight, rightHeight).coerceAtLeast(1.0)

        val longEdge = max(rawWidth, rawHeight)
        val scale = if (longEdge > maxLongEdge) maxLongEdge.toDouble() / longEdge else 1.0

        val outW = (rawWidth * scale).roundToInt().coerceAtLeast(1)
        val outH = (rawHeight * scale).roundToInt().coerceAtLeast(1)
        return outW to outH
    }

    fun normalizeRotation(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return when (mod) {
            90, 180, 270 -> mod
            else -> 0
        }
    }

    fun rotatePointClockwise(point: NormalizedPoint, rotationDegrees: Int): NormalizedPoint {
        return when (normalizeRotation(rotationDegrees)) {
            90 -> clampPoint(1f - point.y, point.x)
            180 -> clampPoint(1f - point.x, 1f - point.y)
            270 -> clampPoint(point.y, 1f - point.x)
            else -> clampPoint(point.x, point.y)
        }
    }

    fun unrotatePoint(point: NormalizedPoint, rotationDegrees: Int): NormalizedPoint {
        val inverse = (360 - normalizeRotation(rotationDegrees)) % 360
        return rotatePointClockwise(point, inverse)
    }

    fun rotateQuadForDisplay(quad: QuadPoints, rotationDegrees: Int): QuadPoints {
        return QuadPoints(
            topLeft = rotatePointClockwise(quad.topLeft, rotationDegrees),
            topRight = rotatePointClockwise(quad.topRight, rotationDegrees),
            bottomRight = rotatePointClockwise(quad.bottomRight, rotationDegrees),
            bottomLeft = rotatePointClockwise(quad.bottomLeft, rotationDegrees),
        )
    }

    /**
     * Splits a two-page book spread quad vertically down the middle into (leftPage, rightPage).
     */
    fun splitBookQuad(quad: QuadPoints): Pair<QuadPoints, QuadPoints> {
        val q = clampQuad(quad)
        val topMid = NormalizedPoint(
            x = (q.topLeft.x + q.topRight.x) * 0.5f,
            y = (q.topLeft.y + q.topRight.y) * 0.5f,
        )
        val bottomMid = NormalizedPoint(
            x = (q.bottomLeft.x + q.bottomRight.x) * 0.5f,
            y = (q.bottomLeft.y + q.bottomRight.y) * 0.5f,
        )
        val left = QuadPoints(
            topLeft = q.topLeft,
            topRight = topMid,
            bottomRight = bottomMid,
            bottomLeft = q.bottomLeft,
        )
        val right = QuadPoints(
            topLeft = topMid,
            topRight = q.topRight,
            bottomRight = q.bottomRight,
            bottomLeft = bottomMid,
        )
        return left to right
    }

    /**
     * Exponential Moving Average smoothing to stabilize live camera edge detection overlay.
     */
    fun smoothQuad(
        previous: QuadPoints?,
        current: QuadPoints?,
        alpha: Float = 0.35f,
    ): QuadPoints? {
        if (current == null) return null
        if (previous == null) return clampQuad(current)
        val clampedAlpha = alpha.coerceIn(0f, 1f)
        fun lerpPoint(p: NormalizedPoint, c: NormalizedPoint): NormalizedPoint {
            return clampPoint(
                x = p.x + (c.x - p.x) * clampedAlpha,
                y = p.y + (c.y - p.y) * clampedAlpha,
            )
        }
        return QuadPoints(
            topLeft = lerpPoint(previous.topLeft, current.topLeft),
            topRight = lerpPoint(previous.topRight, current.topRight),
            bottomRight = lerpPoint(previous.bottomRight, current.bottomRight),
            bottomLeft = lerpPoint(previous.bottomLeft, current.bottomLeft),
        )
    }
}
