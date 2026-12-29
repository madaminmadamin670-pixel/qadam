package uz.qadam.core.account

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault

@OptIn(ExperimentalForeignApi::class)
internal actual fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray {
    val key = ByteArray(32)
    val status = salt.usePinned { from ->
        key.usePinned { to ->
            CCKeyDerivationPBKDF(
                kCCPBKDF2, password, password.encodeToByteArray().size.convert(),
                from.addressOf(0).reinterpret(), salt.size.convert(),
                kCCPRFHmacAlgSHA256, rounds.convert(),
                to.addressOf(0).reinterpret(), key.size.convert(),
            )
        }
    }
    check(status == 0) { "PBKDF2 $status" }
    return key
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun randomBytes(count: Int): ByteArray = ByteArray(count).also { bytes ->
    val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.convert(), it.addressOf(0)) }
    check(status == 0) { "random $status" }
}
