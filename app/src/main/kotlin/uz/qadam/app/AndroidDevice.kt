package uz.qadam.app

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import uz.qadam.app.account.OldVersion
import uz.qadam.app.account.SyncWorker
import uz.qadam.app.data.Ledger
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.adapted
import uz.qadam.app.lang.current
import uz.qadam.app.steps.Reminders
import uz.qadam.app.steps.StepFeed
import uz.qadam.app.steps.StepService
import uz.qadam.app.widget.StepWidget
import uz.qadam.core.Award

/** What an Android phone does for the shared part of the app. */
class AndroidDevice(private val app: Context) : Device {
    override val lang: Lang get() = Lang.current(app.adapted())
    override val hours24: Boolean get() = DateFormat.is24HourFormat(app)
    override val feelsSteps: Boolean get() = app.graph.feed.source != StepFeed.Source.NONE

    /** Older versions of Android let every app count steps and show notifications. */
    override val asksForSteps: Boolean get() = Build.VERSION.SDK_INT >= 29
    override val asksForNotes: Boolean get() = Build.VERSION.SDK_INT >= 33
    override val asksAtOnce: Boolean get() = false
    override val remindsAwake: Boolean get() = true

    override fun mayCount(): Boolean = StepFeed.allowed(app)
    override fun startCounting() = StepService.start(app)
    override fun stopCounting() = StepService.stop(app)
    override fun setLive(on: Boolean) = app.graph.feed.setLive(on)

    /** The service never sleeps, and the first reading after a pause brings what it has missed. */
    override suspend fun catchUp() = Unit

    override fun planReminders() = Reminders.schedule(app)
    override fun cheerGoal(steps: Int) = app.graph.notes.goalReached(steps)
    override fun cheerAwards(new: Set<Award>) = app.graph.notes.awards(new)
    override fun redrawWidget() = StepWidget.refreshSoon(app)

    override fun startCopying() = SyncWorker.start(app)
    override fun copySoon() = SyncWorker.soon(app)
    override fun stopCopying() = SyncWorker.stop(app)

    /** Android itself shows the names of the notification channels. */
    override fun languageChanged() = app.graph.notes.createChannels()

    override suspend fun bringOldDays(owner: String, ledger: Ledger) = OldVersion.moveInto(app, owner, ledger)

    override fun report(what: String, problem: Throwable) {
        Log.e("Qadam", what, problem)
    }
}
