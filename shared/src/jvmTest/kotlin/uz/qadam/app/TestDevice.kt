package uz.qadam.app

import kotlin.math.roundToInt
import uz.qadam.app.data.Ledger
import uz.qadam.app.lang.Lang
import uz.qadam.app.steps.Walked
import uz.qadam.core.Award

/** An iPhone without the iPhone: does nothing and remembers what it was asked for. */
open class TestDevice(override var lang: Lang = Lang.UZBEK) : Device {
    val cheers = ArrayList<String>()
    var allowed = true

    override val hours24 = true
    override val feelsSteps = true
    override val asksForSteps = true
    override val asksForNotes = true
    override val asksAtOnce = true
    override val remindsAwake = false

    override fun mayCount() = allowed
    override fun startCounting() = Unit
    override fun stopCounting() = Unit
    override fun setLive(on: Boolean) = Unit
    override suspend fun catchUp() = Unit
    override fun planReminders() = Unit
    override fun cheerGoal(steps: Int) { cheers += "goal $steps" }
    override fun cheerAwards(new: Set<Award>) { cheers += new.map { it.name } }
    override fun redrawWidget() = Unit
    override fun startCopying() = Unit
    override fun copySoon() = Unit
    override fun stopCopying() = Unit
    override fun languageChanged() = Unit
    override suspend fun bringOldDays(owner: String, ledger: Ledger) = Unit
    override fun report(what: String, problem: Throwable) = throw problem
}

/** The step memory of a phone, with a time for every single step. */
class Memory {
    private val steps = ArrayList<Long>()
    var silent = false

    fun walk(from: Long, minutes: Int, perMinute: Int = 100) = repeat(minutes * perMinute) { i ->
        steps += from + (i * 60_000.0 / perMinute).roundToInt()
    }

    fun ask(from: Long, to: Long): Walked? =
        if (silent) null else steps.count { it in from until to }.let { Walked(it, it * 600L) }
}
