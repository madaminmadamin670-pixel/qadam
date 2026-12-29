package uz.qadam.app.account

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import uz.qadam.app.Device
import uz.qadam.app.data.Ledger
import uz.qadam.app.data.PeopleDao
import uz.qadam.app.data.PersonRow
import uz.qadam.app.data.Prefs
import uz.qadam.app.data.Settings
import uz.qadam.app.data.Vault
import uz.qadam.core.Award
import uz.qadam.core.Body
import uz.qadam.core.Goals
import uz.qadam.core.account.Accounts
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.Problem
import uz.qadam.core.account.Session
import uz.qadam.core.account.Tokens
import uz.qadam.core.sync.Firestore
import uz.qadam.core.sync.MonthRecord
import uz.qadam.core.sync.Profile
import uz.qadam.core.sync.Sync
import uz.qadam.core.sync.SyncStore
import uz.qadam.core.time.now
import uz.qadam.core.time.nowMs

/** Who uses the app: signing in and out, the person's own numbers, and the copy in the cloud. */
class People(
    private val device: Device,
    private val scope: CoroutineScope,
    private val settings: Settings,
    private val vault: Vault,
    private val dao: PeopleDao,
    private val ledger: Ledger,
    private val accounts: Accounts,
    private val cloud: Firestore?,
    /** Saves the walk that is going on: it belongs to the person who leaves and not to the next one. */
    private val endWalk: suspend (owner: String) -> Unit,
) {
    /** False when no Firebase project is configured and accounts stay on this phone. */
    val online: Boolean get() = accounts.online

    private val current = MutableStateFlow(vault[SESSION]?.let(::decode))
    val session: StateFlow<Session?> = current.asStateFlow()

    enum class SyncState { IDLE, RUNNING, OFFLINE, FAILED }

    private val syncing = MutableStateFlow(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = syncing.asStateFlow()

    // One exchange with the server at a time, or two of them would overwrite each other's token.
    private val lock = Mutex()

    init {
        // The settings came back from a backup but the session could not: ask to sign in again.
        val owner = settings.now.owner
        if (owner != null && owner != Prefs.GUEST && current.value?.uid != owner) settings.change { copy(owner = null) }
    }

    fun row(owner: String): Flow<PersonRow?> = dao.person(owner)

    suspend fun goalNow(owner: String): Int = dao.personNow(owner)?.goal ?: Goals.DEFAULT

    suspend fun bodyNow(owner: String): Body = dao.personNow(owner)?.let { Body(it.heightCm, it.weightKg) } ?: Body()

    // ---- signing in

    suspend fun signUp(name: String, email: String, password: String) =
        enter(isNew = true) { accounts.signUp(name, email, password) }

    suspend fun signIn(email: String, password: String) = enter(isNew = false) { accounts.signIn(email, password) }

    suspend fun signInWithGoogle(idToken: String) = enter(isNew = false) { accounts.signInWithGoogle(idToken) }

    suspend fun sendPasswordReset(email: String, language: String) =
        withContext(Dispatchers.IO) { accounts.sendPasswordReset(email, language) }

    suspend fun continueAsGuest() = withContext(Dispatchers.IO) {
        if (dao.personNow(Prefs.GUEST) == null) dao.save(newcomer(Prefs.GUEST, ""))
        device.bringOldDays(Prefs.GUEST, ledger)
        switchTo(Prefs.GUEST, restored = true)
    }

    private suspend fun enter(isNew: Boolean, open: () -> Session) = withContext(Dispatchers.IO) {
        val session = open()
        val guest = dao.personNow(Prefs.GUEST).takeIf { settings.now.owner == Prefs.GUEST }
        keep(session)
        if (dao.personNow(session.uid) == null) {
            // A profile that is already on the server has to win over this one, hence the old date for a sign in.
            val start = guest?.copy(owner = session.uid, name = session.name) ?: newcomer(session.uid, session.name)
            dao.save(start.copy(changedAt = if (isNew) nowMs() else 0))
        }
        // Without this download the person would be asked for height and goal again. When it fails, the app
        // opens anyway and the worker repeats it.
        val restored = cloud == null || isNew || runCatching { exchange(everything = true) }.isSuccess
        if (guest != null) {
            ledger.adopt(Prefs.GUEST, session.uid)
            dao.forget(Prefs.GUEST)
        }
        device.bringOldDays(session.uid, ledger)
        switchTo(session.uid, restored)
        device.startCopying()
        device.copySoon()
    }

    private fun newcomer(owner: String, name: String) =
        PersonRow(owner, name, Body().heightCm, Body().weightKg, Goals.DEFAULT, nowMs(), ready = false)

    private suspend fun switchTo(owner: String?, restored: Boolean) {
        ledger.startOver()
        settings.change { copy(owner = owner, restored = restored, syncedAt = 0) }
    }

    // ---- leaving

    suspend fun signOut() = withContext(Dispatchers.IO) {
        settings.now.owner?.let { endWalk(it) }
        if (cloud != null && current.value != null) runCatching { exchange(everything = false) }
        leave()
    }

    /**
     * Deletes the account and everything that belongs to it. The password is asked again, both to be sure
     * and because the server demands a recent sign in for this.
     */
    suspend fun deleteAccount(password: String?, googleIdToken: String?) = withContext(Dispatchers.IO) {
        val owner = settings.now.owner ?: return@withContext
        val session = current.value
        if (session != null) {
            val fresh = if (googleIdToken != null) {
                accounts.signInWithGoogle(googleIdToken)
            } else {
                accounts.signIn(session.email, password.orEmpty())
            }
            if (fresh.uid != session.uid) throw CloudException(Problem.WRONG_LOGIN, "another account")
            lock.withLock {
                cloud?.let { Sync(it, store(session.uid)).erase(session.uid, fresh.tokens!!.id) }
                accounts.delete(fresh)
            }
        }
        endWalk(owner)
        ledger.forget(owner)
        dao.forget(owner)
        leave()
    }

    private suspend fun leave() {
        settings.now.owner?.let { endWalk(it) }
        device.stopCounting()
        device.stopCopying()
        vault[SESSION] = null
        current.value = null
        switchTo(null, restored = true)
    }

    // ---- the person's numbers

    suspend fun change(edit: PersonRow.() -> PersonRow) = withContext(Dispatchers.IO) {
        val owner = settings.now.owner ?: return@withContext
        val before = dao.personNow(owner) ?: newcomer(owner, current.value?.name.orEmpty())
        val after = before.edit()
        if (after == before) return@withContext
        dao.save(after.copy(changedAt = nowMs()))
        if (after.goal != before.goal) ledger.setGoal(owner, LocalDate.now(), after.goal)
    }

    suspend fun rename(name: String) = withContext(Dispatchers.IO) {
        change { copy(name = name.trim()) }
        val session = current.value ?: return@withContext
        runCatching { lock.withLock { keep(accounts.rename(session, name)) } }
    }

    // ---- the copy in the cloud

    /** @throws CloudException when the server could not be reached or refused */
    suspend fun sync() = withContext(Dispatchers.IO) { exchange(everything = !settings.now.restored) }

    private suspend fun exchange(everything: Boolean) = lock.withLock {
        val server = cloud ?: return@withLock
        val session = current.value ?: return@withLock
        syncing.value = SyncState.RUNNING
        try {
            val fresh = accounts.refresh(session).also { if (it != session) keep(it) }
            Sync(server, store(fresh.uid)).run(fresh.uid, fresh.tokens!!.id, LocalDate.now(), everything)
            settings.change { if (owner == fresh.uid) copy(syncedAt = nowMs(), restored = true) else this }
            syncing.value = SyncState.IDLE
        } catch (e: CloudException) {
            syncing.value = if (e.problem == Problem.NETWORK) SyncState.OFFLINE else SyncState.FAILED
            // The password was changed or the account removed elsewhere.
            if (e.problem == Problem.EXPIRED || e.problem == Problem.DISABLED) scope.launch(Dispatchers.IO) { leave() }
            throw e
        } catch (e: Exception) {
            syncing.value = SyncState.FAILED
            throw e
        }
    }

    private fun store(owner: String) = object : SyncStore {
        override suspend fun profile(): Profile? = dao.personNow(owner)?.takeIf { it.ready || it.changedAt == 0L }?.let {
            Profile(it.name, Body(it.heightCm, it.weightKg), it.goal, it.changedAt)
        }

        override suspend fun saveProfile(profile: Profile) {
            dao.save(PersonRow(owner, profile.name, profile.body.heightCm, profile.body.weightKg, profile.goal, profile.changedAt, ready = profile.changedAt > 0))
            ledger.setGoal(owner, LocalDate.now(), profile.goal)
        }

        override suspend fun awards(): Map<Award, LocalDate> = ledger.awardDatesNow(owner)
        override suspend fun saveAwards(awards: Map<Award, LocalDate>) = ledger.saveAwards(owner, awards, seen = true)
        override suspend fun changedMonths(): Set<YearMonth> = ledger.unsentMonths(owner)
        override suspend fun month(month: YearMonth): MonthRecord = ledger.month(owner, month)
        override suspend fun saveMonth(record: MonthRecord) = ledger.mergeMonth(owner, record)
        override suspend fun markSent(record: MonthRecord) = ledger.markSent(owner, record)
    }

    // ---- the session on disk

    private fun keep(session: Session) {
        vault[SESSION] = encode(session)
        current.value = session
    }

    private fun encode(session: Session): String = buildJsonObject {
        put("uid", session.uid)
        put("email", session.email)
        put("name", session.name)
        session.tokens?.let {
            put("id", it.id)
            put("refresh", it.refresh)
            put("expiresAt", it.expiresAt)
        }
    }.toString()

    private fun decode(text: String): Session? = runCatching {
        val json = Json.parseToJsonElement(text).jsonObject
        fun field(key: String) = json[key] as? JsonPrimitive
        Session(
            uid = field("uid")!!.content,
            email = field("email")!!.content,
            name = field("name")!!.content,
            tokens = field("id")?.let { Tokens(it.content, field("refresh")!!.content, field("expiresAt")!!.longOrNull ?: 0) },
        )
    }.getOrNull()

    private companion object {
        const val SESSION = "session"
    }
}
