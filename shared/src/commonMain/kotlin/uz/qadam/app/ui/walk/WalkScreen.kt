package uz.qadam.app.ui.walk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import uz.qadam.app.res.Res
import uz.qadam.app.res.pluralStringResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.steps.LiveWalk
import uz.qadam.app.steps.WalkKeeper
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.body
import uz.qadam.app.ui.parts.BackHandler
import uz.qadam.app.ui.parts.Confirm
import uz.qadam.app.ui.parts.Link
import uz.qadam.app.ui.parts.Pill
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.RoundIcon
import uz.qadam.app.ui.parts.StatusBarIcons
import uz.qadam.app.ui.parts.rememberShare
import uz.qadam.app.ui.stats.walkCard
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.core.Body
import uz.qadam.core.Walk
import uz.qadam.core.time.nowMs

/** A walk in progress: readable at arm's length, in the sun, while moving. */
@Composable
fun WalkScreen(model: AppModel, lying: Boolean) {
    val state by model.walk.collectAsStateWithLifecycle()
    val person by model.person.collectAsStateWithLifecycle()
    val walk = state ?: return
    val body = person?.body ?: Body()
    val shades = Look.shades
    var ending by rememberSaveable { mutableStateOf(false) }
    val now = clock(running = !walk.paused)
    StatusBarIcons(light = true)
    BackHandler { if (ending) ending = false else model.showWalk(false) }

    CompositionLocalProvider(LocalContentColor provides shades.chalk) {
        Box(Modifier.fillMaxSize().background(shades.lapis)) {
            if (lying) {
                Row(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(40.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1.2f)) { Time(walk, now, ending, body) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Numbers(walk, now, body)
                        Actions(model, walk, now, body, ending, { ending = it }, Modifier.padding(top = 28.dp))
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        RoundIcon(Res.drawable.ic_arrow_back, stringResource(Res.string.back), { model.showWalk(false) }, Modifier.padding(top = 4.dp))
                        Time(walk, now, ending, body)
                        Numbers(walk, now, body, Modifier.padding(top = 32.dp))
                    }
                    Actions(model, walk, now, body, ending, { ending = it }, Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

/** The current time, moving on every second while somebody looks at it. */
@Composable
private fun clock(running: Boolean): Long {
    var now by remember { mutableLongStateOf(nowMs()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(running, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                now = nowMs()
                delay(1000 - now % 1000)
            } while (running)
        }
    }
    return now
}

private fun LiveWalk.asWalk(now: Long) = Walk(id, startedAt, now, movingSec(now), steps)

private fun LiveWalk.tooShort(now: Long) = steps < WalkKeeper.MIN_STEPS || movingSec(now) < WalkKeeper.MIN_SEC

@Composable
private fun Time(walk: LiveWalk, now: Long, ending: Boolean, body: Body) {
    val title = when {
        ending -> Res.string.walk_over
        walk.paused -> Res.string.walk_paused
        else -> Res.string.walk_running
    }
    Text(stringResource(title), Modifier.semantics { heading() }, style = Type.section)
    BasicText(
        Look.words.clock(walk.movingSec(now)),
        style = Type.figure.copy(color = Look.shades.chalk, fontSize = 148.sp, lineHeight = 0.95.em, letterSpacing = 0.02.em),
        maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(56.sp, 148.sp, 2.sp),
    )
}

@Composable
private fun Numbers(walk: LiveWalk, now: Long, body: Body, modifier: Modifier = Modifier) {
    val words = Look.words
    val done = walk.asWalk(now)
    val all = listOf(
        words.count(walk.steps) to pluralStringResource(Res.plurals.steps_word, walk.steps),
        words.distanceExact(body.metres(walk.steps)) to words.distanceUnit,
        words.pace(done.paceSec(body)) to words.paceUnit,
        words.count(done.cadence) to stringResource(Res.string.cadence_unit),
    )
    Column(modifier, Arrangement.spacedBy(22.dp)) {
        for (pair in all.chunked(2)) {
            Row(Modifier.fillMaxWidth()) {
                for ((value, unit) in pair) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(value, style = Type.figure.copy(fontSize = 52.sp, lineHeight = 54.sp), maxLines = 1, softWrap = false)
                        Text(unit, style = Type.small)
                    }
                }
            }
        }
    }
}

@Composable
private fun Actions(model: AppModel, walk: LiveWalk, now: Long, body: Body, ending: Boolean, onEnding: (Boolean) -> Unit, modifier: Modifier) {
    val words = Look.words
    val share = rememberShare(model.graph.setup.storeLink)
    var asking by rememberSaveable { mutableStateOf(false) }
    val goOn = { onEnding(false); model.resumeWalk() }
    Column(modifier.widthIn(max = 520.dp), Arrangement.spacedBy(10.dp)) {
        when {
            !ending -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(
                    stringResource(if (walk.paused) Res.string.go_on else Res.string.pause), if (walk.paused) model::resumeWalk else model::pauseWalk,
                    Modifier.weight(1f), Pill.DEEP, icon = if (walk.paused) Res.drawable.ic_play_arrow else Res.drawable.ic_pause, height = 62.dp,
                )
                PillButton(stringResource(Res.string.finish), { model.pauseWalk(); onEnding(true) }, Modifier.weight(1f), Pill.CHALK, icon = Res.drawable.ic_flag, height = 62.dp)
            }
            walk.tooShort(now) -> {
                Text(stringResource(Res.string.walk_too_short), style = Type.body)
                PillButton(stringResource(Res.string.go_on), goOn, Modifier.fillMaxWidth(), Pill.CHALK, height = 62.dp)
                Link(stringResource(Res.string.close_walk), model::dropWalk, Modifier.align(Alignment.CenterHorizontally), Look.shades.chalk)
            }
            else -> {
                val card = walkCard(walk.asWalk(now), body)
                val message = pluralStringResource(Res.plurals.share_walk_text, walk.steps, words.count(walk.steps), words.distanceWithUnit(body.metres(walk.steps)))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(stringResource(Res.string.share), { share(card, message) }, Modifier.weight(1f), Pill.DEEP, icon = Res.drawable.ic_share, height = 62.dp)
                    PillButton(stringResource(Res.string.save), model::saveWalk, Modifier.weight(1f), Pill.CHALK, height = 62.dp)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Link(stringResource(Res.string.go_on), goOn, color = Look.shades.chalk)
                    Link(stringResource(Res.string.delete), { asking = true }, color = Look.shades.chalk)
                }
            }
        }
    }
    if (asking) {
        Confirm(
            stringResource(Res.string.delete_walk_question), stringResource(Res.string.delete_walk_text), stringResource(Res.string.delete),
            onYes = model::dropWalk, onDismiss = { asking = false },
        )
    }
}
