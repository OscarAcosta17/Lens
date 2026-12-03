package com.oscar.lens.core.vision

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.junit.Test

class FilterMathTest {

    @Test
    fun computeDecodeMaxEdge_fullQuad_returnsTargetLongEdge() {
        val result = FilterMath.computeDecodeMaxEdge(
            quad = QuadPoints.FULL,
            targetLongEdge = 3200,
            hardCap = 4096,
        )
        assertThat(result).isEqualTo(3200)
    }

    @Test
    fun computeDecodeMaxEdge_halfFrameQuad_scalesUpToHardCap() {
        val halfQuad = QuadPoints(
            topLeft = NormalizedPoint(0.25f, 0.25f),
            topRight = NormalizedPoint(0.75f, 0.25f),
            bottomRight = NormalizedPoint(0.75f, 0.75f),
            bottomLeft = NormalizedPoint(0.25f, 0.75f),
        )
        val capped = FilterMath.computeDecodeMaxEdge(
            quad = halfQuad,
            targetLongEdge = 3200,
            hardCap = 4096,
        )
        assertThat(capped).isEqualTo(4096)

        val uncapped = FilterMath.computeDecodeMaxEdge(
            quad = halfQuad,
            targetLongEdge = 1600,
            hardCap = 4096,
        )
        assertThat(uncapped).isEqualTo(3200)
    }

    @Test
    fun computeDecodeMaxEdge_tinyQuad_clampsAtHardCap() {
        val tinyQuad = QuadPoints(
            topLeft = NormalizedPoint(0.45f, 0.45f),
            topRight = NormalizedPoint(0.55f, 0.45f),
            bottomRight = NormalizedPoint(0.55f, 0.55f),
            bottomLeft = NormalizedPoint(0.45f, 0.55f),
        )
        val result = FilterMath.computeDecodeMaxEdge(
            quad = tinyQuad,
            targetLongEdge = 1600,
            hardCap = 2400,
        )
        assertThat(result).isEqualTo(2400)
    }

    @Test
    fun buildLevelsLut_clampsBlackAndWhitePointsAndIsMonotonic() {
        val lut = FilterMath.buildLevelsLut(
            blackPoint = 40,
            whitePoint = 220,
            gamma = 1.3,
            sCurveStrength = 0.4,
        )
        assertThat(lut.size).isEqualTo(256)

        for (i in 0..40) {
            assertThat(lut[i].toInt() and 0xFF).isEqualTo(0)
        }
        for (i in 220..255) {
            assertThat(lut[i].toInt() and 0xFF).isEqualTo(255)
        }
        for (i in 1..255) {
            val prev = lut[i - 1].toInt() and 0xFF
            val curr = lut[i].toInt() and 0xFF
            assertThat(curr).isAtLeast(prev)
        }
    }

    @Test
    fun buildLevelsLut_gammaGreaterThanOne_darkensMidtonesRelativeToLinear() {
        val linear = FilterMath.buildLevelsLut(blackPoint = 0, whitePoint = 255, gamma = 1.0, sCurveStrength = 0.0)
        val darkened = FilterMath.buildLevelsLut(blackPoint = 0, whitePoint = 255, gamma = 1.5, sCurveStrength = 0.0)

        val linearMid = linear[128].toInt() and 0xFF
        val darkMid = darkened[128].toInt() and 0xFF
        assertThat(darkMid).isLessThan(linearMid)
    }

    @Test
    fun computeMidpointContrastBeta_anchorsAtMidGray() {
        assertThat(FilterMath.computeMidpointContrastBeta(0f, 1f)).isWithin(1e-6).of(0.0)
        assertThat(FilterMath.computeMidpointContrastBeta(0f, 1.5f)).isWithin(1e-6).of(-64.0)
        assertThat(FilterMath.computeMidpointContrastBeta(0.5f, 1f)).isWithin(1e-6).of(30.0)
    }
}
