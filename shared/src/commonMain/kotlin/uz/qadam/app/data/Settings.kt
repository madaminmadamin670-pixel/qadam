package uz.qadam.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.qadam.core.hold
import uz.qadam.core.newLock

enum class Theme { SYSTEM, LIGHT, DARK }

enum class Units { KM, MILES }

/** What belongs to the phone rather than to the person. */
data class Prefs(
    val languageChosen: Boolean = false,
    val permissionAsked: Boolean = false,
    /** Whose steps are being counted: an account id, [GUEST], or null while nobody is signed in. */
    val owner: String? = null,
    val counting: Boolean = true,
    val theme: Theme = Theme.SYSTEM,
    val units: Units = Units.KM,
    /** Minute of the day for the evening reminder, or null when it is off. */
    val remindAt: Int? = 19 * 60,
    val moveReminder: Boolean = false,
    val syncedAt: Long = 0,
    /** False between signing in and the first full download. */
    val restored: Boolean = true,
) {
    companion object {
        const val GUEST = "guest"
    }
}

/** A few named values that outlive the app: true or false, whole numbers and texts. */
interface Drawer {
    operator fun get(key: String): Any?

    /** Writes all of them at once. Null takes a value out. */
    fun put(values: Map<String, Any?>)
}

class Settings(private val drawer: Drawer) {
    private val turn = newLock()
    private val state = MutableStateFlow(read())
    val prefs: StateFlow<Prefs> = state.asStateFlow()
    val now: Prefs get() = state.value

    fun change(edit: Prefs.() -> Prefs): Unit = turn.hold {
        val next = state.value.edit()
        if (next == state.value) return@hold
        drawer.put(
            mapOf(
                "languageChosen" to next.languageChosen,
                "permissionAsked" to next.permissionAsked,
                "owner" to next.owner,
                "counting" to next.counting,
                "theme" to next.theme.name,
                "units" to next.units.name,
                "remindAt" to (next.remindAt ?: -1),
                "moveReminder" to next.moveReminder,
                "syncedAt" to next.syncedAt,
                "restored" to next.restored,
            ),
        )
        state.value = next
    }

    private fun read(): Prefs {
        val start = Prefs()
        fun yes(key: String, otherwise: Boolean) = drawer[key] as? Boolean ?: otherwise
        return Prefs(
            languageChosen = yes("languageChosen", start.languageChosen),
            permissionAsked = yes("permissionAsked", start.permissionAsked),
            owner = drawer["owner"] as? String,
            counting = yes("counting", start.counting),
            theme = Theme.entries.firstOrNull { it.name == drawer["theme"] } ?: start.theme,
            units = Units.entries.firstOrNull { it.name == drawer["units"] } ?: start.units,
            remindAt = (drawer["remindAt"] as? Int ?: start.remindAt)?.takeIf { it >= 0 },
            moveReminder = yes("moveReminder", start.moveReminder),
            syncedAt = drawer["syncedAt"] as? Long ?: start.syncedAt,
            restored = yes("restored", start.restored),
        )
    }
}
