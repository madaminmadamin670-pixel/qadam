package uz.qadam.app

import android.content.Context
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import uz.qadam.app.data.FileDrawer
import uz.qadam.app.data.Prefs
import uz.qadam.app.steps.WalkKeeper
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.Problem
import uz.qadam.core.time.of

/** Accounts that live on this phone only: the app as it is before Firebase is set up. */
@RunWith(RobolectricTestRunner::class)
class AccountsTest {
    private val graph get() = app.graph
    private val people get() = app.graph.people
    private val owner get() = graph.settings.now.owner

    @Before
    fun setUp() = hour(17)

    private fun days(of: String) = io { graph.ledger.daysNow(of) }

    private fun problem(work: suspend () -> Unit): Problem = assertFailsWith<CloudException> { io { work() } }.problem

    @Test
    fun `signing out hides the history, signing in brings it back`() {
        moveIn()
        live(10)
        val madina = owner!!
        io { people.signOut() }
        assertNull(owner)
        assertNull(people.session.value)

        assertEquals(Problem.WRONG_LOGIN, problem { people.signIn("madina@mail.uz", "notogri1") })
        assertNull(owner)
        io { people.signIn(" Madina@Mail.uz ", "parol12345") }
        assertEquals(madina, owner)
        assertEquals(10, days(madina).size)
        assertEquals(168, io { people.bodyNow(madina) }.heightCm)
    }

    @Test
    fun `two people on one phone do not see each other`() {
        moveIn()
        live(10)
        val madina = owner!!
        io { people.signOut() }
        assertEquals(Problem.EMAIL_TAKEN, problem { people.signUp("Boshqa", "madina@mail.uz", "parol12345") })
        moveIn(name = "Sardor", email = "sardor@mail.uz")
        assertNotEquals(madina, owner)
        assertEquals(0, days(owner!!).size)
        assertEquals("Sardor", people.session.value!!.name)
    }

    @Test
    fun `a walk stays with the person who started it`() {
        moveIn()
        val madina = owner!!
        val hourAgo = WalkKeeper(FileDrawer(app, "walk")) { System.currentTimeMillis() - 1_200_000 }
        hourAgo.start()
        hourAgo.add(1500, System.currentTimeMillis())
        io { AndroidGraph(app, OpenSeal).people.signOut() }
        assertEquals(1500, io { graph.ledger.walksNow(madina) }.single().steps)
        assertNull(WalkKeeper(FileDrawer(app, "walk")).live.value)
    }

    @Test
    fun `a guest keeps everything when opening an account`() {
        moveIn(email = null)
        live(12)
        stroll(1, 9, 30, 3000)
        io { graph.tracker.lookForAwards(Prefs.GUEST) }
        val awards = io { graph.ledger.awardDatesNow(Prefs.GUEST) }
        assertTrue(awards.isNotEmpty())

        io { people.signUp("Madina", "madina@mail.uz", "parol12345") }
        val account = owner!!
        assertNotEquals(Prefs.GUEST, account)
        assertEquals(12, days(account).size)
        assertEquals(1, io { graph.ledger.walksNow(account) }.size)
        assertEquals(awards, io { graph.ledger.awardDatesNow(account) })
        assertEquals(168, io { people.bodyNow(account) }.heightCm)
        assertEquals(0, days(Prefs.GUEST).size)
    }

    @Test
    fun `deleting an account needs the password and leaves nothing behind`() {
        moveIn()
        live(10)
        val madina = owner!!
        assertEquals(Problem.WRONG_LOGIN, problem { people.deleteAccount("notogri1", null) })
        assertEquals(10, days(madina).size)

        io { people.deleteAccount("parol12345", null) }
        assertNull(owner)
        assertEquals(0, days(madina).size)
        assertEquals(Problem.WRONG_LOGIN, problem { people.signIn("madina@mail.uz", "parol12345") })
    }

    @Test
    fun `days of the first version move into the first account`() {
        app.getSharedPreferences("steps", Context.MODE_PRIVATE).edit()
            .putInt("day_2026-01-15", 5400).putInt("day_2026-01-16", 9100).putInt("day_oops", 5).putInt("goal", 7000).commit()
        io { people.signUp("Madina", "madina@mail.uz", "parol12345") }
        val days = days(owner!!)
        assertEquals(listOf(LocalDate.of(2026, 1, 15) to 5400, LocalDate.of(2026, 1, 16) to 9100), days.map { it.date to it.steps })
        assertEquals(listOf(7000, 7000), days.map { it.goal })

        io { people.signOut() }
        io { people.signUp("Sardor", "sardor@mail.uz", "parol12345") }
        assertEquals(0, days(owner!!).size)
    }

    @Test
    fun `settings from a backup without the session ask to sign in again`() {
        moveIn()
        app.getSharedPreferences("vault", Context.MODE_PRIVATE).edit().clear().commit()
        assertNull(AndroidGraph(app, OpenSeal).settings.now.owner)
    }
}
