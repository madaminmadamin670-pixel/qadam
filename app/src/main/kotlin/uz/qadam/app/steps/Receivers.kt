package uz.qadam.app.steps

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import uz.qadam.app.graph
import uz.qadam.app.widget.StepWidget
import uz.qadam.core.time.hereZone
import uz.qadam.core.time.now
import uz.qadam.core.time.nowMs
import uz.qadam.core.time.plusDays
import uz.qadam.core.time.toMs
import uz.qadam.core.time.wallClock

/** Brings counting back after a restart or an update. */
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        StepService.start(context)
        Reminders.schedule(context)
        StepWidget.refreshSoon(context)
    }
}

/** Times do not have to be exact, so no exact alarm permission is needed. */
object Reminders {
    private const val GOAL = "uz.qadam.app.REMIND_GOAL"
    private const val MOVE = "uz.qadam.app.REMIND_MOVE"
    private const val MOVE_MINUTE = 50
    private val MOVE_HOURS = 10..19

    fun schedule(context: Context) {
        val prefs = context.graph.settings.now
        val now = wallClock(nowMs())
        val signedIn = prefs.owner != null
        set(context, GOAL, prefs.remindAt?.takeIf { signedIn }?.let { nextDaily(now, LocalTime(it / 60, it % 60)) })
        set(context, MOVE, if (signedIn && prefs.moveReminder) nextHourly(now) else null)
    }

    internal fun nextDaily(now: LocalDateTime, time: LocalTime): LocalDateTime =
        now.date.atTime(time).takeIf { it > now } ?: now.date.plusDays(1).atTime(time)

    internal fun nextHourly(now: LocalDateTime): LocalDateTime =
        MOVE_HOURS.map { now.date.atTime(it, MOVE_MINUTE) }.firstOrNull { it > now }
            ?: now.date.plusDays(1).atTime(MOVE_HOURS.first, MOVE_MINUTE)

    private fun set(context: Context, action: String, at: LocalDateTime?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) {
            alarms.cancel(intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toMs(hereZone()), intent)
        }
    }

    suspend fun remind(context: Context, action: String?) {
        val graph = context.graph
        if (!graph.settings.now.counting) return
        when (action) {
            GOAL -> {
                val day = graph.tracker.today() ?: return
                val left = day.goal - day.steps
                if (left > 0) graph.notes.goalReminder(left, minutes = (left / STEPS_PER_MINUTE).coerceAtLeast(1))
            }
            MOVE -> if (graph.tracker.stepsInLastHour(LocalTime.now()) < ENOUGH_STEPS) graph.notes.moveReminder()
        }
    }

    private const val STEPS_PER_MINUTE = 100
    private const val ENOUGH_STEPS = 250
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.graph.scope.launch {
            try {
                context.graph.notes.createChannels()
                Reminders.remind(context, intent.action)
            } finally {
                Reminders.schedule(context)
                pending.finish()
            }
        }
    }
}
