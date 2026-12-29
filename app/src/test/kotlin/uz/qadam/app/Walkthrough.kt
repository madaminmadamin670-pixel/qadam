package uz.qadam.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.WindowManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.core.app.ActivityScenario
import java.io.File
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import org.junit.Before
import org.junit.Rule
import org.robolectric.Shadows.shadowOf
import uz.qadam.core.time.now

/** Uses the app like a person does: looks for words on the screen, taps them, scrolls, takes pictures. */
abstract class Walkthrough {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Before
    fun setUp() = hour(17)

    protected lateinit var screen: ActivityScenario<MainActivity>

    protected fun open() {
        screen = ActivityScenario.launch(MainActivity::class.java)
    }

    /** The back gesture. */
    protected fun back() {
        screen.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    protected fun waitFor(id: Int, vararg args: Any) = waitFor(app.text(id, *args))

    protected fun waitFor(text: String) =
        compose.waitUntil("no \"$text\"", 10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    protected fun waitUntil(what: String, condition: () -> Boolean) = compose.waitUntil("not yet: $what", 10_000) {
        compose.waitForIdle()
        condition()
    }

    protected fun tap(id: Int, scroll: Boolean = false) = tap(app.text(id), scroll)

    /** Presses buttons without touching the glass, for touches leave marks that never fade on a computer. */
    protected open val quiet = false

    /** The last one wins: a dialog lies above the page it was opened from. */
    protected fun tap(text: String, scroll: Boolean = false) {
        val button = compose.onAllNodes(hasClickAction() and (hasText(text) or hasContentDescription(text))).onLast()
        if (scroll) button.performScrollTo()
        if (quiet) button.performSemanticsAction(SemanticsActions.OnClick) else button.performClick()
        compose.waitForIdle()
    }

    /** The first button whose name has [part] in it. */
    protected fun tapPart(part: String) {
        compose.onAllNodes(hasClickAction() and (hasText(part, substring = true) or hasContentDescription(part, substring = true))).onFirst().performClick()
        compose.waitForIdle()
    }

    protected fun type(id: Int, text: String) = compose.onNodeWithContentDescription(app.text(id)).performTextInput(text)

    /** Pulls the sheet away. */
    protected fun dismiss() {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).onLast().performSemanticsAction(SemanticsActions.Dismiss)
        compose.waitForIdle()
    }

    private fun scroller() =
        compose.onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onFirst()

    protected fun down(times: Int = 1) = repeat(times) {
        scroller().performTouchInput { swipeUp() }
        compose.waitForIdle()
    }

    protected fun up(times: Int = 1) = repeat(times) {
        scroller().performTouchInput { swipeDown() }
        compose.waitForIdle()
    }

    /** Everything that is on the glass now, dialogs included. */
    protected fun shoot(name: String) {
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val views = compose.onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view }
        val whole = Bitmap.createBitmap(views[0].rootView.width, views[0].rootView.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(whole)
        for (view in views) {
            val dialog = generateSequence(view.parent) { it.parent }.filterIsInstance<DialogWindowProvider>().firstOrNull()
            val window = dialog?.window ?: view.context.activity().window
            val decor = window.decorView
            val layer = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, layer, {}, Handler(Looper.getMainLooper()))
            shadowOf(Looper.getMainLooper()).idle()
            if (dialog != null && window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                canvas.drawColor(Color.argb((window.attributes.dimAmount * 255).toInt(), 0, 0, 0))
            }
            canvas.drawBitmap(layer, (whole.width - layer.width) / 2f, (whole.height - layer.height) / 2f, null)
        }
        val file = File(System.getProperty("screens")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { whole.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun Context.activity() = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.firstNotNullOf { it as? Activity }

    /** No text may be cut off, whatever the language, the size of the screen and of the letters. */
    protected fun nothingCutOff(where: String) {
        compose.waitForIdle()
        val cut = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { node ->
            val results = ArrayList<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            results.firstOrNull(::cutOff)?.let { "${it.layoutInput.text.text} ${it.size} of ${it.multiParagraph.width}x${it.multiParagraph.height}" }
        }
        assertEquals(emptyList(), cut, "cut off on $where")
    }

    /** A pixel is allowed for rounding. A word that is broken in two counts as cut off. */
    private fun cutOff(text: TextLayoutResult) = (0 until text.lineCount).any {
        text.isLineEllipsized(it) || text.getLineRight(it) - text.getLineLeft(it) > text.size.width + 1 ||
            it < text.lineCount - 1 && text.layoutInput.text[text.getLineEnd(it) - 1].isLetterOrDigit()
    } || text.multiParagraph.height > text.size.height + 1 || text.multiParagraph.didExceedMaxLines

    /** Two and a half months of a person who walks most days. */
    protected fun history(steps: Int = 6240, email: String? = "madina@mail.uz") {
        moveIn(email = email)
        live(75)
        walkToday(steps)
        stroll(0, 8, 24, 2612)
        stroll(1, 18, 41, 4380)
        stroll(3, 19, 33, 3490)
        val owner = app.graph.settings.now.owner!!
        io { app.graph.ledger.giveAwards(owner, app.graph.people.bodyNow(owner), LocalDate.now()) }
        app.graph.let { graph -> io { graph.ledger.markAwardsSeen(owner) } }
    }
}
