package uz.qadam.app.ui.parts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

/** A measuring tape. The person pulls it under the pointer; screen readers move it by steps. */
@Composable
fun Ruler(
    title: String,
    value: Int,
    onChange: (Int) -> Unit,
    range: IntRange,
    figure: String,
    unit: String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    mark: (Int) -> String = Int::toString,
) {
    val shades = Look.shades
    val haptics = LocalHapticFeedback.current
    val last = (range.last - range.first) / step
    fun indexOf(value: Int) = ((value - range.first).toFloat() / step).roundToInt().coerceIn(0, last)
    val list = rememberLazyListState(indexOf(value))
    val tick = 11.dp
    val tickPx = with(LocalDensity.current) { tick.toPx() }
    // The numbers grow with the letter size of the phone and must stay below the marker.
    val tall = 45.dp + with(LocalDensity.current) { Type.label.lineHeight.toDp() }
    val report by rememberUpdatedState(onChange)

    LaunchedEffect(list) {
        snapshotFlow { (list.firstVisibleItemIndex + (list.firstVisibleItemScrollOffset / tickPx).roundToInt()).coerceIn(0, last) }
            .distinctUntilChanged()
            .drop(1)
            .collect {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                report(range.first + it * step)
            }
    }
    // Follows a value that was set from outside, for example by a screen reader or a suggestion.
    LaunchedEffect(value) {
        if (!list.isScrollInProgress && list.firstVisibleItemIndex != indexOf(value)) list.scrollToItem(indexOf(value))
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clearAndSetSemantics {}, Arrangement.SpaceBetween) {
            Text(title, Modifier.alignByBaseline(), style = Type.body)
            Row(Modifier.alignByBaseline()) {
                Text(figure, Modifier.alignByBaseline(), style = Type.figure)
                Text(unit, Modifier.alignByBaseline().padding(start = 5.dp), style = Type.small, color = shades.ink2)
            }
        }
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(tall).clip(RoundedCornerShape(16.dp)).background(shades.surface).clearAndSetSemantics {
                contentDescription = title
                stateDescription = "$figure $unit"
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), last - 1)
                setProgress { wanted ->
                    onChange(range.first + indexOf(wanted.roundToInt()) * step)
                    true
                }
            },
        ) {
            LazyRow(
                Modifier.fillMaxWidth().fillMaxHeight(),
                state = list,
                contentPadding = PaddingValues(horizontal = maxWidth / 2 - tick / 2),
                flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start),
            ) {
                items(last + 1) { index ->
                    val amount = range.first + index * step
                    val ten = amount % (step * 10) == 0
                    val five = amount % (step * 5) == 0
                    Box(Modifier.width(tick).fillMaxHeight()) {
                        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                            val length = (if (ten) 24.dp else if (five) 17.dp else 11.dp).toPx()
                            drawLine(
                                if (ten) shades.ink else shades.ink2.copy(alpha = 0.6f),
                                Offset(size.width / 2, 0f), Offset(size.width / 2, length),
                                strokeWidth = (if (ten) 2.dp else 1.5.dp).toPx(),
                            )
                        }
                        if (ten) {
                            Text(
                                mark(amount),
                                Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).wrapContentWidth(unbounded = true),
                                style = Type.label, color = shades.ink2, maxLines = 1, softWrap = false,
                            )
                        }
                    }
                }
            }
            Canvas(Modifier.align(Alignment.TopCenter).width(4.dp).height(34.dp)) {
                drawLine(shades.accent, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), size.width, StrokeCap.Round)
            }
        }
    }
}
