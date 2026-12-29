package uz.qadam.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIImage
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import uz.qadam.app.data.Theme
import uz.qadam.app.data.data
import uz.qadam.app.lang.Lang
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.Host

/** What the screens need from the view controller around them. */
class ScreenHost(private val device: IosDevice, private val model: AppModel) : Host {
    var controller: UIViewController? = null
        set(value) {
            field = value
            choose(model.prefs.value.theme)
        }

    private val scope = MainScope()
    var onStatusBar: () -> Unit = {}
    var lightStatusBar = true
        private set

    /** The system asks only once in a lifetime. After a no, only its settings can change the answer. */
    override fun askToCount() {
        val chip = device.pedometer
        if (chip.works && !chip.allowed && !chip.unasked) return open(UIApplicationOpenSettingsURLString)
        scope.launch {
            if (chip.works && chip.unasked) chip.request()
            device.notes.askPermission()
            model.permissionAnswered()
            device.planReminders()
        }
    }

    override fun share(picture: ImageBitmap, message: String) {
        val png = Image.makeFromBitmap(picture.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
        offer(listOf(UIImage(data = png.data()), message))
    }

    override fun exportDays() {
        scope.launch {
            val file = NSURL.fileURLWithPath(NSTemporaryDirectory() + "qadam.csv")
            withContext(Dispatchers.IO) { model.table().data().writeToURL(file, atomically = true) }
            offer(listOf(file))
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun offer(things: List<Any>) {
        val screen = controller ?: return
        val sheet = UIActivityViewController(things, null)
        // An iPad shows it as a bubble that has to point somewhere.
        sheet.popoverPresentationController?.let { bubble ->
            bubble.sourceView = screen.view
            bubble.sourceRect = screen.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 1.0, 1.0) }
        }
        (screen.presentedViewController ?: screen).presentViewController(sheet, animated = true, completion = null)
    }

    override fun writeTo(email: String) = open("mailto:$email")

    override fun choose(lang: Lang) {
        device.choose(lang)
        model.languageChanged()
    }

    override fun choose(theme: Theme) {
        controller?.overrideUserInterfaceStyle = when (theme) {
            Theme.SYSTEM -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            Theme.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            Theme.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
        }
    }

    override fun statusBar(light: Boolean) {
        if (lightStatusBar == light) return
        lightStatusBar = light
        onStatusBar()
    }

    /** The system never stops the chip, a widget is placed by hand, and signing in with Google would call for Apple's own as well. */
    override val freeBattery: (() -> Unit)? get() = null
    override val pinWidget: (() -> Unit)? get() = null
    override val google: (suspend () -> String?)? get() = null

    private fun open(address: String) {
        NSURL.URLWithString(address)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }
}
