package uz.qadam.core.account

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.qadam.core.time.nowMs

/** Firebase Authentication over its public REST API, so the app needs no Firebase SDK and no Play services. */
class FirebaseAccounts(
    private val http: Http,
    private val apiKey: String,
    private val identityUrl: String = "https://identitytoolkit.googleapis.com",
    private val tokenUrl: String = "https://securetoken.googleapis.com",
    private val now: () -> Long = ::nowMs,
) : Accounts {
    override val online = true

    override fun signUp(name: String, email: String, password: String): Session {
        val created = session(call("signUp") {
            put("email", Credentials.cleanEmail(email))
            put("password", password)
            put("returnSecureToken", true)
        })
        return rename(created, name)
    }

    override fun signIn(email: String, password: String): Session {
        val session = session(call("signInWithPassword") {
            put("email", Credentials.cleanEmail(email))
            put("password", password)
            put("returnSecureToken", true)
        })
        // The answer to a password login does not include the name.
        val people = call("lookup") { put("idToken", session.tokens!!.id) }.let { it as? JsonObject }?.get("users")
        return session.copy(name = (people as? JsonArray)?.firstOrNull().text("displayName").orEmpty())
    }

    override fun signInWithGoogle(googleIdToken: String): Session = session(call("signInWithIdp") {
        put("postBody", "id_token=${encode(googleIdToken)}&providerId=google.com")
        put("requestUri", "http://localhost")
        put("returnSecureToken", true)
    })

    override fun sendPasswordReset(email: String, language: String) {
        try {
            call("sendOobCode", mapOf("X-Firebase-Locale" to language)) {
                put("requestType", "PASSWORD_RESET")
                put("email", Credentials.cleanEmail(email))
            }
        } catch (e: CloudException) {
            // Saying "no such account" would tell strangers who uses the app.
            if (e.problem != Problem.WRONG_LOGIN) throw e
        }
    }

    override fun refresh(session: Session): Session {
        val tokens = session.tokens ?: throw CloudException(Problem.EXPIRED, "no tokens")
        if (tokens.expiresAt - now() > FRESH_MS) return session
        val reply = http.send(
            "$tokenUrl/v1/token?key=${encode(apiKey)}",
            "grant_type=refresh_token&refresh_token=${encode(tokens.refresh)}",
            mapOf("Content-Type" to "application/x-www-form-urlencoded"),
        )
        if (!reply.ok) throw failure(reply)
        return session.copy(
            tokens = Tokens(
                id = reply.json.text("id_token") ?: throw unexpected("id_token"),
                refresh = reply.json.text("refresh_token") ?: tokens.refresh,
                expiresAt = expiry(reply.json.text("expires_in")),
            ),
        )
    }

    override fun rename(session: Session, name: String): Session {
        val fresh = refresh(session)
        call("update") {
            put("idToken", fresh.tokens!!.id)
            put("displayName", name.trim())
        }
        return fresh.copy(name = name.trim())
    }

    override fun delete(session: Session) {
        val fresh = refresh(session)
        call("delete") { put("idToken", fresh.tokens!!.id) }
    }

    private fun call(
        method: String,
        headers: Map<String, String> = emptyMap(),
        body: JsonObjectBuilder.() -> Unit,
    ): JsonElement {
        val reply = http.send("$identityUrl/v1/accounts:$method?key=${encode(apiKey)}", buildJsonObject(body).toString(), headers)
        if (!reply.ok) throw failure(reply)
        return reply.json
    }

    private fun session(json: JsonElement) = Session(
        uid = json.text("localId") ?: throw unexpected("localId"),
        email = json.text("email").orEmpty(),
        name = json.text("displayName").orEmpty(),
        tokens = Tokens(
            id = json.text("idToken") ?: throw unexpected("idToken"),
            refresh = json.text("refreshToken") ?: throw unexpected("refreshToken"),
            expiresAt = expiry(json.text("expiresIn")),
        ),
    )

    private fun expiry(seconds: String?) = now() + (seconds?.toLongOrNull() ?: 3600) * 1000

    private fun failure(reply: HttpReply): CloudException {
        // Codes come alone ("EMAIL_EXISTS") or with an explanation ("WEAK_PASSWORD : Password should be...").
        val message = reply.json.obj("error").text("message").orEmpty()
        val problem = when (message.substringBefore(' ').substringBefore(':')) {
            "EMAIL_EXISTS" -> Problem.EMAIL_TAKEN
            "INVALID_EMAIL", "MISSING_EMAIL" -> Problem.BAD_EMAIL
            "WEAK_PASSWORD", "MISSING_PASSWORD", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS" -> Problem.WEAK_PASSWORD
            "INVALID_LOGIN_CREDENTIALS", "EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_IDP_RESPONSE" -> Problem.WRONG_LOGIN
            "TOO_MANY_ATTEMPTS_TRY_LATER", "RESET_PASSWORD_EXCEED_LIMIT", "QUOTA_EXCEEDED" -> Problem.TOO_MANY_TRIES
            "USER_DISABLED" -> Problem.DISABLED
            "TOKEN_EXPIRED", "INVALID_ID_TOKEN", "INVALID_REFRESH_TOKEN", "USER_NOT_FOUND",
            "CREDENTIAL_TOO_OLD_LOGIN_AGAIN", "MISSING_REFRESH_TOKEN",
            -> Problem.EXPIRED
            "OPERATION_NOT_ALLOWED", "PASSWORD_LOGIN_DISABLED", "CONFIGURATION_NOT_FOUND" -> Problem.NOT_AVAILABLE
            else -> Problem.SERVER
        }
        return CloudException(problem, "HTTP ${reply.status} $message")
    }

    private fun unexpected(field: String) = CloudException(Problem.SERVER, "no $field in the answer")

    private fun encode(value: String) = encodeQuery(value)

    private companion object {
        const val FRESH_MS = 5 * 60_000L
    }
}
