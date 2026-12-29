package uz.qadam.app.steps

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import uz.qadam.app.graph
import uz.qadam.app.widget.StepWidget

/** Keeps counting while the app is closed and shows the steps in the notification shade. */
class StepService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** While the screen is off nobody looks, so nothing is redrawn. */
    private val wake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON) graph.feed.flush()
            scope.launch { publish() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        graph.notes.createChannels()
        ContextCompat.registerReceiver(
            this, wake,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            graph.tracker.changes.conflate().collect {
                publish()
                delay(REDRAW_MS)
            }
        }
        scope.launch { graph.walks.live.collectLatest { publish() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
            ServiceCompat.startForeground(this, Notes.STEPS_ID, graph.notes.steps(graph.tracker.lastSeen(), graph.walks.live.value), type)
        } catch (e: RuntimeException) {
            // The permission was taken away or the system does not allow a start right now.
            Log.w(TAG, "startForeground", e)
            stopSelf()
            return START_NOT_STICKY
        }
        graph.feed.setBackground(true)
        scope.launch { publish() }
        return START_STICKY
    }

    override fun onDestroy() {
        graph.feed.setBackground(false)
        unregisterReceiver(wake)
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun publish() {
        if (!getSystemService(PowerManager::class.java).isInteractive) return
        val day = graph.tracker.today() ?: return
        graph.notes.showSteps(day, graph.walks.live.value)
        StepWidget.refresh(this)
    }

    companion object {
        private const val TAG = "StepService"
        private const val REDRAW_MS = 1_500L

        /** Starts counting if it is wanted, allowed and possible. Safe to call at any time. */
        fun start(context: Context) {
            val graph = context.graph
            val prefs = graph.settings.now
            if (prefs.owner == null || !prefs.counting || !StepFeed.allowed(context)) return
            if (graph.feed.source == StepFeed.Source.NONE) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, StepService::class.java))
            } catch (e: IllegalStateException) {
                // Android 12 and later refuse this in the background; the next opening of the app does it.
                Log.w(TAG, "startForegroundService", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, StepService::class.java))
        }
    }
}
