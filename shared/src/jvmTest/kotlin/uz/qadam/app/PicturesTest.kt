package uz.qadam.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import java.io.File
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import uz.qadam.app.data.LooseDrawer
import uz.qadam.app.data.LooseVault
import uz.qadam.app.data.Theme
import uz.qadam.app.data.Units
import uz.qadam.app.data.looseDb
import uz.qadam.app.lang.Lang
import uz.qadam.app.res.Res
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.Host
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.Place
import uz.qadam.app.ui.Root
import uz.qadam.app.ui.theme.Fonts
import uz.qadam.app.ui.theme.QadamTheme

/** Draws every page at the size of an iPhone, with the same Skia that draws there, into build/pictures. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class, ExperimentalTextApi::class, ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)
class PicturesTest {
    private val main = newSingleThreadContext("main")
    private val zone = TimeZone.getDefault()

    @BeforeTest
    fun start() {
        // Wherever the test runs, it is between five and six in the afternoon.
        val hour = (System.currentTimeMillis() / 3_600_000 % 24).toInt()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%+03d:00".format((17 - hour + 12).mod(24) - 12)))
        Dispatchers.setMain(main)
        fun file(name: String) = File("../app/src/main/res/font/$name.ttf").readBytes()
        Fonts.painted = FontFamily(
            Font("fira_bold", file("fira_bold"), FontWeight.Bold, FontStyle.Normal),
            Font("fira_extrabold", file("fira_extrabold"), FontWeight.ExtraBold, FontStyle.Normal),
        )
        Fonts.plain = FontFamily(
            listOf(400, 500, 600, 700).map { Font("onest$it", file("onest"), FontWeight(it), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(it))) },
        )
    }

    @AfterTest
    fun end() {
        Dispatchers.resetMain()
        main.close()
        TimeZone.setDefault(zone)
    }

    @Test
    fun firstSteps() {
        draw("uz-language", Lang.UZBEK)
        draw("uz-welcome", Lang.UZBEK) { graph, _ -> graph.settings.change { copy(languageChosen = true) } }
        draw("ru-permission", Lang.RUSSIAN) { graph, _ ->
            Demo.moveIn(graph)
            graph.settings.change { copy(permissionAsked = false) }
        }
    }

    @Test
    fun pages() {
        for (place in Place.entries) draw("uz-${place.name.lowercase()}", Lang.UZBEK) { graph, model ->
            Demo.moveIn(graph)
            model.go(place)
        }
        draw("uz-walk", Lang.UZBEK) { graph, model ->
            Demo.moveIn(graph)
            model.startWalk()
        }
    }

    @Test
    fun darkAndLying() {
        draw("ru-dark-today", Lang.RUSSIAN, dark = true) { graph, _ -> Demo.moveIn(graph, steps = 11_240) }
        draw("cyrl-dark-stats", Lang.UZBEK_CYRILLIC, dark = true) { graph, model ->
            Demo.moveIn(graph)
            model.go(Place.STATS)
        }
        draw("en-lying-today", Lang.ENGLISH, width = 874, height = 402) { graph, _ -> Demo.moveIn(graph) }
    }

    private fun draw(
        name: String, lang: Lang, dark: Boolean = false, width: Int = 402, height: Int = 874,
        prepare: suspend (Graph, AppModel) -> Unit = { _, _ -> },
    ) = runBlocking(main) {
        val drawers = HashMap<String, LooseDrawer>()
        val graph = Graph(
            Setup("2.1", store = "App Store", storeLink = "", backup = Res.string.backup_iphone), TestDevice(lang), looseDb(), LooseVault(),
            http = { error("offline") }, drawer = { drawers.getOrPut(it) { LooseDrawer() } }, install = { "test" },
        )
        val model = AppModel(graph)
        prepare(graph, model)
        model.onVisible()
        val owner = Around()
        val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner, LocalViewModelStoreOwner provides owner, LocalHost provides NoHost,
                LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light,
            ) {
                QadamTheme(lang, Units.KM, hours24 = true) { Root(model) }
            }
        }
        // Long enough for the database to answer and for every animation to end.
        var picture = scene.render(0)
        for (frame in 1..90) {
            delay(10)
            picture = scene.render(frame * 40_000_000L)
        }
        val png = picture.encodeToData(EncodedImageFormat.PNG)!!.bytes
        scene.close()
        File("build/pictures").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
        assertTrue(png.size > 20_000, "$name is empty")
    }

    private class Around : LifecycleOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore = ViewModelStore()
    }

    private object NoHost : Host {
        override fun askToCount() = Unit
        override fun share(picture: ImageBitmap, message: String) = Unit
        override fun exportDays() = Unit
        override fun writeTo(email: String) = Unit
        override fun choose(lang: Lang) = Unit
        override fun choose(theme: Theme) = Unit
        override fun statusBar(light: Boolean) = Unit
        override val freeBattery: (() -> Unit)? = null
        override val pinWidget: (() -> Unit)? = null
        override val google: (suspend () -> String?)? = null
    }
}
