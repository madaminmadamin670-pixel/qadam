package uz.qadam.core

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Counts steps from raw accelerometer samples, for phones without a step counter chip.
 *
 * Gravity is removed with a slow average and jitter with a fast one. What is left rises and falls once
 * per step, so a step is a peak that is high enough and comes at a walking rhythm. Nothing is reported
 * until [WARM_UP] such peaks follow each other, otherwise picking up the phone would count as walking.
 */
class StepDetector {
    private var gravity = Double.NaN
    private var smooth = 0.0
    private var before = 0.0
    private var rising = false
    private var low = 0.0
    private var lastSampleNs = 0L
    private var lastPeakNs = 0L
    private var usualSwing = MIN_SWING
    private var usualGapNs = 0L
    private var pending = 0

    /** Returns how many steps this sample completes; more than one only at the end of the warm-up. */
    fun onSample(timeNs: Long, x: Float, y: Float, z: Float): Int {
        val size = sqrt((x * x + y * y + z * z).toDouble())
        val dt = if (lastSampleNs == 0L) 0.02 else ((timeNs - lastSampleNs) / 1e9).coerceIn(0.001, 0.5)
        lastSampleNs = timeNs
        if (gravity.isNaN()) gravity = size
        gravity += (size - gravity) * (dt / (GRAVITY_S + dt))
        before = smooth
        smooth += (size - gravity - smooth) * (dt / (JITTER_S + dt))

        if (smooth > before) {
            if (!rising) low = before
            rising = true
            return 0
        }
        if (!rising) return if (timeNs - lastPeakNs > MAX_GAP_NS) forget() else 0
        rising = false
        return onPeak(timeNs, swing = before - low)
    }

    private fun onPeak(timeNs: Long, swing: Double): Int {
        if (swing < max(MIN_SWING, usualSwing * 0.45)) return 0
        val gap = timeNs - lastPeakNs
        if (gap < MIN_GAP_NS) return 0
        lastPeakNs = timeNs
        usualSwing = (usualSwing * 0.8 + swing * 0.2).coerceAtMost(MAX_SWING)

        val steady = usualGapNs == 0L || gap in usualGapNs / 2..usualGapNs * 2
        if (gap > MAX_GAP_NS || !steady) {
            pending = 1
            usualGapNs = 0
            return 0
        }
        usualGapNs = if (usualGapNs == 0L) gap else (usualGapNs * 3 + gap) / 4
        if (pending >= WARM_UP) return 1
        pending++
        return if (pending == WARM_UP) WARM_UP else 0
    }

    private fun forget(): Int {
        pending = 0
        usualGapNs = 0
        usualSwing = MIN_SWING
        return 0
    }

    private companion object {
        const val WARM_UP = 8
        const val GRAVITY_S = 0.8
        const val JITTER_S = 0.06
        const val MIN_SWING = 0.9
        const val MAX_SWING = 6.0
        const val MIN_GAP_NS = 260_000_000L
        const val MAX_GAP_NS = 1_600_000_000L
    }
}
