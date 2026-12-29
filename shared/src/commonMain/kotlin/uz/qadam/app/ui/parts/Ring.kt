package uz.qadam.app.ui.parts

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import uz.qadam.app.art.Progress
import uz.qadam.app.art.RingArt
import uz.qadam.app.ui.theme.Look

/** The ring of the day. When the app opens it fills up from the start, once. */
@Composable
fun Ring(progress: Progress, modifier: Modifier = Modifier) {
    val shades = Look.shades
    val art = remember(shades) { RingArt(shades) }
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }

    @Composable
    fun fill(share: Float): Float {
        val now by animateFloatAsState(if (started) share else 0f, tween(1100, easing = FastOutSlowInEasing), label = "ring")
        return now
    }

    val now = Progress(fill(progress.you), progress.yesterday?.let { fill(it) }, progress.usual?.let { fill(it) })
    Canvas(modifier) {
        drawIntoCanvas { art.draw(it, size.toRect(), now) }
    }
}
