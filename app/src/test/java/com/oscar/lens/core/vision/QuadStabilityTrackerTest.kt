package com.oscar.lens.core.vision

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.junit.Test

class QuadStabilityTrackerTest {

    private fun sampleQuad(offset: Float = 0f): QuadPoints = QuadPoints(
        topLeft = NormalizedPoint(0.1f + offset, 0.1f + offset),
        topRight = NormalizedPoint(0.9f + offset, 0.1f + offset),
        bottomRight = NormalizedPoint(0.9f + offset, 0.9f + offset),
        bottomLeft = NormalizedPoint(0.1f + offset, 0.9f + offset),
    )

    @Test
    fun `steady quad triggers once after requiredStableMs and enters cooldown`() {
        val tracker = QuadStabilityTracker(
            maxCornerDelta = 0.03f,
            requiredStableMs = 1000L,
            cooldownMs = 2000L,
        )

        val f1 = tracker.onFrame(sampleQuad(0f), nowMs = 1000L)
        assertThat(f1.shouldTriggerCapture).isFalse()
        assertThat(f1.progress).isWithin(0.001f).of(0f)

        val f2 = tracker.onFrame(sampleQuad(0.01f), nowMs = 1500L)
        assertThat(f2.shouldTriggerCapture).isFalse()
        assertThat(f2.progress).isWithin(0.01f).of(0.5f)

        val f3 = tracker.onFrame(sampleQuad(0.005f), nowMs = 2000L)
        assertThat(f3.shouldTriggerCapture).isTrue()
        assertThat(f3.progress).isWithin(0.001f).of(1f)

        // During cooldown it must stay suppressed
        val f4 = tracker.onFrame(sampleQuad(0f), nowMs = 3100L)
        assertThat(f4.shouldTriggerCapture).isFalse()
        assertThat(f4.progress).isWithin(0.001f).of(0f)
    }

    @Test
    fun `movement beyond maxCornerDelta resets progress`() {
        val tracker = QuadStabilityTracker(maxCornerDelta = 0.02f, requiredStableMs = 1000L)

        tracker.onFrame(sampleQuad(0f), nowMs = 100L)
        val halfway = tracker.onFrame(sampleQuad(0.005f), nowMs = 600L)
        assertThat(halfway.progress).isGreaterThan(0.4f)

        val moved = tracker.onFrame(sampleQuad(0.08f), nowMs = 800L)
        assertThat(moved.shouldTriggerCapture).isFalse()
        assertThat(moved.progress).isWithin(0.001f).of(0f)
    }

    @Test
    fun `null quad resets progress`() {
        val tracker = QuadStabilityTracker(requiredStableMs = 1000L)
        tracker.onFrame(sampleQuad(0f), nowMs = 100L)
        tracker.onFrame(sampleQuad(0f), nowMs = 600L)

        val lost = tracker.onFrame(null, nowMs = 700L)
        assertThat(lost.shouldTriggerCapture).isFalse()
        assertThat(lost.progress).isWithin(0.001f).of(0f)
    }
}
