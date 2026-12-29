package uz.qadam.core.account

/** PBKDF2 with HMAC-SHA-256; gives 32 bytes. Slow on purpose, so that guessing passwords is slow too. */
internal expect fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray

internal expect fun randomBytes(count: Int): ByteArray

/** Looks at every byte, so the time it takes tells nothing about where the difference is. */
internal fun sameBytes(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != b.size) return false
    var difference = 0
    for (i in a.indices) difference = difference or (a[i].toInt() xor b[i].toInt())
    return difference == 0
}
