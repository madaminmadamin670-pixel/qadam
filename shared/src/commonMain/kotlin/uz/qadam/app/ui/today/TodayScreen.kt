package uz.qadam.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalTime
import uz.qadam.app.art.Card
import uz.qadam.app.art.Progress
import uz.qadam.app.art.RingArt
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.pluralStringResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.steps.LiveWalk
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.Today
import uz.qadam.app.ui.body
import uz.qadam.app.ui.parts.Columns
import uz.qadam.app.ui.parts.Notice
import uz.qadam.app.ui.parts.Pill
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.Pillar
import uz.qadam.app.ui.parts.Readout
import uz.qadam.app.ui.parts.Ring
import uz.qadam.app.ui.parts.RoundIcon
import uz.qadam.app.ui.parts.SectionTitle
import uz.qadam.app.ui.parts.Sheet
import uz.qadam.app.ui.parts.StatusBarIcons
import uz.qadam.app.ui.parts.rememberShare
import uz.qadam.app.ui.start.GoalRuler
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.core.Body
import uz.qadam.core.Race
import uz.qadam.core.time.nowMs
import uz.qadam.core.time.of

@Composable
fun TodayScreen(model: AppModel, lying: Boolean) {
    val state by model.today.collectAsStateWithLifecycle()
    val person by model.person.collectAsStateWithLifecycle()
    var goalOpen by rememberSaveable { mutableStateOf(false) }
    StatusBarIcons(light = true)

    val today = state
    if (today == null) {
        Box(Modifier.fillMaxSize().background(Look.shades.lapis))
        return
    }
    val body = person?.body ?: Body()
    if (lying) {
        Row(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().background(Look.shades.lapis)) {
                // The ring leaves room for the words above and below it, so that nobody has to scroll on an ordinary phone.
                val ring = (maxHeight - 220.dp).coerceAtLeast(180.dp)
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
                    Hero(model, today, body, { goalOpen = true }, Modifier.widthIn(max = 520.dp), ring)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                Rest(model, today, body)
            }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().background(Look.shades.lapis), Alignment.TopCenter) {
                Hero(model, today, body, { goalOpen = true }, Modifier.widthIn(max = 520.dp))
            }
            Box(Modifier.widthIn(max = 520.dp)) { Rest(model, today, body) }
        }
    }
    if (goalOpen) {
        GoalSheet(today.day.goal, today.suggestion, { goal -> model.changePerson { copy(goal = goal) } }) { goalOpen = false }
    }
}

/** Width of the ring's place by its height. */
private const val RING_SHAPE = 328f / 272f

/** What the race looks like right now, in one sentence. */
@Composable
private fun raceLine(today: Today): String {
    val words = Look.words
    val steps = today.day.steps
    val left = today.day.goal - steps
    val lead = today.race.lead
    return when {
        today.day.reached -> stringResource(Res.string.finish_reached)
        steps == 0 -> stringResource(Res.string.first_step)
        lead == null -> pluralStringResource(Res.plurals.to_finish, left, words.count(left))
        lead > 0 -> pluralStringResource(Res.plurals.ahead, lead, words.count(lead))
        lead < 0 -> pluralStringResource(Res.plurals.behind, -lead, words.count(-lead))
        else -> stringResource(Res.string.even)
    }
}

private fun Race.progress(goal: Int): Progress {
    fun share(steps: Int) = if (goal > 0) steps.toFloat() / goal else 0f
    return Progress(share(today), yesterday?.let(::share), usual?.let(::share))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(model: AppModel, today: Today, body: Body, onGoal: () -> Unit, modifier: Modifier, ringHeight: Dp = Dp.Infinity) {
    val shades = Look.shades
    val words = Look.words
    val share = rememberShare(model.graph.setup.storeLink)
    val day = today.day
    val line = raceLine(today)
    val ofSteps = pluralStringResource(Res.plurals.of_steps, day.goal, words.count(day.goal))
    val card = Card(
        date = words.fullDate(day.date),
        headline = line,
        number = words.count(day.steps),
        caption = ofSteps,
        progress = today.race.progress(day.goal),
        facts = figures(today, body),
    )
    val message = pluralStringResource(Res.plurals.share_text, day.steps, words.count(day.steps))

    CompositionLocalProvider(LocalContentColor provides shades.chalk) {
        Column(modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(words.dayTitle(day.date), Modifier.weight(1f).padding(start = 4.dp), style = Type.small.copy(fontWeight = Type.label.fontWeight, fontSize = 15.sp))
                if (today.streak > 0) StreakBadge(today.streak)
                RoundIcon(Res.drawable.ic_share, stringResource(Res.string.share), { share(card, message) })
            }
            Text(line, Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp).semantics { heading() }, style = Type.race)
            BoxWithConstraints(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).widthIn(max = ringHeight * RING_SHAPE).fillMaxWidth().aspectRatio(RING_SHAPE),
                Alignment.Center,
            ) {
                Ring(card.progress!!, Modifier.fillMaxSize())
                val unit = maxHeight / 272
                val biggest = with(LocalDensity.current) { (unit * 84).toSp() }
                Column(
                    Modifier.width(maxHeight * RingArt.ROOM).clip(RoundedCornerShape(24.dp))
                        .clickable(onClickLabel = stringResource(Res.string.change_goal), role = Role.Button, onClick = onGoal)
                        .padding(vertical = unit * 4),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        words.count(day.steps),
                        style = Type.figure.copy(color = shades.chalk, fontSize = biggest, lineHeight = 0.92.em, textAlign = TextAlign.Center),
                        maxLines = 1, softWrap = false,
                        autoSize = TextAutoSize.StepBased(biggest * 0.4f, biggest, 1.sp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Large letters stop where the ring begins.
                        val size = with(LocalDensity.current) { minOf(Type.small.fontSize.toDp(), unit * 15).toSp() }
                        Text(ofSteps, style = Type.small.copy(fontSize = size, lineHeight = 1.3.em), maxLines = 1)
                        Icon(painterResource(Res.drawable.ic_edit), null, Modifier.padding(start = 5.dp).size(unit * 13))
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp), Arrangement.SpaceBetween, Arrangement.spacedBy(2.dp)) {
                val yesterday = today.race.yesterday
                val usual = today.race.usual
                if (yesterday != null) Legend(Modifier.background(shades.chalk, CircleShape), stringResource(Res.string.yesterday_by_now, words.count(yesterday)))
                if (usual != null) Legend(Modifier.border(2.dp, shades.ghost, CircleShape), stringResource(Res.string.usually, words.count(usual)))
                if (yesterday == null && usual == null) Text(stringResource(Res.string.race_tomorrow), style = Type.small)
            }
        }
    }
}

@Composable
private fun StreakBadge(days: Int) {
    val spoken = pluralStringResource(Res.plurals.streak_spoken, days, days)
    Row(
        Modifier.clip(CircleShape).background(Look.shades.lapisDeep).heightIn(min = 34.dp).padding(start = 9.dp, end = 13.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(Res.drawable.ic_fire), null, Modifier.size(18.dp), tint = Look.shades.gold)
        Text(pluralStringResource(Res.plurals.days, days, days), style = Type.small.copy(fontWeight = Type.strong.fontWeight))
    }
}

/** [mark] draws the same sign as inside the ring. */
@Composable
private fun Legend(mark: Modifier, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).then(mark))
    Text(text, Modifier.padding(start = 7.dp), style = Type.small)
}

/** Distance, energy and time of the day with their units. */
@Composable
private fun figures(today: Today, body: Body): List<Pair<String, String>> {
    val words = Look.words
    val minutes = today.day.activeSec / 60
    return listOf(
        words.distance(body.metres(today.day.steps)) to words.distanceUnit,
        words.count(body.kcal(today.day.steps, today.day.activeSec)) to stringResource(Res.string.unit_kcal),
        words.count(minutes) to pluralStringResource(Res.plurals.unit_minutes, minutes),
    )
}

@Composable
private fun Rest(model: AppModel, today: Today, body: Body) {
    val allowed by model.allowed.collectAsStateWithLifecycle()
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val walk by model.walk.collectAsStateWithLifecycle()
    val words = Look.words
    val host = LocalHost.current

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
        when {
            !model.feelsSteps -> Notice(stringResource(Res.string.not_counting), stringResource(Res.string.no_sensor), null, {}, Modifier.padding(bottom = 18.dp))
            !allowed -> Notice(stringResource(Res.string.not_counting), stringResource(Res.string.permission_steps_text), stringResource(Res.string.allow), host::askToCount, Modifier.padding(bottom = 18.dp))
            !prefs.counting -> Notice(stringResource(Res.string.counting_paused), null, stringResource(Res.string.count_again), { model.setCounting(true) }, Modifier.padding(bottom = 18.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            for ((value, unit) in figures(today, body)) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(value, style = Type.figure)
                    Text(unit, style = Type.label, color = Look.shades.ink2)
                }
            }
        }
        val going = walk
        if (going == null) {
            PillButton(stringResource(Res.string.start_walk), model::startWalk, Modifier.fillMaxWidth().padding(top = 14.dp), enabled = allowed && prefs.counting && model.feelsSteps)
        } else {
            WalkButton(going) { model.showWalk(true) }
        }
        Hours(today, Modifier.padding(top = 24.dp))
        today.suggestion?.let { goal ->
            Suggestion(goal) { model.changePerson { copy(goal = goal) } }
        }
    }
}

@Composable
private fun WalkButton(walk: LiveWalk, onClick: () -> Unit) {
    var now by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(walk.runningSince) {
        while (!walk.paused) {
            now = nowMs()
            delay(1000)
        }
    }
    val state = stringResource(if (walk.paused) Res.string.walk_paused else Res.string.walk_running)
    PillButton("$state  ${Look.words.clock(walk.movingSec(now))}", onClick, Modifier.fillMaxWidth().padding(top = 14.dp), icon = Res.drawable.ic_walk)
}

@Composable
private fun Hours(today: Today, modifier: Modifier) {
    val words = Look.words
    var selected by rememberSaveable(today.day.date) { mutableStateOf<Int?>(null) }
    val names = today.hours.mapIndexed { hour, steps ->
        val time = "${words.time(LocalTime.of(hour, 0))}–${words.time(LocalTime.of((hour + 1) % 24, 0))}"
        "$time: " + pluralStringResource(Res.plurals.steps, steps, words.count(steps))
    }
    val busiest = today.hours.indices.maxBy { today.hours[it] }.takeIf { today.hours[it] > 0 }
    Column(modifier) {
        SectionTitle(stringResource(Res.string.hour_by_hour))
        Readout(
            when {
                selected != null -> names[selected!!]
                busiest != null -> stringResource(Res.string.busiest_hour, names[busiest])
                else -> stringResource(Res.string.no_hours_yet)
            },
        )
        Columns(
            today.hours.mapIndexed { hour, steps ->
                Pillar(steps, Look.shades.accent, names[hour], if (hour % 6 == 0) words.time(LocalTime.of(hour, 0)) else null)
            },
            tall = 86.dp, selected = selected, onSelect = { selected = it }, widest = 9.dp,
        )
    }
}

@Composable
private fun Suggestion(goal: Int, onTake: () -> Unit) {
    val words = Look.words
    Column(Modifier.fillMaxWidth().padding(top = 26.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.goal_suggestion, words.count(goal)), style = Type.body)
        PillButton(stringResource(Res.string.take_goal, words.count(goal)), onTake, pill = Pill.QUIET)
    }
}

@Composable
fun GoalSheet(goal: Int, suggestion: Int?, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable { mutableIntStateOf(goal) }
    Sheet(onDismiss) {
        GoalRuler(value) { value = it }
        if (suggestion != null && suggestion != value) {
            Text(stringResource(Res.string.goal_suggestion, Look.words.count(suggestion)), style = Type.small, color = Look.shades.ink2)
        }
        Spacer(Modifier.height(4.dp))
        PillButton(stringResource(Res.string.save), { onSave(value); onDismiss() }, Modifier.fillMaxWidth())
    }
}
