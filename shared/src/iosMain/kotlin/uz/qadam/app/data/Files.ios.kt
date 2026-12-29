package uz.qadam.app.data

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.writeToURL
import platform.posix.memcpy

/** Named values in the user defaults. Each is kept as a text that begins with its kind, so that it comes back as what it was. */
class DefaultsDrawer(private val name: String) : Drawer {
    private val file = NSUserDefaults.standardUserDefaults

    override fun get(key: String): Any? {
        val text = file.stringForKey("$name.$key") ?: return null
        val rest = text.drop(1)
        return when (text.first()) {
            'b' -> rest.toBoolean()
            'i' -> rest.toInt()
            'l' -> rest.toLong()
            else -> rest
        }
    }

    override fun put(values: Map<String, Any?>) {
        for ((key, value) in values) {
            val kind = when (value) {
                null -> null
                is Boolean -> "b"
                is Int -> "i"
                is Long -> "l"
                is String -> "s"
                else -> throw IllegalArgumentException("$key is a ${value::class}")
            }
            if (kind == null) file.removeObjectForKey("$name.$key") else file.setObject(kind + value, "$name.$key")
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private val support: NSURL
    get() = NSFileManager.defaultManager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)!!

fun openDb(): QadamDb = Room.databaseBuilder<QadamDb>(support.URLByAppendingPathComponent(QadamDb.FILE)!!.path!!)
    .setDriver(BundledSQLiteDriver())
    .setQueryCoroutineContext(Dispatchers.IO)
    .build()

/** Kept out of backups, so another phone makes a name of its own. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
fun installName(): String {
    val file = support.URLByAppendingPathComponent("install")!!
    NSData.create(contentsOfURL = file)?.text()?.let { return it }
    val name = NSUUID().UUIDString
    name.data().writeToURL(file, atomically = true)
    file.setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    return name
}

@OptIn(BetaInteropApi::class)
fun String.data(): NSData = NSString.create(string = this).dataUsingEncoding(NSUTF8StringEncoding)!!

@OptIn(BetaInteropApi::class)
fun NSData.text(): String? = NSString.create(data = this, encoding = NSUTF8StringEncoding)?.toString()

@OptIn(ExperimentalForeignApi::class)
fun NSData.toBytes(): ByteArray = ByteArray(length.toInt()).also { all ->
    if (all.isNotEmpty()) all.usePinned { memcpy(it.addressOf(0), bytes, length) }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
fun ByteArray.data(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
