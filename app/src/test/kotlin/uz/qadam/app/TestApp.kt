package uz.qadam.app

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.yearMonth
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorBuilder
import uz.qadam.app.data.Seal
import uz.qadam.core.Mark
import uz.qadam.core.StepMath
import uz.qadam.core.Walk
import uz.qadam.core.account.Accounts
import uz.qadam.core.sync.DayRecord
import uz.qadam.core.sync.Firestore
import uz.qadam.core.sync.MonthRecord
import uz.qadam.core.time.hereZone
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.now
import uz.qadam.core.time.toMs

/** The app as it is, except that nothing is encrypted: a computer has no Android Keystore. */
open class TestApp : QadamApp() {
    protected open val hasSensor = true
    protected open val accounts: Accounts? = null
    protected open val cloud: Firestore? = null

    override fun build(): AndroidGraph {
        val sensors = shadowOf(getSystemService(SensorManager::class.java))
        if (hasSensor) sensors.addSensor(SensorBuilder.newBuilder().setType(Sensor.TYPE_STEP_COUNTER).build())
        return AndroidGraph(this, OpenSeal, accounts, cloud)
    }

    override fun onCreate() {
        // Robolectric starts its own clock in 1970, java.time shows the real one.
        SystemClock.setCurrentTimeMillis(Instant.now().toEpochMilli())
        super.onCreate()
    }
}

/** A phone without any way to feel steps. */
class NoSensorApp : TestApp() {
    override val hasSensor = false
}

/** Moves the phone to a time zone where it is [hour] o'clock now. */
fun hour(hour: Int) {
    val offset = (hour - Instant.now().atZone(ZoneOffset.UTC).hour).let { if (it > 14) it - 24 else if (it < -11) it + 24 else it }
    TimeZone.setDefault(TimeZone.getTimeZone("GMT%+03d:00".format(offset)))
}

object OpenSeal : Seal {
    override fun close(text: String) = text.reversed()
    override fun open(sealed: String) = sealed.reversed()
}

val app: TestApp get() = ApplicationProvider.getApplicationContext()

/** The database refuses to work on the main thread, where tests run. */
fun <T> io(work: suspend () -> T): T = runBlocking(Dispatchers.IO) { work() }

fun allow(vararg permissions: String = arrayOf(Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS)) =
    shadowOf(app).grantPermissions(*permissions)

/** Skips everything that comes before the first screen of the app. */
fun moveIn(name: String = "Madina", height: Int = 168, goal: Int = 8000, email: String? = "madina@mail.uz") = io {
    allow()
    val people = app.graph.people
    if (email == null) people.continueAsGuest() else people.signUp(name, email, "parol12345")
    people.change { copy(heightCm = height, weightKg = 62, goal = goal, ready = true) }
    app.graph.settings.change { copy(languageChosen = true, permissionAsked = true) }
}

/** The hours of an ordinary day: to work, to lunch, home and a stroll in the evening. */
private val rhythm = listOf(0, 0, 0, 0, 0, 0, 2, 9, 14, 6, 4, 5, 10, 9, 4, 3, 4, 8, 11, 7, 3, 1, 0, 0)

fun hoursOf(steps: Int, until: Int = 24): List<Int> {
    val part = rhythm.take(until).ifEmpty { listOf(1) }
    val all = part.sum().coerceAtLeast(1)
    val hours = List(24) { hour -> part.getOrElse(hour) { 0 } * steps / all }
    return hours.toMutableList().also { it[(until - 1).coerceIn(0, 23)] += steps - hours.sum() }
}

/** [days] days that end yesterday, the same ones every time. */
fun live(days: Int, goal: Int = 8000, today: LocalDate = LocalDate.now()) = io {
    val owner = app.graph.settings.now.owner!!
    val random = Random(7)
    val records = (days downTo 1).map { ago ->
        val date = today.minusDays(ago.toLong())
        val steps = if (ago in 1..5) 8200 + random.nextInt(2600) else 4200 + random.nextInt(8000)
        DayRecord(uz.qadam.core.DayTotal(date, steps, goal, (StepMath.activeMs(steps, Long.MAX_VALUE) / 1000)), hoursOf(steps))
    }
    records.groupBy { it.total.date.yearMonth }.forEach { (month, list) ->
        app.graph.ledger.mergeMonth(owner, MonthRecord(month, list.associateBy { it.total.date }))
    }
}

/** Steps of today, up to the hour that is now. */
fun walkToday(steps: Int, goal: Int = 8000) = io {
    val today = LocalDate.now()
    val total = uz.qadam.core.DayTotal(today, steps, goal, StepMath.activeMs(steps, Long.MAX_VALUE) / 1000)
    app.graph.ledger.mergeMonth(
        app.graph.settings.now.owner!!,
        MonthRecord(today.yearMonth, mapOf(today to DayRecord(total, hoursOf(steps, LocalTime.now().hour + 1)))),
    )
}

fun stroll(daysAgo: Long, hour: Int, minutes: Int, steps: Int) = io {
    val start = LocalDate.now().minusDays(daysAgo).atTime(hour, 12).toMs(hereZone())
    app.graph.ledger.saveWalk(app.graph.settings.now.owner!!, Walk("walk-$daysAgo-$hour", start, start + minutes * 60_000L, minutes * 60, steps))
}

fun mark(total: Long, at: Long = System.currentTimeMillis(), up: Long = at, boot: Int = 1) = Mark(total, boot, at, up)

fun Context.text(id: Int, vararg args: Any): String = getString(id, *args)
