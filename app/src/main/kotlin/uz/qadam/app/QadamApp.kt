package uz.qadam.app

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import uz.qadam.app.data.FileDrawer
import uz.qadam.app.data.KeystoreSeal
import uz.qadam.app.data.Seal
import uz.qadam.app.data.SealedVault
import uz.qadam.app.data.installName
import uz.qadam.app.data.openDb
import uz.qadam.app.res.Res
import uz.qadam.app.steps.Notes
import uz.qadam.app.steps.StepFeed
import uz.qadam.core.account.Accounts
import uz.qadam.core.account.UrlHttp
import uz.qadam.core.sync.Firestore

open class QadamApp : Application() {
    val graph: AndroidGraph by lazy { build() }

    /** Tests put other parts in here. */
    protected open fun build() = AndroidGraph(this)

    override fun onCreate() {
        super.onCreate()
        loadFonts()
        graph.notes.createChannels()
    }
}

/** The shared parts of the app with those that only Android has. */
class AndroidGraph(
    context: Context,
    seal: Seal = KeystoreSeal(),
    accounts: Accounts? = null,
    cloud: Firestore? = null,
) : Graph(
    setup = Setup(
        version = BuildConfig.VERSION_NAME,
        firebaseKey = BuildConfig.FIREBASE_API_KEY,
        firebaseProject = BuildConfig.FIREBASE_PROJECT_ID,
        supportEmail = BuildConfig.SUPPORT_EMAIL,
        guests = BuildConfig.GUESTS_ALLOWED,
        store = "Google Play",
        storeLink = "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}",
        backup = Res.string.backup_android,
    ),
    device = AndroidDevice(context.applicationContext),
    db = openDb(context.applicationContext),
    vault = SealedVault(context.applicationContext, seal),
    http = { UrlHttp(identity(context)) },
    drawer = { name -> FileDrawer(context.applicationContext, name) },
    install = { installName(context) },
    accounts = accounts,
    cloud = cloud,
) {
    val notes = Notes(context.applicationContext) { settings.now }

    /** The sensor has a thread of its own and waits there until a reading is written down. */
    val feed = StepFeed(
        context.applicationContext,
        lastTotal = { boot -> runBlocking { ledger.lastMark() }?.takeIf { it.boot == boot }?.total ?: 0 },
        onReading = { mark, longestGapMs -> runBlocking { tracker.onReading(mark, longestGapMs) } },
    )

    private companion object {
        /** Lets the API key be restricted to this app in the Google Cloud console. */
        fun identity(context: Context): Map<String, String> {
            @Suppress("DEPRECATION")
            val signature = if (Build.VERSION.SDK_INT >= 28) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners?.firstOrNull()
            } else {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
            } ?: return emptyMap()
            val sha1 = MessageDigest.getInstance("SHA-1").digest(signature.toByteArray()).joinToString("") { "%02X".format(it) }
            return mapOf("X-Android-Package" to context.packageName, "X-Android-Cert" to sha1)
        }
    }
}

val Context.graph: AndroidGraph get() = (applicationContext as QadamApp).graph
