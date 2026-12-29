package uz.qadam.app.steps

import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreMotion.CMAuthorizationStatusAuthorized
import platform.CoreMotion.CMAuthorizationStatusNotDetermined
import platform.CoreMotion.CMPedometer
import platform.CoreMotion.CMPedometerData
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970
import uz.qadam.core.time.nowMs

/** The motion chip of the iPhone, which counts all the time and remembers the last seven days. */
class Pedometer {
    private val chip = CMPedometer()

    val works: Boolean get() = CMPedometer.isStepCountingAvailable()
    val allowed: Boolean get() = CMPedometer.authorizationStatus() == CMAuthorizationStatusAuthorized
    val unasked: Boolean get() = CMPedometer.authorizationStatus() == CMAuthorizationStatusNotDetermined

    /** The system shows its question at the first look into the memory. */
    suspend fun request() {
        look(nowMs() - 60_000, nowMs())
        // In case the look fails before the person has answered.
        withTimeoutOrNull(ANSWER_MS) { while (unasked) delay(200) }
    }

    suspend fun ask(from: Long, to: Long): Walked? = if (allowed) look(from, to) else null

    /** Reports everything since [from], at once and after every few steps, until [stop]. */
    fun listen(from: Long, onSteps: (Walked) -> Unit) {
        chip.stopPedometerUpdates()
        chip.startPedometerUpdatesFromDate(date(from)) { data, _ -> data?.let { onSteps(walked(it)) } }
    }

    fun stop() = chip.stopPedometerUpdates()

    private suspend fun look(from: Long, to: Long): Walked? = suspendCancellableCoroutine { waiting ->
        chip.queryPedometerDataFromDate(date(from), toDate = date(to)) { data, _ -> waiting.resume(data?.let(::walked)) }
    }

    private fun walked(data: CMPedometerData): Walked {
        val steps = data.numberOfSteps.intValue
        val metres = data.distance?.doubleValue
        val secondsPerMetre = data.averageActivePace?.doubleValue
        val activeMs = if (metres != null && secondsPerMetre != null) (metres * secondsPerMetre * 1000).toLong() else steps * USUAL_MS
        return Walked(steps, activeMs.coerceIn(steps * SHORTEST_MS, steps * LONGEST_MS))
    }

    private fun date(ms: Long) = NSDate.dateWithTimeIntervalSince1970(ms / 1000.0)

    private companion object {
        const val ANSWER_MS = 120_000L
        const val USUAL_MS = 600L
        const val SHORTEST_MS = 250L
        const val LONGEST_MS = 1500L
    }
}
