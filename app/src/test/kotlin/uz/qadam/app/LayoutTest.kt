package uz.qadam.app

import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Every language on small and large screens, by day and by night: nothing may be cut off. */
@RunWith(ParameterizedRobolectricTestRunner::class)
abstract class EveryPhone(private val name: String, private val qualifiers: String, private val fontScale: Float) : Walkthrough() {
    protected fun prepare() {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
    }

    protected fun look(place: String) {
        shoot("$name/$place")
        nothingCutOff("$name: $place")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = listOf(
            arrayOf<Any>("uz", "+uz", 1f),
            arrayOf<Any>("uz-cyrl", "+b+uz+Cyrl", 1f),
            arrayOf<Any>("ru", "+ru", 1f),
            arrayOf<Any>("en-night", "+en-night", 1f),
            arrayOf<Any>("small-ru", "+ru-w320dp-h568dp-xhdpi", 1f),
            arrayOf<Any>("small-uz-big-letters", "+uz-w360dp-h640dp-xhdpi", 1.3f),
            arrayOf<Any>("ru-huge-letters", "+ru", 2f),
            arrayOf<Any>("tablet-uz", "+uz-w800dp-h1280dp-xhdpi", 1f),
            arrayOf<Any>("lying-ru", "+ru-w891dp-h411dp-land", 1f),
        )
    }
}

class LayoutTest(name: String, qualifiers: String, fontScale: Float) : EveryPhone(name, qualifiers, fontScale) {
    @Test
    fun `nothing is cut off`() {
        prepare()
        history()
        open()
        waitFor(R.string.hour_by_hour)
        look("1-today")
        down(3)
        look("2-today-end")
        tap(R.string.stats)
        waitFor(R.string.per_day)
        look("3-stats")
        down(3)
        look("4-stats-end")
        tap(R.string.awards)
        look("6-awards")
        tap(R.string.profile)
        look("7-profile")
        down(3)
        look("8-profile-end")
        tap(R.string.today)
        up(3)
        tap(R.string.start_walk, scroll = true)
        waitFor(R.string.walk_running)
        look("9-walk")
    }
}

/** The way in. The accounts are in the cloud here, which adds a few words to these pages. */
@Config(application = OfflineApp::class)
class EntryLayoutTest(name: String, qualifiers: String, fontScale: Float) : EveryPhone(name, qualifiers, fontScale) {
    @Test
    fun `nothing is cut off`() {
        prepare()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        app.graph.settings.change { copy(languageChosen = true) }
        open()
        waitFor(R.string.welcome_title)
        look("a-welcome")
        tap(R.string.sign_in, scroll = true)
        look("b-sign-in")
        tap(R.string.forgot_password, scroll = true)
        look("c-reset")
        back()
        tap(R.string.create_account, scroll = true)
        look("d-sign-up")
        back()
        tap(R.string.as_guest, scroll = true)
        waitFor(R.string.setup_title)
        look("e-setup")
        tap(R.string.go_on)
        waitFor(R.string.permission_title)
        look("f-permission")
    }
}
