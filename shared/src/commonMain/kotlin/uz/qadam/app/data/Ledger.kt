package uz.qadam.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import uz.qadam.core.Award
import uz.qadam.core.Body
import uz.qadam.core.DayHours
import uz.qadam.core.DayTotal
import uz.qadam.core.Facts
import uz.qadam.core.Mark
import uz.qadam.core.Slice
import uz.qadam.core.StepMath
import uz.qadam.core.Walk
import uz.qadam.core.sync.DayRecord
import uz.qadam.core.sync.MonthRecord
import uz.qadam.core.time.hereZone
import uz.qadam.core.time.ofEpochDay
import uz.qadam.core.time.toEpochDay
import uz.qadam.core.time.wallClock

/**
 * The history of steps.
 *
 * @param install a name for this copy of the app: a backup may put the database on another phone, where the last reading means nothing
 */
class Ledger(private val dao: StepsDao, install: () -> String) {
    private val install: String by lazy(install)

    class Added(val steps: Int, val before: DayTotal?, val after: DayTotal)

    suspend fun lastMark(): Mark? = dao.mark(install)?.mark()

    /** The next reading becomes the new baseline: steps taken in between belong to nobody. */
    suspend fun startOver() = dao.clearMark()

    /** @param longestGapMs the steps cannot be older than this, or null when they were counted while the app was dead */
    suspend fun record(owner: String, goal: Int, now: Mark, longestGapMs: Long?): Added? {
        val last = lastMark()
        if (last != null && (now.total == last.total && now.boot == last.boot || StepMath.isStale(last, now))) return null
        val steps = StepMath.stepsSince(last, now)
        val gap = if (last == null) 0 else StepMath.gapMs(last, now).coerceAtMost(longestGapMs ?: Long.MAX_VALUE)
        val slices = StepMath.spread(steps, now.at, gap, hereZone())
        return record(owner, goal, slices, now)
    }

    /** [slices] are steps nobody has written down yet, and [now] is the moment up to which that is so. */
    suspend fun record(owner: String, goal: Int, slices: List<Slice>, now: Mark): Added? {
        val row = MarkRow(1, install, now.total, now.boot, now.at, now.up)
        if (slices.isEmpty()) {
            dao.saveMark(row)
            return null
        }
        val today = slices.last().date.toEpochDay()
        val before = dao.dayNow(owner, today)?.total()
        dao.record(owner, goal, slices, row)
        return Added(slices.sumOf { it.steps }, before, dao.dayNow(owner, today)!!.total())
    }

    fun days(owner: String): Flow<List<DayTotal>> = dao.days(owner).map { rows -> rows.map(DayRow::total) }

    suspend fun dayNow(owner: String, date: LocalDate): DayTotal? = dao.dayNow(owner, date.toEpochDay())?.total()

    suspend fun daysNow(owner: String): List<DayTotal> = dao.daysNow(owner, 0, Long.MAX_VALUE).map(DayRow::total)

    fun hours(owner: String, from: LocalDate, to: LocalDate): Flow<List<DayHours>> =
        dao.hours(owner, from.toEpochDay(), to.toEpochDay()).map(::byDay)

    suspend fun hoursNow(owner: String, from: LocalDate, to: LocalDate): List<DayHours> =
        byDay(dao.hoursNow(owner, from.toEpochDay(), to.toEpochDay()))

    private fun byDay(rows: List<HourRow>): List<DayHours> = rows.groupBy { it.date }.map { (date, hours) ->
        DayHours(LocalDate.ofEpochDay(date), IntArray(24).also { all -> hours.forEach { all[it.hour] = it.steps } })
    }

    suspend fun setGoal(owner: String, from: LocalDate, goal: Int) = dao.setGoal(owner, from.toEpochDay(), goal)

    fun walks(owner: String): Flow<List<Walk>> = dao.walks(owner).map { rows -> rows.map(WalkRow::walk) }

    suspend fun walksNow(owner: String): List<Walk> = dao.walksNow(owner).filter { !it.deleted }.map(WalkRow::walk)

    suspend fun saveWalk(owner: String, walk: Walk) = dao.saveWalks(listOf(WalkRow.of(owner, walk)))

    suspend fun deleteWalk(owner: String, id: String) = dao.deleteWalk(owner, id)

    fun awards(owner: String): Flow<List<AwardRow>> = dao.awards(owner)

    suspend fun awardDatesNow(owner: String): Map<Award, LocalDate> =
        dao.awardsNow(owner).mapNotNull { row -> Award.of(row.id)?.let { it to LocalDate.ofEpochDay(row.date) } }.toMap()

    suspend fun markAwardsSeen(owner: String) = dao.markAwardsSeen(owner)

    suspend fun saveAwards(owner: String, awards: Map<Award, LocalDate>, seen: Boolean) =
        dao.saveAwards(awards.map { AwardRow(owner, it.key.id, it.value.toEpochDay(), seen) })

    suspend fun factsNow(owner: String, body: Body, today: LocalDate): Facts = Facts.from(
        days = daysNow(owner),
        walks = walksNow(owner),
        bestMorning = dao.bestBetween(owner, 0, Facts.MORNING_ENDS),
        bestEvening = dao.bestBetween(owner, Facts.EVENING_STARTS, 24),
        today = today,
        body = body,
    )

    /** Puts tiles on the wall for everything earned since the last look and returns only the new ones. */
    suspend fun giveAwards(owner: String, body: Body, today: LocalDate): Set<Award> {
        val have = dao.awardsNow(owner).mapTo(HashSet()) { it.id }
        val new = factsNow(owner, body, today).earned().filterTo(LinkedHashSet()) { it.id !in have }
        if (new.isNotEmpty()) dao.addAwards(new.map { AwardRow(owner, it.id, today.toEpochDay(), seen = false) })
        return new
    }

    suspend fun forget(owner: String) = dao.forget(owner)

    // ---- exchange with the server

    suspend fun unsentMonths(owner: String): Set<YearMonth> =
        dao.unsentDays(owner).mapTo(HashSet()) { LocalDate.ofEpochDay(it.date).yearMonth } +
            dao.walksNow(owner).filter { !it.sent }.map { monthOf(it.startedAt) }

    suspend fun month(owner: String, month: YearMonth): MonthRecord {
        val from = month.firstDay.toEpochDay()
        val to = month.lastDay.toEpochDay()
        val hours = byDay(dao.hoursNow(owner, from, to)).associateBy { it.date }
        return MonthRecord(
            month,
            dao.daysNow(owner, from, to).map(DayRow::total).associate { day ->
                day.date to DayRecord(day, hours[day.date]?.hours?.toList() ?: List(24) { 0 })
            },
            dao.walksNow(owner).filter { monthOf(it.startedAt) == month }.associate { it.id to it.walk() },
        )
    }

    /** Steps that were counted while the server was being asked are kept: a day is replaced only by a bigger one. */
    suspend fun mergeMonth(owner: String, record: MonthRecord) {
        val newer = record.days.values.filter { day ->
            val mine = dao.dayNow(owner, day.total.date.toEpochDay())
            mine == null || day.total.steps > mine.steps
        }
        dao.saveDays(newer.map { DayRow(owner, it.total.date.toEpochDay(), it.total.steps, it.total.goal, it.total.activeSec * 1000) })
        dao.saveHours(newer.flatMap { day -> day.hours.mapIndexed { hour, steps -> HourRow(owner, day.total.date.toEpochDay(), hour, steps) } })
        val mine = dao.walksNow(owner).associateBy { it.id }
        dao.saveWalks(record.walks.values.filter { mine[it.id]?.walk() != it }.map { WalkRow.of(owner, it) })
    }

    suspend fun markSent(owner: String, record: MonthRecord) {
        record.days.values.forEach { dao.markDaySent(owner, it.total.date.toEpochDay(), it.total.steps, it.total.goal) }
        record.walks.values.forEach { dao.markWalkSent(owner, it.id, it.deleted) }
    }

    /** Days without hours, from the first version of the app. Days that are already known stay as they are. */
    suspend fun addDays(owner: String, steps: Map<LocalDate, Int>, goal: Int) = dao.saveDays(
        steps.filter { dao.dayNow(owner, it.key.toEpochDay()) == null }
            .map { (date, n) -> DayRow(owner, date.toEpochDay(), n, goal, StepMath.activeMs(n, Long.MAX_VALUE)) },
    )

    /** Moves a guest's history into the account that was just opened. */
    suspend fun adopt(from: String, to: String) {
        val months = dao.daysNow(from, 0, Long.MAX_VALUE).map { LocalDate.ofEpochDay(it.date).yearMonth } +
            dao.walksNow(from).map { monthOf(it.startedAt) }
        months.toSet().forEach { mergeMonth(to, month(from, it)) }
        saveAwards(to, awardDatesNow(from) + awardDatesNow(to), seen = true)
        forget(from)
    }

    private fun monthOf(ms: Long): YearMonth = wallClock(ms).date.yearMonth
}
