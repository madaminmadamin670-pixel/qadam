package uz.qadam.app

import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSLog
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIApplication
import uz.qadam.app.data.Ledger
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.Words
import uz.qadam.app.res.Texts
import uz.qadam.app.steps.Notes
import uz.qadam.app.steps.Pedometer
import uz.qadam.core.Award

/** What an iPhone does for the shared part of the app. [reloadWidget] is Swift's part: only Swift can talk to WidgetKit. */
class IosDevice(private val reloadWidget: () -> Unit) : Device {
    lateinit var graph: IosGraph

    // ---- language

    private val chosen = MutableStateFlow(Lang.of(NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String ?: "en"))
    val language: StateFlow<Lang> = chosen.asStateFlow()
    override val lang: Lang get() = chosen.value

    /** The system reads the same setting, so its own questions come in this language from the next start on. */
    fun choose(lang: Lang) {
        NSUserDefaults.standardUserDefaults.setObject(listOf(lang.tag), "AppleLanguages")
        chosen.value = lang
    }

    override val hours24: Boolean
        get() = NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)?.contains('a') != true

    override fun languageChanged() = planReminders()

    fun words() = Words(Texts(lang), graph.settings.now.units, hours24)

    // ---- steps

    val pedometer = Pedometer()
    private val walkMeter = Pedometer()

    @Volatile
    private var seen = false
    private var walkWatch: Job? = null

    /** Where the present listener began. */
    @Volatile
    private var listeningFrom: Long? = null

    /** A simulator has no chip; for pictures it pretends to have one. */
    var demo = false

    override val feelsSteps: Boolean get() = demo || pedometer.works
    override val asksForSteps: Boolean get() = true
    override val asksForNotes: Boolean get() = true
    override val asksAtOnce: Boolean get() = true
    override val remindsAwake: Boolean get() = false

    override fun mayCount(): Boolean = demo || pedometer.allowed

    /** The chip counts by itself; what starts here is only the reading of it. */
    override fun startCounting() {
        plan()
        graph.scope.launch {
            graph.recall.catchUp()
            if (seen) listen()
        }
    }

    override fun stopCounting() = stopListening()

    private fun stopListening() {
        pedometer.stop()
        walkMeter.stop()
        walkWatch?.cancel()
    }

    override fun setLive(on: Boolean) {
        seen = on
        if (on) return
        stopListening()
        // Nobody has to be reminded today who has reached the goal in the meantime.
        planReminders()
    }

    override suspend fun catchUp() = graph.recall.catchUp()

    /** Counts along while a screen is open. The hour of the listener passes, and then a new one begins. */
    private suspend fun listen() {
        val recall = graph.recall
        val from = recall.listenFrom() ?: return
        listeningFrom = from
        pedometer.listen(from) { walked ->
            graph.scope.launch {
                when {
                    listeningFrom != from -> Unit
                    recall.listenFrom() == from -> recall.hear(from, walked)
                    else -> {
                        listeningFrom = null
                        startCounting()
                    }
                }
            }
        }
        walkWatch?.cancel()
        walkWatch = graph.scope.launch {
            graph.walks.live.map { it?.runningSince }.distinctUntilChanged().collect { since ->
                if (since == null) walkMeter.stop() else walkMeter.listen(since) { walked -> graph.scope.launch { recall.hearWalk(since, walked) } }
            }
        }
    }

    // ---- notifications

    val notes = Notes(::words)
    private val planning = Mutex()

    override fun planReminders() {
        graph.scope.launch {
            planning.withLock {
                val prefs = graph.settings.now
                notes.planReminders(prefs.remindAt.takeIf { prefs.owner != null && prefs.counting }, graph.tracker.today())
            }
        }
    }

    override fun cheerGoal(steps: Int) = notes.goalReached(steps)
    override fun cheerAwards(new: Set<Award>) = notes.awards(new)

    // ---- the widget

    override fun redrawWidget() {
        graph.scope.launch { showOnWidget() }
    }

    private suspend fun showOnWidget() {
        WidgetNote.write(graph)
        reloadWidget()
    }

    // ---- the copy in the cloud

    override fun startCopying() = Unit
    override fun stopCopying() = Unit

    /** The system lets the app finish this when the person has already left it. What fails is sent at the next opening. */
    override fun copySoon() {
        val people = graph.people
        if (!people.online || people.session.value == null) return
        graph.scope.launch(Dispatchers.Main) {
            val app = UIApplication.sharedApplication
            val work = graph.scope.launch { copy() }
            val pass = app.beginBackgroundTaskWithName("copy") { work.cancel() }
            work.join()
            app.endBackgroundTask(pass)
        }
    }

    private suspend fun copy() = try {
        graph.people.sync()
    } catch (e: Exception) {
        // The profile page shows that the last copy is old.
        NSLog("Qadam: no copy, ${e.message}")
    }

    // ---- from time to time in the background

    /** Has to run before the app has finished launching. */
    fun begin() {
        BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(REFRESH, null) { task -> task?.let(::refresh) }
    }

    /** The system decides when, mostly before the person usually opens the app. */
    @OptIn(ExperimentalForeignApi::class)
    private fun plan() {
        val request = BGAppRefreshTaskRequest(REFRESH).apply { earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(1800.0) }
        BGTaskScheduler.sharedScheduler.submitTaskRequest(request, null)
    }

    private fun refresh(task: BGTask) {
        plan()
        val work = graph.scope.launch {
            val owner = graph.settings.now.owner ?: return@launch
            graph.recall.catchUp()
            graph.tracker.lookForAwards(owner)
            showOnWidget()
            planReminders()
            if (graph.people.online && graph.people.session.value != null) copy()
        }
        task.expirationHandler = { work.cancel() }
        work.invokeOnCompletion { task.setTaskCompletedWithSuccess(it == null) }
    }

    override suspend fun bringOldDays(owner: String, ledger: Ledger) = Unit

    override fun report(what: String, problem: Throwable) = NSLog("Qadam: $what, ${problem.stackTraceToString()}")

    private companion object {
        const val REFRESH = "uz.qadam.app.refresh"
    }
}
