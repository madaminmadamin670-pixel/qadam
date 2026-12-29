package uz.qadam.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import uz.qadam.app.data.Units
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.Words
import uz.qadam.app.res.LocalTexts
import uz.qadam.app.res.Res
import uz.qadam.app.res.Texts
import uz.qadam.app.res.colorOf

/** The colours of values/colors.xml, so that the widget and the shared picture use the same ones. */
@Immutable
class Shades(val dark: Boolean) {
    private val pick = { id: Int -> colorOf(id, dark) }

    val lapis = pick(Res.color.lapis)
    val lapisDeep = pick(Res.color.lapis_deep)
    val chalk = pick(Res.color.chalk)
    val gold = pick(Res.color.gold)
    val turquoise = pick(Res.color.turquoise)
    val ghost = pick(Res.color.ghost)
    val ground = pick(Res.color.ground)
    val surface = pick(Res.color.surface)
    val ink = pick(Res.color.ink)
    val ink2 = pick(Res.color.ink2)
    val line = pick(Res.color.line)
    val tile = pick(Res.color.tile)
    val onTile = pick(Res.color.on_tile)
    val accent = pick(Res.color.accent)
    val danger = pick(Res.color.danger)
    val barShort = pick(Res.color.bar_short)
    val awardLapis = pick(Res.color.award_lapis)
    val awardAmber = pick(Res.color.award_amber)
    val onAmber = pick(Res.color.on_amber)
    val awardTile = pick(Res.color.award_tile)
    val awardRose = pick(Res.color.award_rose)
    val wall = pick(Res.color.wall)
    val emptyTile = pick(Res.color.empty_tile)
    val emptyTileLine = pick(Res.color.empty_tile_line)
}

/** The two typefaces. Every phone loads them in its own way, before the first screen. */
object Fonts {
    /** Fira Sans Extra Condensed for headlines and numbers. */
    var painted: FontFamily = FontFamily.Default
    /** Onest for everything that is read. */
    var plain: FontFamily = FontFamily.Default
}

object Type {
    private val painted = Fonts.painted
    private val plain = Fonts.plain

    val page = TextStyle(fontFamily = painted, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 40.sp, lineBreak = LineBreak.Heading)
    val race = TextStyle(fontFamily = painted, fontWeight = FontWeight.ExtraBold, fontSize = 31.sp, lineHeight = 32.sp, lineBreak = LineBreak.Heading)
    val section = TextStyle(fontFamily = painted, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 26.sp, lineBreak = LineBreak.Heading)

    /** Numbers of equal width, so that they do not jump while counting. */
    val figure = TextStyle(
        fontFamily = painted, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 32.sp, fontFeatureSettings = "tnum",
    )
    val rowFigure = figure.copy(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 24.sp)

    val body = TextStyle(fontFamily = plain, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
    val small = body.copy(fontSize = 14.sp, lineHeight = 20.sp)
    val label = body.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp)
}

private val LocalShades = staticCompositionLocalOf<Shades> { error("QadamTheme is missing") }
private val LocalWords = staticCompositionLocalOf<Words> { error("QadamTheme is missing") }

object Look {
    val shades: Shades @Composable @ReadOnlyComposable get() = LocalShades.current
    val words: Words @Composable @ReadOnlyComposable get() = LocalWords.current
}

@Composable
fun QadamTheme(lang: Lang, units: Units, hours24: Boolean, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val shades = remember(dark) { Shades(dark) }
    val texts = remember(lang) { Texts(lang) }
    val words = remember(texts, units, hours24) { Words(texts, units, hours24) }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = remember(shades) {
        base.copy(
            primary = shades.tile,
            onPrimary = shades.onTile,
            primaryContainer = shades.tile,
            onPrimaryContainer = shades.onTile,
            secondaryContainer = shades.line,
            onSecondaryContainer = shades.ink,
            tertiaryContainer = shades.line,
            onTertiaryContainer = shades.ink,
            background = shades.ground,
            onBackground = shades.ink,
            surface = shades.surface,
            onSurface = shades.ink,
            surfaceVariant = shades.line,
            onSurfaceVariant = shades.ink2,
            surfaceContainerLowest = shades.ground,
            surfaceContainerLow = shades.surface,
            surfaceContainer = shades.surface,
            surfaceContainerHigh = shades.surface,
            surfaceContainerHighest = shades.line,
            outline = shades.ink2,
            outlineVariant = shades.line,
            error = shades.danger,
        )
    }
    val type = Typography()
    MaterialTheme(
        colorScheme = colors,
        typography = Typography(
            displayLarge = type.displayLarge.merge(Type.figure.copy(fontSize = 57.sp, lineHeight = 64.sp)),
            headlineSmall = Type.section,
            titleLarge = Type.section,
            titleMedium = Type.strong,
            bodyLarge = Type.body,
            bodyMedium = Type.small,
            bodySmall = Type.label,
            labelLarge = Type.strong.copy(fontSize = 15.sp),
            labelMedium = Type.label,
            labelSmall = Type.label,
        ),
    ) {
        CompositionLocalProvider(
            LocalShades provides shades,
            LocalTexts provides texts,
            LocalWords provides words,
            LocalContentColor provides shades.ink,
            LocalTextStyle provides Type.body,
            content = content,
        )
    }
}
