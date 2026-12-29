package uz.qadam.app.steps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import uz.qadam.app.Action
import uz.qadam.app.MainActivity
import uz.qadam.app.R
import uz.qadam.app.data.Prefs
import uz.qadam.app.lang.Words
import uz.qadam.app.lang.adapted
import uz.qadam.core.Award
import uz.qadam.core.DayTotal

/** Everything the app puts into the notification shade. */
class Notes(base: Context, private val prefs: () -> Prefs) {
    private val app = base.applicationContext
    private val manager = app.getSystemService(NotificationManager::class.java)

    // The language may change while the app lives, so nothing is cached.
    private val context: Context get() = app.adapted()

    /** Channel names follow the language, so this runs again after it changes. */
    fun createChannels() {
        val c = context
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(STEPS, c.getString(R.string.channel_steps), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
                NotificationChannel(CHEER, c.getString(R.string.channel_cheer), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(REMIND, c.getString(R.string.channel_remind), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    /** The lasting notification of the counting service. */
    fun steps(day: DayTotal, walk: LiveWalk?): Notification {
        val c = context
        val words = Words(c, prefs().units)
        val left = day.goal - day.steps
        val text = when {
            walk != null && walk.paused -> c.getString(R.string.walk_paused)
            walk != null -> c.getString(R.string.walk_running)
            left <= 0 -> c.getString(R.string.finish_reached)
            else -> c.resources.getQuantityString(R.plurals.to_finish, left, words.count(left))
        }
        return NotificationCompat.Builder(c, STEPS)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(c.getColor(R.color.lapis))
            .setContentTitle(c.resources.getQuantityString(R.plurals.steps, day.steps, words.count(day.steps)))
            .setContentText(text)
            .setProgress(day.goal, day.steps.coerceAtMost(day.goal), false)
            .setContentIntent(open(if (walk != null) Action.WALK else null))
            .setOngoing(true)
            .setShowWhen(false)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun showSteps(day: DayTotal, walk: LiveWalk?) = manager.notify(STEPS_ID, steps(day, walk))

    fun goalReached(steps: Int) {
        val c = context
        show(GOAL_ID, CHEER, c.getString(R.string.finish_title), c.getString(R.string.finish_text, Words(c, prefs().units).count(steps)))
    }

    fun awards(awards: Collection<Award>) {
        if (awards.isEmpty()) return
        val c = context
        val words = Words(c, prefs().units)
        show(
            AWARD_ID, CHEER,
            c.resources.getQuantityString(R.plurals.new_tiles, awards.size, awards.size),
            awards.joinToString { awardName(words, it) },
            Action.AWARDS,
        )
    }

    fun goalReminder(left: Int, minutes: Int) {
        val c = context
        show(
            REMIND_ID, REMIND,
            c.resources.getQuantityString(R.plurals.to_finish, left, Words(c, prefs().units).count(left)),
            c.resources.getQuantityString(R.plurals.remind_text, minutes, minutes),
        )
    }

    fun moveReminder() {
        val c = context
        show(MOVE_ID, REMIND, c.getString(R.string.move_title), c.getString(R.string.move_text))
    }

    private fun show(id: Int, channel: String, title: String, text: String, place: String? = null) {
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        manager.notify(
            id,
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_note)
                .setColor(app.getColor(R.color.lapis))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open(place))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun open(place: String?): PendingIntent = PendingIntent.getActivity(
        app, place.hashCode(),
        Intent(app, MainActivity::class.java).setAction(place ?: Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val STEPS_ID = 1
        private const val GOAL_ID = 2
        private const val AWARD_ID = 3
        private const val REMIND_ID = 4
        private const val MOVE_ID = 5
        private const val STEPS = "steps"
        private const val CHEER = "cheer"
        private const val REMIND = "remind"
    }
}
