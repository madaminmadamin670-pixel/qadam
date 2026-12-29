package uz.qadam.app.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalFontFamilyResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.qadam.app.art.Card
import uz.qadam.app.art.ShareCard
import uz.qadam.app.res.LocalTexts
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.theme.Look

/** Draws a card and hands it to the other apps, with the address of this one under the message. */
@Composable
fun rememberShare(storeLink: String): (Card, String) -> Unit {
    val host = LocalHost.current
    val shades = Look.shades
    val fonts = LocalFontFamilyResolver.current
    val texts = LocalTexts.current
    val scope = rememberCoroutineScope()
    return { card, message ->
        scope.launch {
            val picture = withContext(Dispatchers.Default) { ShareCard.draw(card, shades, texts, fonts) }
            host.share(picture, if (storeLink.isEmpty()) message else "$message\n$storeLink")
        }
    }
}
