package uz.qadam.app.ui.parts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The eight-pointed star of Samarkand's tiles: two squares laid across each other. */
object StarShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(starPath(size.center, size.minDimension / 2))
}

fun starPath(center: Offset, radius: Float): Path = Path().apply {
    repeat(16) { i ->
        val r = if (i % 2 == 0) radius else radius * NOTCH
        val angle = PI / 8 * i - PI / 2
        val x = center.x + r * cos(angle).toFloat()
        val y = center.y + r * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** cos 45° / cos 22.5°, where the edges of the two squares cross. */
private const val NOTCH = 0.76537f
