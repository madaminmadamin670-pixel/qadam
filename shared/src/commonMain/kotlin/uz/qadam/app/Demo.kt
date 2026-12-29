package uz.qadam.app

import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.yearMonth
import uz.qadam.core.DayTotal
import uz.qadam.core.StepMath
import uz.qadam.core.Walk
import uz.qadam.core.sync.DayRecord
import uz.qadam.core.sync.MonthRecord
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.now
import uz.qadam.core.time.toMs

/** Two and a half months of somebody who walks most days. Only for pictures: no released app has a way in here. */
internal object Demo {
    /** The hours of an ordinary day: to work, to lunch, home and a stroll in the evening. */
    private val rhythm = listOf(0, 0, 0, 0, 0, 0, 2, 9, 14, 6, 4, 5, 10, 9, 4, 3, 4, 8, 11, 7, 3, 1, 0, 0)

    suspend fun moveIn(graph: Graph, steps: Int = 8640, goal: Int = 10_000, name: String = "Madina") = withContext(Dispatchers.IO) {
        if (graph.settings.now.owner != null) return@withContext
        graph.people.signUp(name, "madina@mail.uz", "parol12345")
        graph.people.change { copy(heightCm = 168, weightKg = 62, goal = goal, ready = true) }
        val owner = graph.settings.now.owner!!
        val today = LocalDate.now()
        val random = Random(7)
        val past = (75L downTo 1L).map { ago -> day(today.minusDays(ago), if (ago in 1..5) goal + 200 + random.nextInt(2600) else 5200 + random.nextInt(8000), goal) }
        val days = past + day(today, steps, goal, LocalTime.now().hour + 1)
        days.groupBy { it.total.date.yearMonth }.forEach { (month, list) -> graph.ledger.mergeMonth(owner, MonthRecord(month, list.associateBy { it.total.date })) }
        for ((ago, hour, minutes, count) in listOf(listOf(0, 8, 24, 2612), listOf(1, 18, 41, 4380), listOf(3, 19, 33, 3490))) {
            val start = today.minusDays(ago.toLong()).atTime(hour, 12).toMs()
            graph.ledger.saveWalk(owner, Walk("walk-$ago", start, start + minutes * 60_000L, minutes * 60, count))
        }
        graph.ledger.giveAwards(owner, graph.people.bodyNow(owner), today)
        graph.ledger.markAwardsSeen(owner)
        graph.settings.change { copy(languageChosen = true, permissionAsked = true) }
    }

    private fun day(date: LocalDate, steps: Int, goal: Int, until: Int = 24): DayRecord {
        val part = rhythm.take(until)
        val all = part.sum().coerceAtLeast(1)
        val hours = MutableList(24) { hour -> part.getOrElse(hour) { 0 } * steps / all }
        hours[until.coerceAtMost(24) - 1] += steps - hours.sum()
        return DayRecord(DayTotal(date, steps, goal, StepMath.activeMs(steps, Long.MAX_VALUE) / 1000), hours)
    }
}
