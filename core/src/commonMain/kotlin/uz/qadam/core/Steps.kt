package uz.qadam.core

import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import uz.qadam.core.time.isBefore
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.wallClock

/**
 * One reading of the hardware step counter.
 *
 * @param total steps since the phone was switched on
 * @param boot which boot the reading belongs to
 * @param at wall clock, milliseconds
 * @param up milliseconds since boot; unlike [at] it never jumps when the user changes the clock
 */
data class Mark(val total: Long, val boot: Int, val at: Long, val up: Long)

/** Steps that belong to one hour of one day. */
data class Slice(val date: LocalDate, val hour: Int, val steps: Int, val activeMs: Int)

object StepMath {
    private const val MAX_STEPS_PER_SECOND = 5
    private const val MS_PER_STEP = 600L
    const val LIVE_GAP_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val LONG_GAP_MS = 2 * HOUR_MS
    private const val LONGEST_GAP_MS = 7 * 24 * HOUR_MS
    private val WAKING_HOURS = 7..22

    /** Batched sensors may deliver an older reading late. It must not be mistaken for a reboot. */
    fun isStale(last: Mark?, now: Mark): Boolean =
        last != null && now.boot == last.boot && now.total < last.total && now.total >= last.total / 2

    /** Time the steps between the two readings may have been taken in. */
    fun gapMs(last: Mark, now: Mark): Long =
        (if (sameRun(last, now) && now.up >= last.up) now.up - last.up else now.up).coerceIn(0, LONGEST_GAP_MS)

    fun stepsSince(last: Mark?, now: Mark): Int {
        if (last == null || isStale(last, now)) return 0
        val added = if (sameRun(last, now)) now.total - last.total else now.total
        val possible = gapMs(last, now) / 1000 * MAX_STEPS_PER_SECOND + 100
        return added.coerceIn(0, possible).toInt()
    }

    /**
     * Puts [steps] into calendar hours.
     *
     * The service reports every few seconds, so normally this is a single slice. After the system has
     * killed the service the counter hands over hours of walking at once; those are spread over the
     * gap, mostly over waking hours, instead of piling up at the moment the app came back.
     */
    fun spread(steps: Int, endMs: Long, gapMs: Long, zone: TimeZone): List<Slice> {
        if (steps <= 0) return emptyList()
        val startMs = endMs - gapMs.coerceIn(0, LONGEST_GAP_MS)
        class Cell(val date: LocalDate, val hour: Int, val weight: Double)
        val cells = ArrayList<Cell>()
        var from = startMs
        while (from < endMs) {
            val clock = wallClock(from, zone)
            val to = minOf(from + HOUR_MS - clock.time.toMillisecondOfDay() % HOUR_MS, endMs)
            val asleep = gapMs > LONG_GAP_MS && clock.hour !in WAKING_HOURS
            cells += Cell(clock.date, clock.hour, (to - from) * if (asleep) 0.02 else 1.0)
            from = to
        }
        if (cells.isEmpty()) wallClock(endMs, zone).let { cells += Cell(it.date, it.hour, 1.0) }

        val active = activeMs(steps, gapMs)
        val sum = cells.sumOf { it.weight }
        var seen = 0.0
        var usedSteps = 0
        var usedActive = 0
        return cells.mapNotNull { cell ->
            seen += cell.weight
            val upToSteps = (steps * seen / sum).roundToInt()
            val upToActive = (active * seen / sum).roundToInt()
            val slice = Slice(cell.date, cell.hour, upToSteps - usedSteps, upToActive - usedActive)
            usedSteps = upToSteps
            usedActive = upToActive
            slice.takeIf { it.steps > 0 }
        }
    }

    /** Continuous walking counts in full; for a long gap the time is estimated from the usual cadence. */
    fun activeMs(steps: Int, gapMs: Long): Int {
        val walking = gapMs in 1..LIVE_GAP_MS && steps * 1000.0 / gapMs >= 0.6
        return (if (walking) gapMs else minOf(steps * MS_PER_STEP, maxOf(gapMs, 1_000))).toInt()
    }

    private fun sameRun(last: Mark, now: Mark) = now.boot == last.boot && now.total >= last.total
}

/** What the distance and calorie estimates are based on. Nothing else about the body is asked. */
data class Body(val heightCm: Int = 170, val weightKg: Int = 70) {
    val strideM: Double get() = heightCm * 0.00414

    fun metres(steps: Int): Double = steps * strideM

    /** ACSM walking and running equations: oxygen cost of the distance plus the cost of the time. */
    fun kcal(steps: Int, activeSec: Int): Int {
        val metres = metres(steps)
        val minutes = activeSec / 60.0
        val running = minutes > 0 && metres / minutes > RUNNING_M_PER_MIN
        val oxygenMl = metres * (if (running) 0.2 else 0.1) + minutes * 3.5
        return (oxygenMl / 1000 * weightKg * 5).roundToInt()
    }

    companion object {
        private const val RUNNING_M_PER_MIN = 134
        val HEIGHTS = 100..230
        val WEIGHTS = 25..250
    }
}

object Goals {
    const val DEFAULT = 8_000
    const val STEP = 500
    val RANGE = 1_000..50_000

    fun clean(goal: Int): Int = goal.coerceIn(RANGE) / STEP * STEP

    /** A goal a little above what the person really walks, or null when there is nothing useful to say. */
    fun suggest(days: List<DayTotal>, today: LocalDate, current: Int): Int? {
        val recent = days.filter { it.steps > 0 && it.date.isBefore(today) && !it.date.isBefore(today.minusDays(14)) }
        if (recent.size < 5) return null
        val better = clean((recent.map { it.steps }.average() * 1.1).toInt() + STEP / 2).coerceIn(3_000, 20_000)
        return better.takeIf { kotlin.math.abs(it - current) >= STEP }
    }
}

data class DayTotal(val date: LocalDate, val steps: Int, val goal: Int, val activeSec: Int = 0) {
    val reached: Boolean get() = goal in 1..steps
}

fun shareOf(steps: Int, goal: Int): Float =
    if (goal <= 0) 0f else (steps.toFloat() / goal).coerceIn(0f, 1f)
