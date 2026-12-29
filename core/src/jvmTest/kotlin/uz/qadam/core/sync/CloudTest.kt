package uz.qadam.core.sync

import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import uz.qadam.core.Award
import uz.qadam.core.Body
import uz.qadam.core.DayTotal
import uz.qadam.core.Walk
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.FirebaseAccounts
import uz.qadam.core.account.Http
import uz.qadam.core.account.HttpReply
import uz.qadam.core.account.Problem
import uz.qadam.core.account.Session
import uz.qadam.core.account.UrlHttp
import uz.qadam.core.time.*

/**
 * Talks to the real Firebase emulators, security rules included. Skipped unless they are running:
 * `cd firebase && firebase emulators:exec --project demo-qadam "../gradlew -p .. :core:jvmTest"`
 */
class CloudTest {
    private val authHost = System.getenv("FIREBASE_AUTH_EMULATOR_HOST")
    private val storeHost = System.getenv("FIRESTORE_EMULATOR_HOST")
    private val project = System.getenv("GCLOUD_PROJECT") ?: "demo-qadam"
    private val today = LocalDate.of(2026, 12, 27)

    private lateinit var accounts: FirebaseAccounts
    private lateinit var cloud: Firestore
    private var clock = System.currentTimeMillis()

    @Before
    fun connect() {
        assumeTrue("emulators are not running", authHost != null && storeHost != null)
        accounts = FirebaseAccounts(
            UrlHttp(), "demo-key",
            "http://$authHost/identitytoolkit.googleapis.com", "http://$authHost/securetoken.googleapis.com",
        ) { clock }
        cloud = Firestore(UrlHttp(), project, "http://$storeHost")
    }

    private fun Sync.now(uid: String, token: String, today: LocalDate, everything: Boolean) = runBlocking { run(uid, token, today, everything) }
    private fun mail() = "u${System.nanoTime()}@mail.uz"
    private fun problem(block: () -> Unit) = assertFailsWith<CloudException> { block() }.problem
    private val Session.token get() = tokens!!.id

    private fun day(date: LocalDate, steps: Int) =
        DayRecord(DayTotal(date, steps, 8_000, steps / 2), List(24) { if (it == 9) steps else 0 })

    /** A phone with its own copy of the data. */
    private class Phone(var profile: Profile? = null) : SyncStore {
        val days = HashMap<LocalDate, DayRecord>()
        val sentSteps = HashMap<LocalDate, Int>()
        val walks = HashMap<String, Walk>()
        val sentWalks = HashMap<String, Walk>()
        var medals = emptyMap<Award, LocalDate>()

        private fun monthOf(walk: Walk) =
            YearMonth.from(wallClock(walk.startedAt, TimeZone.UTC).date)

        override suspend fun profile() = profile
        override suspend fun saveProfile(profile: Profile) { this.profile = profile }
        override suspend fun awards() = medals
        override suspend fun saveAwards(awards: Map<Award, LocalDate>) { medals = awards }
        override suspend fun changedMonths() =
            days.filter { sentSteps[it.key] != it.value.total.steps }.keys.map { YearMonth.from(it) }.toSet() +
                walks.values.filter { sentWalks[it.id] != it }.map(::monthOf)
        override suspend fun month(month: YearMonth) = MonthRecord(
            month,
            days.filterKeys { YearMonth.from(it) == month },
            walks.filterValues { monthOf(it) == month },
        )
        override suspend fun saveMonth(record: MonthRecord) { days += record.days; walks += record.walks }
        override suspend fun markSent(record: MonthRecord) {
            record.days.forEach { (date, day) -> sentSteps[date] = day.total.steps }
            sentWalks += record.walks
        }
    }

    @Test
    fun `sign up, sign in, wrong password, taken address`() {
        val mail = mail()
        val created = accounts.signUp(" Aziza Karimova ", mail, "yetti-qadam")
        assertEquals("Aziza Karimova", created.name)
        val back = accounts.signIn(mail.uppercase(), "yetti-qadam")
        assertEquals(created.uid, back.uid)
        assertEquals("Aziza Karimova", back.name)
        assertEquals(Problem.WRONG_LOGIN, problem { accounts.signIn(mail, "sakkiz-qadam") })
        assertEquals(Problem.WRONG_LOGIN, problem { accounts.signIn(mail(), "yetti-qadam") })
        assertEquals(Problem.EMAIL_TAKEN, problem { accounts.signUp("B", mail, "yetti-qadam") })
        assertEquals(Problem.WEAK_PASSWORD, problem { accounts.signUp("B", mail(), "123") })
        assertEquals(Problem.BAD_EMAIL, problem { accounts.signUp("B", "bu-email-emas", "yetti-qadam") })
    }

    @Test
    fun `the token is renewed only when it is about to expire`() {
        val session = accounts.signUp("A", mail(), "yetti-qadam")
        assertEquals(session, accounts.refresh(session))
        clock += 3_580_000
        val renewed = accounts.refresh(session)
        assertNotEquals(session.tokens!!.expiresAt, renewed.tokens!!.expiresAt)
        assertEquals(session.uid, renewed.uid)
        cloud.list("users/${session.uid}/months", renewed.token)
        val broken = session.copy(tokens = session.tokens.copy(refresh = "yaroqsiz"))
        assertEquals(Problem.EXPIRED, problem { accounts.refresh(broken) })
    }

    @Test
    fun `a password reset never tells whether the address is known`() {
        val mail = mail()
        accounts.signUp("A", mail, "yetti-qadam")
        accounts.sendPasswordReset(mail, "ru")
        accounts.sendPasswordReset(mail(), "ru")
    }

    @Test
    fun `google sign in returns the same person every time`() {
        val id = System.nanoTime()
        val google = """{"sub":"$id","email":"g$id@gmail.com","email_verified":true,"name":"Botir"}"""
        val first = accounts.signInWithGoogle(google)
        assertEquals("Botir", first.name)
        assertEquals(first.uid, accounts.signInWithGoogle(google).uid)
    }

    @Test
    fun `a new phone gets the whole history back`() {
        val me = accounts.signUp("Aziza", mail(), "yetti-qadam")
        val old = Phone(Profile("Aziza", Body(165, 58), 9_000, changedAt = 10))
        listOf(today, today.minusDays(1), today.minusDays(40), today.minusDays(400)).forEach { old.days[it] = day(it, 7_000) }
        old.walks["w1"] = Walk("w1", 1_766_000_000_000, 1_766_001_800_000, 1_700, 3_000)
        old.medals = mapOf(Award.DAY_5K to today.minusDays(400))
        Sync(cloud, old).now(me.uid, me.token, today, everything = true)
        assertTrue(runBlocking { old.changedMonths() }.isEmpty())

        val fresh = Phone()
        Sync(cloud, fresh).now(me.uid, me.token, today, everything = true)
        assertEquals(old.days, fresh.days)
        assertEquals(old.walks, fresh.walks)
        assertEquals(old.medals, fresh.medals)
        assertEquals(old.profile, fresh.profile)
        assertTrue(runBlocking { fresh.changedMonths() }.isEmpty())
    }

    @Test
    fun `two phones agree on the bigger day, every walk and the latest profile`() {
        val me = accounts.signUp("A", mail(), "yetti-qadam")
        val a = Phone(Profile("A", Body(170, 70), 8_000, changedAt = 10))
        val b = Phone(Profile("A", Body(170, 68), 10_000, changedAt = 20))
        a.days[today] = day(today, 3_000)
        b.days[today] = day(today, 4_500)
        b.days[today.minusDays(1)] = day(today.minusDays(1), 900)
        val at = today.atTime(9, 0).toMs(TimeZone.UTC)
        a.walks["a"] = Walk("a", at, at + 600_000, 600, 1_000)
        b.walks["b"] = Walk("b", at, at + 700_000, 700, 1_200)
        Sync(cloud, a).now(me.uid, me.token, today, everything = true)
        Sync(cloud, b).now(me.uid, me.token, today, everything = true)
        a.walks["a"] = Walk("a", at, at, 0, 0, deleted = true)
        Sync(cloud, a).now(me.uid, me.token, today, everything = false)
        Sync(cloud, b).now(me.uid, me.token, today, everything = false)
        assertEquals(a.days, b.days)
        assertEquals(4_500, a.days[today]!!.total.steps)
        assertEquals(a.walks, b.walks)
        assertEquals(setOf("a", "b"), b.walks.keys)
        assertTrue(b.walks["a"]!!.deleted)
        assertEquals(10_000, a.profile!!.goal)
        assertEquals(a.profile, b.profile)
    }

    @Test
    fun `writing over somebody else's change is noticed and merged`() {
        val me = accounts.signUp("A", mail(), "yetti-qadam")
        val other = Phone().apply { days[today] = day(today, 5_000) }
        var interrupted = false
        val http = object : Http {
            val real = UrlHttp()
            override fun send(url: String, body: String?, headers: Map<String, String>): HttpReply {
                if (url.endsWith(":commit") && !interrupted) {
                    interrupted = true
                    Sync(cloud, other).now(me.uid, me.token, today, everything = false)
                }
                return real.send(url, body, headers)
            }
        }
        val mine = Phone().apply { days[today] = day(today, 4_000); days[today.minusDays(1)] = day(today.minusDays(1), 100) }
        Sync(Firestore(http, project, "http://$storeHost"), mine).now(me.uid, me.token, today, everything = false)
        assertTrue(interrupted)
        assertEquals(5_000, mine.days[today]!!.total.steps)
        val check = Phone()
        Sync(cloud, check).now(me.uid, me.token, today, everything = true)
        assertEquals(mine.days, check.days)
    }

    @Test
    fun `nobody can read or write another person's data`() {
        val me = accounts.signUp("A", mail(), "yetti-qadam")
        val stranger = accounts.signUp("B", mail(), "yetti-qadam")
        Sync(cloud, Phone(Profile("A", Body(), 8_000, 1)).apply { days[today] = day(today, 100) })
            .now(me.uid, me.token, today, everything = true)
        assertFailsWith<CloudException> { cloud.read(listOf("users/${me.uid}"), stranger.token) }
        assertFailsWith<CloudException> { cloud.list("users/${me.uid}/months", stranger.token) }
        assertFailsWith<CloudException> { cloud.commit(listOf(Write.Put("users/${me.uid}/months/2026-11", mapOf("days" to emptyMap<String, Any>(), "walks" to emptyMap<String, Any>()), null)), stranger.token) }
        assertFailsWith<CloudException> { cloud.commit(listOf(Write.Put("users/${stranger.uid}/files/a", mapOf("days" to 1), null)), stranger.token) }
        assertFailsWith<CloudException> { cloud.commit(listOf(Write.Put("users/${stranger.uid}", mapOf("name" to "x", "admin" to true), null)), stranger.token) }
        assertFailsWith<CloudException> { cloud.commit(listOf(Write.Put("users/${stranger.uid}/months/yanvar", mapOf("days" to emptyMap<String, Any>(), "walks" to emptyMap<String, Any>()), null)), stranger.token) }
    }

    @Test
    fun `deleting an account leaves nothing behind`() {
        val mail = mail()
        val me = accounts.signUp("A", mail, "yetti-qadam")
        val phone = Phone(Profile("A", Body(), 8_000, 1)).apply {
            days[today] = day(today, 100); days[today.minusDays(60)] = day(today.minusDays(60), 100)
        }
        val sync = Sync(cloud, phone)
        sync.now(me.uid, me.token, today, everything = true)
        assertEquals(2, cloud.list("users/${me.uid}/months", me.token).size)
        runBlocking { sync.erase(me.uid, me.token) }
        assertTrue(cloud.list("users/${me.uid}/months", me.token).isEmpty())
        assertTrue(cloud.read(listOf("users/${me.uid}"), me.token).isEmpty())
        accounts.delete(me)
        assertEquals(Problem.WRONG_LOGIN, problem { accounts.signIn(mail, "yetti-qadam") })
    }

    @Test
    fun `no connection is reported as such`() {
        val nowhere = FirebaseAccounts(UrlHttp(), "k", "http://127.0.0.1:9", "http://127.0.0.1:9")
        assertEquals(Problem.NETWORK, problem { nowhere.signIn("a@mail.uz", "12345678") })
    }

    @Test
    fun `values survive the trip through the wire format`() {
        val value = mapOf("s" to "a\"b", "n" to 5L, "b" to true, "z" to null, "l" to listOf(1L, "x"), "m" to mapOf("k" to 2L))
        assertEquals(value, Firestore.decode(Firestore.encode(value)))
        assertNull(Firestore.decode(Firestore.encode(null)))
    }
}
