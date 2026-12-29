package uz.qadam.app.account

import android.content.Context
import kotlinx.datetime.LocalDate
import kotlinx.datetime.parseOrNull
import uz.qadam.app.data.Ledger
import uz.qadam.core.Goals

/** Version 1.0 kept its days in a preferences file. An update in place moves them into the first account. */
object OldVersion {
    suspend fun moveInto(context: Context, owner: String, ledger: Ledger) {
        val file = context.getSharedPreferences("steps", Context.MODE_PRIVATE)
        val all = file.all
        if (all.isEmpty()) return
        val goal = (all["goal"] as? Number)?.toInt() ?: Goals.DEFAULT
        val days = all.mapNotNull { (key, value) ->
            val steps = (value as? Number)?.toInt() ?: return@mapNotNull null
            if (!key.startsWith("day_") || steps <= 0) return@mapNotNull null
            LocalDate.parseOrNull(key.removePrefix("day_"))?.let { it to steps }
        }
        ledger.addDays(owner, days.toMap(), goal)
        context.deleteSharedPreferences("steps")
    }
}
