package uz.qadam.app.steps

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import uz.qadam.core.Mark
import uz.qadam.core.StepDetector
import uz.qadam.core.StepMath

/**
 * The only listener to the step hardware in the app. The service needs readings now and then, an open
 * screen needs them at once; both ask here, and the sensor is registered once at the faster of the two.
 *
 * Phones differ in what they have:
 *  - a step counter chip gives a running total and costs next to nothing;
 *  - a step detector reports single steps;
 *  - otherwise steps are found in the accelerometer signal, which keeps the processor awake.
 */
class StepFeed(
    private val context: Context,
    /** Total of the last saved reading of this boot; continues the count for phones without a counter. */
    private val lastTotal: (boot: Int) -> Long,
    /** Called on the sensor thread. The second argument is null for the first reading after a pause. */
    private val onReading: (Mark, Long?) -> Unit,
) : SensorEventListener {
    enum class Source { COUNTER, DETECTOR, ACCELEROMETER, NONE }

    private val manager = context.getSystemService(SensorManager::class.java)
    private val thread = HandlerThread("steps").apply { start() }
    private val handler = Handler(thread.looper)
    private val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    private val awake by lazy {
        context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qadam:steps")
    }

    // Everything below is touched on the sensor thread only.
    private var background = false
    private var live = false
    private var registered = false
    private var first = true
    private var detector = StepDetector()
    private var total = -1L
    private var steppedAtNs = 0L
    private var reportedTotal = -1L
    private var reportedAtNs = 0L

    /** Single steps are reported together; the last ones of a walk must not wait for the next walk. */
    private val report = Runnable {
        if (total == reportedTotal) return@Runnable
        reportedTotal = total
        reportedAtNs = steppedAtNs
        onReading(mark(steppedAtNs, total), LIVE_MS)
    }

    val source: Source = when {
        manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null -> Source.COUNTER
        manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null -> Source.DETECTOR
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null -> Source.ACCELEROMETER
        else -> Source.NONE
    }

    fun setBackground(on: Boolean) = handler.post { background = on; listen() }

    fun setLive(on: Boolean) {
        handler.post { live = on; listen() }
    }

    /** Asks the hardware to hand over what it has collected. */
    fun flush() = handler.post { if (registered) manager.flush(this) }

    /** Runs [block] between two readings. */
    fun post(block: () -> Unit) = handler.post(block)

    private fun listen() {
        if (registered) {
            manager.unregisterListener(this)
            handler.removeCallbacks(report)
            report.run()
            registered = false
        }
        if (awake.isHeld) awake.release()
        if (!background && !live || !allowed(context)) return

        val sensor = when (source) {
            Source.COUNTER -> manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            Source.DETECTOR -> manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            Source.ACCELEROMETER ->
                manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            Source.NONE -> null
        } ?: return
        first = true
        detector = StepDetector()
        if (source != Source.COUNTER && total < 0) {
            total = lastTotal(boot)
            reportedTotal = total
            onReading(mark(SystemClock.elapsedRealtimeNanos(), total), LIVE_MS)
        }
        val period = if (source == Source.ACCELEROMETER) ACCELEROMETER_US else SensorManager.SENSOR_DELAY_NORMAL
        registered = manager.registerListener(this, sensor, period, if (live) 0 else BATCH_US, handler)
        if (registered && source == Source.ACCELEROMETER && !sensor.isWakeUpSensor) awake.acquire()
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                onReading(mark(event.timestamp, event.values[0].toLong()), if (first) null else LIVE_MS)
                first = false
            }
            Sensor.TYPE_STEP_DETECTOR -> count(1, event.timestamp)
            Sensor.TYPE_ACCELEROMETER ->
                count(detector.onSample(event.timestamp, event.values[0], event.values[1], event.values[2]), event.timestamp)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private fun count(steps: Int, atNs: Long) {
        if (steps == 0) return
        total += steps
        steppedAtNs = atNs
        handler.removeCallbacks(report)
        val pauseMs = if (live) 1_000L else 10_000L
        if (atNs - reportedAtNs >= pauseMs * 1_000_000) report.run() else handler.postDelayed(report, pauseMs)
    }

    /** Sensor time counts from boot. Readings can be up to a batch old, so the wall clock is worked out from it. */
    private fun mark(timestampNs: Long, total: Long): Mark {
        val nowUp = SystemClock.elapsedRealtime()
        // A few phones stamp events with another clock; such a stamp is useless and "now" is close enough.
        val up = (timestampNs / 1_000_000).takeIf { it in nowUp - OLDEST_MS..nowUp } ?: nowUp
        return Mark(total, boot, System.currentTimeMillis() - (nowUp - up), up)
    }

    companion object {
        private const val LIVE_MS = StepMath.LIVE_GAP_MS
        private const val BATCH_US = 15_000_000
        private const val ACCELEROMETER_US = 20_000
        private const val OLDEST_MS = 10 * 60_000L

        fun allowed(context: Context): Boolean = Build.VERSION.SDK_INT < 29 ||
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    }
}
