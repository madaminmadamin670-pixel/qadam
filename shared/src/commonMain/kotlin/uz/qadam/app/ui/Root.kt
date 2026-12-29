package uz.qadam.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import uz.qadam.app.data.Prefs
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.awards.AwardsScreen
import uz.qadam.app.ui.awards.NewAwards
import uz.qadam.app.ui.parts.BackHandler
import uz.qadam.app.ui.parts.Page
import uz.qadam.app.ui.parts.PageScreen
import uz.qadam.app.ui.parts.VerticalRule
import uz.qadam.app.ui.profile.ProfileScreen
import uz.qadam.app.ui.start.Door
import uz.qadam.app.ui.start.EntryModel
import uz.qadam.app.ui.start.EntryScreen
import uz.qadam.app.ui.start.LanguageScreen
import uz.qadam.app.ui.start.PermissionScreen
import uz.qadam.app.ui.start.SetupScreen
import uz.qadam.app.ui.stats.StatsScreen
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type
import uz.qadam.app.ui.today.TodayScreen
import uz.qadam.app.ui.walk.WalkScreen

/** Decides which part of the app is on the screen. */
@Composable
fun Root(model: AppModel) {
    val stage by model.stage.collectAsStateWithLifecycle()
    val walk by model.walk.collectAsStateWithLifecycle()
    val walkShown by model.walkShown.collectAsStateWithLifecycle()
    val prefs by model.prefs.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    // A guest who is creating an account; over as soon as somebody is signed in.
    var joining by rememberSaveable { mutableStateOf(false) }
    val entry: EntryModel = viewModel { EntryModel(model.graph) }
    if (prefs.owner != Prefs.GUEST) joining = false

    BoxWithConstraints(Modifier.fillMaxSize().background(Look.shades.ground)) {
        val wide = maxWidth >= 600.dp
        val lying = wide && maxWidth > maxHeight
        val tabWidth = if (wide) 92.dp else maxWidth / 5
        val shown: Any = page ?: when {
            stage != Stage.MAIN -> stage
            joining -> Stage.ENTRY
            walkShown && walk != null -> Over.WALK
            else -> stage
        }
        AnimatedContent(shown, Modifier.fillMaxSize(), { fadeIn() togetherWith fadeOut() }, label = "stage") { now ->
            when (now) {
                is Page -> PageScreen(now, model.graph.setup) { page = null }
                Over.WALK -> WalkScreen(model, lying)
                Stage.LANGUAGE -> LanguageScreen(model)
                Stage.ENTRY -> EntryScreen(lying, onPage = { page = it }, onLeave = { entry.open(Door.WELCOME); joining = false }.takeIf { joining }, entry)
                Stage.SETUP -> SetupScreen(model)
                Stage.PERMISSION -> PermissionScreen(model)
                Stage.MAIN -> Main(model, wide, lying, tabWidth, onPage = { page = it }, onJoin = { entry.open(Door.SIGN_UP); joining = true })
                else -> Box(Modifier.fillMaxSize().background(Look.shades.lapis))
            }
        }
    }
    BackHandler(page != null) { page = null }
}

private enum class Over { WALK }

private enum class Tab(val place: Place, val title: Int, val icon: Int) {
    TODAY(Place.TODAY, Res.string.today, Res.drawable.nav_today),
    STATS(Place.STATS, Res.string.stats, Res.drawable.nav_bars),
    AWARDS(Place.AWARDS, Res.string.awards, Res.drawable.nav_star),
    PROFILE(Place.PROFILE, Res.string.profile, Res.drawable.nav_me),
}

@Composable
private fun Main(model: AppModel, wide: Boolean, lying: Boolean, tabWidth: Dp, onPage: (Page) -> Unit, onJoin: () -> Unit) {
    val place by model.place.collectAsStateWithLifecycle()
    val kept = rememberSaveableStateHolder()
    val titleSize = tabTitleSize(tabWidth)
    BackHandler(place != Place.TODAY) { model.go(Place.TODAY) }

    val content: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            kept.SaveableStateProvider(place) {
                when (place) {
                    Place.TODAY -> TodayScreen(model, lying)
                    Place.STATS -> StatsScreen(model)
                    Place.AWARDS -> AwardsScreen(model)
                    Place.PROFILE -> ProfileScreen(model, onPage, onJoin)
                }
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxHeight().background(Look.shades.surface)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                    .width(tabWidth).padding(vertical = 8.dp).selectableGroup(),
                Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                for (tab in Tab.entries) TabItem(tab, tab.place == place, titleSize, { model.go(tab.place) }, Modifier.fillMaxWidth())
            }
            VerticalRule()
            content(Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)))
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            content(Modifier.weight(1f).fillMaxWidth())
            HorizontalDivider(color = Look.shades.line)
            Row(Modifier.fillMaxWidth().background(Look.shades.surface).navigationBarsPadding().selectableGroup()) {
                for (tab in Tab.entries) TabItem(tab, tab.place == place, titleSize, { model.go(tab.place) }, Modifier.weight(1f))
            }
        }
    }
    NewAwards(model)
}

/** The largest size at which the longest of the titles still fits. */
@Composable
private fun tabTitleSize(width: Dp): TextUnit {
    val measurer = rememberTextMeasurer()
    val style = Type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
    val longest = Tab.entries.maxOf { measurer.measure(stringResource(it.title), style, maxLines = 1, softWrap = false).size.width }
    return with(LocalDensity.current) { (style.fontSize.toPx() * minOf(1f, (width - 6.dp).toPx() / longest)).toSp() }
}

@Composable
private fun TabItem(tab: Tab, on: Boolean, titleSize: TextUnit, onClick: () -> Unit, modifier: Modifier) {
    val color = if (on) Look.shades.accent else Look.shades.ink2
    Column(
        modifier.selectable(on, role = Role.Tab, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 2.dp, vertical = 8.dp),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(tab.icon), null, Modifier.size(24.dp), tint = color)
        Text(
            stringResource(tab.title),
            style = Type.label.copy(fontSize = titleSize, lineHeight = 1.25.em, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
            color = color, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        )
    }
}

/** Pages with a light ground keep their text in a readable column on wide screens. */
@Composable
fun LightPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    uz.qadam.app.ui.parts.StatusBarIcons(light = Look.shades.dark)
    Box(modifier.fillMaxSize().statusBarsPadding(), Alignment.TopCenter) { content() }
}
