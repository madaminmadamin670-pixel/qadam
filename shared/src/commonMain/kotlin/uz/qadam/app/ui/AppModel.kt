package uz.qadam.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import uz.qadam.app.Action
import uz.qadam.app.Graph
import uz.qadam.app.data.AwardRow
import uz.qadam.app.data.PersonRow
import uz.qadam.app.data.Prefs
import uz.qadam.app.lang.fixed
import uz.qadam.app.steps.LiveWalk
import uz.qadam.core.Award
import uz.qadam.core.Body
import uz.qadam.core.DayHours
import uz.qadam.core.DayTotal
import uz.qadam.core.Facts
import uz.qadam.core.Goals
import uz.qadam.core.Race
import uz.qadam.core.Streaks
import uz.qadam.core.Walk
import uz.qadam.core.time.minusDays
import uz.qadam.core.time.now
import uz.qadam.core.time.nowMs

enum class Stage { WAIT, LANGUAGE, ENTRY, SETUP, PERMISSION, MAIN }

enum class Place { TODAY, STATS, AWARDS, PROFILE }

/** Everything the first screen shows. */
class Today(val day: DayTotal, val race: Race, val hours: IntArray, val streak: Int, val suggestion: Int?) {
    companion object {
        fun of(date: LocalDate, time: LocalTime, days: List<DayTotal>, hours: List<DayHours>, person: PersonRow): Today {
            val day = days.lastOrNull { it.date == date } ?: DayTotal(date, 0, person.goal)
            return Today(
                day = day,
                race = Race.at(date, time, day.steps, hours),
                hours = hours.firstOrNull { it.date == date }?.hours ?: IntArray(24),
                streak = Streaks.of(days, date).current,
                suggestion = Goals.suggest(days, date, person.goal),
            )
        }
    }
}

val PersonRow.body: Body get() = Body(heightCm, weightKg)

@OptIn(ExperimentalCoroutinesApi::class)
class AppModel(val graph: Graph) : ViewModel() {
    private val device = graph.device
    private val ledger = graph.ledger
    val people = graph.people

    val prefs: StateFlow<Prefs> = graph.settings.prefs
    val feelsSteps: Boolean get() = device.feelsSteps

    /** The owner is kept with the row, so a switch of accounts is never shown with the numbers of the last one. */
    private class Who(val owner: String?, val row: PersonRow?)

    private val who: StateFlow<Who?> = prefs.map { it.owner }.distinctUntilChanged().flatMapLatest { owner ->
        if (owner == null) flowOf(Who(null, null)) else people.row(owner).map { Who(owner, it) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val person: StateFlow<PersonRow?> = who.map { it?.row }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val mayCount = MutableStateFlow(device.mayCount())
    val allowed: StateFlow<Boolean> = mayCount.asStateFlow()

    val stage: StateFlow<Stage> = combine(prefs, who, allowed) { prefs, who, allowed ->
        when {
            !prefs.languageChosen -> Stage.LANGUAGE
            who == null || who.owner != prefs.owner -> Stage.WAIT
            who.owner == null -> Stage.ENTRY
            who.row?.ready != true -> Stage.SETUP
            !prefs.permissionAsked && device.asksForSteps -> Stage.PERMISSION
            else -> Stage.MAIN
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Stage.WAIT)

    private fun <T> ofPerson(empty: T, load: (PersonRow) -> Flow<T>): StateFlow<T> =
        who.flatMapLatest { who -> who?.row?.let(load) ?: flowOf(empty) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), empty)

    private val minutes = flow {
        while (true) {
            emit(Unit)
            delay(60_000 - nowMs() % 60_000)
        }
    }

    val today: StateFlow<Today?> = ofPerson(null) { person ->
        minutes.map { LocalDate.now() }.distinctUntilChanged().flatMapLatest { date ->
            combine(ledger.days(person.owner), ledger.hours(person.owner, date.minusDays(Race.USUAL_DAYS), date), minutes) { days, hours, _ ->
                Today.of(date, LocalTime.now(), days, hours, person)
            }
        }
    }

    /** Null until it has been read. */
    val history: StateFlow<Pair<List<DayTotal>, List<Walk>>?> = ofPerson(null) { person ->
        combine(ledger.days(person.owner), ledger.walks(person.owner)) { days, walks -> days to walks }
    }
    val awards: StateFlow<Map<Award, AwardRow>?> = ofPerson(null) { person ->
        ledger.awards(person.owner).map { rows -> rows.mapNotNull { row -> Award.of(row.id)?.let { it to row } }.toMap() }
    }
    val facts: StateFlow<Facts> = ofPerson(Facts()) { person ->
        combine(ledger.days(person.owner), ledger.walks(person.owner)) { _, _ ->
            withContext(Dispatchers.IO) { ledger.factsNow(person.owner, person.body, LocalDate.now()) }
        }
    }

    val walk: StateFlow<LiveWalk?> = graph.walks.live

    init {
        // Whoever comes next starts from the first page.
        viewModelScope.launch { prefs.map { it.owner }.distinctUntilChanged().drop(1).collect { if (it == null) go(Place.TODAY) } }
        // Counting, reminders and the widget follow whoever has just come in or left.
        viewModelScope.launch {
            stage.map { it == Stage.MAIN }.combine(prefs.map { it.owner }) { inside, owner -> owner.takeIf { inside } }.distinctUntilChanged().collect { owner ->
                if (owner != null) device.startCounting()
                device.planReminders()
                device.redrawWidget()
            }
        }
    }

    // ---- where the person is

    private val shownPlace = MutableStateFlow(Place.TODAY)
    val place: StateFlow<Place> = shownPlace.asStateFlow()
    private val walkOpen = MutableStateFlow(false)
    val walkShown: StateFlow<Boolean> = walkOpen.asStateFlow()

    fun go(place: Place) { shownPlace.value = place }
    fun showWalk(on: Boolean) { walkOpen.value = on }

    /** From a notification or the launcher shortcut. */
    fun open(action: String?) {
        when (action) {
            Action.WALK -> if (prefs.value.owner != null) {
                if (walk.value == null) startWalk() else showWalk(true)
            }
            Action.AWARDS -> go(Place.AWARDS)
        }
    }

    // ---- the app comes and goes

    fun onVisible() {
        mayCount.value = device.mayCount()
        graph.tracker.watched = true
        device.setLive(true)
        device.startCounting()
        device.planReminders()
        device.startCopying()
        if (nowMs() - prefs.value.syncedAt > SYNC_EVERY_MS) device.copySoon()
        background {
            val owner = prefs.value.owner ?: return@background
            device.catchUp()
            graph.walks.finishForgotten()?.let { ledger.saveWalk(owner, it) }
            graph.tracker.lookForAwards(owner)
        }
    }

    fun onHidden() {
        device.setLive(false)
        graph.tracker.watched = false
        device.copySoon()
        device.redrawWidget()
    }

    fun permissionAnswered() {
        change { copy(permissionAsked = true) }
        mayCount.value = device.mayCount()
        device.setLive(true)
        device.startCounting()
    }

    // ---- walks

    fun startWalk() {
        graph.walks.start()
        device.startCounting()
        showWalk(true)
    }

    fun pauseWalk() = graph.walks.pause()
    fun resumeWalk() = graph.walks.resume()
    fun dropWalk() {
        graph.walks.drop()
        showWalk(false)
    }

    fun saveWalk() {
        background {
            device.catchUp()
            graph.tracker.finishWalk()
        }
        showWalk(false)
    }

    fun deleteWalk(walk: Walk) = background { prefs.value.owner?.let { ledger.deleteWalk(it, walk.id) } }

    // ---- settings

    fun change(edit: Prefs.() -> Prefs) = graph.settings.change(edit)

    fun changePerson(edit: PersonRow.() -> PersonRow) = background { people.change(edit) }

    fun rename(name: String) = background { people.rename(name) }

    fun setCounting(on: Boolean) = background { graph.tracker.setCounting(on) }

    fun changeReminders(edit: Prefs.() -> Prefs) {
        change(edit)
        device.planReminders()
    }

    fun awardsSeen() = background { prefs.value.owner?.let { ledger.markAwardsSeen(it) } }

    fun syncNow() = device.copySoon()

    fun languageChanged() {
        device.languageChanged()
        device.redrawWidget()
    }

    /** All days as a table that spreadsheets open. */
    suspend fun table(): String = withContext(Dispatchers.IO) {
        val person = person.value!!
        table(ledger.daysNow(person.owner), person.body)
    }

    private fun background(work: suspend () -> Unit) {
        graph.scope.launch(Dispatchers.IO) { work() }
    }

    companion object {
        private const val SYNC_EVERY_MS = 3_600_000L

        internal fun table(days: List<DayTotal>, body: Body): String = buildString {
            append("date,steps,goal,distance_km,kcal,active_min\r\n")
            for (day in days) {
                val km = fixed(body.metres(day.steps) / 1000, 2)
                append("${day.date},${day.steps},${day.goal},$km,${body.kcal(day.steps, day.activeSec)},${day.activeSec / 60}\r\n")
            }
        }
    }
}
