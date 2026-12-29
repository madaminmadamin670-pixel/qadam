package uz.qadam.app

import java.util.TimeZone
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import uz.qadam.app.account.People
import uz.qadam.app.data.Ledger
import uz.qadam.app.data.LooseDrawer
import uz.qadam.app.data.LooseVault
import uz.qadam.app.data.Settings
import uz.qadam.app.data.looseDb
import uz.qadam.app.steps.Recall
import uz.qadam.app.steps.Tracker
import uz.qadam.app.steps.WalkKeeper
import uz.qadam.core.account.PhoneAccounts
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.toMs

/** From the step memory of an iPhone to the history. */
class RecallTest {
    private val today = LocalDate(2026, 12, 29)
    private var now = 0L
    private val memory = Memory()
    private val device = TestDevice()
    private val vault = LooseVault()
    private val db = looseDb()
    private val settings by lazy { Settings(LooseDrawer()) }
    private val ledger by lazy { Ledger(db.steps()) { "this phone" } }
    private val walks by lazy { WalkKeeper(LooseDrawer()) { now } }
    private val people by lazy {
        People(device, CoroutineScope(Dispatchers.Default), settings, vault, db.people(), ledger, PhoneAccounts({ vault["people"] }, { vault["people"] = it }), null) {}
    }
    private val tracker by lazy { Tracker(device, settings, people, ledger, walks) }
    private val recall by lazy { Recall(settings, people, ledger, walks, tracker, LooseDrawer(), { "this phone" }, { now }) { from, to -> memory.ask(from, to) } }

    @BeforeTest
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tashkent"))

    private fun at(hour: Int, minute: Int = 0, daysAgo: Long = 0) = today.minusDays(daysAgo).atTime(hour, minute).toMs()
    private val owner get() = settings.now.owner!!
    private suspend fun steps(daysAgo: Long = 0) = ledger.dayNow(owner, today.minusDays(daysAgo))?.steps ?: 0
    private suspend fun hours() = ledger.hoursNow(owner, today, today).single().hours.withIndex().filter { it.value > 0 }.associate { it.index to it.value }

    private suspend fun look(hour: Int, minute: Int = 0) {
        now = at(hour, minute)
        recall.catchUp()
    }

    @Test
    fun `the first person gets the past week and every hour of it`() = runBlocking {
        memory.walk(at(9, daysAgo = 8), 10)
        for (day in 0L..6L) memory.walk(at(8, 45, day), 30)
        people.continueAsGuest()
        look(17)
        assertEquals((0L..6L).map { 3000 }, (0L..6L).map { steps(it) })
        assertEquals(mapOf(8 to 1500, 9 to 1500), hours())
        assertEquals(7, ledger.daysNow(owner).size)
        assertEquals(3000 * 600 / 1000, ledger.dayNow(owner, today)!!.activeSec)
    }

    @Test
    fun `steps that reach the memory late are found, and nothing counts twice`() = runBlocking {
        people.continueAsGuest()
        memory.walk(at(10), 5)
        look(10, 5)
        assertEquals(500, steps())
        look(10, 6)
        look(10, 6)
        assertEquals(500, steps())
        memory.walk(at(10, 4), 1, perMinute = 30)
        look(10, 50)
        assertEquals(530, steps())
        memory.walk(at(10, 49), 1, perMinute = 40)
        memory.walk(at(12), 1, perMinute = 7)
        look(12, 30)
        assertEquals(577, steps())
        assertEquals(mapOf(10 to 570, 12 to 7), hours())
    }

    @Test
    fun `whoever comes later on this phone starts from now`() = runBlocking {
        memory.walk(at(9), 10)
        people.signUp("Madina", "madina@mail.uz", "parol12345")
        look(10, 20)
        val madina = owner
        people.signOut()
        memory.walk(at(10, 25), 5)
        people.signUp("Karim", "karim@mail.uz", "parol12345")
        look(10, 40)
        assertEquals(0, steps())
        memory.walk(at(10, 45), 2)
        look(10, 50)
        assertEquals(200, steps())
        assertEquals(1000, ledger.dayNow(madina, today)!!.steps)
    }

    @Test
    fun `steps taken while counting is off never come back`() = runBlocking {
        people.continueAsGuest()
        memory.walk(at(10), 3)
        look(10, 5)
        tracker.setCounting(false)
        memory.walk(at(10, 10), 5)
        look(10, 20)
        tracker.setCounting(true)
        look(10, 21)
        memory.walk(at(10, 30), 4)
        look(10, 40)
        assertEquals(700, steps())
        memory.walk(at(11, 30), 1)
        look(12)
        assertEquals(mapOf(10 to 700, 11 to 100), hours())
    }

    @Test
    fun `an open screen shows every step at once`() = runBlocking {
        people.continueAsGuest()
        memory.walk(at(10), 1)
        look(10, 1)
        val from = recall.listenFrom()!!
        assertEquals(at(10), from)
        memory.walk(at(10, 1), 1)
        now = at(10, 2)
        recall.hear(from, memory.ask(from, now)!!)
        assertEquals(200, steps())
        now = at(11, 1)
        recall.hear(from, memory.ask(from, now)!!)
        assertEquals(200, steps())
        assertEquals(at(11), recall.listenFrom())
        // Somebody else listens from the moment they came.
        ledger.startOver()
        look(11, 5)
        assertEquals(at(11, 5), recall.listenFrom())
    }

    @Test
    fun `nothing happens before the person has allowed it`() = runBlocking {
        memory.walk(at(9, daysAgo = 3), 10)
        memory.silent = true
        people.continueAsGuest()
        look(12)
        assertNull(recall.listenFrom())
        memory.silent = false
        look(12, 1)
        assertEquals(1000, steps(daysAgo = 3))
    }

    @Test
    fun `a walk goes on while the phone is in the pocket`() = runBlocking {
        people.continueAsGuest()
        look(9)
        walks.start()
        memory.walk(at(9), 65)
        look(10, 6)
        assertEquals(6500, walks.live.value!!.steps)
        now = at(10, 7)
        walks.pause()
        memory.walk(at(10, 8), 5)
        look(10, 14)
        now = at(10, 15)
        walks.resume()
        memory.walk(at(10, 15), 10)
        look(10, 26)
        assertEquals(7500, walks.live.value!!.steps)
        recall.hearWalk(at(10, 15), memory.ask(at(10, 15), now)!!)
        val walk = walks.finish()!!
        assertEquals(7500, walk.steps)
        assertEquals((67 + 11) * 60, walk.movingSec)
    }

    @Test
    fun `a forgotten walk ends where the steps ended`() = runBlocking {
        people.continueAsGuest()
        look(9)
        walks.start()
        memory.walk(at(9), 20)
        memory.walk(at(11), 10)
        look(11, 15)
        assertNull(walks.live.value)
        val walk = ledger.walksNow(owner).single()
        assertEquals(2000, walk.steps)
        assertEquals(at(9, 20), walk.endedAt)
        assertEquals(3000, steps())
    }

    @Test
    fun `a walk nobody has looked at for hours is still there while the steps go on`() = runBlocking {
        people.continueAsGuest()
        look(9)
        walks.start()
        repeat(6) { memory.walk(at(9 + it / 2, it % 2 * 30), 5) }
        look(11, 50)
        assertEquals(3000, assertNotNull(walks.live.value).steps)
        Unit
    }
}
