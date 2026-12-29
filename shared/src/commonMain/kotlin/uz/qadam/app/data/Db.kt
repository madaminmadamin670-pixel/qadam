package uz.qadam.app.data

import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import uz.qadam.app.account.People
import uz.qadam.core.DayTotal
import uz.qadam.core.Mark
import uz.qadam.core.Slice
import uz.qadam.core.Walk
import uz.qadam.core.time.ofEpochDay
import uz.qadam.core.time.toEpochDay

// Every row names its owner: an account id or the guest. People who share a phone do not see each other's
// steps, and signing out keeps the history in place for the next sign in.

/** [date] is the epoch day. The sent columns hold what the server saw last; -1 means nothing yet. */
@Entity(tableName = "day", primaryKeys = ["owner", "date"])
data class DayRow(
    val owner: String,
    val date: Long,
    val steps: Int,
    val goal: Int,
    val activeMs: Int,
    val sentSteps: Int = -1,
    val sentGoal: Int = -1,
) {
    fun total() = DayTotal(LocalDate.ofEpochDay(date), steps, goal, activeMs / 1000)
}

@Entity(tableName = "hour", primaryKeys = ["owner", "date", "hour"])
data class HourRow(val owner: String, val date: Long, val hour: Int, val steps: Int)

@Entity(tableName = "walk", primaryKeys = ["owner", "id"])
data class WalkRow(
    val owner: String,
    val id: String,
    val startedAt: Long,
    val endedAt: Long,
    val movingSec: Int,
    val steps: Int,
    val deleted: Boolean = false,
    val sent: Boolean = false,
) {
    fun walk() = Walk(id, startedAt, endedAt, movingSec, steps, deleted)

    companion object {
        fun of(owner: String, walk: Walk, sent: Boolean = false) =
            WalkRow(owner, walk.id, walk.startedAt, walk.endedAt, walk.movingSec, walk.steps, walk.deleted, sent)
    }
}

/** [seen] is false until the person has been congratulated. */
@Entity(tableName = "award", primaryKeys = ["owner", "id"])
data class AwardRow(val owner: String, val id: String, val date: Long, val seen: Boolean)

@Entity(tableName = "person")
data class PersonRow(
    @PrimaryKey val owner: String,
    val name: String,
    val heightCm: Int,
    val weightKg: Int,
    val goal: Int,
    val changedAt: Long,
    /** False until height, weight and goal have been confirmed once. */
    val ready: Boolean,
)

/** The last counter reading. [install] ties it to this installation, because a backup may move to another phone. */
@Entity(tableName = "mark")
data class MarkRow(
    @PrimaryKey val id: Int,
    val install: String,
    val total: Long,
    val boot: Int,
    val at: Long,
    val up: Long,
) {
    fun mark() = Mark(total, boot, at, up)
}

@Dao
abstract class StepsDao {
    @Query("SELECT * FROM mark WHERE id = 1 AND install = :install")
    abstract suspend fun mark(install: String): MarkRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveMark(mark: MarkRow)

    @Query("DELETE FROM mark")
    abstract suspend fun clearMark()

    @Query("SELECT * FROM day WHERE owner = :owner AND date = :date")
    abstract suspend fun dayNow(owner: String, date: Long): DayRow?

    @Query("SELECT * FROM day WHERE owner = :owner AND date BETWEEN :from AND :to ORDER BY date")
    abstract suspend fun daysNow(owner: String, from: Long, to: Long): List<DayRow>

    @Query("SELECT * FROM day WHERE owner = :owner ORDER BY date")
    abstract fun days(owner: String): Flow<List<DayRow>>

    @Query("SELECT * FROM hour WHERE owner = :owner AND date BETWEEN :from AND :to")
    abstract fun hours(owner: String, from: Long, to: Long): Flow<List<HourRow>>

    @Query("SELECT * FROM hour WHERE owner = :owner AND date BETWEEN :from AND :to")
    abstract suspend fun hoursNow(owner: String, from: Long, to: Long): List<HourRow>

    @Query("SELECT COALESCE(MAX(n), 0) FROM (SELECT SUM(steps) AS n FROM hour WHERE owner = :owner AND hour >= :from AND hour < :to GROUP BY date)")
    abstract suspend fun bestBetween(owner: String, from: Int, to: Int): Int

    @Query("INSERT OR IGNORE INTO day (owner, date, steps, goal, activeMs, sentSteps, sentGoal) VALUES (:owner, :date, 0, :goal, 0, -1, -1)")
    protected abstract suspend fun ensureDay(owner: String, date: Long, goal: Int)

    @Query("UPDATE day SET steps = steps + :steps, activeMs = activeMs + :activeMs WHERE owner = :owner AND date = :date")
    protected abstract suspend fun addToDay(owner: String, date: Long, steps: Int, activeMs: Int)

    @Query("INSERT OR IGNORE INTO hour (owner, date, hour, steps) VALUES (:owner, :date, :hour, 0)")
    protected abstract suspend fun ensureHour(owner: String, date: Long, hour: Int)

    @Query("UPDATE hour SET steps = steps + :steps WHERE owner = :owner AND date = :date AND hour = :hour")
    protected abstract suspend fun addToHour(owner: String, date: Long, hour: Int, steps: Int)

    /** The reading and the steps it brought are saved together, so a crash can neither lose nor double them. */
    @Transaction
    open suspend fun record(owner: String, goal: Int, slices: List<Slice>, mark: MarkRow) {
        for (slice in slices) {
            val date = slice.date.toEpochDay()
            ensureDay(owner, date, goal)
            addToDay(owner, date, slice.steps, slice.activeMs)
            ensureHour(owner, date, slice.hour)
            addToHour(owner, date, slice.hour, slice.steps)
        }
        saveMark(mark)
    }

    /** A new goal applies from [date] on; the days before keep the goal they were walked with. */
    @Query("UPDATE day SET goal = :goal WHERE owner = :owner AND date >= :date")
    abstract suspend fun setGoal(owner: String, date: Long, goal: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveDays(days: List<DayRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveHours(hours: List<HourRow>)

    @Query("SELECT * FROM day WHERE owner = :owner AND (steps != sentSteps OR goal != sentGoal)")
    abstract suspend fun unsentDays(owner: String): List<DayRow>

    @Query("UPDATE day SET sentSteps = :steps, sentGoal = :goal WHERE owner = :owner AND date = :date")
    abstract suspend fun markDaySent(owner: String, date: Long, steps: Int, goal: Int)

    @Query("SELECT * FROM walk WHERE owner = :owner AND deleted = 0 ORDER BY startedAt DESC")
    abstract fun walks(owner: String): Flow<List<WalkRow>>

    @Query("SELECT * FROM walk WHERE owner = :owner")
    abstract suspend fun walksNow(owner: String): List<WalkRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveWalks(walks: List<WalkRow>)

    @Query("UPDATE walk SET deleted = 1, sent = 0 WHERE owner = :owner AND id = :id")
    abstract suspend fun deleteWalk(owner: String, id: String)

    @Query("UPDATE walk SET sent = 1 WHERE owner = :owner AND id = :id AND deleted = :deleted")
    abstract suspend fun markWalkSent(owner: String, id: String, deleted: Boolean)

    @Query("SELECT * FROM award WHERE owner = :owner")
    abstract fun awards(owner: String): Flow<List<AwardRow>>

    @Query("SELECT * FROM award WHERE owner = :owner")
    abstract suspend fun awardsNow(owner: String): List<AwardRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addAwards(awards: List<AwardRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveAwards(awards: List<AwardRow>)

    @Query("UPDATE award SET seen = 1 WHERE owner = :owner")
    abstract suspend fun markAwardsSeen(owner: String)

    @Query("DELETE FROM day WHERE owner = :owner")
    protected abstract suspend fun forgetDays(owner: String)

    @Query("DELETE FROM hour WHERE owner = :owner")
    protected abstract suspend fun forgetHours(owner: String)

    @Query("DELETE FROM walk WHERE owner = :owner")
    protected abstract suspend fun forgetWalks(owner: String)

    @Query("DELETE FROM award WHERE owner = :owner")
    protected abstract suspend fun forgetAwards(owner: String)

    @Transaction
    open suspend fun forget(owner: String) {
        forgetDays(owner)
        forgetHours(owner)
        forgetWalks(owner)
        forgetAwards(owner)
    }
}

@Dao
interface PeopleDao {
    @Query("SELECT * FROM person WHERE owner = :owner")
    fun person(owner: String): Flow<PersonRow?>

    @Query("SELECT * FROM person WHERE owner = :owner")
    suspend fun personNow(owner: String): PersonRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(person: PersonRow)

    @Query("DELETE FROM person WHERE owner = :owner")
    suspend fun forget(owner: String)
}

@Database(
    entities = [DayRow::class, HourRow::class, WalkRow::class, AwardRow::class, PersonRow::class, MarkRow::class],
    version = 1,
)
@ConstructedBy(QadamDbConstructor::class)
abstract class QadamDb : RoomDatabase() {
    abstract fun steps(): StepsDao
    abstract fun people(): PeopleDao

    companion object {
        const val FILE = "qadam.db"
    }
}

/** Room writes the other half of this for every phone. */
@Suppress("KotlinNoActualForExpect")
expect object QadamDbConstructor : RoomDatabaseConstructor<QadamDb> {
    override fun initialize(): QadamDb
}
