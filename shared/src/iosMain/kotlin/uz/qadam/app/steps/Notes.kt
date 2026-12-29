package uz.qadam.app.steps

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.number
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import uz.qadam.app.Action
import uz.qadam.app.lang.Words
import uz.qadam.app.res.Res
import uz.qadam.core.Award
import uz.qadam.core.DayTotal
import uz.qadam.core.time.nowMs
import uz.qadam.core.time.plusDays
import uz.qadam.core.time.wallClock

/** Everything the app puts on the locked screen. */
class Notes(private val words: () -> Words) {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    /** The center holds on to its delegate only weakly. */
    private var taps: NSObject? = null

    /** [onTap] gets the place a notification leads to. */
    fun listen(onTap: (String?) -> Unit) {
        val taps = object : NSObject(), UNUserNotificationCenterDelegateProtocol {
            override fun userNotificationCenter(
                center: UNUserNotificationCenter,
                didReceiveNotificationResponse: UNNotificationResponse,
                withCompletionHandler: () -> Unit,
            ) {
                onTap(didReceiveNotificationResponse.notification.request.content.userInfo[PLACE] as? String)
                withCompletionHandler()
            }

            override fun userNotificationCenter(
                center: UNUserNotificationCenter,
                willPresentNotification: UNNotification,
                withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
            ) = withCompletionHandler(UNNotificationPresentationOptionBanner)
        }
        this.taps = taps
        center.delegate = taps
    }

    suspend fun askPermission(): Boolean = suspendCancellableCoroutine { waiting ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { yes, _ -> waiting.resume(yes) }
    }

    fun goalReached(steps: Int) {
        val words = words()
        show("goal", words.texts.string(Res.string.finish_title), words.texts.string(Res.string.finish_text, words.count(steps)))
    }

    fun awards(awards: Collection<Award>) {
        if (awards.isEmpty()) return
        val words = words()
        show("awards", words.texts.plural(Res.plurals.new_tiles, awards.size, awards.size), awards.joinToString { awardName(words, it) }, Action.AWARDS)
    }

    /**
     * The system shows a reminder without waking the app, so nobody knows by then how many steps are left. They are set
     * for two weeks ahead, and today's is taken back as soon as the goal is reached.
     */
    fun planReminders(minute: Int?, today: DayTotal?) {
        center.removePendingNotificationRequestsWithIdentifiers((0 until DAYS_AHEAD).map(::reminder))
        if (minute == null) return
        val now = wallClock(nowMs())
        val texts = words().texts
        for (ahead in 0 until DAYS_AHEAD) {
            val at = now.date.plusDays(ahead.toLong()).atTime(LocalTime(minute / 60, minute % 60))
            if (at <= now || ahead == 0 && today?.reached == true) continue
            show(reminder(ahead), texts.string(Res.string.remind_title), texts.string(Res.string.remind_look), at = at)
        }
    }

    private fun reminder(ahead: Int) = "remind-$ahead"

    private fun show(id: String, title: String, text: String, place: String? = null, at: LocalDateTime? = null) {
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(text)
            setSound(UNNotificationSound.defaultSound)
            if (place != null) setUserInfo(mapOf(PLACE to place))
        }
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, at?.let(::trigger)), null)
    }

    private fun trigger(at: LocalDateTime): UNNotificationTrigger {
        val parts = NSDateComponents().apply {
            year = at.year.toLong()
            month = at.month.number.toLong()
            day = at.day.toLong()
            hour = at.hour.toLong()
            minute = at.minute.toLong()
        }
        return UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(parts, repeats = false)
    }

    private companion object {
        const val DAYS_AHEAD = 14
        const val PLACE = "place"
    }
}
