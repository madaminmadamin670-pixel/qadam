package uz.qadam.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import uz.qadam.core.time.isBefore
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.plusDays

/** Steps of one day, hour by hour. */
class DayHours(val date: LocalDate, val hours: IntArray) {
    val total: Int get() = hours.sum()

    /** Steps taken by [at], assuming an even pace within the running hour. */
    fun by(at: LocalTime): Int =
        hours.take(at.hour).sum() + (hours[at.hour] * (at.minute * 60 + at.second) / 3600)
}

/**
 * Three runners on one track: you now, you yesterday at this time, and you on a usual day at this time.
 * A runner is null when there is no day to compare with yet.
 */
data class Race(val today: Int, val yesterday: Int?, val usual: Int?) {
    val lead: Int? get() = yesterday?.let { today - it }

    companion object {
        const val USUAL_DAYS = 7L

        fun at(today: LocalDate, time: LocalTime, steps: Int, past: List<DayHours>): Race {
            val days = past.filter { it.total > 0 && it.date.isBefore(today) && !it.date.isBefore(today.minusDays(USUAL_DAYS)) }
            val yesterday = days.firstOrNull { it.date == today.minusDays(1) }?.by(time)
            val usual = if (days.size >= 2) days.map { it.by(time) }.average().toInt() else null
            return Race(steps, yesterday, usual)
        }
    }
}

data class Streaks(val current: Int, val best: Int) {
    companion object {
        /** Today does not break a streak until it is over. */
        fun of(days: Collection<DayTotal>, today: LocalDate): Streaks {
            val reached = days.filter { it.reached }.mapTo(HashSet()) { it.date }
            var day = if (today in reached) today else today.minusDays(1)
            var current = 0
            while (day in reached) {
                current++
                day = day.minusDays(1)
            }
            var best = 0
            var run = 0
            var last: LocalDate? = null
            for (date in reached.sorted()) {
                run = if (last != null && date == last.plusDays(1)) run + 1 else 1
                best = maxOf(best, run)
                last = date
            }
            return Streaks(current, best)
        }
    }
}
