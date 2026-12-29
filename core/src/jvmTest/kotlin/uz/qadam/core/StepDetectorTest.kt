package uz.qadam.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Synthetic signals only: they check the logic, not how a particular phone behaves in a pocket. */
class StepDetectorTest {
    private val g = 9.81

    private fun run(seconds: Int, hz: Int = 50, seed: Int = 1, noise: Double = 0.25, signal: (Double) -> Double): Int {
        val detector = StepDetector()
        val random = Random(seed)
        // Any fixed orientation: only the size of the vector may matter.
        val (ax, ay, az) = Triple(0.48, 0.6, 0.64)
        var steps = 0
        for (i in 0 until seconds * hz) {
            val size = g + signal(i / hz.toDouble())
            fun jitter() = (random.nextDouble() - 0.5) * 2 * noise
            steps += detector.onSample(
                1_000_000_000L + i * 1_000_000_000L / hz,
                (size * ax + jitter()).toFloat(), (size * ay + jitter()).toFloat(), (size * az + jitter()).toFloat(),
            )
        }
        return steps
    }

    private fun walk(cadence: Double, strength: Double): (Double) -> Double =
        { t -> strength * sin(2 * PI * cadence * t) + strength * 0.35 * cos(4 * PI * cadence * t) }

    @Test
    fun `walking at different speeds is counted within five percent`() {
        for ((cadence, strength) in listOf(1.5 to 1.6, 1.8 to 2.2, 2.0 to 3.0, 2.6 to 6.0)) for (hz in listOf(25, 50, 100)) {
            val expected = (cadence * 120).toInt()
            val counted = run(120, hz, signal = walk(cadence, strength))
            assertTrue(abs(counted - expected) <= expected * 0.05, "$cadence steps/s at $hz Hz: $counted of $expected")
        }
    }

    @Test
    fun `a phone on a table counts nothing`() = assertEquals(0, run(300) { 0.0 })

    @Test
    fun `engine vibration counts nothing`() = assertEquals(0, run(300, noise = 0.4) { t -> 0.5 * sin(2 * PI * 13 * t) })

    @Test
    fun `picking the phone up now and then counts nothing`() =
        assertEquals(0, run(300) { t -> if (t % 20 < 1.2) 3 * sin(2 * PI * 1.7 * t) else 0.0 })
}
