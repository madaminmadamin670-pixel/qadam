package uz.qadam.app.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSLog
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** Secrets of this app on this phone. They never leave it, not even in a backup. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class Keychain(private val service: String, drawer: Drawer) : Vault {
    init {
        // The keychain outlives the app. Whoever installs it anew starts without the secrets of the time before.
        if (drawer["begun"] != true) {
            with(describe(null)) { SecItemDelete(it) }
            drawer.put(mapOf("begun" to true))
        }
    }

    override fun get(key: String): String? = memScoped {
        val found = alloc<CFTypeRefVar>()
        val state = with(describe(key, kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne)) { SecItemCopyMatching(it, found.ptr) }
        if (state == errSecSuccess) (CFBridgingRelease(found.value) as? NSData)?.text() else null
    }

    override fun set(key: String, value: String?) {
        if (value == null) {
            with(describe(key)) { SecItemDelete(it) }
            return
        }
        val data = CFBridgingRetain(value.data())
        var state = with(describe(key)) { secret -> with(dictionary(kSecValueData to data)) { SecItemUpdate(secret, it) } }
        if (state == errSecItemNotFound) {
            val whole = describe(key, kSecValueData to data, kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            state = with(whole) { SecItemAdd(it, null) }
        }
        CFRelease(data)
        if (state != errSecSuccess) NSLog("Qadam: the keychain refuses, $state")
    }

    /** Fits the secret called [key], or all of them. */
    private fun describe(key: String?, vararg more: Pair<CFStringRef?, CFTypeRef?>): CFMutableDictionaryRef? {
        val name = CFBridgingRetain(service)
        val account = key?.let(::CFBridgingRetain)
        return dictionary(kSecClass to kSecClassGenericPassword, kSecAttrService to name, *more).also {
            if (account != null) CFDictionaryAddValue(it, kSecAttrAccount, account)
            CFRelease(name)
            account?.let(::CFRelease)
        }
    }

    /** Holds on to everything in it, and has to be released itself. */
    private fun dictionary(vararg all: Pair<CFStringRef?, CFTypeRef?>): CFMutableDictionaryRef? =
        CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
            .also { for ((name, value) in all) CFDictionaryAddValue(it, name, value) }

    private fun with(description: CFMutableDictionaryRef?, work: (CFMutableDictionaryRef?) -> Int): Int =
        work(description).also { CFRelease(description) }
}
