package uz.qadam.app.ui.parts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import uz.qadam.app.res.Res
import uz.qadam.app.res.painterResource
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

enum class Pill { TILE, CHALK, DEEP, QUIET, DANGER }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pill: Pill = Pill.TILE,
    icon: Int? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 52.dp,
) {
    val shades = Look.shades
    val (ground, ink) = when (pill) {
        Pill.TILE -> shades.tile to shades.onTile
        Pill.CHALK -> shades.chalk to shades.lapis
        Pill.DEEP -> shades.lapisDeep to shades.chalk
        Pill.QUIET -> shades.line to shades.ink
        Pill.DANGER -> shades.awardLapis to shades.chalk
    }
    Surface(
        onClick = { if (!busy) onClick() },
        modifier = modifier.heightIn(min = height),
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) ground else ground.copy(alpha = 0.45f),
        contentColor = ink,
    ) {
        Row(
            Modifier.padding(horizontal = if (icon == null) 22.dp else 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), color = ink, strokeWidth = 2.5.dp)
            } else if (icon != null) {
                Icon(painterResource(icon), null, Modifier.size(22.dp))
            }
            BasicText(text, style = Type.strong.copy(color = ink, textAlign = TextAlign.Center), autoSize = WholeWords(Type.strong.fontSize))
        }
    }
}

/** Letters become smaller before a word is broken in two. */
data class WholeWords(val size: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit =
        generateSequence(1f) { it - 0.04f }.takeWhile { it > 0.6f }.map { size * it }
            .firstOrNull { !breaksWords(performLayout(constraints, text, it)) } ?: size

    private fun breaksWords(layout: TextLayoutResult): Boolean {
        val text = layout.layoutInput.text
        return (0 until layout.lineCount - 1).any { text[layout.getLineEnd(it) - 1].isLetterOrDigit() }
    }
}

/** A quiet action in running text. Its touch area is as large as a button's. */
@Composable
fun Link(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Look.shades.tile) {
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.strong.copy(fontSize = Type.strong.fontSize * 0.95f), color = color, textAlign = TextAlign.Center)
    }
}

@Composable
fun RoundIcon(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick, modifier.size(48.dp), enabled = enabled) { Icon(painterResource(icon), description, Modifier.size(24.dp)) }
}

@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = Type.page)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = Type.section)
}

/** Header of a full page that was opened on top of another one. */
@Composable
fun BackBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Res.drawable.ic_arrow_back, stringResource(Res.string.back), onBack)
        Spacer(Modifier.width(4.dp))
        Text(title, Modifier.semantics { heading() }, style = Type.race)
    }
}

/** One of a few choices, side by side. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val shades = Look.shades
    Row(modifier.clip(CircleShape).background(shades.line).padding(4.dp).selectableGroup()) {
        for ((option, label) in options) {
            val on = option == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape)
                    .background(if (on) shades.surface else Color.Transparent)
                    .selectable(on, role = Role.Tab, onClick = { onSelect(option) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Type.strong.copy(fontSize = Type.small.fontSize), color = if (on) shades.ink else shades.ink2, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun FigureRow(label: String, figure: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), style = Type.body)
            Text(figure, style = Type.rowFigure)
        }
        HorizontalDivider(color = Look.shades.line)
    }
}

@Composable
fun SettingRow(
    icon: Int,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    about: String? = null,
    danger: Boolean = false,
) {
    // With large letters the title and its value do not fit side by side.
    val below = LocalDensity.current.fontScale > 1.3f
    SettingFrame(icon, title, about ?: value.takeIf { below }, modifier.clickable(role = Role.Button, onClick = onClick), danger) {
        if (value != null && !below) Text(value, Modifier.padding(start = 12.dp), style = Type.small, color = Look.shades.ink2, textAlign = TextAlign.End)
    }
}

@Composable
fun SwitchRow(
    icon: Int,
    title: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    about: String? = null,
) = SettingFrame(icon, title, about, modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), danger = false) {
    Switch(on, onCheckedChange = null, Modifier.padding(start = 12.dp))
}

@Composable
private fun SettingFrame(
    icon: Int,
    title: String,
    about: String?,
    modifier: Modifier,
    danger: Boolean,
    end: @Composable RowScope.() -> Unit,
) {
    val shades = Look.shades
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = if (danger) shades.danger else shades.ink2)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.body, color = if (danger) shades.danger else shades.ink)
            if (about != null) Text(about, style = Type.label.copy(fontWeight = Type.body.fontWeight), color = shades.ink2)
        }
        end()
    }
}

/** Something that needs the person's attention, with one way out of it. */
@Composable
fun Notice(title: String, text: String?, action: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val shades = Look.shades
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(20.dp), color = shades.surface, border = BorderStroke(1.5.dp, shades.accent)) {
        Column(Modifier.padding(18.dp), Arrangement.spacedBy(6.dp)) {
            SectionTitle(title)
            if (text != null) Text(text, style = Type.small, color = shades.ink2)
            if (action != null) PillButton(action, onAction, Modifier.padding(top = 8.dp).fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = Look.shades.surface,
        contentColor = Look.shades.ink,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** A choice from a short list; closes itself by the caller reacting to [onSelect]. */
@Composable
fun <T> ChoiceSheet(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        SectionTitle(title)
        Column(Modifier.selectableGroup()) {
            for ((option, label) in options) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(14.dp))
                        .selectable(option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, Modifier.weight(1f), style = if (option == selected) Type.strong else Type.body)
                    if (option == selected) Icon(painterResource(Res.drawable.ic_check), null, tint = Look.shades.tile)
                }
            }
        }
    }
}

@Composable
fun Confirm(title: String, text: String?, yes: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it, style = Type.body) } },
        confirmButton = { TextButton({ onDismiss(); onYes() }) { Text(yes, color = Look.shades.danger) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
        containerColor = Look.shades.surface,
    )
}

/** Clock and battery are drawn light on lapis and dark on the light ground. */
@Composable
fun StatusBarIcons(light: Boolean) {
    val host = LocalHost.current
    SideEffect { host.statusBar(light) }
}

@Composable
fun Gap(height: Dp) = Spacer(Modifier.height(height))

@Composable
fun VerticalRule(modifier: Modifier = Modifier) = Box(modifier.width(1.dp).fillMaxHeight().background(Look.shades.line))
