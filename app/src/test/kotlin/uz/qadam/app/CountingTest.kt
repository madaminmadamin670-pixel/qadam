package uz.qadam.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.SystemClock
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorBuilder
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSystemClock
import uz.qadam.app.data.FileDrawer
import uz.qadam.app.steps.Reminders
import uz.qadam.app.steps.StartReceiver
import uz.qadam.app.steps.StepFeed
import uz.qadam.app.steps.StepService
import uz.qadam.app.steps.WalkKeeper
import uz.qadam.core.Award
import uz.qadam.core.time.now
import uz.qadam.core.time.of
import uz.qadam.core.time.plusDays

/** From the step sensor to the history, the notifications and the reminders. */
@RunWith(RobolectricTestRunner::class)
class CountingTest {
    private val graph get() = app.graph
    private val owner get() = graph.settings.now.owner!!
    private val shade get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val sensors get() = app.getSystemService(SensorManager::class.java)
    private var now = 0L

    @Before
    fun setUp() {
        hour(17)
        now = System.currentTimeMillis() - 20 * 60_000
    }

    /** The counter shows [total] some [seconds] after the reading before. */
    private fun read(total: Long, seconds: Int = 10, boot: Int = 1) = io {
        now += seconds * 1000
        graph.tracker.onReading(mark(total, now, boot = boot), 15_000)
    }

    private fun steps(date: LocalDate = LocalDate.now()) = io { graph.ledger.dayNow(owner, date)?.steps ?: 0 }

    private fun await(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            check(System.nanoTime() < end) { "not yet: $what" }
            Thread.sleep(10)
        }
    }

    @Test
    fun `only steps after the first reading count, a restart loses nothing`() {
        moveIn()
        read(10_000)
        assertEquals(0, steps())
        read(10_030)
        read(10_050)
        assertEquals(50, steps())
        read(40, boot = 2)
        assertEquals(90, steps())
        assertEquals(90, io { graph.ledger.hoursNow(owner, LocalDate.now(), LocalDate.now()) }.single().hours.sum())
    }

    @Test
    fun `nothing is counted while counting is off`() {
        moveIn()
        read(100)
        read(120)
        io { graph.tracker.setCounting(false) }
        read(500)
        io { graph.tracker.setCounting(true) }
        read(700)
        read(710)
        assertEquals(30, steps())
    }

    @Test
    fun `the finish is announced once and only when nobody is looking`() {
        moveIn(goal = 1000)
        read(0)
        read(990, seconds = 600)
        assertNull(shade.getNotification(2))
        read(1010)
        assertEquals(app.text(R.string.finish_title), shadowOf(shade.getNotification(2)).contentTitle)
        app.getSystemService(NotificationManager::class.java).cancel(2)
        read(1040)
        assertNull(shade.getNotification(2))
    }

    @Test
    fun `an open screen keeps the shade quiet`() {
        moveIn(goal = 1000)
        graph.tracker.watched = true
        read(0)
        read(1500, seconds = 900)
        assertNull(shade.getNotification(2))
        assertEquals(1500, steps())
    }

    /** A sensor that jumps by thousands in ten seconds is broken; nobody walks like that. */
    @Test
    fun `impossible jumps are cut down`() {
        moveIn()
        read(0)
        read(5000)
        assertTrue(steps() < 200, "${steps()}")
    }

    @Test
    fun `awards are given once`() {
        moveIn()
        live(3)
        walkToday(9000)
        val first = io { graph.tracker.lookForAwards(owner) }
        assertTrue(Award.DAY_5K in first && Award.STREAK_3 in first, first.toString())
        assertEquals(emptySet(), io { graph.tracker.lookForAwards(owner) })
    }

    @Test
    fun `the service listens to the sensor and keeps a notification`() {
        moveIn()
        val service = Robolectric.buildService(StepService::class.java, Intent()).create().startCommand(0, 1)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        await("listener") { shadowOf(sensors).hasListener(graph.feed) }
        val counter = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)!!
        for (total in listOf(5000f, 5012f)) {
            val event = SensorEventBuilder.newBuilder(counter, floatArrayOf(total)).setTimestamp(SystemClock.elapsedRealtimeNanos()).build()
            val done = CountDownLatch(1)
            graph.feed.post { shadowOf(sensors).sendSensorEventToListeners(event); done.countDown() }
            assertTrue(done.await(5, TimeUnit.SECONDS))
            SystemClock.setCurrentTimeMillis(System.currentTimeMillis() + 4_000)
        }
        assertEquals(12, steps())
        service.destroy()
        await("no listener") { !shadowOf(sensors).hasListener(graph.feed) }
    }

    /** Phones without a step counter chip tell of single steps, which are saved together. */
    @Test
    fun `the last steps of a walk do not wait for the next walk`() {
        moveIn()
        val shadow = shadowOf(sensors)
        shadow.removeSensor(sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER))
        val chip = SensorBuilder.newBuilder().setType(Sensor.TYPE_STEP_DETECTOR).build()
        shadow.addSensor(chip)
        val totals = CopyOnWriteArrayList<Long>()
        val feed = StepFeed(app, lastTotal = { 100 }) { mark, _ -> totals += mark.total }
        assertEquals(StepFeed.Source.DETECTOR, feed.source)
        feed.setBackground(true)
        await("listener") { shadow.hasListener(feed) }
        repeat(14) {
            val event = SensorEventBuilder.newBuilder(chip, floatArrayOf(1f)).setTimestamp(SystemClock.elapsedRealtimeNanos()).build()
            val done = CountDownLatch(1)
            feed.post { shadow.sendSensorEventToListeners(event); done.countDown() }
            assertTrue(done.await(5, TimeUnit.SECONDS))
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        }
        assertEquals(listOf(100L, 101L, 111L), totals.toList())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
        await("the last three steps") { totals.last() == 114L }
        feed.setBackground(false)
        await("no listener") { !shadow.hasListener(feed) }
        assertEquals(4, totals.size)
    }

    @Test
    fun `counting comes back after the phone restarts`() {
        moveIn()
        assertEquals(StepFeed.Source.COUNTER, graph.feed.source)
        shadowOf(app).clearStartedServices()
        StartReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(StepService::class.java.name, shadowOf(app).nextStartedService.component!!.className)

        io { graph.people.signOut() }
        shadowOf(app).clearStartedServices()
        StartReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun `a walk counts its own steps and time`() {
        var clock = 1_000_000L
        val keeper = WalkKeeper(FileDrawer(app, "walk")) { clock }
        keeper.start()
        clock += 60_000
        keeper.add(110, clock)
        keeper.pause()
        clock += 300_000
        keeper.add(500, clock)
        keeper.resume()
        clock += 60_000
        keeper.add(90, clock)
        // The app was closed and opened again.
        val walk = WalkKeeper(FileDrawer(app, "walk")) { clock }.finish()!!
        assertEquals(200, walk.steps)
        assertEquals(120, walk.movingSec)
        assertNull(WalkKeeper(FileDrawer(app, "walk")).live.value)
    }

    @Test
    fun `a forgotten walk ends at its last step and a short one is not kept`() {
        var clock = 1_000_000L
        val keeper = WalkKeeper(FileDrawer(app, "walk")) { clock }
        keeper.start()
        clock += 600_000
        keeper.add(1000, clock)
        clock += 3_600_000
        assertEquals(600, keeper.finishForgotten()!!.movingSec)
        keeper.start()
        clock += 5_000
        keeper.add(8, clock)
        assertNull(keeper.finish())
        assertNull(keeper.live.value)
    }

    @Test
    fun `reminders come only when they help`() {
        moveIn()
        walkToday(6500)
        io { Reminders.remind(app, "uz.qadam.app.REMIND_GOAL") }
        val note = shadowOf(shade.getNotification(4))
        assertTrue("1\u00A0500" in note.contentTitle.toString(), note.contentTitle.toString())
        app.getSystemService(NotificationManager::class.java).cancelAll()

        walkToday(8200)
        io { Reminders.remind(app, "uz.qadam.app.REMIND_GOAL") }
        assertEquals(0, shade.size())
    }

    @Test
    fun `alarms are set for the next evening and the next working hour`() {
        val today = LocalDate.of(2026, 12, 27)
        val tomorrow = today.plusDays(1)
        val noon = today.atTime(12, 0)
        assertEquals(today.atTime(19, 0), Reminders.nextDaily(noon, LocalTime.of(19, 0)))
        assertEquals(tomorrow.atTime(9, 0), Reminders.nextDaily(noon, LocalTime.of(9, 0)))
        assertEquals(today.atTime(12, 50), Reminders.nextHourly(noon))
        assertEquals(tomorrow.atTime(10, 50), Reminders.nextHourly(today.atTime(20, 0)))

        moveIn()
        Reminders.schedule(app)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        assertEquals(1, alarms.scheduledAlarms.size)
        graph.settings.change { copy(remindAt = null, moveReminder = true) }
        Reminders.schedule(app)
        assertEquals(1, alarms.scheduledAlarms.size)
        graph.settings.change { copy(moveReminder = false) }
        Reminders.schedule(app)
        assertEquals(0, alarms.scheduledAlarms.size)
    }
}
