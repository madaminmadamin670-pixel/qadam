package uz.qadam.core

/** One thread at a time. The thread that holds it may take it again. */
interface Lock {
    fun lock()
    fun unlock()
}

expect fun newLock(): Lock

inline fun <T> Lock.hold(work: () -> T): T {
    lock()
    try {
        return work()
    } finally {
        unlock()
    }
}
