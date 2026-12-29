package uz.qadam.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import uz.qadam.app.data.Settings
import uz.qadam.app.data.Theme
import uz.qadam.app.lang.Lang

/** The activity or view controller around the screens, and what only it can do for them. */
interface Host {
    /** Asks for the permission to count steps. The model hears the answer. */
    fun askToCount()

    /** Opens the system's sheet with the other apps. */
    fun share(picture: ImageBitmap, message: String)

    /** Lets the person choose a place for the table of all days, writes it there and says how it went. */
    fun exportDays()

    fun writeTo(email: String)
    fun choose(lang: Lang)
    fun choose(theme: Theme)

    /** Clock and battery are drawn light on lapis and dark on the light ground. */
    fun statusBar(light: Boolean)

    /** Settings that keep the system from stopping the app, or null when there is nothing to change. */
    val freeBattery: (() -> Unit)?

    /** Puts the widget on the home screen, or null when only the person can do that. */
    val pinWidget: (() -> Unit)?

    /** Google's own dialog; gives a token, or null when it was closed. Null when this copy of the app has no such sign in. */
    val google: (suspend () -> String?)?
}

val LocalHost = staticCompositionLocalOf<Host> { error("There is no host around the screens") }
