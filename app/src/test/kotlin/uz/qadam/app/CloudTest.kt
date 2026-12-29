package uz.qadam.app

import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.qadam.app.account.People
import uz.qadam.app.account.SyncWorker
import uz.qadam.app.data.openDb
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.FirebaseAccounts
import uz.qadam.core.account.Problem
import uz.qadam.core.account.UrlHttp
import uz.qadam.core.sync.Firestore

/** Talks to the Firebase emulators, which "firebase emulators:exec" announces in these variables. */
class CloudApp : TestApp() {
    private val http = UrlHttp()
    override val accounts = FirebaseAccounts(http, "demo", "http://$auth/identitytoolkit.googleapis.com", "http://$auth/securetoken.googleapis.com")
    override val cloud = Firestore(http, "demo-qadam", "http://$store")

    companion object {
        val auth: String? = System.getenv("FIREBASE_AUTH_EMULATOR_HOST")
        val store: String? = System.getenv("FIRESTORE_EMULATOR_HOST")
    }
}

/** The same with a server that does not answer. */
class OfflineApp : TestApp() {
    private val http = UrlHttp()
    override val accounts = FirebaseAccounts(http, "demo", "http://127.0.0.1:1", "http://127.0.0.1:1")
    override val cloud = Firestore(http, "demo-qadam", "http://127.0.0.1:1")
}

/** The app with Firebase behind it. Needs the emulators: see README. */
@RunWith(RobolectricTestRunner::class)
@Config(application = CloudApp::class)
class CloudTest {
    private val people get() = app.graph.people
    private val ledger get() = app.graph.ledger
    private val owner get() = app.graph.settings.now.owner
    private val email = "app-${UUID.randomUUID()}@example.com"
    private val password = "parol12345"

    @Before
    fun setUp() {
        assumeTrue("emulators are not running", CloudApp.auth != null && CloudApp.store != null)
        hour(17)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    /** What a new phone looks like: the same account, but nothing on the disk. */
    private fun newPhone(uid: String) = io {
        ledger.forget(uid)
        openDb(app).apply { people().forget(uid) }.close()
    }

    private fun worker() = TestListenableWorkerBuilder<SyncWorker>(app).build()

    @Test
    fun `everything comes back on a new phone`() {
        moveIn(email = email)
        live(70)
        stroll(1, 9, 30, 3000)
        val uid = owner!!
        io { app.graph.tracker.lookForAwards(uid) }
        val days = io { ledger.daysNow(uid) }
        val hours = io { ledger.hoursNow(uid, days.first().date, days.last().date) }.associate { it.date to it.hours.toList() }
        val awards = io { ledger.awardDatesNow(uid) }
        io { people.signOut() }
        assertEquals(People.SyncState.IDLE, people.syncState.value)
        newPhone(uid)

        io { people.signIn(email, password) }
        assertEquals(uid, owner)
        assertTrue(app.graph.settings.now.restored)
        assertEquals("Madina", people.session.value!!.name)
        assertEquals(168, io { people.bodyNow(uid) }.heightCm)
        assertEquals(days, io { ledger.daysNow(uid) })
        assertEquals(hours, io { ledger.hoursNow(uid, days.first().date, days.last().date) }.associate { it.date to it.hours.toList() })
        assertEquals(1, io { ledger.walksNow(uid) }.size)
        assertEquals(awards, io { ledger.awardDatesNow(uid) })
        assertEquals(emptySet(), io { ledger.unsentMonths(uid) })
    }

    @Test
    fun `the worker sends what is new`() {
        moveIn(email = email)
        walkToday(3000)
        assertEquals(1, io { ledger.unsentMonths(owner!!) }.size)
        assertEquals(ListenableWorker.Result.success(), io { worker().doWork() })
        assertEquals(0, io { ledger.unsentMonths(owner!!) }.size)
        assertTrue(app.graph.settings.now.syncedAt > 0)
    }

    @Test
    fun `a deleted account is gone from the server`() {
        moveIn(email = email)
        live(40)
        io { people.sync() }
        assertEquals(Problem.WRONG_LOGIN, assertFailsWith<CloudException> { io { people.deleteAccount("notogri1", null) } }.problem)
        io { people.deleteAccount(password, null) }
        assertNull(owner)
        assertEquals(Problem.WRONG_LOGIN, assertFailsWith<CloudException> { io { people.signIn(email, password) } }.problem)

        // The address is free again, and the new account starts empty.
        io { people.signUp("Madina", email, password) }
        io { people.sync() }
        assertEquals(0, io { ledger.daysNow(owner!!) }.size)
    }

    @Test
    @Config(application = OfflineApp::class)
    fun `without a connection nobody gets in, and the app says why`() {
        assertEquals(Problem.NETWORK, assertFailsWith<CloudException> { io { people.signIn(email, password) } }.problem)
        assertNull(owner)
    }
}
