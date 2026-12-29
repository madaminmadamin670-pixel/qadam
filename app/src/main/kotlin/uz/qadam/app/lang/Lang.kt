package uz.qadam.app.lang

import android.app.LocaleManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.text.format.DateFormat
import androidx.core.content.edit
import java.util.Locale
import uz.qadam.app.data.Theme
import uz.qadam.app.data.Units
import uz.qadam.app.res.Texts

private val Lang.locale: Locale get() = Locale.forLanguageTag(tag)

/** What the interface is shown in right now. */
fun Lang.Companion.current(context: Context): Lang = context.resources.configuration.locales[0].let { of(it.language, it.script) }

/**
 * Android 13 and later remember the language per app and redraw everything themselves.
 * Before that the choice is kept here and applied by [adapted]; the caller recreates the activity.
 */
fun Lang.Companion.choose(context: Context, lang: Lang) {
    if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList(lang.locale)
    } else {
        looks(context).edit { putString("lang", lang.tag) }
    }
}

/** Numbers and dates for a place outside the screens. */
fun Words(context: Context, units: Units) = Words(Texts(Lang.current(context)), units, DateFormat.is24HourFormat(context))

object Night {
    /** Android 12 and later remember this per app too. */
    fun choose(context: Context, theme: Theme) {
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
                when (theme) {
                    Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
                    Theme.DARK -> UiModeManager.MODE_NIGHT_YES
                },
            )
        } else {
            looks(context).edit { putString("theme", theme.name) }
        }
    }
}

private fun looks(context: Context) = context.getSharedPreferences("looks", Context.MODE_PRIVATE)

/** The context with the chosen language and theme, for Android versions that do not do this on their own. */
fun Context.adapted(): Context {
    val lang = if (Build.VERSION.SDK_INT < 33) looks(this).getString("lang", null) else null
    val theme = if (Build.VERSION.SDK_INT < 31) looks(this).getString("theme", null) else null
    if (lang == null && (theme == null || theme == Theme.SYSTEM.name)) return this
    val config = Configuration(resources.configuration)
    if (lang != null) config.setLocales(LocaleList(Locale.forLanguageTag(lang)))
    val night = when (theme) {
        Theme.DARK.name -> Configuration.UI_MODE_NIGHT_YES
        Theme.LIGHT.name -> Configuration.UI_MODE_NIGHT_NO
        else -> config.uiMode and Configuration.UI_MODE_NIGHT_MASK
    }
    config.uiMode = config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or night
    return createConfigurationContext(config)
}
