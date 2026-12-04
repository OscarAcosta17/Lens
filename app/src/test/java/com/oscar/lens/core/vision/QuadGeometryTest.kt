package com.oscar.lens.core.vision

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.junit.Test

class QuadGeometryTest {

    @Test
    fun `orderCorners sorts shuffled points into TL TR BR BL`() {
        val shuffled = listOf(
            NormalizedPoint(0.9f, 0.85f), // BR
            NormalizedPoint(0.1f, 0.12f), // TL
            NormalizedPoint(0.15f, 0.88f), // BL
            NormalizedPoint(0.88f, 0.1f), // TR
        )

        val ordered = QuadGeometry.orderCorners(shuffled)

        assertThat(ordered.topLeft).isEqualTo(NormalizedPoint(0.1f, 0.12f))
        assertThat(ordered.topRight).isEqualTo(NormalizedPoint(0.88f, 0.1f))
        assertThat(ordered.bottomRight).isEqualTo(NormalizedPoint(0.9f, 0.85f))
        assertThat(ordered.bottomLeft).isEqualTo(NormalizedPoint(0.15f, 0.88f))
    }

    @Test
    fun `isValidDocumentQuad rejects tiny area and concave shapes`() {
        val tiny = QuadPoints(
            topLeft = NormalizedPoint(0.1f, 0.1f),
            topRight = NormalizedPoint(0.2f, 0.1f),
            bottomRight = NormalizedPoint(0.2f, 0.2f),
            bottomLeft = NormalizedPoint(0.1f, 0.2f),
        )
        assertThat(QuadGeometry.isValidDocumentQuad(tiny, minAreaRatio = 0.08f)).isFalse()

        val bowTie = QuadPoints(
            topLeft = NormalizedPoint(0.1f, 0.1f),
            topRight = NormalizedPoint(0.9f, 0.9f),
            bottomRight = NormalizedPoint(0.9f, 0.1f),
            bottomLeft = NormalizedPoint(0.1f, 0.9f),
        )
        assertThat(QuadGeometry.isValidDocumentQuad(bowTie)).isFalse()
    }

    @Test
    fun `isValidDocumentQuad accepts full document sheet`() {
        assertThat(QuadGeometry.isValidDocumentQuad(QuadPoints.FULL)).isTrue()
    }

    @Test
    fun `computeTargetSize caps long edge while preserving aspect ratio`() {
        val (w, h) = QuadGeometry.computeTargetSize(
            quad = QuadPoints.FULL,
            srcWidth = 3000,
            srcHeight = 4000,
            maxLongEdge = 2400,
        )

        assertThat(h).isEqualTo(2400)
        assertThat(w).isEqualTo(1800)
    }

    @Test
    fun `smoothQuad interpolates smoothly between frames`() {
        val prev = QuadPoints.FULL
        val curr = QuadPoints(
            topLeft = NormalizedPoint(0.2f, 0.2f),
            topRight = NormalizedPoint(0.8f, 0.2f),
            bottomRight = NormalizedPoint(0.8f, 0.8f),
            bottomLeft = NormalizedPoint(0.2f, 0.8f),
        )

        val smoothed = QuadGeometry.smoothQuad(prev, curr, alpha = 0.5f)!!
        assertThat(smoothed.topLeft.x).isWithin(0.001f).of(0.1f)
        assertThat(smoothed.bottomRight.y).isWithin(0.001f).of(0.9f)
    }

    @Test
    fun `splitBookQuad divides spread down center into two valid halves`() {
        val spread = QuadPoints(
            topLeft = NormalizedPoint(0.1f, 0.2f),
            topRight = NormalizedPoint(0.9f, 0.2f),
            bottomRight = NormalizedPoint(0.9f, 0.8f),
            bottomLeft = NormalizedPoint(0.1f, 0.8f),
        )

        val (left, right) = QuadGeometry.splitBookQuad(spread)

        assertThat(left.topRight.x).isWithin(0.001f).of(0.5f)
        assertThat(left.bottomRight.x).isWithin(0.001f).of(0.5f)
        assertThat(right.topLeft).isEqualTo(left.topRight)
        assertThat(right.bottomLeft).isEqualTo(left.bottomRight)
        assertThat(QuadGeometry.isValidDocumentQuad(left)).isTrue()
        assertThat(QuadGeometry.isValidDocumentQuad(right)).isTrue()

        val totalArea = QuadGeometry.normalizedArea(spread)
        val halvesArea = QuadGeometry.normalizedArea(left) + QuadGeometry.normalizedArea(right)
        assertThat(halvesArea).isWithin(0.0001f).of(totalArea)
    }

    @Test
    fun `rotatePointClockwise and unrotatePoint round trip cleanly across all quadrants`() {
        val original = NormalizedPoint(0.2f, 0.35f)
        for (deg in listOf(0, 90, 180, 270)) {
            val rotated = QuadGeometry.rotatePointClockwise(original, deg)
            val restored = QuadGeometry.unrotatePoint(rotated, deg)
            assertThat(restored.x).isWithin(0.0001f).of(original.x)
            assertThat(restored.y).isWithin(0.0001f).of(original.y)
        }

        val quad = QuadPoints(
            topLeft = NormalizedPoint(0.1f, 0.2f),
            topRight = NormalizedPoint(0.8f, 0.2f),
            bottomRight = NormalizedPoint(0.8f, 0.9f),
            bottomLeft = NormalizedPoint(0.1f, 0.9f),
        )
        val rotated90 = QuadGeometry.rotateQuadForDisplay(quad, 90)
        assertThat(rotated90.topLeft.x).isWithin(0.0001f).of(0.8f)
        assertThat(rotated90.topLeft.y).isWithin(0.0001f).of(0.1f)
        assertThat(rotated90.bottomRight.x).isWithin(0.0001f).of(0.1f)
        assertThat(rotated90.bottomRight.y).isWithin(0.0001f).of(0.8f)
    }

    @Test
    fun `translateDisplayEdge moves both endpoints vertically for horizontal edge and horizontally for vertical edge`() {
        val quad = QuadPoints(
            topLeft = NormalizedPoint(0.2f, 0.2f),
            topRight = NormalizedPoint(0.8f, 0.25f),
            bottomRight = NormalizedPoint(0.85f, 0.8f),
            bottomLeft = NormalizedPoint(0.15f, 0.75f),
        )

        val movedBottom = QuadGeometry.translateDisplayEdge(
            displayQuad = quad,
            edge = QuadEdge.BOTTOM,
            dx = 0.08f,
            dy = -0.1f,
        )
        assertThat(movedBottom.bottomLeft.x).isWithin(0.0001f).of(0.15f)
        assertThat(movedBottom.bottomRight.x).isWithin(0.0001f).of(0.85f)
        assertThat(movedBottom.bottomLeft.y).isWithin(0.0001f).of(0.65f)
        assertThat(movedBottom.bottomRight.y).isWithin(0.0001f).of(0.70f)
        assertThat(movedBottom.topLeft).isEqualTo(quad.topLeft)
        assertThat(movedBottom.topRight).isEqualTo(quad.topRight)

        val movedRight = QuadGeometry.translateDisplayEdge(
            displayQuad = quad,
            edge = QuadEdge.RIGHT,
            dx = -0.1f,
            dy = 0.12f,
        )
        assertThat(movedRight.topRight.x).isWithin(0.0001f).of(0.70f)
        assertThat(movedRight.bottomRight.x).isWithin(0.0001f).of(0.75f)
        assertThat(movedRight.topRight.y).isWithin(0.0001f).of(0.25f)
        assertThat(movedRight.bottomRight.y).isWithin(0.0001f).of(0.80f)
    }

    @Test
    fun `translateDisplayEdge clamps uniformly at border and prevents crossing opposite edge`() {
        val tiltedBottom = QuadPoints(
            topLeft = NormalizedPoint(0.2f, 0.2f),
            topRight = NormalizedPoint(0.8f, 0.2f),
            bottomRight = NormalizedPoint(0.8f, 0.9f),
            bottomLeft = NormalizedPoint(0.2f, 0.75f),
        )

        val clampedAtBottom = QuadGeometry.translateDisplayEdge(
            displayQuad = tiltedBottom,
            edge = QuadEdge.BOTTOM,
            dx = 0f,
            dy = 0.25f,
        )
        assertThat(clampedAtBottom.bottomRight.y).isWithin(0.0001f).of(1.0f)
        assertThat(clampedAtBottom.bottomLeft.y).isWithin(0.0001f).of(0.85f)

        val preventedFlip = QuadGeometry.translateDisplayEdge(
            displayQuad = tiltedBottom,
            edge = QuadEdge.BOTTOM,
            dx = 0f,
            dy = -0.8f,
        )
        assertThat(preventedFlip).isEqualTo(tiltedBottom)
    }

    @Test
    fun `translateDisplayEdge works seamlessly when image is rotated 90 degrees`() {
        val orig = QuadPoints(
            topLeft = NormalizedPoint(0.2f, 0.2f),
            topRight = NormalizedPoint(0.8f, 0.2f),
            bottomRight = NormalizedPoint(0.8f, 0.8f),
            bottomLeft = NormalizedPoint(0.2f, 0.8f),
        )
        val display = QuadGeometry.rotateQuadForDisplay(orig, 90)
        // After 90 deg CW rotation, topRight->bottomRight lies horizontally along the bottom visual edge (y = 0.8)
        val updatedDisplay = QuadGeometry.translateDisplayEdge(
            displayQuad = display,
            edge = QuadEdge.RIGHT,
            dx = 0f,
            dy = -0.1f,
        )
        val updatedOrig = QuadGeometry.unrotateQuadFromDisplay(updatedDisplay, 90)

        assertThat(updatedOrig.topRight.x).isWithin(0.0001f).of(0.7f)
        assertThat(updatedOrig.bottomRight.x).isWithin(0.0001f).of(0.7f)
        assertThat(updatedOrig.topLeft.x).isWithin(0.0001f).of(0.2f)
        assertThat(updatedOrig.bottomLeft.x).isWithin(0.0001f).of(0.2f)
    }

    @Test
    fun `computeLoupeRegion computes centered zoom crop and clips safely near edges`() {
        val centerRegion = QuadGeometry.computeLoupeRegion(
            focus = NormalizedPoint(0.5f, 0.5f),
            bitmapWidth = 2000,
            bitmapHeight = 3000,
            fittedWidthPx = 1000f,
            loupeDiameterPx = 300f,
            zoom = 2.5f,
        )
        assertThat(centerRegion).isNotNull()
        assertThat(centerRegion!!.srcW).isEqualTo(240)
        assertThat(centerRegion.srcH).isEqualTo(240)
        assertThat(centerRegion.srcX).isEqualTo(880)
        assertThat(centerRegion.srcY).isEqualTo(1380)
        assertThat(centerRegion.dstX).isEqualTo(0)
        assertThat(centerRegion.dstY).isEqualTo(0)
        assertThat(centerRegion.dstW).isEqualTo(300)
        assertThat(centerRegion.dstH).isEqualTo(300)

        val cornerRegion = QuadGeometry.computeLoupeRegion(
            focus = NormalizedPoint(0f, 0f),
            bitmapWidth = 2000,
            bitmapHeight = 3000,
            fittedWidthPx = 1000f,
            loupeDiameterPx = 300f,
            zoom = 2.5f,
        )
        assertThat(cornerRegion).isNotNull()
        assertThat(cornerRegion!!.srcX).isEqualTo(0)
        assertThat(cornerRegion.srcY).isEqualTo(0)
        assertThat(cornerRegion.srcW).isEqualTo(120)
        assertThat(cornerRegion.srcH).isEqualTo(120)
        assertThat(cornerRegion.dstX).isEqualTo(150)
        assertThat(cornerRegion.dstY).isEqualTo(150)
        assertThat(cornerRegion.dstW).isEqualTo(150)
        assertThat(cornerRegion.dstH).isEqualTo(150)
    }
}
