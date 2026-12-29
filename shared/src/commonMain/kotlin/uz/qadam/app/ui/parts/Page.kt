package uz.qadam.app.ui.parts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.qadam.app.Setup
import uz.qadam.app.res.LocalTexts
import uz.qadam.app.res.Res
import uz.qadam.app.res.Texts
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.LightPage
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

/** Long texts that come with the app. */
enum class Page(val title: Int) { PRIVACY(Res.string.privacy_policy), LICENCES(Res.string.licences) }

private fun Texts.of(page: Page, setup: Setup): String = when (page) {
    Page.PRIVACY -> raw(if (setup.online) Res.raw.privacy_cloud else Res.raw.privacy_phone)
        .replace("{contact}", setup.supportEmail.ifEmpty { string(Res.string.contact_on_store, setup.store) })
        .replace("{store}", setup.store)
        .replace("{backup}", string(setup.backup))
    Page.LICENCES -> raw(Res.raw.licences)
}

/** Paragraphs are divided by empty lines; one that starts with "# " is a heading. */
@Composable
fun PageScreen(page: Page, setup: Setup, onBack: () -> Unit) {
    val texts = LocalTexts.current
    val paragraphs = remember(page, texts) { texts.of(page, setup).split("\n\n") }
    LightPage {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            BackBar(stringResource(page.title), onBack)
            SelectionContainer(Modifier.widthIn(max = 680.dp)) {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    items(paragraphs) { paragraph ->
                        if (paragraph.startsWith("# ")) {
                            SectionTitle(paragraph.removePrefix("# "), Modifier.padding(top = 22.dp, bottom = 6.dp))
                        } else {
                            Text(paragraph, Modifier.padding(vertical = 5.dp), style = Type.body, color = Look.shades.ink)
                        }
                    }
                    item { Gap(24.dp); Column(Modifier.navigationBarsPadding()) {} }
                }
            }
        }
    }
}
