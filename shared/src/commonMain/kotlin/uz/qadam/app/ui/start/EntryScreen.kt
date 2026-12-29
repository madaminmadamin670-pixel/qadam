package uz.qadam.app.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uz.qadam.app.lang.Lang
import uz.qadam.app.res.LocalTexts
import uz.qadam.app.res.Res
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.parts.BackHandler
import uz.qadam.app.ui.parts.ChoiceSheet
import uz.qadam.app.ui.parts.Field
import uz.qadam.app.ui.parts.Input
import uz.qadam.app.ui.parts.Link
import uz.qadam.app.ui.parts.Mosaic
import uz.qadam.app.ui.parts.Page
import uz.qadam.app.ui.parts.Pill
import uz.qadam.app.ui.parts.PillButton
import uz.qadam.app.ui.parts.RoundIcon
import uz.qadam.app.ui.parts.StatusBarIcons
import uz.qadam.app.ui.parts.UnderMosaic
import uz.qadam.app.ui.parts.WholeWords
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

/**
 * Creating an account, signing in, and getting a forgotten password back.
 *
 * @param onLeave the way back for a guest who came here from the profile, or null at the first start
 */
@Composable
fun EntryScreen(lying: Boolean, onPage: (Page) -> Unit, onLeave: (() -> Unit)?, entry: EntryModel) {
    val shades = Look.shades
    StatusBarIcons(light = true)
    val first = if (onLeave != null) Door.SIGN_UP else Door.WELCOME
    val back: (() -> Unit)? = when (entry.door) {
        first, Door.WELCOME -> onLeave
        Door.RESET -> { { entry.open(Door.SIGN_IN) } }
        else -> { { entry.open(first) } }
    }
    BackHandler(back != null) { back?.invoke() }
    CompositionLocalProvider(LocalContentColor provides shades.chalk) {
        Box(Modifier.fillMaxSize().background(shades.lapis)) {
            if (lying) {
                Row(Modifier.fillMaxSize()) {
                    Mosaic(Modifier.weight(1f).fillMaxHeight())
                    Column(
                        Modifier.weight(1f).fillMaxHeight().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 24.dp),
                        Arrangement.Center,
                    ) { Doors(entry, onPage) }
                }
            } else {
                UnderMosaic(Modifier.fillMaxSize().imePadding()) {
                    Column(Modifier.widthIn(max = 520.dp).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp)) {
                        Doors(entry, onPage)
                    }
                }
            }
            if (back != null) {
                RoundIcon(
                    Res.drawable.ic_arrow_back, stringResource(Res.string.back), back,
                    Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(4.dp).background(shades.lapis, CircleShape),
                )
            }
            LanguageCorner(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(4.dp))
        }
    }
}

@Composable
private fun LanguageCorner(modifier: Modifier) {
    val host = LocalHost.current
    var open by remember { mutableStateOf(false) }
    RoundIcon(Res.drawable.ic_translate, stringResource(Res.string.language), { open = true }, modifier.background(Look.shades.lapis, CircleShape))
    if (open) {
        ChoiceSheet(
            stringResource(Res.string.language), Lang.entries.map { it to it.label }, LocalTexts.current.lang,
            onSelect = { open = false; host.choose(it) },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun ColumnScope.Doors(entry: EntryModel, onPage: (Page) -> Unit) {
    when (entry.door) {
        Door.WELCOME -> Welcome(entry)
        Door.SIGN_UP -> SignUp(entry, onPage)
        Door.SIGN_IN -> SignIn(entry)
        Door.RESET -> Reset(entry)
    }
}

@Composable
private fun Headline(text: String) =
    BasicText(
        text, Modifier.padding(bottom = 10.dp).semantics { heading() },
        style = Type.page.copy(fontSize = 46.sp, lineHeight = 1.em, color = Look.shades.chalk), autoSize = WholeWords(46.sp),
    )

@Composable
private fun ColumnScope.Welcome(entry: EntryModel) {
    Headline(stringResource(Res.string.welcome_title))
    Text(stringResource(Res.string.welcome_text), style = Type.body)
    Spacer(Modifier.height(22.dp))
    PillButton(stringResource(Res.string.create_account), { entry.open(Door.SIGN_UP) }, Modifier.fillMaxWidth(), Pill.CHALK)
    Spacer(Modifier.height(10.dp))
    PillButton(stringResource(Res.string.sign_in), { entry.open(Door.SIGN_IN) }, Modifier.fillMaxWidth(), Pill.DEEP)
    WithGoogle(entry)
    Trouble(entry)
    if (entry.guests) {
        Link(stringResource(Res.string.as_guest), entry::guest, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), Look.shades.chalk)
    }
}

@Composable
private fun WithGoogle(entry: EntryModel) {
    val google = LocalHost.current.google ?: return
    Spacer(Modifier.height(10.dp))
    PillButton(stringResource(Res.string.with_google), { entry.google(google) }, Modifier.fillMaxWidth(), Pill.DEEP, enabled = !entry.busy)
}

@Composable
private fun ColumnScope.SignUp(entry: EntryModel, onPage: (Page) -> Unit) {
    val autofill = LocalAutofillManager.current
    val submit = { entry.submit { autofill?.commit() } }
    Headline(stringResource(Res.string.create_account))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(entry.name, stringResource(Res.string.name), Input.NAME, problem = entry.nameProblem?.let { stringResource(it) }, onLapis = true)
        Field(entry.email, stringResource(Res.string.email), Input.EMAIL, problem = entry.emailProblem?.let { stringResource(it) }, onLapis = true)
        Field(
            entry.password, stringResource(Res.string.password), Input.NEW_PASSWORD,
            hint = stringResource(Res.string.password_hint), problem = entry.passwordProblem?.let { stringResource(it) },
            onLapis = true, last = true, onDone = submit,
        )
    }
    Trouble(entry)
    Spacer(Modifier.height(16.dp))
    PillButton(stringResource(Res.string.create_account), submit, Modifier.fillMaxWidth(), Pill.CHALK, busy = entry.busy)
    WithGoogle(entry)
    if (!entry.online) Text(stringResource(Res.string.phone_only), Modifier.padding(top = 12.dp), style = Type.small)
    FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
        Link(stringResource(Res.string.have_account), { entry.open(Door.SIGN_IN) }, color = Look.shades.chalk)
        Link(stringResource(Res.string.privacy_policy), { onPage(Page.PRIVACY) }, color = Look.shades.chalk)
    }
}

@Composable
private fun ColumnScope.SignIn(entry: EntryModel) {
    val autofill = LocalAutofillManager.current
    val submit = { entry.submit { autofill?.commit() } }
    Headline(stringResource(Res.string.welcome_back))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(entry.email, stringResource(Res.string.email), Input.EMAIL, problem = entry.emailProblem?.let { stringResource(it) }, onLapis = true)
        Field(
            entry.password, stringResource(Res.string.password), Input.PASSWORD,
            problem = entry.passwordProblem?.let { stringResource(it) }, onLapis = true, last = true, onDone = submit,
        )
    }
    if (entry.online) {
        Link(stringResource(Res.string.forgot_password), { entry.open(Door.RESET) }, Modifier.align(Alignment.End), Look.shades.chalk)
    }
    Trouble(entry)
    Spacer(Modifier.height(if (entry.online) 4.dp else 16.dp))
    PillButton(stringResource(Res.string.sign_in), submit, Modifier.fillMaxWidth(), Pill.CHALK, busy = entry.busy)
    WithGoogle(entry)
    Link(stringResource(Res.string.create_account), { entry.open(Door.SIGN_UP) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), Look.shades.chalk)
}

@Composable
private fun Reset(entry: EntryModel) {
    Headline(stringResource(Res.string.reset_password))
    val sent = entry.sentTo
    if (sent == null) {
        Field(
            entry.email, stringResource(Res.string.email), Input.EMAIL,
            problem = entry.emailProblem?.let { stringResource(it) }, onLapis = true, last = true, onDone = { entry.submit() },
        )
        Trouble(entry)
        Spacer(Modifier.height(16.dp))
        PillButton(stringResource(Res.string.send_link), { entry.submit() }, Modifier.fillMaxWidth(), Pill.CHALK, busy = entry.busy)
    } else {
        Text(stringResource(Res.string.link_sent, sent), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body)
        Spacer(Modifier.height(16.dp))
        PillButton(stringResource(Res.string.sign_in), { entry.open(Door.SIGN_IN) }, Modifier.fillMaxWidth(), Pill.CHALK)
    }
}

@Composable
private fun Trouble(entry: EntryModel) {
    val problem = entry.problem ?: return
    Text(
        stringResource(problem),
        Modifier.fillMaxWidth().padding(top = 14.dp).background(Look.shades.chalk, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Assertive },
        style = Type.small.copy(fontWeight = Type.strong.fontWeight), color = Look.shades.lapis,
    )
}
