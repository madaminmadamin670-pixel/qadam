package uz.qadam.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import uz.qadam.core.time.*

class StoryTest {
    private val today = LocalDate.of(2026, 12, 27)

    private fun day(back: Long, steps: Int, goal: Int = 8_000) = DayTotal(today.minusDays(back), steps, goal, steps / 2)
    private fun hours(back: Long, vararg steps: Pair<Int, Int>) =
        DayHours(today.minusDays(back), IntArray(24).also { h -> steps.forEach { (hour, n) -> h[hour] = n } })

    @Test
    fun `yesterday runs only as far as it had walked by this time`() {
        val past = listOf(hours(1, 9 to 2_000, 18 to 6_000), hours(2, 9 to 1_000, 18 to 1_000))
        val race = Race.at(today, LocalTime.of(18, 30), 5_600, past)
        assertEquals(5_000, race.yesterday)
        assertEquals((5_000 + 1_500) / 2, race.usual)
        assertEquals(600, race.lead)
    }

    @Test
    fun `there is nobody to race on the first day`() {
        assertEquals(Race(300, null, null), Race.at(today, LocalTime(12, 0), 300, emptyList()))
        val onlyYesterday = Race.at(today, LocalTime(23, 59, 59), 300, listOf(hours(1, 9 to 500)))
        assertEquals(500, onlyYesterday.yesterday)
        assertNull(onlyYesterday.usual)
        // A day older than a week and an empty day are not opponents.
        assertEquals(Race(300, null, null), Race.at(today, LocalTime(12, 0), 300, listOf(hours(9, 9 to 500), hours(1))))
    }

    @Test
    fun `an unfinished day neither adds to a streak nor breaks it`() {
        val days = listOf(day(0, 100), day(1, 8_000), day(2, 9_000), day(3, 7_999), day(4, 8_000), day(5, 8_000), day(6, 8_000))
        assertEquals(Streaks(current = 2, best = 3), Streaks.of(days, today))
        assertEquals(3, Streaks.of(days + day(0, 8_100), today).current)
        assertEquals(Streaks(0, 0), Streaks.of(emptyList(), today))
    }

    @Test
    fun `a day is judged by the goal it had`() =
        assertEquals(2, Streaks.of(listOf(day(0, 5_000, goal = 5_000), day(1, 8_000, goal = 8_000)), today).current)

    @Test
    fun `week starts on Monday and compares with the week before`() {
        val week = Period.of(Span.WEEK, today)
        assertEquals(LocalDate.of(2026, 12, 21), week.from)
        assertEquals(today, week.to)
        val summary = Summary.of(week, listOf(day(0, 6_000), day(1, 10_000), day(8, 4_000)), today)
        assertEquals(7, summary.bars.size)
        assertEquals(8_000, summary.average)
        assertEquals(16_000, summary.total)
        assertEquals(100, summary.change)
        assertEquals(1, summary.reachedDays)
        assertEquals(10_000, summary.best?.steps)
        assertNull(Summary.of(week, listOf(day(0, 6_000)), today).change)
    }

    @Test
    fun `month and year have the right bars`() {
        val month = Summary.of(Period.of(Span.MONTH, today), listOf(day(0, 6_000)), today)
        assertEquals(31, month.bars.size)
        assertEquals(4, month.bars.count { it.future })
        val year = Summary.of(Period.of(Span.YEAR, today), listOf(day(0, 6_000), day(1, 10_000), day(40, 3_000)), today)
        assertEquals(12, year.bars.size)
        assertEquals(8_000, year.bars[11].steps)
        assertTrue(year.bars[11].reached)
        assertEquals(3_000, year.bars[10].steps)
        assertEquals(Period.of(Span.YEAR, LocalDate.of(2025, 5, 5)), year.period.previous())
        assertEquals(LocalDate.of(2027, 1, 31), month.period.next().to)
    }

    @Test
    fun `awards follow from the history`() {
        val days = listOf(day(0, 16_000), day(1, 9_000), day(2, 8_500), day(3, 8_100), day(4, 100))
        val walks = listOf(Walk("a", 0, 4_000_000, 3_700, 6_000))
        val facts = Facts.from(days, walks, bestMorning = 1_200, bestEvening = 0, today = today, body = Body())
        assertEquals(
            setOf(
                Award.DAY_5K, Award.DAY_10K, Award.DAY_15K, Award.STREAK_3, Award.WALKS_1, Award.WALK_HOUR,
                Award.EARLY, Award.WINNER, Award.DOUBLE,
            ),
            facts.earned(),
        )
        assertEquals(4, facts.wins)
        assertEquals(0.8f, facts.share(Award.DAY_20K))
        assertEquals(24, Award.entries.size)
        assertEquals(24, Award.entries.map { it.id }.toSet().size)
    }

    @Test
    fun `pace and cadence of a walk`() {
        val walk = Walk("a", 0, 1_800_000, 1_500, 2_600)
        assertEquals(104, walk.cadence)
        assertEquals(820, walk.paceSec(Body(170, 70)))
        assertNull(walk.copy(steps = 10).paceSec(Body()))
    }
}
