package uz.qadam.core.sync

import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import uz.qadam.core.Award
import uz.qadam.core.Body
import uz.qadam.core.DayTotal
import uz.qadam.core.Goals
import uz.qadam.core.Walk
import uz.qadam.core.time.atDay
import uz.qadam.core.time.from

/** A day together with its hours, which is what travels between phones. */
data class DayRecord(val total: DayTotal, val hours: List<Int>)

data class Profile(
    val name: String,
    val body: Body,
    val goal: Int,
    /** When the person last changed any of this. The latest change wins. */
    val changedAt: Long,
)

data class MonthRecord(
    val month: YearMonth,
    val days: Map<LocalDate, DayRecord> = emptyMap(),
    val walks: Map<String, Walk> = emptyMap(),
)

/** The phone's side of the exchange. All data belongs to the signed in person. */
interface SyncStore {
    suspend fun profile(): Profile?
    suspend fun saveProfile(profile: Profile)
    suspend fun awards(): Map<Award, LocalDate>
    suspend fun saveAwards(awards: Map<Award, LocalDate>)

    /** Months with anything the server has not seen yet. */
    suspend fun changedMonths(): Set<YearMonth>
    suspend fun month(month: YearMonth): MonthRecord
    suspend fun saveMonth(record: MonthRecord)

    /** [record] is on the server now. Anything that changed meanwhile must stay marked as changed. */
    suspend fun markSent(record: MonthRecord)
}

object Merge {
    /** Steps only ever grow, so the bigger number is the newer one. */
    fun day(mine: DayRecord, theirs: DayRecord): DayRecord = if (theirs.total.steps > mine.total.steps) theirs else mine

    fun walk(mine: Walk, theirs: Walk): Walk = if (theirs.deleted) theirs else mine

    fun month(mine: MonthRecord, theirs: MonthRecord) = MonthRecord(
        month = mine.month,
        days = join(mine.days, theirs.days, ::day),
        walks = join(mine.walks, theirs.walks, ::walk),
    )

    fun awards(mine: Map<Award, LocalDate>, theirs: Map<Award, LocalDate>): Map<Award, LocalDate> =
        join(mine, theirs) { a, b -> minOf(a, b) }

    private fun <K, V> join(mine: Map<K, V>, theirs: Map<K, V>, pick: (V, V) -> V): Map<K, V> =
        (mine.keys + theirs.keys).associateWith { key ->
            val a = mine[key]
            val b = theirs[key]
            if (a != null && b != null) pick(a, b) else (a ?: b)!!
        }
}

/**
 * Brings the phone and the server to the same state. The phone always holds the full data and works
 * offline; the server is the copy that survives a lost phone.
 *
 * Layout: `users/{uid}` holds the profile and awards, `users/{uid}/months/{yyyy-MM}` holds the days and
 * walks of one month, so a year of history costs twelve reads.
 */
class Sync(private val cloud: Firestore, private val store: SyncStore) {

    /** @param everything also fetch months the phone knows nothing about; needed after signing in */
    suspend fun run(uid: String, token: String, today: LocalDate, everything: Boolean) {
        repeat(ATTEMPTS - 1) {
            try {
                return exchange(uid, token, today, everything)
            } catch (_: ConflictException) {
                // Another phone wrote between our read and our write. Merge with what it wrote.
            }
        }
        exchange(uid, token, today, everything)
    }

    private suspend fun exchange(uid: String, token: String, today: LocalDate, everything: Boolean) {
        val user = "users/$uid"
        val changed = store.changedMonths()
        val wanted = changed + YearMonth.from(today)
        val found = if (everything) {
            cloud.read(listOf(user), token) + cloud.list("$user/months", token)
        } else {
            cloud.read(listOf(user) + wanted.map { "$user/months/$it" }, token)
        }.associateBy { it.path }

        val writes = ArrayList<Write>()
        person(found[user])?.let { writes += Write.Put(user, it, found[user]?.updateTime) }

        val theirs = found.values.filter { it.path != user }.mapNotNull(Codec::month).associateBy { it.month }
        val sent = ArrayList<MonthRecord>()
        for (month in wanted + theirs.keys) {
            val remote = theirs[month] ?: MonthRecord(month)
            val local = store.month(month)
            val merged = Merge.month(local, remote)
            if (merged != local) store.saveMonth(merged)
            if (merged != remote) {
                val path = "$user/months/$month"
                writes += Write.Put(path, Codec.fields(merged), found[path]?.updateTime)
            }
            sent += merged
        }
        writes.chunked(MAX_WRITES).forEach { cloud.commit(it, token) }
        sent.forEach { store.markSent(it) }
    }

    /** Returns the document to write, or null when the server already has the latest. */
    private suspend fun person(remote: Document?): Map<String, Any?>? {
        val mine = store.profile()
        val theirs = remote?.let(Codec::profile)
        val profile = listOfNotNull(mine, theirs).maxByOrNull { it.changedAt } ?: return null
        if (profile != mine) store.saveProfile(profile)

        val theirAwards = remote?.let(Codec::awards).orEmpty()
        val myAwards = store.awards()
        val awards = Merge.awards(myAwards, theirAwards)
        if (awards != myAwards) store.saveAwards(awards)

        return if (profile == theirs && awards == theirAwards) null else Codec.fields(profile, awards)
    }

    /** Removes every trace of the person from the database. The account itself is deleted separately. */
    suspend fun erase(uid: String, token: String) {
        val user = "users/$uid"
        val writes = cloud.list("$user/months", token).map { Write.Remove(it.path) } + Write.Remove(user)
        writes.chunked(MAX_WRITES).forEach { cloud.commit(it, token) }
    }

    private companion object {
        const val ATTEMPTS = 3
        const val MAX_WRITES = 200
    }
}

/** Short field names, because every one of them is stored again for every day. */
internal object Codec {
    fun fields(profile: Profile, awards: Map<Award, LocalDate>): Map<String, Any?> = mapOf(
        "name" to profile.name,
        "height" to profile.body.heightCm,
        "weight" to profile.body.weightKg,
        "goal" to profile.goal,
        "changedAt" to profile.changedAt,
        "awards" to awards.entries.associate { it.key.id to it.value.toString() },
    )

    fun profile(document: Document): Profile? = with(document.fields) {
        Profile(
            name = get("name") as? String ?: "",
            body = Body(
                int("height")?.coerceIn(Body.HEIGHTS) ?: Body().heightCm,
                int("weight")?.coerceIn(Body.WEIGHTS) ?: Body().weightKg,
            ),
            goal = Goals.clean(int("goal") ?: Goals.DEFAULT),
            changedAt = get("changedAt") as? Long ?: return null,
        )
    }

    fun awards(document: Document): Map<Award, LocalDate> =
        (document.fields["awards"] as? Map<*, *>).orEmpty().entries.mapNotNull { (id, date) ->
            val award = Award.of(id.toString()) ?: return@mapNotNull null
            award to (parseDate(date) ?: return@mapNotNull null)
        }.toMap()

    fun fields(record: MonthRecord): Map<String, Any?> = mapOf(
        "days" to record.days.entries.associate { (date, day) ->
            "d" + date.day.toString().padStart(2, '0') to mapOf(
                "s" to day.total.steps,
                "g" to day.total.goal,
                "a" to day.total.activeSec,
                "h" to day.hours.joinToString(","),
            )
        },
        "walks" to record.walks.values.associate { walk ->
            walk.id to if (walk.deleted) {
                mapOf("x" to true, "b" to walk.startedAt)
            } else {
                mapOf("b" to walk.startedAt, "e" to walk.endedAt, "m" to walk.movingSec, "s" to walk.steps)
            }
        },
    )

    fun month(document: Document): MonthRecord? {
        val month = runCatching { YearMonth.parse(document.path.substringAfterLast('/')) }.getOrNull() ?: return null
        val days = (document.fields["days"] as? Map<*, *>).orEmpty().entries.mapNotNull { (key, value) ->
            val number = key.toString().removePrefix("d").toIntOrNull()?.takeIf { it in 1..month.numberOfDays } ?: return@mapNotNull null
            val fields = value as? Map<*, *> ?: return@mapNotNull null
            val date = month.atDay(number)
            val hours = (fields["h"] as? String).orEmpty().split(',').map { it.toIntOrNull() ?: 0 }
            date to DayRecord(
                DayTotal(date, fields.int("s") ?: 0, fields.int("g") ?: Goals.DEFAULT, fields.int("a") ?: 0),
                List(24) { hours.getOrElse(it) { 0 } },
            )
        }.toMap()
        val walks = (document.fields["walks"] as? Map<*, *>).orEmpty().entries.mapNotNull { (key, value) ->
            val fields = value as? Map<*, *> ?: return@mapNotNull null
            val started = fields["b"] as? Long ?: return@mapNotNull null
            val id = key.toString()
            id to if (fields["x"] == true) {
                Walk(id, started, started, 0, 0, deleted = true)
            } else {
                Walk(id, started, fields["e"] as? Long ?: started, fields.int("m") ?: 0, fields.int("s") ?: 0)
            }
        }.toMap()
        return MonthRecord(month, days, walks)
    }

    private fun Map<*, *>.int(key: String): Int? = (get(key) as? Long)?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt()

    private fun parseDate(value: Any?): LocalDate? = runCatching { LocalDate.parse(value as String) }.getOrNull()
}
