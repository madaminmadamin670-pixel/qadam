package uz.qadam.app.data

/** Named secrets: the session and the accounts of this phone. Never part of a backup that others could read. */
interface Vault {
    operator fun get(key: String): String?
    operator fun set(key: String, value: String?)
}
