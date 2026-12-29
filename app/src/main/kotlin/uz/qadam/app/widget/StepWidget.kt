package uz.qadam.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.text.TextPaint
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.toComposeRect
import androidx.core.content.res.ResourcesCompat
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uz.qadam.app.MainActivity
import uz.qadam.app.R
import uz.qadam.app.art.Progress
import uz.qadam.app.art.RingArt
import uz.qadam.app.graph
import uz.qadam.app.lang.Words
import uz.qadam.app.lang.adapted
import uz.qadam.app.steps.RaceNow
import uz.qadam.app.ui.theme.Shades

/** Today's ring on the home screen. */
class StepWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = redraw(context)

    private fun redraw(context: Context) {
        val pending = goAsync()
        context.graph.scope.launch {
            try {
                refresh(context)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        private val turn = Mutex()

        fun refreshSoon(context: Context) {
            context.graph.scope.launch { refresh(context) }
        }

        /** One at a time, so that the picture drawn last is also the newest one. */
        suspend fun refresh(context: Context): Unit = turn.withLock {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidget::class.java))
            if (ids.isEmpty()) return
            val look = context.adapted()
            val race = context.graph.tracker.raceNow()
            for (id in ids) manager.updateAppWidget(id, views(look, race, manager.getAppWidgetOptions(id)))
        }

        private fun views(context: Context, race: RaceNow?, options: Bundle): RemoteViews {
            if (Build.VERSION.SDK_INT >= 31) {
                @Suppress("DEPRECATION")
                val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                if (!sizes.isNullOrEmpty()) return RemoteViews(sizes.associateWith { view(context, race, it.width, it.height) })
            }
            fun size(key: String, otherwise: Int) = options.getInt(key).takeIf { it > 0 } ?: otherwise
            val portrait = view(
                context, race,
                size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).toFloat(),
                size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150).toFloat(),
            )
            val landscape = view(
                context, race,
                size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250).toFloat(),
                size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).toFloat(),
            )
            return RemoteViews(landscape, portrait)
        }

        private fun view(context: Context, race: RaceNow?, widthDp: Float, heightDp: Float): RemoteViews {
            val words = Words(context, context.graph.settings.now.units)
            return RemoteViews(context.packageName, R.layout.widget).apply {
                setImageViewBitmap(R.id.picture, picture(context, race, words, widthDp, heightDp))
                setContentDescription(R.id.picture, describe(context, race, words))
                setOnClickPendingIntent(
                    android.R.id.background,
                    PendingIntent.getActivity(
                        context, 0, Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
        }

        private fun describe(context: Context, race: RaceNow?, words: Words): String =
            if (race == null) {
                context.getString(R.string.widget_closed)
            } else {
                context.resources.getQuantityString(R.plurals.steps, race.race.today, words.count(race.race.today)) + ", " +
                    context.resources.getQuantityString(R.plurals.of_steps, race.goal, words.count(race.goal))
            }

        /** Drawn as a picture, because a home screen cannot show the app's own typeface or the ring. */
        internal fun picture(context: Context, race: RaceNow?, words: Words, widthDp: Float, heightDp: Float): Bitmap {
            val density = context.resources.displayMetrics.density.coerceAtMost(3f)
            val w = ((widthDp - 2 * EDGE_DP) * density).roundToInt().coerceIn(1, 1600)
            val h = ((heightDp - 2 * EDGE_DP) * density).roundToInt().coerceIn(1, 1600)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // A wide widget has the number beside the ring, a narrow one inside it.
            val side = minOf(w, h).toFloat()
            val wide = w >= side * 1.7f
            val ring = if (wide) RectF(0f, 0f, side, side) else RectF((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2)
            val progress = race?.let { Progress(it.share(it.race.today), it.race.yesterday?.let(it::share), it.race.usual?.let(it::share)) }
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            RingArt(Shades(night)).draw(ComposeCanvas(canvas), ring.toComposeRect(), progress ?: Progress(0f, null, null))

            fun pen(font: Int, size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = ResourcesCompat.getFont(context, font)
                textAlign = if (wide) Paint.Align.LEFT else Paint.Align.CENTER
                textSize = size
                color = context.getColor(R.color.chalk)
            }
            val x = if (wide) side * 1.12f else ring.centerX()
            val room = if (wide) w - x else side * RingArt.ROOM
            val number = pen(R.font.fira_extrabold, side * 0.44f).apply { fontFeatureSettings = "tnum" }
            val value = race?.let { words.count(it.race.today) } ?: context.getString(R.string.app_name)
            number.textSize *= minOf(1f, room / number.measureText(value))
            val small = pen(R.font.onest, maxOf(13 * density, side * 0.06f))
            val caption = race?.let { context.resources.getQuantityString(R.plurals.of_steps, it.goal, words.count(it.goal)) }
            // Inside the ring the caption is left out when it would touch the tiles.
            val captionFits = caption != null && small.measureText(caption) <= room
            val y = ring.centerY() + number.textSize * (if (captionFits) 0.12f else 0.34f)
            canvas.drawText(value, x, y, number)
            if (captionFits) canvas.drawText(caption, x, y + number.textSize * 0.16f + small.textSize * 1.3f, small)
            if (wide && progress != null) {
                val share = pen(R.font.fira_extrabold, side * 0.2f).apply { textAlign = Paint.Align.CENTER }
                canvas.drawText("${(progress.you * 100).toInt()}%", ring.centerX(), ring.centerY() + share.textSize * 0.34f, share)
            }
            return bitmap
        }

        private const val EDGE_DP = 10
    }
}
