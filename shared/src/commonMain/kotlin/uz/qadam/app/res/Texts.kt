package uz.qadam.app.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import uz.qadam.app.lang.Lang

/** What one language has for the names in [Res]. A plural has four forms: one, few, many, other. */
internal class Table(
    val strings: Array<String>,
    val plurals: Array<Array<String?>>,
    val arrays: Array<List<String>>,
    val raws: Array<String>,
)

/** The texts of a language. Needs no screen, so notifications are written with it too. */
class Texts(val lang: Lang) {
    private val table = when (lang) {
        Lang.UZBEK -> UZBEK
        Lang.UZBEK_CYRILLIC -> UZBEK_CYRILLIC
        Lang.RUSSIAN -> RUSSIAN
        Lang.ENGLISH -> ENGLISH
    }

    fun string(id: Int, vararg args: Any): String = fill(table.strings[id], args)

    fun plural(id: Int, count: Int, vararg args: Any): String {
        val forms = table.plurals[id]
        return fill(forms[form(count)] ?: forms.last()!!, args)
    }

    fun array(id: Int): List<String> = table.arrays[id]

    /** A long text, for example the privacy policy. */
    fun raw(id: Int): String = table.raws[id]

    private fun form(count: Int): Int = when {
        lang != Lang.RUSSIAN -> if (count == 1) 0 else 3
        count % 10 == 1 && count % 100 != 11 -> 0
        count % 10 in 2..4 && count % 100 !in 12..14 -> 1
        else -> 2
    }

    private companion object {
        /** %s, %d, %2$s, %2$02d and %%, which is all that the texts use. */
        val HOLE = Regex("""%(?:(\d+)\$)?(?:0(\d))?([sd%])""")

        fun fill(text: String, args: Array<out Any>): String {
            if (args.isEmpty()) return text
            var next = 0
            return HOLE.replace(text) { hole ->
                val (index, width, kind) = hole.destructured
                if (kind == "%") "%" else args[if (index.isEmpty()) next++ else index.toInt() - 1].toString().padStart(width.toIntOrNull() ?: 0, '0')
            }
        }
    }
}

val LocalTexts = staticCompositionLocalOf { Texts(Lang.ENGLISH) }

@Composable
@ReadOnlyComposable
fun stringResource(id: Int, vararg args: Any): String = LocalTexts.current.string(id, *args)

@Composable
@ReadOnlyComposable
fun pluralStringResource(id: Int, count: Int, vararg args: Any): String = LocalTexts.current.plural(id, count, *args)

private val drawn = arrayOfNulls<ImageVector>(ICONS)

@Composable
fun painterResource(id: Int): Painter = rememberVectorPainter(drawn[id] ?: icon(id).also { drawn[id] = it })

fun colorOf(id: Int, dark: Boolean) = Color((if (dark) DARK else LIGHT)[id])
