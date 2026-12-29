package uz.qadam.core.account

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class HttpReply(val status: Int, val body: String) {
    val ok: Boolean get() = status in 200..299

    /** Parsed body, or an empty object when the server answered with something that is not JSON. */
    val json: JsonElement by lazy {
        runCatching { Json.parseToJsonElement(body) }.getOrDefault(JsonObject(emptyMap()))
    }
}

/** Blocking on purpose: callers move it off the main thread. */
interface Http {
    /** @throws CloudException with [Problem.NETWORK] when the server cannot be reached */
    fun send(url: String, body: String? = null, headers: Map<String, String> = emptyMap()): HttpReply
}

/** Percent-encoding for the values in an address or a form. */
internal fun encodeQuery(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val char = (byte.toInt() and 0xff).toChar()
        if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "-._~") {
            append(char)
        } else {
            append('%').append(char.code.toString(16).uppercase().padStart(2, '0'))
        }
    }
}

internal fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject

internal fun JsonElement?.text(key: String): String? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull
