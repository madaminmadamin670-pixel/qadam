package uz.qadam.core

import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.yearMonth
import uz.qadam.core.time.isAfter
import uz.qadam.core.time.isBefore
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.plusDays
import uz.qadam.core.time.plusMonths

enum class Span { WEEK, MONTH, YEAR }

data class Period(val span: Span, val from: LocalDate, val to: LocalDate) {
    fun previous(): Period = of(span, from.minusDays(1))
    fun next(): Period = of(span, to.plusDays(1))
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(from) && !date.isAfter(to)

    companion object {
        fun of(span: Span, day: LocalDate): Period = when (span) {
            Span.WEEK -> day.minusDays(day.dayOfWeek.isoDayNumber - 1L).let { Period(span, it, it.plusDays(6)) }
            Span.MONTH -> day.yearMonth.let { Period(span, it.firstDay, it.lastDay) }
            Span.YEAR -> Period(span, LocalDate(day.year, 1, 1), LocalDate(day.year, 12, 31))
        }
    }
}

/** One bar of a chart: a day, or a month with its daily average. */
data class Bar(val from: LocalDate, val steps: Int, val reached: Boolean, val future: Boolean)

data class Summary(
    val period: Period,
    val bars: List<Bar>,
    val total: Int,
    /** Average over the days that have steps, so the days before the app was installed do not drag it down. */
    val average: Int,
    val activeSec: Int,
    val best: DayTotal?,
    val reachedDays: Int,
    val countedDays: Int,
    /** Change of the average against the previous period, in percent. */
    val change: Int?,
) {
    val empty: Boolean get() = total == 0

    companion object {
        fun of(period: Period, days: Collection<DayTotal>, today: LocalDate): Summary {
            val byDate = days.associateBy { it.date }
            val mine = days.filter { it.date in period && it.steps > 0 }
            val average = mine.averageSteps()
            val before = period.previous().let { previous -> days.filter { it.date in previous && it.steps > 0 } }.averageSteps()
            return Summary(
                period = period,
                bars = if (period.span == Span.YEAR) months(period, mine, today) else dates(period, byDate, today),
                total = mine.sumOf { it.steps },
                average = average,
                activeSec = mine.sumOf { it.activeSec },
                best = mine.maxByOrNull { it.steps },
                reachedDays = mine.count { it.reached },
                countedDays = mine.size,
                change = if (before > 0 && average > 0) ((average - before) * 100.0 / before).roundToInt() else null,
            )
        }

        private fun dates(period: Period, days: Map<LocalDate, DayTotal>, today: LocalDate): List<Bar> =
            generateSequence(period.from) { it.plusDays(1) }.takeWhile { !it.isAfter(period.to) }.map { date ->
                val day = days[date]
                Bar(date, day?.steps ?: 0, day?.reached == true, date.isAfter(today))
            }.toList()

        private fun months(period: Period, days: List<DayTotal>, today: LocalDate): List<Bar> =
            (0L..11L).map { n ->
                val first = period.from.plusMonths(n)
                val month = days.filter { it.date.month.number == first.month.number }
                val average = month.averageSteps()
                val goal = if (month.isEmpty()) 0 else month.map { it.goal }.average().toInt()
                Bar(first, average, goal in 1..average, first.isAfter(today))
            }

        private fun List<DayTotal>.averageSteps(): Int = if (isEmpty()) 0 else map { it.steps }.average().roundToInt()
    }
}

/** A walk the person started and finished by hand. Times are wall clock milliseconds. */
data class Walk(
    val id: String,
    val startedAt: Long,
    val endedAt: Long,
    /** Time without the pauses. */
    val movingSec: Int,
    val steps: Int,
    val deleted: Boolean = false,
) {
    val cadence: Int get() = if (movingSec > 0) (steps * 60.0 / movingSec).roundToInt() else 0

    /** Seconds per kilometre, or null when the distance is too short to say anything. */
    fun paceSec(body: Body): Int? {
        val km = body.metres(steps) / 1000
        return if (km < 0.05 || movingSec <= 0) null else (movingSec / km).roundToInt()
    }
}
