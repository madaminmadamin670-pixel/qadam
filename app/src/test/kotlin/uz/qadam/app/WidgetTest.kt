package uz.qadam.app

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.widget.ImageView
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.qadam.app.widget.StepWidget

/** The widget on the home screen. The pictures of "4x2" are also the previews in res/drawable*-xxhdpi. */
@RunWith(RobolectricTestRunner::class)
class WidgetTest {
    private val manager get() = AppWidgetManager.getInstance(app)

    @Before
    fun setUp() = hour(17)

    private fun place(width: Int, height: Int): Int {
        val id = shadowOf(manager).createWidget(StepWidget::class.java, R.layout.widget)
        manager.updateAppWidgetOptions(id, Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(width.toFloat(), height.toFloat())))
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        })
        io { StepWidget.refresh(app) }
        return id
    }

    private fun words(id: Int) = shadowOf(manager).getViewFor(id).findViewById<View>(R.id.picture).contentDescription.toString()

    private fun shoot(id: Int, name: String, width: Int, height: Int) {
        val density = app.resources.displayMetrics.density
        val (w, h) = (width * density).roundToInt() to (height * density).roundToInt()
        val view = shadowOf(manager).getViewFor(id)
        view.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        File(System.getProperty("screens")!!, "widget/$name.png").apply { parentFile!!.mkdirs() }.outputStream()
            .use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "+xxhdpi")
    fun `shows the steps of today in every size and language`() {
        moveIn()
        live(30)
        walkToday(6240)
        for ((name, width, height) in listOf(Triple("2x2", 160, 170), Triple("4x1", 340, 110), Triple("5x4", 400, 380))) {
            shoot(place(width, height), name, width, height)
        }
        val said = mapOf(
            "en" to "6,240 steps, of 8,000 steps",
            "ru" to "6 240 шагов, из 8 000 шагов",
            "b+uz+Cyrl" to "6 240 қадам, 8 000 қадамдан",
            "uz" to "6 240 qadam, 8 000 qadamdan",
        )
        for ((language, words) in said) {
            RuntimeEnvironment.setQualifiers("+$language")
            val id = place(340, 170)
            assertEquals(words, words(id).replace('\u00A0', ' '))
            shoot(id, "4x2-$language", 340, 170)
        }
    }

    @Test
    fun `follows the counter`() {
        moveIn()
        walkToday(6240)
        val id = place(340, 170)
        assertTrue("6\u00A0240" in words(id))
        walkToday(7000)
        io { StepWidget.refresh(app) }
        assertTrue("7\u00A0000" in words(id))
    }

    @Test
    fun `asks to open the app when nobody has signed in`() {
        val id = place(340, 170)
        assertEquals(app.text(R.string.widget_closed), words(id))
        shoot(id, "closed", 340, 170)
    }

    @Test
    @Config(sdk = [28])
    fun `works on old phones, upright and lying`() {
        moveIn()
        walkToday(6240)
        val id = place(300, 150)
        assertTrue("6\u00A0240" in words(id))
        shoot(id, "old", 300, 150)
        RuntimeEnvironment.setQualifiers("+land")
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, app.resources.configuration.orientation)
        io { StepWidget.refresh(app) }
        assertTrue(shadowOf(manager).getViewFor(id).findViewById<ImageView>(R.id.picture).drawable != null)
    }
}
