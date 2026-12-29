package uz.qadam.app.steps

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.qadam.app.data.Drawer
import uz.qadam.core.Walk
import uz.qadam.core.hold
import uz.qadam.core.newLock
import uz.qadam.core.time.nowMs

/** A walk that is going on. [runningSince] is null during a pause. */
data class LiveWalk(
    val id: String,
    val startedAt: Long,
    val steps: Int,
    val movedMs: Long,
    val runningSince: Long?,
    val lastStepAt: Long,
    /** Steps up to the last pause. */
    val before: Int = 0,
) {
    val paused: Boolean get() = runningSince == null

    fun movingSec(now: Long): Int =
        ((movedMs + (runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0)) / 1000).toInt()
}

/** Keeps the current walk in a drawer, so it survives the app being closed or the phone restarting. */
class WalkKeeper(private val drawer: Drawer, private val clock: () -> Long = ::nowMs) {
    private val turn = newLock()
    private val state = MutableStateFlow(read())
    val live: StateFlow<LiveWalk?> = state.asStateFlow()

    fun start(): Unit = turn.hold {
        if (state.value != null) return@hold
        val now = clock()
        save(LiveWalk(newId(), now, 0, 0, now, now))
    }

    fun pause(): Unit = turn.hold {
        val walk = state.value ?: return@hold
        val since = walk.runningSince ?: return@hold
        save(walk.copy(movedMs = walk.movedMs + (clock() - since).coerceAtLeast(0), runningSince = null))
    }

    fun resume(): Unit = turn.hold {
        val walk = state.value ?: return@hold
        val now = clock()
        if (walk.paused) save(walk.copy(runningSince = now, lastStepAt = now, before = walk.steps))
    }

    /** Returns the finished walk when the steps belong to a new outing after a forgotten one. */
    fun add(steps: Int, at: Long): Walk? = turn.hold {
        val walk = state.value ?: return@hold null
        if (walk.paused || at < walk.startedAt) return@hold null
        if (forgotten(walk, at)) return@hold finish()
        save(walk.copy(steps = walk.steps + steps, lastStepAt = maxOf(at, walk.lastStepAt)))
        null
    }

    /** Ends a walk nobody has finished: no step for half an hour. */
    fun finishForgotten(): Walk? = turn.hold { state.value?.takeIf { forgotten(it, clock()) }?.let { finish() } }

    /** Returns null when the walk is too short to keep. */
    fun finish(): Walk? = turn.hold {
        val walk = state.value ?: return@hold null
        val end = if (forgotten(walk, clock())) walk.lastStepAt else clock()
        val moving = walk.movingSec(end)
        save(null)
        Walk(walk.id, walk.startedAt, end, moving, walk.steps).takeIf { it.steps >= MIN_STEPS && it.movingSec >= MIN_SEC }
    }

    fun drop() = turn.hold { save(null) }

    private fun forgotten(walk: LiveWalk, now: Long) = !walk.paused && now - walk.lastStepAt > FORGOTTEN_MS

    private fun save(walk: LiveWalk?) {
        drawer.put(
            mapOf(
                "id" to walk?.id,
                "startedAt" to walk?.startedAt,
                "steps" to walk?.steps,
                "movedMs" to walk?.movedMs,
                "runningSince" to walk?.let { it.runningSince ?: -1L },
                "lastStepAt" to walk?.lastStepAt,
                "before" to walk?.before,
            ),
        )
        state.value = walk
    }

    private fun read(): LiveWalk? {
        val id = drawer["id"] as? String ?: return null
        fun moment(key: String) = drawer[key] as? Long ?: 0
        return LiveWalk(
            id = id,
            startedAt = moment("startedAt"),
            steps = drawer["steps"] as? Int ?: 0,
            movedMs = moment("movedMs"),
            runningSince = (drawer["runningSince"] as? Long)?.takeIf { it >= 0 },
            lastStepAt = moment("lastStepAt"),
            before = drawer["before"] as? Int ?: 0,
        )
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newId() = Uuid.random().toString()

    companion object {
        const val MIN_STEPS = 20
        const val MIN_SEC = 30
        const val FORGOTTEN_MS = 30 * 60_000L
    }
}
