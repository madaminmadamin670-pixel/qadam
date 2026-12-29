package uz.qadam.app.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlinx.datetime.LocalDate
import uz.qadam.app.art.Card
import uz.qadam.app.res.Res
import uz.qadam.app.res.pluralStringResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LightPage
import uz.qadam.app.ui.body
import uz.qadam.app.ui.parts.Columns
import uz.qadam.app.ui.parts.Confirm
import uz.qadam.app.ui.parts.FigureRow
import uz.qadam.app.ui.parts.Link
import uz.qadam.app.ui.parts.PageTitle
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.Pillar
import uz.qadam.app.ui.parts.RoundIcon
import uz.qadam.app.ui.parts.SectionTitle
import uz.qadam.app.ui.parts.Segments
import uz.qadam.app.ui.parts.Sheet
import uz.qadam.app.ui.parts.rememberShare
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.core.Body
import uz.qadam.core.DayTotal
import uz.qadam.core.Period
import uz.qadam.core.Span
import uz.qadam.core.Summary
import uz.qadam.core.Walk
import uz.qadam.core.time.isBefore
import uz.qadam.core.time.now
import uz.qadam.core.time.ofEpochDay
import uz.qadam.core.time.toEpochDay
import uz.qadam.core.time.wallClock

@Composable
fun StatsScreen(model: AppModel) {
    val history by model.history.collectAsStateWithLifecycle()
    val person by model.person.collectAsStateWithLifecycle()
    val state by model.today.collectAsStateWithLifecycle()
    val date = state?.day?.date ?: LocalDate.now()
    val body = person?.body ?: Body()

    var span by rememberSaveable { mutableStateOf(Span.WEEK) }
    // Nothing for a blink is better than a page full of zeros for a blink.
    val (days, walks) = history ?: return LightPage {}
    var anchor by rememberSaveable { mutableLongStateOf(date.toEpochDay()) }
    val period = Period.of(span, LocalDate.ofEpochDay(anchor))
    val summary = remember(days, period, date) { Summary.of(period, days, date) }
    val goal = days.lastOrNull { it.date in period }?.goal ?: person?.goal ?: 0
    var opened by remember { mutableStateOf<Walk?>(null) }
    val shownWalks = remember(walks, period) { walks.filter { dayOf(it) in period } }

    LightPage {
        LazyColumn(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                PageTitle(stringResource(Res.string.stats), Modifier.padding(top = 20.dp, bottom = 16.dp))
                Segments(
                    listOf(Span.WEEK to stringResource(Res.string.week), Span.MONTH to stringResource(Res.string.month), Span.YEAR to stringResource(Res.string.year)),
                    span, { span = it }, Modifier.fillMaxWidth(),
                )
                Pager(
                    period,
                    canGoBack = days.firstOrNull()?.date?.isBefore(period.from) == true,
                    canGoOn = !period.contains(date) && period.to.isBefore(date),
                    onGo = { anchor = minOf(it.from, date).toEpochDay() },
                )
                Chart(summary, goal)
            }
            item { Figures(summary, body) }
            item { SectionTitle(stringResource(Res.string.walks), Modifier.padding(top = 28.dp, bottom = 4.dp)) }
            if (shownWalks.isEmpty()) {
                item { Text(stringResource(Res.string.no_walks), Modifier.padding(top = 4.dp), style = Type.body, color = Look.shades.ink2) }
            }
            items(shownWalks, key = { it.id }) { walk -> WalkRow(walk, body) { opened = walk } }
            item { Column(Modifier.padding(bottom = 28.dp)) {} }
        }
    }
    opened?.let { walk -> WalkSheet(model, walk, body) { opened = null } }
}

private fun dayOf(walk: Walk): LocalDate = wallClock(walk.startedAt).date

@Composable
private fun Pager(period: Period, canGoBack: Boolean, canGoOn: Boolean, onGo: (Period) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Res.drawable.ic_chevron_left, stringResource(Res.string.earlier), { onGo(period.previous()) }, enabled = canGoBack)
        Text(Look.words.period(period), Modifier.weight(1f), style = Type.strong, textAlign = TextAlign.Center)
        RoundIcon(Res.drawable.ic_chevron_right, stringResource(Res.string.later_period), { onGo(period.next()) }, enabled = canGoOn)
    }
}

@Composable
private fun Chart(summary: Summary, goal: Int) {
    val words = Look.words
    val shades = Look.shades
    val span = summary.period.span
    var selected by rememberSaveable(summary.period.from, span) { mutableStateOf<Int?>(null) }
    val bar = selected?.let(summary.bars::getOrNull)
    val perDay = stringResource(Res.string.per_day)

    fun title(date: LocalDate) = if (span == Span.YEAR) words.month(date) else words.dayTitle(date)
    val pillars = summary.bars.mapIndexed { i, b ->
        Pillar(
            value = b.steps,
            color = if (b.reached) shades.accent else shades.barShort,
            name = title(b.from) + ": " + pluralStringResource(Res.plurals.steps, b.steps, words.count(b.steps)) + if (span == Span.YEAR) " $perDay" else "",
            label = when (span) {
                Span.WEEK -> words.weekday(b.from)
                Span.MONTH -> if (i == 0 || (i + 1) % 5 == 0) "${i + 1}" else null
                Span.YEAR -> words.monthShort(b.from)
            },
        )
    }
    val best = summary.bars.indices.maxByOrNull { summary.bars[it].steps }?.takeIf { summary.bars[it].steps > 0 }
    val labelled = selected ?: best

    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(words.count(bar?.steps ?: summary.average), Modifier.alignByBaseline(), style = Type.figure.copy(fontSize = 56.sp, lineHeight = 58.sp))
            if (bar == null || span == Span.YEAR) Text(perDay, Modifier.alignByBaseline(), style = Type.small, color = shades.ink2)
        }
        Text(
            when {
                bar != null -> title(bar.from)
                summary.empty -> stringResource(Res.string.no_steps_here)
                else -> change(summary)
            },
            Modifier.heightIn(min = 22.dp), style = Type.small,
        )
    }
    Columns(
        pillars, tall = 194.dp, selected = selected, onSelect = { selected = it }, modifier = Modifier.padding(top = 6.dp),
        goal = goal.takeIf { it > 0 },
        numbered = true,
        figure = labelled?.let { it to words.count(summary.bars[it].steps) },
    )
    if (goal > 0) {
        Text(stringResource(Res.string.goal_line, words.count(goal)), Modifier.padding(top = 4.dp), style = Type.label, color = shades.ink2)
    }
}

@Composable
private fun change(summary: Summary): String {
    val change = summary.change ?: return stringResource(Res.string.nothing_to_compare)
    if (change == 0) return stringResource(Res.string.same_as_before)
    val text = when (summary.period.span) {
        Span.WEEK -> if (change > 0) Res.string.more_than_week else Res.string.less_than_week
        Span.MONTH -> if (change > 0) Res.string.more_than_month else Res.string.less_than_month
        Span.YEAR -> if (change > 0) Res.string.more_than_year else Res.string.less_than_year
    }
    return stringResource(text, abs(change))
}

@Composable
private fun Figures(summary: Summary, body: Body) {
    val words = Look.words
    Column(Modifier.padding(top = 12.dp)) {
        FigureRow(stringResource(Res.string.total_steps), words.count(summary.total))
        FigureRow(stringResource(Res.string.distance), words.distanceWithUnit(body.metres(summary.total)))
        FigureRow(stringResource(Res.string.calories), "${words.count(body.kcal(summary.total, summary.activeSec))} ${stringResource(Res.string.unit_kcal)}")
        FigureRow(stringResource(Res.string.active_time), words.duration(summary.activeSec))
        FigureRow(stringResource(Res.string.days_finished), stringResource(Res.string.of_days, summary.reachedDays, summary.countedDays))
        summary.best?.let { best: DayTotal ->
            FigureRow(stringResource(Res.string.best_day), "${words.count(best.steps)}, ${words.dayMonth(best.date)}")
        }
    }
}

@Composable
private fun WalkRow(walk: Walk, body: Body, onClick: () -> Unit) {
    val words = Look.words
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 9.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${words.dayMonth(dayOf(walk))}, ${words.time(walk.startedAt)}", style = Type.body)
                Text("${words.clock(walk.movingSec)}, ${words.distanceWithUnit(body.metres(walk.steps))}", style = Type.small, color = Look.shades.ink2)
            }
            Text(words.count(walk.steps), style = Type.rowFigure)
        }
        HorizontalDivider(color = Look.shades.line)
    }
}

@Composable
private fun WalkSheet(model: AppModel, walk: Walk, body: Body, onDismiss: () -> Unit) {
    val words = Look.words
    val share = rememberShare(model.graph.setup.storeLink)
    var asking by remember { mutableStateOf(false) }
    val card = walkCard(walk, body)
    val message = pluralStringResource(Res.plurals.share_walk_text, walk.steps, words.count(walk.steps), words.distanceWithUnit(body.metres(walk.steps)))
    Sheet(onDismiss) {
        SectionTitle("${words.dayMonth(dayOf(walk))}, ${words.time(walk.startedAt)} – ${words.time(walk.endedAt)}")
        Column {
            FigureRow(stringResource(Res.string.steps_word), words.count(walk.steps))
            FigureRow(stringResource(Res.string.moving_time), words.clock(walk.movingSec))
            FigureRow(stringResource(Res.string.distance), "${words.distanceExact(body.metres(walk.steps))} ${words.distanceUnit}")
            FigureRow(stringResource(Res.string.pace), "${words.pace(walk.paceSec(body))} ${words.paceUnit}")
            FigureRow(stringResource(Res.string.cadence), "${walk.cadence} ${stringResource(Res.string.cadence_unit)}")
            FigureRow(stringResource(Res.string.calories), "${words.count(body.kcal(walk.steps, walk.movingSec))} ${stringResource(Res.string.unit_kcal)}")
        }
        PillButton(stringResource(Res.string.share), { share(card, message) }, Modifier.fillMaxWidth().padding(top = 6.dp), icon = Res.drawable.ic_share)
        Link(stringResource(Res.string.delete_walk), { asking = true }, Modifier.align(Alignment.CenterHorizontally), Look.shades.danger)
    }
    if (asking) {
        Confirm(
            stringResource(Res.string.delete_walk_question), stringResource(Res.string.delete_walk_text), stringResource(Res.string.delete),
            onYes = { model.deleteWalk(walk); onDismiss() }, onDismiss = { asking = false },
        )
    }
}

@Composable
fun walkCard(walk: Walk, body: Body): Card {
    val words = Look.words
    val metres = body.metres(walk.steps)
    return Card(
        date = words.fullDate(dayOf(walk)),
        headline = stringResource(Res.string.walk_card_title),
        number = words.count(walk.steps),
        caption = pluralStringResource(Res.plurals.steps_word, walk.steps),
        progress = null,
        facts = listOf(
            words.distanceExact(metres) to words.distanceUnit,
            words.clock(walk.movingSec) to stringResource(Res.string.moving_time),
            words.pace(walk.paceSec(body)) to words.paceUnit,
        ),
    )
}
