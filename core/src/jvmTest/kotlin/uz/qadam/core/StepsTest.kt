package uz.qadam.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import uz.qadam.core.time.*

private const val MIN = 60_000L
private const val HOUR = 60 * MIN
private val TASHKENT = TimeZoneContext.System.get("Asia/Tashkent")

private fun at(text: String) = LocalDateTime.parse(text).toMs(TASHKENT)

class StepsTest {
    private val base = Mark(total = 1_000, boot = 4, at = at("2026-12-27T10:00:00"), up = 5 * HOUR)

    private fun later(steps: Long, ms: Long) = base.copy(total = base.total + steps, at = base.at + ms, up = base.up + ms)

    @Test
    fun `first reading only sets the baseline`() = assertEquals(0, StepMath.stepsSince(null, base))

    @Test
    fun `steps are the difference between readings`() =
        assertEquals(35, StepMath.stepsSince(base, later(35, 20_000)))

    @Test
    fun `after a reboot the whole counter is new`() {
        val rebooted = Mark(total = 240, boot = 5, at = base.at + 2 * HOUR, up = HOUR)
        assertEquals(240, StepMath.stepsSince(base, rebooted))
        assertEquals(HOUR, StepMath.gapMs(base, rebooted))
    }

    @Test
    fun `a late reading is ignored and does not count as a reboot`() {
        val late = base.copy(total = 990, up = base.up - 1_000)
        assertTrue(StepMath.isStale(base, late))
        assertEquals(0, StepMath.stepsSince(base, late))
        assertFalse(StepMath.isStale(base, base.copy(total = 12)))
    }

    @Test
    fun `an impossible jump is cut to what a person can walk`() =
        assertEquals(200, StepMath.stepsSince(base, later(1_000_000, 20_000)))

    @Test
    fun `changing the clock does not change the gap`() {
        val moved = later(60, 30_000).copy(at = base.at - 9 * HOUR)
        assertEquals(30_000, StepMath.gapMs(base, moved))
        assertEquals(60, StepMath.stepsSince(base, moved))
    }

    @Test
    fun `live steps land in the current hour`() {
        val slices = StepMath.spread(30, at("2026-12-27T17:42:10"), 20_000, TASHKENT)
        assertEquals(listOf(Slice(LocalDate.of(2026, 12, 27), 17, 30, 20_000)), slices)
    }

    @Test
    fun `steps around midnight are shared between the days`() {
        val slices = StepMath.spread(40, at("2026-12-28T00:00:05"), 20_000, TASHKENT)
        assertEquals(
            listOf(Slice(LocalDate.of(2026, 12, 27), 23, 30, 15_000), Slice(LocalDate.of(2026, 12, 28), 0, 10, 5_000)),
            slices,
        )
    }

    @Test
    fun `a long gap is spread over waking hours and loses nothing`() {
        val slices = StepMath.spread(9_000, at("2026-12-28T09:30:00"), 24 * HOUR, TASHKENT)
        assertEquals(9_000, slices.sumOf { it.steps })
        val night = slices.filter { it.hour < 7 }.sumOf { it.steps }
        assertTrue(night < 150, "night got $night")
        val yesterday = slices.filter { it.date == LocalDate.of(2026, 12, 27) }.sumOf { it.steps }
        assertTrue(yesterday in 7_000..8_000, "yesterday got $yesterday")
    }

    @Test
    fun `active time follows the clock while walking and the cadence after a gap`() {
        assertEquals(20_000, StepMath.activeMs(35, 20_000))
        assertEquals(540, StepMath.activeMs(1, 540))
        assertEquals(600, StepMath.activeMs(1, 20_000))
        assertEquals(1_800_000, StepMath.activeMs(3_000, 5 * HOUR))
    }

    @Test
    fun `body estimates match the published equations`() {
        val body = Body(170, 70)
        assertEquals(4_392.0, body.metres(6_240), 1.0)
        assertEquals(225, body.kcal(6_240, 58 * 60))
        // The same distance run costs clearly more than walked.
        assertTrue(body.kcal(6_240, 25 * 60) > 330)
        assertEquals(0, body.kcal(0, 0))
    }

    @Test
    fun `goal is suggested only from enough recent days`() {
        val today = LocalDate.of(2026, 12, 27)
        val days = (1L..6L).map { DayTotal(today.minusDays(it), 9_800, 8_000) }
        assertEquals(11_000, Goals.suggest(days, today, 8_000))
        assertNull(Goals.suggest(days, today, 11_000))
        assertNull(Goals.suggest(days.take(4), today, 8_000))
        assertEquals(1_000, Goals.clean(3))
        assertEquals(8_000, Goals.clean(8_499))
    }
}
