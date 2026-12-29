package uz.qadam.app.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LightPage
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.parts.Link
import uz.qadam.app.ui.parts.PageTitle
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.SectionTitle
import uz.qadam.app.ui.parts.StarShape
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

/** Explains the two permissions before the system asks for them. */
@Composable
fun PermissionScreen(model: AppModel) {
    val host = LocalHost.current
    val device = model.graph.device
    LightPage {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 16.dp), Arrangement.spacedBy(26.dp)) {
                PageTitle(stringResource(Res.string.permission_title))
                Reason(Res.drawable.ic_walk, stringResource(Res.string.permission_steps), stringResource(Res.string.permission_steps_text))
                if (device.asksForNotes) {
                    Reason(Res.drawable.ic_alarm, stringResource(Res.string.permission_notes), stringResource(Res.string.permission_notes_text))
                }
            }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PillButton(stringResource(if (device.asksAtOnce) Res.string.go_on else Res.string.allow), host::askToCount, Modifier.fillMaxWidth())
                if (!device.asksAtOnce) Link(stringResource(Res.string.later), model::permissionAnswered, color = Look.shades.ink2)
            }
        }
    }
}

@Composable
private fun Reason(icon: Int, title: String, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Box(Modifier.size(56.dp).background(Look.shades.awardTile, StarShape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = Look.shades.chalk)
    }
    Column(Modifier.weight(1f)) {
        SectionTitle(title)
        Text(text, style = Type.body, color = Look.shades.ink2)
    }
}
