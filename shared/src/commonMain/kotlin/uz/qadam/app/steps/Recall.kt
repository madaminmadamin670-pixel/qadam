package uz.qadam.app.steps

import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import uz.qadam.app.account.People
import uz.qadam.app.data.Drawer
import uz.qadam.app.data.Ledger
import uz.qadam.app.data.Settings
import uz.qadam.core.Mark
import uz.qadam.core.Slice
import uz.qadam.core.time.hereZone
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.nowMs
import uz.qadam.core.time.toMs
import uz.qadam.core.time.wallClock

/** What the phone has noticed between two moments. */
class Walked(val steps: Int, val activeMs: Long)

/**
 * For a phone that remembers steps on its own, for a week, whether or not the app runs. The app does not listen all
 * the time then: it reads that memory when somebody looks, and writes down what the books do not have yet.
 *
 * The mark in the ledger has another meaning here: `at` is the moment from which steps belong to the owner, `total` is
 * what the books already had for that hour, and `up` is the moment up to which the memory has been read.
 */
class Recall(
    private val settings: Settings,
    private val people: People,
    private val ledger: Ledger,
    private val walks: WalkKeeper,
    private val tracker: Tracker,
    private val drawer: Drawer,
    private val install: () -> String,
    private val clock: () -> Long = ::nowMs,
    /** Null when the phone does not say, for example because the person does not allow it. */
    private val ask: suspend (from: Long, to: Long) -> Walked?,
) {
    /** A calendar hour, or the part of it that counts. */
    private class Cell(val date: LocalDate, val hour: Int, val from: Long, val to: Long)

    private val turn = Mutex()

    /** Reads everything since the last time. */
    suspend fun catchUp() = turn.withLock {
        val owner = owner() ?: return@withLock
        val now = clock()
        val mark = begin(owner, now) ?: return@withLock
        // Steps can reach the memory late, so the hour before the last look is read once more.
        val from = maxOf(mark.at, hourStart(mark.up.coerceAtMost(now)) - HOUR_MS, now - WEEK_MS)
        val days = cells(from, now).groupBy { it.date }.toList().sortedByDescending { it.first }
        // Today comes first, because somebody is waiting for it.
        days.forEachIndexed { i, (_, cells) ->
            val walked = cells.map { it to (ask(it.from, it.to) ?: return@withLock) }
            write(owner, mark, walked, if (i == days.lastIndex) now else mark.up)
        }
        catchUpWalk(owner, now)
    }

    /** An open screen hears of every step: [walked] is everything since [from], the beginning of this hour or of the owner's time. */
    suspend fun hear(from: Long, walked: Walked) = turn.withLock {
        val owner = owner() ?: return@withLock
        val now = clock()
        val mark = ledger.lastMark() ?: return@withLock
        if (hourStart(from) != hourStart(now) || from != maxOf(mark.at, hourStart(now))) return@withLock
        val at = wallClock(from)
        write(owner, mark, listOf(Cell(at.date, at.hour, from, now) to walked), now)
    }

    /** The same for a walk: [walked] is everything since [from], when the walk began or went on. */
    suspend fun hearWalk(from: Long, walked: Walked) = turn.withLock {
        val owner = owner() ?: return@withLock
        if (walks.live.value?.runningSince == from) raiseWalk(owner, walked.steps, clock())
    }

    /** Where listening for [hear] has to start. Null while nobody's steps are counted. */
    suspend fun listenFrom(): Long? = if (owner() == null) null else ledger.lastMark()?.let { maxOf(it.at, hourStart(clock())) }

    /** How far the books go. Null while nobody's steps are counted. */
    suspend fun readUntil(): Long? = if (owner() == null) null else ledger.lastMark()?.up

    private fun owner(): String? = settings.now.takeIf { it.counting }?.owner

    /** The mark, or a new one: whoever comes later on this phone starts now, and the very first person gets the past week. */
    private suspend fun begin(owner: String, now: Long): Mark? {
        ledger.lastMark()?.takeIf { it.at <= now }?.let { return it }
        val first = drawer["begun"] != install()
        // Without this answer nobody may count yet, and the past week must not be given away.
        ask(now - PART_MS, now) ?: return null
        val today = wallClock(now).date
        val mark = if (first) {
            val since = today.minusDays(PAST_DAYS).atTime(0, 0).toMs(hereZone())
            Mark(total = 0, boot = 0, at = since, up = since)
        } else {
            val had = ledger.hoursNow(owner, today, today).firstOrNull()?.hours?.get(wallClock(now).hour) ?: 0
            Mark(total = had.toLong(), boot = 0, at = now, up = now)
        }
        ledger.record(owner, 0, emptyList(), mark)
        drawer.put(mapOf("begun" to install()))
        return mark
    }

    /** The books only ever grow: another phone of the same person may already have brought more for an hour. */
    private suspend fun write(owner: String, mark: Mark, walked: List<Pair<Cell, Walked>>, upTo: Long) {
        val dates = walked.map { it.first.date }
        val books = ledger.hoursNow(owner, dates.min(), dates.max()).associate { it.date to it.hours }
        val slices = walked.mapNotNull { (cell, walked) ->
            val had = if (cell.from == mark.at) mark.total.toInt() else 0
            val new = had + walked.steps - (books[cell.date]?.get(cell.hour) ?: 0)
            if (new <= 0) null else Slice(cell.date, cell.hour, new, (walked.activeMs * new / walked.steps.coerceAtLeast(1)).coerceAtMost(HOUR_MS).toInt())
        }
        val added = ledger.record(owner, people.goalNow(owner), slices, mark.copy(up = maxOf(upTo, mark.up))) ?: return
        tracker.follow(owner, added, clock())
    }

    private suspend fun catchUpWalk(owner: String, now: Long) {
        val walk = walks.live.value ?: return
        val since = walk.runningSince ?: return
        var from = maxOf(walk.lastStepAt, since)
        // Goes through a longer absence in small parts: half an hour without a step ends a walk.
        while (now - from > PART_MS) {
            val to = from + PART_MS
            val steps = (ask(from, to) ?: return).steps
            if (steps > 0) walks.add(steps, to)?.let { return ledger.saveWalk(owner, it) }
            val last = walks.live.value?.lastStepAt ?: return
            if (to - last > WalkKeeper.FORGOTTEN_MS) {
                walks.finishForgotten()?.let { ledger.saveWalk(owner, it) }
                return
            }
            from = to
        }
        raiseWalk(owner, (ask(since, now) ?: return).steps, now)
    }

    /** [steps] is everything since the walk began or went on after a pause. */
    private suspend fun raiseWalk(owner: String, steps: Int, now: Long) {
        val walk = walks.live.value ?: return
        val more = walk.before + steps - walk.steps
        if (more > 0) walks.add(more, now)?.let { ledger.saveWalk(owner, it) }
    }

    private fun cells(from: Long, to: Long): List<Cell> = buildList {
        var start = from
        while (start < to) {
            val at = wallClock(start)
            val end = minOf(hourStart(start) + HOUR_MS, to)
            add(Cell(at.date, at.hour, start, end))
            start = end
        }
    }

    private fun hourStart(ms: Long): Long {
        val at = wallClock(ms)
        return ms - (at.minute * 60_000L + at.second * 1000L + ms.mod(1000L))
    }

    companion object {
        const val HOUR_MS = 3_600_000L
        private const val PART_MS = 2 * 60_000L
        private const val WEEK_MS = 7 * 24 * HOUR_MS
        private const val PAST_DAYS = 6L
    }
}
