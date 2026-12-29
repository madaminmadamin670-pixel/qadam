package uz.qadam.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.experimental.ExperimentalNativeApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController
import uz.qadam.app.data.DefaultsDrawer
import uz.qadam.app.data.Keychain
import uz.qadam.app.data.installName
import uz.qadam.app.data.openDb
import uz.qadam.app.res.Res
import uz.qadam.app.steps.Recall
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.Place
import uz.qadam.app.ui.Root
import uz.qadam.app.ui.theme.QadamTheme
import uz.qadam.core.account.SessionHttp

/** The shared parts of the app with those that only an iPhone has. */
class IosGraph(device: IosDevice) : Graph(
    setup = Setup(
        version = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "",
        firebaseKey = Config.FIREBASE_KEY,
        firebaseProject = Config.FIREBASE_PROJECT,
        supportEmail = Config.SUPPORT_EMAIL,
        guests = Config.GUESTS.toBoolean(),
        store = "App Store",
        storeLink = if (Config.APP_STORE_ID.isEmpty()) "" else "https://apps.apple.com/app/id${Config.APP_STORE_ID}",
        backup = Res.string.backup_iphone,
    ),
    device = device,
    db = openDb(),
    vault = Keychain("uz.qadam.app", DefaultsDrawer("vault")),
    // Lets the API key be restricted to this app in the Google Cloud console.
    http = { SessionHttp(mapOf("X-Ios-Bundle-Identifier" to (NSBundle.mainBundle.bundleIdentifier ?: ""))) },
    drawer = ::DefaultsDrawer,
    install = ::installName,
) {
    val phone = device
    val recall = Recall(settings, people, ledger, walks, tracker, DefaultsDrawer("steps"), ::installName, ask = device.pedometer::ask)
}

/** All that the Xcode project knows of the app. */
@OptIn(ExperimentalNativeApi::class)
object PhoneApp {
    private lateinit var device: IosDevice
    private lateinit var model: AppModel
    private lateinit var host: ScreenHost

    /** Called once, before the app has finished launching. */
    fun start(reloadWidget: () -> Unit) {
        loadFonts()
        device = IosDevice(reloadWidget)
        device.graph = IosGraph(device)
        device.begin()
        model = AppModel(device.graph)
        host = ScreenHost(device, model)
        device.notes.listen(model::open)
        if (Platform.isDebugBinary) NSUserDefaults.standardUserDefaults.stringForKey("demo")?.let(::show)
    }

    /** For pictures from a simulator: "simctl launch booted uz.qadam.app -demo stats" opens the statistics of somebody who walks a lot. */
    private fun show(place: String) {
        device.demo = true
        device.graph.scope.launch {
            Demo.moveIn(device.graph)
            withContext(Dispatchers.Main) { Place.entries.firstOrNull { it.name.equals(place, ignoreCase = true) }?.let(model::go) ?: model.startWalk() }
        }
    }

    /** Whether the writing in the status bar has to be white. [screens] tells when this changes. */
    val lightStatusBar: Boolean get() = host.lightStatusBar

    fun screens(onStatusBar: () -> Unit): UIViewController = ComposeUIViewController {
        val prefs by model.prefs.collectAsStateWithLifecycle()
        val lang by device.language.collectAsStateWithLifecycle()
        CompositionLocalProvider(LocalHost provides host) {
            QadamTheme(lang, prefs.units, device.hours24) { Root(model) }
        }
    }.also {
        host.controller = it
        host.onStatusBar = onStatusBar
    }

    /** [action] comes from a quick action, or is empty when the widget was touched. */
    fun open(action: String?) = model.open(action)

    fun onVisible() = model.onVisible()
    fun onHidden() = model.onHidden()
}
