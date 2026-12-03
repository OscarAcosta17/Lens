package com.oscar.lens.core.vision

import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import kotlin.math.hypot
import kotlin.math.max

data class StabilitySnapshot(
    val progress: Float,
    val shouldTriggerCapture: Boolean,
)

/**
 * Tracks how long a detected document quad remains steady enough to trigger auto-capture.
 */
class QuadStabilityTracker(
    private val maxCornerDelta: Float = 0.03f,
    private val requiredStableMs: Long = 1000L,
    private val cooldownMs: Long = 2200L,
) {
    private var anchor: QuadPoints? = null
    private var stableSinceMs: Long = 0L
    private var cooldownUntilMs: Long = 0L

    fun onFrame(quad: QuadPoints?, nowMs: Long): StabilitySnapshot {
        if (nowMs < cooldownUntilMs || quad == null) {
            anchor = null
            stableSinceMs = 0L
            return StabilitySnapshot(progress = 0f, shouldTriggerCapture = false)
        }

        val currentAnchor = anchor
        if (currentAnchor == null) {
            anchor = quad
            stableSinceMs = nowMs
            return StabilitySnapshot(progress = 0f, shouldTriggerCapture = false)
        }

        val maxDelta = maxCornerDistance(currentAnchor, quad)
        if (maxDelta > maxCornerDelta) {
            anchor = quad
            stableSinceMs = nowMs
            return StabilitySnapshot(progress = 0f, shouldTriggerCapture = false)
        }

        val elapsed = (nowMs - stableSinceMs).coerceAtLeast(0L)
        return if (elapsed >= requiredStableMs) {
            cooldownUntilMs = nowMs + cooldownMs
            anchor = null
            stableSinceMs = 0L
            StabilitySnapshot(progress = 1f, shouldTriggerCapture = true)
        } else {
            val progress = (elapsed.toFloat() / requiredStableMs.toFloat()).coerceIn(0f, 1f)
            StabilitySnapshot(progress = progress, shouldTriggerCapture = false)
        }
    }

    fun notifyCaptureStarted(nowMs: Long) {
        cooldownUntilMs = nowMs + cooldownMs
        anchor = null
        stableSinceMs = 0L
    }

    fun reset() {
        anchor = null
        stableSinceMs = 0L
        cooldownUntilMs = 0L
    }

    private fun maxCornerDistance(a: QuadPoints, b: QuadPoints): Float {
        fun dist(p1: NormalizedPoint, p2: NormalizedPoint): Float =
            hypot((p1.x - p2.x).toDouble(), (p1.y - p2.y).toDouble()).toFloat()

        return max(
            max(dist(a.topLeft, b.topLeft), dist(a.topRight, b.topRight)),
            max(dist(a.bottomRight, b.bottomRight), dist(a.bottomLeft, b.bottomLeft)),
        )
    }
}
