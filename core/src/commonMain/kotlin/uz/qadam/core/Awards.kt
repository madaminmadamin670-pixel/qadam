package uz.qadam.core

import kotlinx.datetime.LocalDate
import uz.qadam.core.time.isAfter
import uz.qadam.core.time.plusDays

enum class AwardRow { DAY, STREAK, TOTAL, WALK, MOMENT, DISTANCE }

/** Tiles of the awards wall, four in a row. [id] is stored and synced, so it must never change. */
enum class Award(val id: String, val row: AwardRow, val target: Int) {
    DAY_5K("day5k", AwardRow.DAY, 5_000),
    DAY_10K("day10k", AwardRow.DAY, 10_000),
    DAY_15K("day15k", AwardRow.DAY, 15_000),
    DAY_20K("day20k", AwardRow.DAY, 20_000),

    STREAK_3("streak3", AwardRow.STREAK, 3),
    STREAK_7("streak7", AwardRow.STREAK, 7),
    STREAK_30("streak30", AwardRow.STREAK, 30),
    STREAK_100("streak100", AwardRow.STREAK, 100),

    TOTAL_100K("total100k", AwardRow.TOTAL, 100_000),
    TOTAL_500K("total500k", AwardRow.TOTAL, 500_000),
    TOTAL_1M("total1m", AwardRow.TOTAL, 1_000_000),
    TOTAL_2M("total2m", AwardRow.TOTAL, 2_000_000),

    WALKS_1("walk1", AwardRow.WALK, 1),
    WALKS_10("walk10", AwardRow.WALK, 10),
    WALKS_50("walk50", AwardRow.WALK, 50),
    WALK_HOUR("walkhour", AwardRow.WALK, 60),

    EARLY("early", AwardRow.MOMENT, 1_000),
    EVENING("evening", AwardRow.MOMENT, 1_000),
    WINNER("winner", AwardRow.MOMENT, 3),
    DOUBLE("double", AwardRow.MOMENT, 200),

    KM_100("km100", AwardRow.DISTANCE, 100),
    KM_250("km250", AwardRow.DISTANCE, 250),
    KM_500("km500", AwardRow.DISTANCE, 500),
    KM_1000("km1000", AwardRow.DISTANCE, 1_000),
    ;

    companion object {
        fun of(id: String): Award? = entries.firstOrNull { it.id == id }
    }
}

/** Everything the awards are decided from. */
data class Facts(
    val bestDay: Int = 0,
    val bestStreak: Int = 0,
    val totalSteps: Long = 0,
    val walks: Int = 0,
    val longestWalkMin: Int = 0,
    /** Most steps before 7 a.m. and after 9 p.m. within one day. */
    val bestMorning: Int = 0,
    val bestEvening: Int = 0,
    /** Longest run of days that each beat the day before. */
    val wins: Int = 0,
    /** Best day as a percentage of its goal. */
    val bestShare: Int = 0,
    val km: Int = 0,
) {
    fun of(award: Award): Int = when (award) {
        Award.DAY_5K, Award.DAY_10K, Award.DAY_15K, Award.DAY_20K -> bestDay
        Award.STREAK_3, Award.STREAK_7, Award.STREAK_30, Award.STREAK_100 -> bestStreak
        Award.TOTAL_100K, Award.TOTAL_500K, Award.TOTAL_1M, Award.TOTAL_2M -> totalSteps.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        Award.WALKS_1, Award.WALKS_10, Award.WALKS_50 -> walks
        Award.WALK_HOUR -> longestWalkMin
        Award.EARLY -> bestMorning
        Award.EVENING -> bestEvening
        Award.WINNER -> wins
        Award.DOUBLE -> bestShare
        Award.KM_100, Award.KM_250, Award.KM_500, Award.KM_1000 -> km
    }

    fun share(award: Award): Float = (of(award).toFloat() / award.target).coerceIn(0f, 1f)

    fun earned(): Set<Award> = Award.entries.filterTo(LinkedHashSet()) { of(it) >= it.target }

    companion object {
        const val MORNING_ENDS = 7
        const val EVENING_STARTS = 21

        fun from(
            days: List<DayTotal>,
            walks: List<Walk>,
            bestMorning: Int,
            bestEvening: Int,
            today: LocalDate,
            body: Body,
        ): Facts {
            val total = days.sumOf { it.steps.toLong() }
            return Facts(
                bestDay = days.maxOfOrNull { it.steps } ?: 0,
                bestStreak = Streaks.of(days, today).best,
                totalSteps = total,
                walks = walks.size,
                longestWalkMin = walks.maxOfOrNull { it.movingSec / 60 } ?: 0,
                bestMorning = bestMorning,
                bestEvening = bestEvening,
                wins = wins(days, today),
                bestShare = days.filter { it.goal > 0 }.maxOfOrNull { (it.steps * 100L / it.goal).toInt() } ?: 0,
                km = (total * body.strideM / 1000).toInt(),
            )
        }

        /** Days in a row that each beat the previous one. The running day counts once it is ahead. */
        internal fun wins(days: List<DayTotal>, today: LocalDate): Int {
            var best = 0
            var run = 0
            var last: DayTotal? = null
            for (day in days.filter { it.steps > 0 && !it.date.isAfter(today) }.sortedBy { it.date }) {
                val before = last
                run = if (before != null && before.date.plusDays(1) == day.date && day.steps > before.steps) run + 1 else 0
                best = maxOf(best, run)
                last = day
            }
            return best
        }
    }
}
