package uz.qadam.app.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.tan
import uz.qadam.app.ui.theme.Shades

/** Parts of the goal: walked today, and by this hour yesterday and on a usual day. Null when it is not known yet. */
data class Progress(val you: Float, val yesterday: Float?, val usual: Float?)

/**
 * The goal as a ring of tiles. They light up clockwise from the top and all turn gold when the goal is reached.
 * Two marks inside the ring show where yesterday and a usual day were at this hour.
 * The same drawing is used on the screen, in the widget and on the shared picture.
 */
class RingArt(shades: Shades) {
    private val empty = shades.lapisDeep
    private val lit = shades.turquoise
    private val gold = shades.gold
    private val chalk = shades.chalk
    private val ghost = shades.ghost
    private val tile = Path()
    private val pen = Paint().apply { isAntiAlias = true }

    /** Draws the ring in the middle of [box], as large as it fits. */
    fun draw(canvas: Canvas, box: Rect, progress: Progress) {
        val size = box.minDimension
        val color = if (progress.you >= 1) gold else lit
        tile(tile, size / 2, size * (0.5f - DEPTH), TILES, size * GAP, size * CORNER)
        pen.style = PaintingStyle.Fill
        canvas.save()
        canvas.translate(box.center.x, box.center.y)
        repeat(TILES) { i ->
            pen.color = lerp(empty, color, (progress.you * TILES - i).coerceIn(0f, 1f))
            canvas.drawPath(tile, pen)
            canvas.rotate(360f / TILES)
        }
        progress.usual?.let {
            pen.style = PaintingStyle.Stroke
            pen.strokeWidth = size * 0.009f
            pen.color = ghost
            mark(canvas, it, size, 0.0215f)
        }
        progress.yesterday?.let {
            pen.style = PaintingStyle.Fill
            pen.color = chalk
            mark(canvas, it, size, 0.0175f)
        }
        canvas.restore()
    }

    /** Whoever has passed the goal waits just before the top, because a mark at the top means nothing walked. */
    private fun mark(canvas: Canvas, share: Float, size: Float, radius: Float) {
        canvas.save()
        canvas.rotate(360 * share.coerceIn(0f, 0.985f))
        canvas.drawCircle(Offset(0f, -size * (0.5f - DEPTH - 0.037f)), size * radius, pen)
        canvas.restore()
    }

    companion object {
        private const val TILES = 40
        private const val DEPTH = 0.094f
        private const val GAP = 0.0125f
        private const val CORNER = 0.014f

        /** How wide a number in the middle may be, as a part of the ring's width. */
        const val ROOM = 0.6f

        /** Leaves in [path] the upper one of [count] tiles that stand in a ring around (0, 0). Sizes are in pixels. */
        fun tile(path: Path, outer: Float, inner: Float, count: Int, gap: Float, corner: Float) {
            val slope = tan(PI / count).toFloat()
            val top = outer * slope - gap / 2
            val low = inner * slope - gap / 2
            val x = floatArrayOf(-top, top, low, -low)
            val y = floatArrayOf(-outer, -outer, -inner, -inner)
            path.rewind()
            for (i in 0..3) {
                // Every corner is cut off between two points on its sides and bent back through itself.
                fun toward(j: Int): Pair<Float, Float> {
                    val part = minOf(0.5f, corner / hypot(x[j] - x[i], y[j] - y[i]))
                    return x[i] + (x[j] - x[i]) * part to y[i] + (y[j] - y[i]) * part
                }
                val (fromX, fromY) = toward((i + 3) % 4)
                val (toX, toY) = toward((i + 1) % 4)
                if (i == 0) path.moveTo(fromX, fromY) else path.lineTo(fromX, fromY)
                path.quadraticTo(x[i], y[i], toX, toY)
            }
            path.close()
        }
    }
}
