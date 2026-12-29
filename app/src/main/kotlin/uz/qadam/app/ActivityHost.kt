package uz.qadam.app

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.qadam.app.account.GoogleLogin
import uz.qadam.app.data.Theme
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.Night
import uz.qadam.app.lang.choose
import uz.qadam.app.steps.StepFeed
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.Host
import uz.qadam.app.widget.StepWidget

/** What the screens need from the activity. Made together with it, so that answers find their way after a turn of the phone. */
class ActivityHost(private val activity: ComponentActivity, private val model: () -> AppModel) : Host {
    private var askedAt = 0L
    private val permissions = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answered() }
    private val place = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(::write) }

    override fun askToCount() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        askedAt = SystemClock.elapsedRealtime()
        if (wanted.isEmpty()) model().permissionAnswered() else permissions.launch(wanted.toTypedArray())
    }

    /** Once the system stops showing its dialog, the app's settings are opened instead. */
    private fun answered() {
        model().permissionAnswered()
        // An answer that comes at once was given by the system and not by a person.
        val silent = SystemClock.elapsedRealtime() - askedAt < 400
        val mayAskAgain = Build.VERSION.SDK_INT < 29 ||
            activity.shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)
        if (silent && !StepFeed.allowed(activity) && !mayAskAgain) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
        }
    }

    override fun share(picture: ImageBitmap, message: String) {
        activity.lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) {
                val file = File(File(activity.cacheDir, "shared").apply { mkdirs() }, "qadam.png")
                file.outputStream().use { picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
                FileProvider.getUriForFile(activity, "${activity.packageName}.files", file)
            }
            val send = Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, message)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            activity.startActivity(Intent.createChooser(send, null))
        }
    }

    override fun exportDays() = try {
        place.launch("qadam.csv")
    } catch (e: ActivityNotFoundException) {
        say(R.string.not_exported)
    }

    private fun write(to: Uri) {
        activity.lifecycleScope.launch {
            val done = withContext(Dispatchers.IO) {
                try {
                    val table = model().table()
                    activity.contentResolver.openOutputStream(to)!!.bufferedWriter().use { it.write(table) }
                    true
                } catch (e: IOException) {
                    false
                }
            }
            say(if (done) R.string.exported else R.string.not_exported)
        }
    }

    override fun writeTo(email: String) = open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email, null)))

    /** Android 13 and later restart the screen on their own; before that it has to be asked. */
    override fun choose(lang: Lang) {
        Lang.choose(activity, lang)
        if (Build.VERSION.SDK_INT < 33) activity.recreate()
    }

    /** Android 12 and later repaint the app on their own. */
    override fun choose(theme: Theme) {
        Night.choose(activity, theme)
        if (Build.VERSION.SDK_INT < 31) activity.recreate()
    }

    override fun statusBar(light: Boolean) {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).isAppearanceLightStatusBars = !light
    }

    override val freeBattery: (() -> Unit)?
        get() {
            if (activity.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(activity.packageName)) return null
            return { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }

    override val pinWidget: (() -> Unit)?
        get() {
            val widgets = AppWidgetManager.getInstance(activity)?.takeIf { it.isRequestPinAppWidgetSupported } ?: return null
            return { widgets.requestPinAppWidget(ComponentName(activity, StepWidget::class.java), null, null) }
        }

    override val google: (suspend () -> String?)?
        get() = if (GoogleLogin.offered) suspend { GoogleLogin.ask(activity) } else null

    private fun open(intent: Intent) = try {
        activity.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        say(R.string.cannot_open)
    }

    private fun say(text: Int) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
