package uz.qadam.app.ui.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import uz.qadam.app.res.Res
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LightPage
import uz.qadam.app.ui.parts.PageTitle
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.Ruler
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.core.Body
import uz.qadam.core.Goals

/** Height, weight and goal, asked once. */
@Composable
fun SetupScreen(model: AppModel) {
    val person by model.person.collectAsStateWithLifecycle()
    var height by rememberSaveable(person?.owner) { mutableIntStateOf(person?.heightCm ?: Body().heightCm) }
    var weight by rememberSaveable(person?.owner) { mutableIntStateOf(person?.weightKg ?: Body().weightKg) }
    var goal by rememberSaveable(person?.owner) { mutableIntStateOf(person?.goal ?: Goals.DEFAULT) }
    val words = Look.words
    val body = Body(height, weight)

    LightPage {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 16.dp), Arrangement.spacedBy(22.dp)) {
                Column {
                    PageTitle(stringResource(Res.string.setup_title))
                    Text(stringResource(Res.string.setup_text), Modifier.padding(top = 8.dp), style = Type.body, color = Look.shades.ink2)
                }
                HeightRuler(height) { height = it }
                WeightRuler(weight) { weight = it }
                GoalRuler(goal) { goal = it }
                Text(
                    stringResource(Res.string.setup_result, (body.strideM * 100).roundToInt(), words.count(goal), words.distanceWithUnit(body.metres(goal))),
                    style = Type.body,
                )
            }
            PillButton(
                stringResource(Res.string.go_on),
                { model.changePerson { copy(heightCm = height, weightKg = weight, goal = goal, ready = true) } },
                Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
fun HeightRuler(value: Int, onChange: (Int) -> Unit) =
    Ruler(stringResource(Res.string.height), value, onChange, Body.HEIGHTS, value.toString(), stringResource(Res.string.unit_cm))

@Composable
fun WeightRuler(value: Int, onChange: (Int) -> Unit) =
    Ruler(stringResource(Res.string.weight), value, onChange, Body.WEIGHTS, value.toString(), stringResource(Res.string.unit_kg))

@Composable
fun GoalRuler(value: Int, onChange: (Int) -> Unit) {
    val words = Look.words
    Ruler(
        stringResource(Res.string.daily_goal), value, onChange, Goals.RANGE, words.count(value), stringResource(Res.string.unit_steps),
        step = Goals.STEP, mark = words::count,
    )
}
