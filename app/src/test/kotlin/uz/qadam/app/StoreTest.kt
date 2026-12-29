package uz.qadam.app

import androidx.core.content.edit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Has been walking for 24 minutes and 18 seconds. */
class WalkingApp : TestApp() {
    override fun build(): AndroidGraph {
        val now = System.currentTimeMillis()
        val start = now - (24 * 60 + 18) * 1000
        getSharedPreferences("walk", MODE_PRIVATE).edit(commit = true) {
            putString("id", "walk").putInt("steps", 2612)
            putLong("startedAt", start).putLong("runningSince", start).putLong("lastStepAt", now)
        }
        return super.build()
    }
}

/** The screens that play/graphics/source/make.mjs puts into frames for the store page. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class StoreTest(private val language: String) : Walkthrough() {
    override val quiet = true
    private val phone = "+$language-w392dp-h684dp-480dpi"

    private fun someone() {
        history(steps = 0)
        io { app.graph.people.change { copy(goal = 10_000) } }
        walkToday(8640, goal = 10_000)
    }

    @Test
    fun phone() {
        RuntimeEnvironment.setQualifiers(phone)
        someone()
        open()
        waitFor(R.string.hour_by_hour)
        shoot("store/$language/1")
        tap(R.string.stats)
        waitFor(R.string.per_day)
        shoot("store/$language/2")
        tap(R.string.awards)
        shoot("store/$language/3")
    }

    @Test
    @Config(application = WalkingApp::class)
    fun walk() {
        RuntimeEnvironment.setQualifiers(phone)
        someone()
        open()
        waitFor(R.string.walk_running)
        tapPart(app.text(R.string.walk_running))
        shoot("store/$language/4")
    }

    @Test
    fun night() {
        RuntimeEnvironment.setQualifiers("+$language-w392dp-h684dp-night-480dpi")
        someone()
        open()
        waitFor(R.string.hour_by_hour)
        tap(R.string.stats)
        waitFor(R.string.per_day)
        shoot("store/$language/5")
    }

    @Test
    fun tablet() {
        RuntimeEnvironment.setQualifiers("+$language-w800dp-h1280dp-xhdpi")
        someone()
        open()
        waitFor(R.string.hour_by_hour)
        shoot("store/$language/tablet-1")
        tap(R.string.stats)
        waitFor(R.string.per_day)
        shoot("store/$language/tablet-2")
        tap(R.string.awards)
        shoot("store/$language/tablet-3")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun languages() = listOf("ru", "en")
    }
}
