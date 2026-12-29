package uz.qadam.app.data

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers

/** Values that are gone when the program ends. */
class LooseDrawer : Drawer {
    private val values = ConcurrentHashMap<String, Any>()

    override fun get(key: String): Any? = values[key]
    override fun put(values: Map<String, Any?>) =
        values.forEach { (key, value) -> if (value == null) this.values.remove(key) else this.values[key] = value }
}

class LooseVault : Vault {
    private val drawer = LooseDrawer()

    override fun get(key: String): String? = drawer[key] as? String
    override fun set(key: String, value: String?) = drawer.put(mapOf(key to value))
}

fun looseDb(): QadamDb =
    Room.inMemoryDatabaseBuilder<QadamDb>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
