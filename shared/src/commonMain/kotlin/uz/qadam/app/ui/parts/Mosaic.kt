package uz.qadam.app.ui.parts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import uz.qadam.app.art.RingArt
import uz.qadam.app.lang.fixed
import uz.qadam.app.ui.theme.Look

/** Up to which angle the rings of the mosaic are lit, from the smallest. A ring that is lit to the end is gold. */
private val LIT = floatArrayOf(64f, 41f, 72f, 27f, 90f, 52f, 34f, 61f, 22f, 47f)

/** Rings of tiles inside each other, one for each day: on some days the goal was reached, on others not quite. */
@Composable
fun Mosaic(modifier: Modifier = Modifier) {
    val shades = Look.shades
    Canvas(modifier.clipToBounds()) {
        val x = -56.dp.toPx()
        val y = size.height + 8.dp.toPx()
        val far = hypot(size.width - x, y)
        val depth = 38.dp.toPx()
        val gap = 6.dp.toPx()
        val pen = Paint().apply { isAntiAlias = true }
        val path = Path()
        drawIntoCanvas { canvas ->
            var inner = 110.dp.toPx()
            var day = 0
            while (inner < far) {
                val count = (2 * PI * (inner + depth) / 34.dp.toPx()).roundToInt()
                val lit = LIT[day % LIT.size]
                RingArt.tile(path, inner + depth, inner, count, gap, 6.dp.toPx())
                canvas.save()
                canvas.translate(x, y)
                for (i in 0..count / 4) {
                    pen.color = if (360f * i / count > lit) shades.lapisDeep else if (lit == 90f) shades.gold else shades.turquoise
                    canvas.drawPath(path, pen)
                    canvas.rotate(360f / count)
                }
                canvas.restore()
                inner += depth + gap
                day++
            }
        }
    }
}

/**
 * The mosaic on top and [content] at the bottom, where the thumb is. The drawing takes the height that is left
 * and gives it up when the keyboard opens or the text is large; after that everything scrolls.
 */
@Composable
fun UnderMosaic(modifier: Modifier = Modifier, least: Dp = 130.dp, content: @Composable () -> Unit) =
    BoxWithConstraints(modifier) {
        val screen = maxHeight
        Layout(
            { Mosaic(); Box(contentAlignment = Alignment.TopCenter) { content() } },
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        ) { (drawing, rest), space ->
            val below = rest.measure(space.copy(minHeight = 0))
            val height = maxOf(least.roundToPx(), screen.roundToPx() - below.height)
            val above = drawing.measure(Constraints.fixed(space.maxWidth, height))
            layout(space.maxWidth, height + below.height) {
                above.place(0, 0)
                below.place(0, height)
            }
        }
    }
