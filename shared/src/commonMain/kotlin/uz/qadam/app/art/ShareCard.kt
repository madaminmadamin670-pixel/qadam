package uz.qadam.app.art

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uz.qadam.app.res.Res
import uz.qadam.app.res.Texts
import uz.qadam.app.ui.theme.Fonts
import uz.qadam.app.ui.theme.Shades

/** What is printed on the picture. A finished walk has no track around the number. */
class Card(
    val date: String,
    val headline: String,
    val number: String,
    val caption: String,
    val progress: Progress?,
    /** Value and label pairs, three at most. */
    val facts: List<Pair<String, String>>,
)

/** A 4:5 picture for messengers and stories. */
object ShareCard {
    private const val W = 1080
    private const val H = 1350
    private const val EDGE = 84f

    fun draw(card: Card, shades: Shades, texts: Texts, fonts: FontFamily.Resolver): ImageBitmap {
        val picture = ImageBitmap(W, H)
        val canvas = Canvas(picture)
        // One sp is one pixel of the picture.
        val measurer = TextMeasurer(fonts, LocaleList(texts.lang.tag), Density(1f), LayoutDirection.Ltr, cacheSize = 0)
        val heavy = TextStyle(shades.chalk, fontFamily = Fonts.painted, fontWeight = FontWeight.ExtraBold)
        val figure = heavy.copy(fontFeatureSettings = "tnum")
        val plain = TextStyle(shades.chalk, fontFamily = Fonts.plain, fontWeight = FontWeight.Normal)

        fun TextStyle.of(size: Float) = copy(fontSize = size.sp)
        fun line(text: String, style: TextStyle): TextLayoutResult = measurer.measure(text, style, softWrap = false, maxLines = 1)
        fun put(text: TextLayoutResult, x: Float, baseline: Float) {
            canvas.save()
            canvas.translate(x, baseline - text.firstBaseline)
            TextPainter.paint(canvas, text)
            canvas.restore()
        }
        /** [side] is 0 for a text that begins at [x], 0.5 for one around it and 1 for one that ends there. */
        fun write(text: String, style: TextStyle, x: Float, baseline: Float, side: Float = 0f) =
            line(text, style).let { put(it, x - it.size.width * side, baseline) }

        canvas.drawRect(Rect(0f, 0f, W.toFloat(), H.toFloat()), Paint().apply { color = shades.lapis })
        write(card.date, plain.of(40f), EDGE, 130f)
        write(texts.string(Res.string.app_name), heavy.of(56f), W - EDGE, 134f, side = 1f)

        val room = Constraints(maxWidth = (W - 2 * EDGE).toInt())
        var size = 96f
        fun headline() = measurer.measure(card.headline, heavy.of(size).copy(lineHeight = 1.03.em), constraints = room)
        while (headline().lineCount > 2) size -= 4
        put(headline(), EDGE, 166f + size * 0.935f)

        val ring = Rect(EDGE, 372f, W - EDGE, 1092f)
        card.progress?.let { RingArt(shades).draw(canvas, ring, it) }
        val biggest = if (card.progress == null) 420f else 250f
        val width = line(card.number, figure.of(biggest)).size.width
        val number = biggest * minOf(1f, (if (card.progress == null) W - 2 * EDGE else ring.height * RingArt.ROOM) / width)
        val foot = ring.center.y + number * 0.22f
        write(card.number, figure.of(number), W / 2f, foot, side = 0.5f)
        write(card.caption, plain.of(42f), W / 2f, foot + 74f, side = 0.5f)

        card.facts.take(3).forEachIndexed { i, (value, label) ->
            val x = EDGE + (W - 2 * EDGE) / 3 * i
            write(value, figure.of(84f), x, 1190f)
            write(label, plain.of(36f), x, 1246f)
        }
        return picture
    }
}
