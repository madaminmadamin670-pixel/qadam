package uz.qadam.app

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import uz.qadam.app.ui.theme.Fonts

@OptIn(ExperimentalTextApi::class)
fun loadFonts() {
    Fonts.painted = FontFamily(Font(R.font.fira_bold, FontWeight.Bold), Font(R.font.fira_extrabold, FontWeight.ExtraBold))
    Fonts.plain = FontFamily(
        listOf(400, 500, 600, 700).map { weight ->
            Font(R.font.onest, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
        },
    )
}
