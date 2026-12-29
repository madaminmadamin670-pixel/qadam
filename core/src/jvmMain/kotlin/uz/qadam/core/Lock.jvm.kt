package uz.qadam.core

import java.util.concurrent.locks.ReentrantLock

actual fun newLock(): Lock = object : Lock {
    private val real = ReentrantLock()
    override fun lock() = real.lock()
    override fun unlock() = real.unlock()
}
