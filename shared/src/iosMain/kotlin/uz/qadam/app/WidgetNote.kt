package uz.qadam.app

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import platform.Foundation.NSFileManager
import platform.Foundation.writeToURL
import uz.qadam.app.data.Theme
import uz.qadam.app.data.data
import uz.qadam.app.res.Res
import uz.qadam.core.DayHours
import uz.qadam.core.Race
import uz.qadam.core.time.minusDays

/**
 * What the widget needs to know. It is a program of its own, written in Swift, and reads this from the folder that the
 * two share; the steps since then it asks the motion chip for.
 */
object WidgetNote {
    private const val GROUP = "group.uz.qadam.app"

    @OptIn(ExperimentalForeignApi::class)
    suspend fun write(graph: IosGraph) {
        // Without the right to share a folder, as in a copy with another signature, the widget only asks the chip.
        val folder = NSFileManager.defaultManager.containerURLForSecurityApplicationGroupIdentifier(GROUP) ?: return
        val words = graph.phone.words()
        val prefs = graph.settings.now
        val day = graph.tracker.today()
        val note = buildJsonObject {
            put("closed", words.texts.string(Res.string.widget_closed))
            put("separator", words.count(1000).substring(1, 2))
            put("dark", when (prefs.theme) { Theme.SYSTEM -> null; Theme.LIGHT -> false; Theme.DARK -> true })
            if (day != null) {
                val past = graph.ledger.hoursNow(prefs.owner!!, day.date.minusDays(Race.USUAL_DAYS), day.date.minusDays(1)).filter { it.total > 0 }
                put("date", day.date.toString())
                put("steps", day.steps)
                put("goal", day.goal)
                put("readUntil", graph.recall.readUntil()?.let { it / 1000.0 })
                put("ofGoal", words.texts.plural(Res.plurals.of_steps, day.goal, words.count(day.goal)))
                put("yesterday", past.firstOrNull { it.date == day.date.minusDays(1) }?.let { row(it.hours) } ?: JsonNull)
                put("usual", usual(past)?.let(::row) ?: JsonNull)
            }
        }
        note.toString().data().writeToURL(folder.URLByAppendingPathComponent("today.json")!!, atomically = true)
    }

    private fun usual(past: List<DayHours>): IntArray? =
        if (past.size < 2) null else IntArray(24) { hour -> past.sumOf { it.hours[hour] } / past.size }

    private fun row(hours: IntArray) = JsonArray(hours.map(::JsonPrimitive))
}
