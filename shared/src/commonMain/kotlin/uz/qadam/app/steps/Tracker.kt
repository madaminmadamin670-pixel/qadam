package uz.qadam.app.steps

import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import uz.qadam.app.Device
import uz.qadam.app.account.People
import uz.qadam.app.data.Ledger
import uz.qadam.app.data.Settings
import uz.qadam.core.Award
import uz.qadam.core.DayTotal
import uz.qadam.core.Goals
import uz.qadam.core.Mark
import uz.qadam.core.Race
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.now

/** Today's race for places outside the app's own screens. */
class RaceNow(val race: Race, val goal: Int) {
    fun share(steps: Int): Float = if (goal > 0) steps.toFloat() / goal else 0f
}

/** Turns sensor readings into history and notices what is worth telling the person. */
class Tracker(
    private val device: Device,
    private val settings: Settings,
    private val people: People,
    private val ledger: Ledger,
    private val walks: WalkKeeper,
) {
    private val changed = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Fires after new steps have been saved. */
    val changes: SharedFlow<Unit> = changed.asSharedFlow()

    /** True while a screen of the app is open: then the screen celebrates and the shade stays quiet. */
    @Volatile
    var watched = false

    @Volatile
    private var last: DayTotal? = null
    private var lookedForAwardsAt = 0L

    /** For a phone that hands over a running total of its step counter. */
    suspend fun onReading(mark: Mark, longestGapMs: Long?) {
        val prefs = settings.now
        val owner = prefs.owner ?: return
        if (!prefs.counting) return
        val added = ledger.record(owner, people.goalNow(owner), mark, longestGapMs) ?: return
        walks.add(added.steps, mark.at)?.let { ledger.saveWalk(owner, it) }
        follow(owner, added, mark.up)
    }

    /** New steps are in the books: cheers, looks for awards and tells whoever shows the number. [at] only ever grows. */
    suspend fun follow(owner: String, added: Ledger.Added, at: Long) {
        last = added.after
        val reachedNow = added.after.reached && added.before?.reached != true
        if (reachedNow && !watched && added.after.date == LocalDate.now()) device.cheerGoal(added.after.steps)
        if (reachedNow || at - lookedForAwardsAt > AWARDS_EVERY_MS) {
            lookedForAwardsAt = at
            lookForAwards(owner)
        }
        changed.tryEmit(Unit)
    }

    /** Also called when a walk ends and when the app opens. */
    suspend fun lookForAwards(owner: String): Set<Award> {
        val new = ledger.giveAwards(owner, people.bodyNow(owner), LocalDate.now())
        if (!watched && new.isNotEmpty()) device.cheerAwards(new)
        return new
    }

    suspend fun today(): DayTotal? = withContext(Dispatchers.IO) {
        val owner = settings.now.owner ?: return@withContext null
        val date = LocalDate.now()
        (ledger.dayNow(owner, date) ?: DayTotal(date, 0, people.goalNow(owner))).also { last = it }
    }

    suspend fun raceNow(): RaceNow? = withContext(Dispatchers.IO) {
        val owner = settings.now.owner ?: return@withContext null
        val day = today() ?: return@withContext null
        val past = ledger.hoursNow(owner, day.date.minusDays(Race.USUAL_DAYS), day.date.minusDays(1))
        RaceNow(Race.at(day.date, LocalTime.now(), day.steps, past), day.goal)
    }

    /** Something to show at once, before the database has been asked. */
    fun lastSeen(): DayTotal = last?.takeIf { it.date == LocalDate.now() } ?: DayTotal(LocalDate.now(), 0, Goals.DEFAULT)

    suspend fun finishWalk(): Boolean = withContext(Dispatchers.IO) {
        val owner = settings.now.owner ?: return@withContext false
        val walk = walks.finish() ?: return@withContext false
        ledger.saveWalk(owner, walk)
        lookForAwards(owner)
        true
    }

    /** Counting on or off. Steps taken while it is off are never added later. */
    suspend fun setCounting(on: Boolean) = withContext(Dispatchers.IO) {
        if (!on) {
            device.catchUp()
            device.stopCounting()
        }
        ledger.startOver()
        settings.change { copy(counting = on) }
        if (on) device.startCounting()
    }

    /** Steps between [hours] of today, for the reminder to move. */
    suspend fun stepsIn(hours: IntRange): Int = withContext(Dispatchers.IO) {
        val owner = settings.now.owner ?: return@withContext 0
        val today = LocalDate.now()
        ledger.hoursNow(owner, today, today).firstOrNull()?.hours?.slice(hours.first.coerceAtLeast(0)..hours.last.coerceAtMost(23))?.sum() ?: 0
    }

    suspend fun stepsInLastHour(time: LocalTime): Int {
        val now = stepsIn(time.hour..time.hour)
        return if (time.minute >= 45) now else now + stepsIn(time.hour - 1 until time.hour)
    }

    private companion object {
        const val AWARDS_EVERY_MS = 60_000L
    }
}
