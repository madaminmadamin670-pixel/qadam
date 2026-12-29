package uz.qadam.app

import android.app.AlarmManager
import android.app.LocaleManager
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.qadam.app.data.Prefs
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.current
import uz.qadam.app.steps.StepService

/** The first minutes with the app, on old and new versions of Android. */
@RunWith(RobolectricTestRunner::class)
class StartTest : Walkthrough() {
    /** Android 12 and older know nothing about a language per app, so the app does it alone. */
    private fun startInRussian() {
        open()
        waitFor("Tilni tanlang")
        tap("Русский")
        waitFor("Каждый шаг на\u00A0счету")
        screen.onActivity { assertEquals(Lang.RUSSIAN, Lang.current(it)) }
        tap("Продолжить как гость")
        waitFor("Измерим ваш шаг")
        shoot("sdk${android.os.Build.VERSION.SDK_INT}-setup")
        tap("Продолжить")
        assertEquals(Prefs.GUEST, app.graph.settings.now.owner)
    }

    @Test
    @Config(sdk = [26])
    fun `Android 8`() {
        startInRussian()
        // There is no permission to ask for yet.
        waitFor("Сделайте первый шаг")
    }

    @Test
    @Config(sdk = [30])
    fun `Android 11`() = startInRussian()

    @Test
    @Config(sdk = [32])
    fun `Android 12`() = startInRussian()

    @Test
    fun `Android 13 and later remember the language themselves`() {
        open()
        waitFor(R.string.choose_language)
        tap("Русский")
        assertEquals("ru", app.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
    }

    @Test
    fun `counting starts and stops together with the account`() {
        allow()
        app.graph.settings.change { copy(languageChosen = true, permissionAsked = true) }
        open()
        waitFor(R.string.welcome_title)
        tap(R.string.as_guest)
        waitFor(R.string.setup_title)
        tap(R.string.go_on)
        waitFor(R.string.first_step)
        val counting = StepService::class.java.name
        waitUntil("the service started") { generateSequence { shadowOf(app).nextStartedService }.any { it.component?.className == counting } }
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        waitUntil("the reminder is set") { alarms.scheduledAlarms.size == 1 }

        io { app.graph.people.deleteAccount(null, null) }
        waitFor(R.string.welcome_title)
        waitUntil("the reminder is gone") { alarms.scheduledAlarms.isEmpty() }
        assertEquals(counting, generateSequence { shadowOf(app).nextStoppedService }.last().component!!.className)
    }

    @Test
    @Config(application = NoSensorApp::class)
    fun `a phone without sensors says so`() {
        moveIn()
        open()
        waitFor(R.string.no_sensor)
        shoot("07-no-sensor")
    }
}
