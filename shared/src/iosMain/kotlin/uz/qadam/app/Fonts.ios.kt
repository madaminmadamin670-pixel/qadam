package uz.qadam.app

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import uz.qadam.app.data.toBytes
import uz.qadam.app.ui.theme.Fonts

/** The same files as on Android. The Xcode project copies them into the app. */
@OptIn(ExperimentalTextApi::class)
fun loadFonts() {
    fun file(name: String): ByteArray {
        val path = checkNotNull(NSBundle.mainBundle.pathForResource(name, "ttf")) { "$name.ttf is not in the app" }
        return NSData.dataWithContentsOfFile(path)!!.toBytes()
    }
    Fonts.painted = FontFamily(
        Font("fira_bold", file("fira_bold"), FontWeight.Bold, FontStyle.Normal),
        Font("fira_extrabold", file("fira_extrabold"), FontWeight.ExtraBold, FontStyle.Normal),
    )
    val onest = file("onest")
    Fonts.plain = FontFamily(
        listOf(400, 500, 600, 700).map { weight ->
            Font("onest$weight", onest, FontWeight(weight), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(weight)))
        },
    )
}
