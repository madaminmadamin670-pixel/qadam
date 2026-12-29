package uz.qadam.app

import androidx.compose.ui.test.onAllNodesWithText
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Walks through the whole app in Uzbek and keeps a picture of every screen. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest : Walkthrough() {
    @Test
    fun `first start, account, setup and permission`() {
        open()
        waitFor(R.string.choose_language)
        shoot("01-language")
        tap("Oʻzbekcha")
        waitFor(R.string.welcome_title)
        shoot("02-welcome")

        tap(R.string.create_account)
        type(R.string.name, "Madina")
        type(R.string.email, "madina@mail")
        type(R.string.password, "12345")
        tap(R.string.create_account)
        waitFor(R.string.password_short)
        waitFor(R.string.email_wrong)
        shoot("03-sign-up")
        type(R.string.email, ".uz")
        type(R.string.password, "678")
        tap(R.string.create_account)

        waitFor(R.string.setup_title)
        shoot("04-setup")
        tap(R.string.go_on)
        waitFor(R.string.permission_title)
        shoot("05-permission")
        tap(R.string.later)
        waitFor(R.string.not_counting)
        shoot("06-not-allowed")
        assertEquals("Madina", app.graph.people.session.value!!.name)
    }

    @Test
    fun `every place`() {
        history()
        open()
        waitFor(R.string.hour_by_hour)
        shoot("10-today")
        down()
        shoot("11-today-below")
        tap(R.string.stats)
        waitFor(R.string.per_day)
        shoot("12-week")
        tap(R.string.month)
        shoot("13-month")
        tap(R.string.year)
        shoot("14-year")
        tap(R.string.week)
        down()
        shoot("15-week-below")
        tap(R.string.awards)
        shoot("17-awards")
        tap(R.string.profile)
        shoot("18-profile")
        down(2)
        shoot("19-profile-end")
    }

    @Test
    fun `sheets and dialogs`() {
        history(steps = 9120)
        open()
        waitFor(R.string.finish_reached)
        shoot("20-finish")
        tap(app.resources.getQuantityString(R.plurals.of_steps, 8000, "8\u00A0000"))
        shoot("21-goal")
        tap(R.string.save)

        tap(R.string.awards)
        tapPart(app.text(R.string.tile_missing))
        shoot("23-tile-missing")
        dismiss()
        tapPart(app.text(R.string.tile_in_place))
        shoot("24-tile")
        dismiss()

        tap(R.string.stats)
        waitFor(R.string.per_day)
        down()
        tapPart("4:")
        shoot("25-walk")
        dismiss()
    }

    @Test
    fun `new tiles are shown once`() {
        history()
        walkToday(15_400)
        io { app.graph.tracker.lookForAwards(app.graph.settings.now.owner!!) }
        open()
        val title = app.resources.getQuantityString(R.plurals.new_tiles, 1, 1)
        waitFor(title)
        shoot("26-new-tile")
        tap(R.string.great)
        waitUntil("the sheet is gone") { compose.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty() }
        val owner = app.graph.settings.now.owner!!
        assertTrue(io { app.graph.ledger.awards(owner).first() }.all { it.seen })
    }

    @Test
    fun `a walk from start to finish`() {
        history()
        open()
        waitFor(R.string.start_walk)
        tap(R.string.start_walk)
        waitFor(R.string.walk_running)
        assertNotNull(app.graph.walks.live.value)
        shoot("30-walk")
        tap(R.string.finish)
        waitFor(R.string.walk_too_short)
        shoot("31-walk-short")
        tap(R.string.close_walk)
        waitFor(R.string.hour_by_hour)
        assertNull(app.graph.walks.live.value)
    }
}
