package com.oscar.lens.data.local.db

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.junit.Test

class RecipeJsonCodecTest {

    @Test
    fun `encode and decode preserve normalized quad coordinates`() {
        val original = QuadPoints(
            topLeft = NormalizedPoint(0.123f, 0.085f),
            topRight = NormalizedPoint(0.892f, 0.101f),
            bottomRight = NormalizedPoint(0.915f, 0.942f),
            bottomLeft = NormalizedPoint(0.077f, 0.903f),
        )

        val json = RecipeJsonCodec.encodeQuad(original)
        val decoded = RecipeJsonCodec.decodeQuad(json)

        assertThat(decoded.topLeft.x).isWithin(0.0001f).of(original.topLeft.x)
        assertThat(decoded.topLeft.y).isWithin(0.0001f).of(original.topLeft.y)
        assertThat(decoded.topRight.x).isWithin(0.0001f).of(original.topRight.x)
        assertThat(decoded.bottomRight.y).isWithin(0.0001f).of(original.bottomRight.y)
        assertThat(decoded.bottomLeft.x).isWithin(0.0001f).of(original.bottomLeft.x)
    }

    @Test
    fun `decodeQuad falls back safely to FULL on malformed json`() {
        assertThat(RecipeJsonCodec.decodeQuad(null)).isEqualTo(QuadPoints.FULL)
        assertThat(RecipeJsonCodec.decodeQuad("")).isEqualTo(QuadPoints.FULL)
        assertThat(RecipeJsonCodec.decodeQuad("{broken json")).isEqualTo(QuadPoints.FULL)
        assertThat(RecipeJsonCodec.decodeQuad("""{"tl":[0.1]}""")).isEqualTo(QuadPoints.FULL)
    }

    @Test
    fun `encodeQuad clamps out of range coordinates`() {
        val outOfBounds = QuadPoints(
            topLeft = NormalizedPoint(-0.5f, 1.5f),
            topRight = NormalizedPoint(2.0f, -0.1f),
            bottomRight = NormalizedPoint(1.2f, 1.2f),
            bottomLeft = NormalizedPoint(-0.2f, 0.5f),
        )

        val decoded = RecipeJsonCodec.decodeQuad(RecipeJsonCodec.encodeQuad(outOfBounds))
        assertThat(decoded.topLeft.x).isEqualTo(0f)
        assertThat(decoded.topLeft.y).isEqualTo(1f)
        assertThat(decoded.topRight.x).isEqualTo(1f)
        assertThat(decoded.topRight.y).isEqualTo(0f)
    }
}
