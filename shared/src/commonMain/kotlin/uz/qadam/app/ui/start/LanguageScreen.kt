package uz.qadam.app.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qadam.app.lang.Lang
import uz.qadam.app.res.LocalTexts
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.parts.StatusBarIcons
import uz.qadam.app.ui.parts.UnderMosaic
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

/** The very first question. Every language is written in itself. */
@Composable
fun LanguageScreen(model: AppModel) {
    val shades = Look.shades
    val host = LocalHost.current
    val current = LocalTexts.current.lang
    StatusBarIcons(light = true)
    UnderMosaic(Modifier.fillMaxSize().background(shades.lapis)) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().navigationBarsPadding().padding(24.dp), Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(Res.string.choose_language), Modifier.padding(bottom = 8.dp).semantics { heading() },
                style = Type.page.copy(fontSize = 46.sp, lineHeight = 46.sp), color = shades.chalk,
            )
            for (lang in Lang.entries) {
                val on = lang == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(CircleShape).background(if (on) shades.chalk else shades.lapisDeep)
                        .clickable(role = Role.Button) {
                            model.change { copy(languageChosen = true) }
                            if (!on) host.choose(lang)
                        }
                        .padding(horizontal = 24.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    val ink = if (on) shades.lapis else shades.chalk
                    Text(lang.label, style = Type.section, color = ink)
                    Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = ink)
                }
            }
        }
    }
}
