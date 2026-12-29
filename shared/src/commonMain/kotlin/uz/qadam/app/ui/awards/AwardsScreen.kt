package uz.qadam.app.ui.awards

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.datetime.LocalDate
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.pluralStringResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.steps.awardName
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LightPage
import uz.qadam.app.ui.parts.PageTitle
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.SectionTitle
import uz.qadam.app.ui.parts.Sheet
import uz.qadam.app.ui.parts.StarShape
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.core.Award
import uz.qadam.core.AwardRow
import uz.qadam.core.Facts
import uz.qadam.core.time.ofEpochDay

/** A wall of star tiles that fills up with what the person has done. */
@Composable
fun AwardsScreen(model: AppModel) {
    val known by model.awards.collectAsStateWithLifecycle()
    val facts by model.facts.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf<Award?>(null) }
    val awards = known ?: return LightPage {}

    LightPage {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(top = 20.dp, bottom = 28.dp)) {
                PageTitle(stringResource(Res.string.awards))
                Text(
                    stringResource(Res.string.tiles_in_place, awards.size, Award.entries.size), Modifier.padding(top = 4.dp, bottom = 16.dp),
                    style = Type.body, color = Look.shades.ink2,
                )
                Column(Modifier.clip(RoundedCornerShape(6.dp)).background(Look.shades.wall)) {
                    for (row in Award.entries.chunked(4)) {
                        Row(Modifier.fillMaxWidth()) {
                            for (award in row) Tile(award, award in awards, Modifier.weight(1f)) { opened = award }
                        }
                    }
                }
            }
        }
    }
    opened?.let { award -> AwardSheet(award, awards[award]?.date, facts) { opened = null } }
}

@Composable
private fun colorOf(row: AwardRow): Color = when (row) {
    AwardRow.DAY, AwardRow.DISTANCE -> Look.shades.awardLapis
    AwardRow.STREAK -> Look.shades.awardAmber
    AwardRow.TOTAL -> Look.shades.awardTile
    AwardRow.WALK, AwardRow.MOMENT -> Look.shades.awardRose
}

/** What is written on the tile: a number with its unit, or a sign. */
private class Face(val text: String?, val under: String?, val icon: Int? = null)

@Composable
private fun faceOf(award: Award): Face {
    val n = award.target
    return when (award.row) {
        AwardRow.DAY -> Face("${n / 1000}k", stringResource(Res.string.tile_day))
        AwardRow.STREAK -> Face("$n", pluralStringResource(Res.plurals.tile_streak, n))
        AwardRow.TOTAL -> Face(if (n >= 1_000_000) "${n / 1_000_000}M" else "${n / 1000}k", stringResource(Res.string.tile_total))
        AwardRow.WALK -> Face("$n", if (award == Award.WALK_HOUR) stringResource(Res.string.tile_minutes) else pluralStringResource(Res.plurals.tile_walks, n))
        AwardRow.MOMENT -> when (award) {
            Award.EARLY -> Face(null, null, Res.drawable.ic_dawn)
            Award.EVENING -> Face(null, null, Res.drawable.ic_moon)
            Award.WINNER -> Face(null, null, Res.drawable.ic_run)
            else -> Face("×2", null)
        }
        AwardRow.DISTANCE -> Face("$n", stringResource(Res.string.unit_km))
    }
}

@Composable
private fun Tile(award: Award, inPlace: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = awardName(Look.words, award)
    val spoken = "$name. " + stringResource(if (inPlace) Res.string.tile_in_place else Res.string.tile_missing)
    Box(
        modifier.aspectRatio(1f).clickable(onClick = onClick).clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick { onClick(); true }
        }.padding(1.dp),
        Alignment.Center,
    ) { Star(award, inPlace, Modifier.fillMaxSize()) }
}

@Composable
private fun Star(award: Award, inPlace: Boolean, modifier: Modifier = Modifier) {
    val shades = Look.shades
    val face = faceOf(award)
    val ink = when {
        !inPlace -> shades.ink2
        award.row == AwardRow.STREAK -> Look.shades.onAmber
        else -> shades.chalk
    }
    BoxWithConstraints(
        modifier.background(if (inPlace) colorOf(award.row) else shades.emptyTile, StarShape)
            .then(if (inPlace) Modifier else Modifier.border(1.5.dp, shades.emptyTileLine, StarShape)),
        Alignment.Center,
    ) {
        if (face.icon != null) {
            Icon(painterResource(face.icon), null, Modifier.fillMaxSize(0.4f), tint = ink)
        } else {
            // Sized to the tile and not to the font setting, or large type would run over its edges.
            val density = LocalDensity.current
            val unit = maxWidth / 92
            fun size(units: Int) = with(density) { (unit * units).toSp() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val big = size(if (face.text!!.length > 3) 21 else 26)
                Text(face.text, style = Type.figure.copy(fontSize = big, lineHeight = big), color = ink, maxLines = 1, softWrap = false)
                if (face.under != null) {
                    Text(face.under, style = Type.label.copy(fontSize = size(11), lineHeight = size(13)), color = ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun AwardSheet(award: Award, date: Long?, facts: Facts, onDismiss: () -> Unit) {
    val words = Look.words
    val name = awardName(words, award)
    Sheet(onDismiss) {
        Star(award, date != null, Modifier.size(132.dp).align(Alignment.CenterHorizontally))
        Text(name, Modifier.fillMaxWidth(), style = Type.race, textAlign = TextAlign.Center)
        if (date != null) {
            Text(
                stringResource(Res.string.tile_since, words.fullDate(LocalDate.ofEpochDay(date))), Modifier.fillMaxWidth(),
                style = Type.body, color = Look.shades.ink2, textAlign = TextAlign.Center,
            )
        } else {
            val now = facts.of(award).coerceAtMost(award.target)
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(12.dp).clip(CircleShape).background(Look.shades.line)) {
                Box(Modifier.fillMaxWidth(facts.share(award).coerceAtLeast(0.02f)).fillMaxHeight().background(colorOf(award.row), CircleShape))
            }
            Text(
                progress(award, words.count(now), words.count(award.target)), Modifier.fillMaxWidth(),
                style = Type.body, color = Look.shades.ink2, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun progress(award: Award, now: String, target: String): String = when {
    award == Award.DOUBLE -> stringResource(Res.string.progress_percent, now, target)
    award == Award.WALK_HOUR -> stringResource(Res.string.progress_minutes, now, target)
    award.row == AwardRow.DISTANCE -> stringResource(Res.string.progress_km, now, target)
    else -> stringResource(Res.string.progress, now, target)
}

/** Congratulates once, the next time the app is open after a tile was earned. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewAwards(model: AppModel) {
    val awards by model.awards.collectAsStateWithLifecycle()
    val new = awards.orEmpty().filterValues { !it.seen }.keys.sorted()
    if (new.isEmpty()) return
    val words = Look.words
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { turn.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }

    Sheet(model::awardsSeen) {
        SectionTitle(pluralStringResource(Res.plurals.new_tiles, new.size, new.size), Modifier.align(Alignment.CenterHorizontally))
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
            for (award in new.take(6)) {
                Star(
                    award, true,
                    Modifier.size(if (new.size == 1) 150.dp else 96.dp).graphicsLayer {
                        scaleX = turn.value
                        scaleY = turn.value
                        rotationZ = (1 - turn.value) * -90
                    },
                )
            }
        }
        Text(new.joinToString("\n") { awardName(words, it) }, Modifier.fillMaxWidth(), style = Type.strong, textAlign = TextAlign.Center)
        PillButton(stringResource(Res.string.great), model::awardsSeen, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}
