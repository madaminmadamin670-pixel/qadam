package uz.qadam.core

import platform.Foundation.NSRecursiveLock

actual fun newLock(): Lock = object : Lock {
    private val real = NSRecursiveLock()
    override fun lock() = real.lock()
    override fun unlock() = real.unlock()
}
