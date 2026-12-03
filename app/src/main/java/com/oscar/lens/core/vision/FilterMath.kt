package com.oscar.lens.core.vision

import com.oscar.lens.domain.model.QuadPoints
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin math helpers for high-resolution decode sizing and smooth LUT tone curves.
 */
object FilterMath {

    /**
     * Computes the source decode ceiling so the cropped quad still retains [targetLongEdge] pixels
     * whenever the original camera capture has enough resolution, safely capped at [hardCap].
     */
    fun computeDecodeMaxEdge(
        quad: QuadPoints,
        targetLongEdge: Int,
        hardCap: Int,
    ): Int {
        require(targetLongEdge > 0) { "targetLongEdge debe ser positivo" }
        val effectiveCap = hardCap.coerceAtLeast(targetLongEdge)
        val q = QuadGeometry.clampQuad(quad)

        val topW = hypot((q.topRight.x - q.topLeft.x).toDouble(), (q.topRight.y - q.topLeft.y).toDouble())
        val botW = hypot((q.bottomRight.x - q.bottomLeft.x).toDouble(), (q.bottomRight.y - q.bottomLeft.y).toDouble())
        val leftH = hypot((q.bottomLeft.x - q.topLeft.x).toDouble(), (q.bottomLeft.y - q.topLeft.y).toDouble())
        val rightH = hypot((q.bottomRight.x - q.topRight.x).toDouble(), (q.bottomRight.y - q.topRight.y).toDouble())

        val maxQuadSpan = max(max(topW, botW), max(leftH, rightH))
            .toFloat()
            .coerceIn(0.25f, 1.0f)

        val required = (targetLongEdge.toFloat() / maxQuadSpan).roundToInt()
        return required.coerceIn(targetLongEdge, effectiveCap)
    }

    /**
     * Builds a 256-entry lookup table mapping [0..blackPoint] -> 0 and [whitePoint..255] -> 255
     * with optional gamma and smoothstep S-curve blending to keep text strokes anti-aliased.
     */
    fun buildLevelsLut(
        blackPoint: Int,
        whitePoint: Int,
        gamma: Double = 1.0,
        sCurveStrength: Double = 0.0,
    ): ByteArray {
        require(blackPoint in 0..254) { "blackPoint debe estar entre 0 y 254" }
        require(whitePoint in (blackPoint + 1)..255) { "whitePoint debe ser mayor que blackPoint y <= 255" }
        require(gamma > 0.0) { "gamma debe ser positivo" }
        require(sCurveStrength in 0.0..1.0) { "sCurveStrength debe estar entre 0.0 y 1.0" }

        val span = (whitePoint - blackPoint).toDouble()
        return ByteArray(256) { i ->
            val mapped = when {
                i <= blackPoint -> 0
                i >= whitePoint -> 255
                else -> {
                    val t = (i - blackPoint).toDouble() / span
                    var v = t.pow(gamma)
                    if (sCurveStrength > 0.0) {
                        val smooth = v * v * (3.0 - 2.0 * v)
                        v = v * (1.0 - sCurveStrength) + smooth * sCurveStrength
                    }
                    (v * 255.0).roundToInt().coerceIn(0, 255)
                }
            }
            mapped.toByte()
        }
    }

    /**
     * Computes `beta` so OpenCV `convertTo(out, -1, contrast, beta)` scales around mid-gray (128)
     * plus user brightness offset instead of blowing out highlights from 0.
     */
    fun computeMidpointContrastBeta(brightness: Float, contrast: Float): Double {
        val clampedContrast = contrast.coerceIn(0.5f, 2.0f).toDouble()
        val clampedBrightness = brightness.coerceIn(-1f, 1f).toDouble()
        return 128.0 * (1.0 - clampedContrast) + clampedBrightness * 60.0
    }
}
