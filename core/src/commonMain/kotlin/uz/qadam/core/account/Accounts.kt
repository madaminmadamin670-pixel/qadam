package uz.qadam.core.account

/** What went wrong, in terms the interface can explain to a person. */
enum class Problem {
    NETWORK,
    BAD_EMAIL,
    WEAK_PASSWORD,
    EMAIL_TAKEN,
    WRONG_LOGIN,
    TOO_MANY_TRIES,
    DISABLED,

    /** The session is over; the person has to sign in again. */
    EXPIRED,
    NOT_AVAILABLE,
    SERVER,
}

class CloudException(val problem: Problem, message: String) : Exception("$problem: $message")

/** Proof of a session with the server. */
data class Tokens(val id: String, val refresh: String, val expiresAt: Long)

/** The signed in person. [tokens] is null for an account that lives on this phone only. */
data class Session(val uid: String, val email: String, val name: String, val tokens: Tokens? = null)

/** Every call blocks and throws [CloudException] when it does not succeed. */
interface Accounts {
    /** True when accounts live on a server and data can be restored on another phone. */
    val online: Boolean

    fun signUp(name: String, email: String, password: String): Session
    fun signIn(email: String, password: String): Session
    fun signInWithGoogle(googleIdToken: String): Session
    fun sendPasswordReset(email: String, language: String)

    /** The same session with an id token that is still good for a few minutes. */
    fun refresh(session: Session): Session
    fun rename(session: Session, name: String): Session
    fun delete(session: Session)
}

object Credentials {
    const val MIN_PASSWORD = 8
    private val EMAIL = Regex("""[^\s@]+@[^\s@]+\.[^\s@.]{2,}""")

    fun cleanEmail(email: String): String = email.trim().lowercase()
    fun isEmail(email: String): Boolean = EMAIL.matches(email.trim())
}
