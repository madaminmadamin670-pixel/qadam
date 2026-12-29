package uz.qadam.app

import uz.qadam.app.data.Ledger
import uz.qadam.app.lang.Lang
import uz.qadam.core.Award

/** What this copy of the app was built with, most of it from gradle.properties. */
class Setup(
    val version: String,
    val firebaseKey: String = "",
    val firebaseProject: String = "",
    val supportEmail: String = "",
    val guests: Boolean = true,
    /** "Google Play" or "App Store". */
    val store: String,
    /** The app's page there, or empty while it has none. */
    val storeLink: String,
    /** The text that says where the phone keeps its backups. */
    val backup: Int,
) {
    val online: Boolean get() = firebaseKey.isNotEmpty() && firebaseProject.isNotEmpty()
}

/** Where a notification, a shortcut or the widget leads. */
object Action {
    const val WALK = "uz.qadam.app.WALK"
    const val AWARDS = "uz.qadam.app.AWARDS"
}

/** The phone apart from any screen: its step sensor, notifications, widget and work in the background. */
interface Device {
    /** What the interface is shown in right now. */
    val lang: Lang

    val hours24: Boolean

    /** False when there is nothing in the phone to count steps with. */
    val feelsSteps: Boolean

    /** True when the system lets nobody count steps without asking the person. */
    val asksForSteps: Boolean
    val asksForNotes: Boolean

    /** True when the system's question has to follow the explanation at once. The App Store insists on it. */
    val asksAtOnce: Boolean

    /** True when the app can look at the steps at the moment of a reminder, and not only beforehand. */
    val remindsAwake: Boolean

    fun mayCount(): Boolean

    /** Starts counting if it is wanted, allowed and possible. Safe to call at any time. */
    fun startCounting()
    fun stopCounting()

    /** An open screen wants every step at once. */
    fun setLive(on: Boolean)

    /** Brings in the steps that were taken while the app was closed, if they do not come by themselves. */
    suspend fun catchUp()

    fun planReminders()
    fun cheerGoal(steps: Int)
    fun cheerAwards(new: Set<Award>)
    fun redrawWidget()

    /** Copies to the cloud: regularly while somebody is signed in, and soon after a change. */
    fun startCopying()
    fun copySoon()
    fun stopCopying()

    fun languageChanged()

    /** Moves the days that an older version of the app has left on this phone. */
    suspend fun bringOldDays(owner: String, ledger: Ledger)

    /** For the developer's eyes. */
    fun report(what: String, problem: Throwable)
}
