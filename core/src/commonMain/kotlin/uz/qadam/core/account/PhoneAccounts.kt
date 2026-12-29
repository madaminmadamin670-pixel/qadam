package uz.qadam.core.account

import kotlin.io.encoding.Base64
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.qadam.core.hold
import uz.qadam.core.newLock

/**
 * Accounts kept on this phone. Used while no Firebase project is configured, so that signing in works
 * right after the first build. Nothing leaves the phone, so nothing can be restored on another one.
 */
class PhoneAccounts(private val load: () -> String?, private val save: (String) -> Unit) : Accounts {
    override val online = false
    private val turn = newLock()

    override fun signUp(name: String, email: String, password: String): Session = turn.hold {
        val key = Credentials.cleanEmail(email)
        if (!Credentials.isEmail(key)) throw CloudException(Problem.BAD_EMAIL, "bad address")
        if (password.length < Credentials.MIN_PASSWORD) throw CloudException(Problem.WEAK_PASSWORD, "too short")
        val people = read()
        if (key in people) throw CloudException(Problem.EMAIL_TAKEN, "exists")
        val salt = randomBytes(16)
        val person = buildJsonObject {
            put("uid", newId())
            put("name", name.trim())
            put("salt", Base64.encode(salt))
            put("hash", hash(password, salt))
        }
        write(people + (key to person))
        session(key, person)
    }

    override fun signIn(email: String, password: String): Session {
        val key = Credentials.cleanEmail(email)
        val person = read()[key] as? JsonObject ?: throw wrong()
        val salt = Base64.decode(person.text("salt") ?: throw wrong())
        val same = sameBytes(hash(password, salt).encodeToByteArray(), person.text("hash").orEmpty().encodeToByteArray())
        return if (same) session(key, person) else throw wrong()
    }

    override fun signInWithGoogle(googleIdToken: String): Session = throw unavailable()

    override fun sendPasswordReset(email: String, language: String): Unit = throw unavailable()

    override fun refresh(session: Session): Session = session

    override fun rename(session: Session, name: String): Session = turn.hold {
        val people = read()
        val person = people[session.email] as? JsonObject ?: throw CloudException(Problem.EXPIRED, "gone")
        write(people + (session.email to buildJsonObject {
            person.forEach { (key, value) -> put(key, value) }
            put("name", name.trim())
        }))
        session.copy(name = name.trim())
    }

    override fun delete(session: Session): Unit = turn.hold { write(read() - session.email) }

    private fun session(email: String, person: JsonObject) =
        Session(person.text("uid").orEmpty(), email, person.text("name").orEmpty())

    private fun read(): Map<String, kotlinx.serialization.json.JsonElement> =
        load()?.let { Json.parseToJsonElement(it) as? JsonObject } ?: emptyMap()

    private fun write(people: Map<String, kotlinx.serialization.json.JsonElement>) = save(JsonObject(people).toString())

    private fun hash(password: String, salt: ByteArray): String = Base64.encode(stretch(password, salt, 120_000))

    @OptIn(ExperimentalUuidApi::class)
    private fun newId() = "phone-" + Uuid.random()

    private fun wrong() = CloudException(Problem.WRONG_LOGIN, "no match")
    private fun unavailable() = CloudException(Problem.NOT_AVAILABLE, "accounts live on this phone")
}
