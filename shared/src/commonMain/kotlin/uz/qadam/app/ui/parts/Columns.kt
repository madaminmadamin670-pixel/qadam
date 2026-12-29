package uz.qadam.app.ui.parts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

/** One column of a chart. [name] is what a screen reader says, [label] stands under the column. */
class Pillar(val value: Int, val color: Color, val name: String, val label: String? = null, val strong: Boolean = false)

/**
 * Columns on a common ground line, with an optional goal line across them. Touching a column selects it;
 * the caller shows its exact value.
 */
@Composable
fun Columns(
    pillars: List<Pillar>,
    /** Room for the columns alone; numbers above and labels below take what they need. */
    tall: Dp,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    goal: Int? = null,
    /** Keeps room for [figure], so that columns do not jump when there is none. */
    numbered: Boolean = false,
    /** Number written above a column, by index. */
    figure: Pair<Int, String>? = null,
    widest: Dp = 28.dp,
) {
    val shades = Look.shades
    val measurer = rememberTextMeasurer(64)
    val top = maxOf(pillars.maxOfOrNull { it.value } ?: 0, goal ?: 0, 1)
    val density = LocalDensity.current
    val above = if (!numbered) 4.dp else with(density) { Type.rowFigure.lineHeight.toDp() } + 3.dp
    val below = with(density) { Type.label.lineHeight.toDp() } + 9.dp

    Box(modifier.fillMaxWidth().height(above + tall + below)) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.height - below.toPx()
            val cell = size.width / pillars.size
            val width = minOf(widest.toPx(), cell * 0.62f)
            val scale = tall.toPx() / top
            var labelEnd = 0f

            pillars.forEachIndexed { i, pillar ->
                val center = cell * (i + 0.5f)
                val length = pillar.value * scale
                val dim = selected != null && selected != i
                if (length < 2.dp.toPx()) {
                    // A day without steps still has its place.
                    drawRect(shades.line, Offset(center - width / 2, base - 2.dp.toPx()), Size(width, 2.dp.toPx()))
                } else {
                    val round = CornerRadius(minOf(4.dp.toPx(), width / 2, length))
                    val bar = Path().apply {
                        addRoundRect(RoundRect(Rect(center - width / 2, base - length, center + width / 2, base), topLeft = round, topRight = round))
                    }
                    drawPath(bar, pillar.color, alpha = if (dim) 0.45f else 1f)
                }
                if (pillar.label != null) {
                    val strong = pillar.strong || selected == i
                    val style = Type.label.copy(
                        color = if (strong) shades.ink else shades.ink2,
                        fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
                    )
                    val text = measurer.measure(pillar.label, style, maxLines = 1, softWrap = false)
                    val x = (center - text.size.width / 2).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                    if (x >= labelEnd) {
                        drawText(text, topLeft = Offset(x, base + 7.dp.toPx()))
                        labelEnd = x + text.size.width + 4.dp.toPx()
                    }
                }
            }
            if (goal != null) {
                val y = base - goal * scale
                drawLine(
                    shades.ink, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), StrokeCap.Round,
                    PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())),
                )
            }
            if (figure != null && figure.first in pillars.indices) {
                val text = measurer.measure(figure.second, Type.rowFigure.copy(color = shades.ink, fontSize = Type.rowFigure.fontSize * 0.86f))
                val center = cell * (figure.first + 0.5f)
                val x = (center - text.size.width / 2).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                val y = (base - pillars[figure.first].value * scale - text.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                drawText(text, topLeft = Offset(x, y))
            }
        }
        Row(Modifier.fillMaxSize()) {
            pillars.forEachIndexed { i, pillar ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(
                            selected == i, remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                            onClick = { onSelect(if (selected == i) null else i) },
                        )
                        .semantics { contentDescription = pillar.name },
                )
            }
        }
    }
}

/** Space for the value of the touched column, always there so that nothing jumps. */
@Composable
fun Readout(text: String, modifier: Modifier = Modifier) = Column(modifier) {
    androidx.compose.material3.Text(text, style = Type.small, color = Look.shades.ink2)
}
