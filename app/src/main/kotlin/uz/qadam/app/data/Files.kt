package uz.qadam.app.data

import android.content.Context
import androidx.core.content.edit
import androidx.room.Room
import java.io.File
import java.util.UUID

/** Named values in a preferences file. */
class FileDrawer(context: Context, name: String) : Drawer {
    private val file = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    override fun get(key: String): Any? = file.all[key]

    override fun put(values: Map<String, Any?>) = file.edit {
        for ((key, value) in values) {
            when (value) {
                null -> remove(key)
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is Long -> putLong(key, value)
                is String -> putString(key, value)
                else -> throw IllegalArgumentException("$key is a ${value::class}")
            }
        }
    }
}

fun openDb(context: Context): QadamDb = Room.databaseBuilder(context, QadamDb::class.java, QadamDb.FILE).build()

/** Kept out of backups, so another phone makes a name of its own. */
fun installName(context: Context): String {
    val file = File(context.noBackupFilesDir, "install")
    if (!file.exists()) file.writeText(UUID.randomUUID().toString())
    return file.readText()
}
