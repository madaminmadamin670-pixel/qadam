package uz.qadam.core.sync

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.qadam.core.account.CloudException
import uz.qadam.core.account.Http
import uz.qadam.core.account.HttpReply
import uz.qadam.core.account.Problem
import uz.qadam.core.account.encodeQuery
import uz.qadam.core.account.obj
import uz.qadam.core.account.text

/** A document as plain Kotlin values: String, Long, Boolean, Map and List. */
class Document(val path: String, val fields: Map<String, Any?>, val updateTime: String?)

/** The other phone wrote first. Read again and retry. */
class ConflictException : Exception()

sealed interface Write {
    val path: String

    /** Replaces the document. Fails with [ConflictException] if it changed since [readAt]; null means it did not exist. */
    class Put(override val path: String, val fields: Map<String, Any?>, val readAt: String?) : Write
    class Remove(override val path: String) : Write
}

/** The few Firestore calls the app needs, over REST. */
class Firestore(
    private val http: Http,
    projectId: String,
    baseUrl: String = "https://firestore.googleapis.com",
) {
    private val root = "projects/$projectId/databases/(default)/documents"
    private val api = "$baseUrl/v1/$root"

    /** Existing documents among [paths]. */
    fun read(paths: List<String>, token: String): List<Document> {
        if (paths.isEmpty()) return emptyList()
        val reply = http.send(
            "$api:batchGet",
            buildJsonObject { put("documents", buildJsonArray { paths.forEach { add(JsonPrimitive("$root/$it")) } }) }.toString(),
            bearer(token),
        )
        if (!reply.ok) throw failure(reply)
        return (reply.json as? JsonArray).orEmpty().mapNotNull { it.obj("found")?.let(::document) }
    }

    fun list(collection: String, token: String): List<Document> {
        val found = ArrayList<Document>()
        var page: String? = null
        do {
            val more = page?.let { "&pageToken=" + encodeQuery(it) }.orEmpty()
            val reply = http.send("$api/$collection?pageSize=100$more", headers = bearer(token))
            if (!reply.ok) throw failure(reply)
            ((reply.json as? JsonObject)?.get("documents") as? JsonArray).orEmpty().mapTo(found, ::document)
            page = reply.json.text("nextPageToken")
        } while (!page.isNullOrEmpty())
        return found
    }

    /** All writes succeed or none does. */
    fun commit(writes: List<Write>, token: String) {
        if (writes.isEmpty()) return
        val body = buildJsonObject {
            put("writes", buildJsonArray {
                writes.forEach { write ->
                    add(buildJsonObject {
                        when (write) {
                            is Write.Remove -> put("delete", "$root/${write.path}")
                            is Write.Put -> {
                                put("update", buildJsonObject {
                                    put("name", "$root/${write.path}")
                                    put("fields", JsonObject(write.fields.mapValues { encode(it.value) }))
                                })
                                put("currentDocument", buildJsonObject {
                                    if (write.readAt == null) put("exists", false) else put("updateTime", write.readAt)
                                })
                            }
                        }
                    })
                }
            })
        }
        val reply = http.send("$api:commit", body.toString(), bearer(token))
        if (!reply.ok) throw if (isConflict(reply)) ConflictException() else failure(reply)
    }

    private fun bearer(token: String) = mapOf("Authorization" to "Bearer $token")

    private fun document(json: JsonElement) = Document(
        path = json.text("name").orEmpty().substringAfter("$root/"),
        fields = json.obj("fields").orEmpty().mapValues { decode(it.value) },
        updateTime = json.text("updateTime"),
    )

    private fun error(reply: HttpReply): JsonObject? {
        val json = (reply.json as? JsonArray)?.firstOrNull() ?: reply.json
        return json.obj("error")
    }

    private fun isConflict(reply: HttpReply): Boolean =
        reply.status == 409 || error(reply).text("status") in setOf("FAILED_PRECONDITION", "ABORTED", "ALREADY_EXISTS")

    private fun failure(reply: HttpReply): CloudException {
        val problem = when (reply.status) {
            401 -> Problem.EXPIRED
            429 -> Problem.TOO_MANY_TRIES
            else -> Problem.SERVER
        }
        return CloudException(problem, "HTTP ${reply.status} ${error(reply).text("message").orEmpty()}")
    }

    internal companion object {
        fun encode(value: Any?): JsonObject = buildJsonObject {
            when (value) {
                null -> put("nullValue", JsonNull)
                is Boolean -> put("booleanValue", value)
                is Int, is Long -> put("integerValue", value.toString())
                is String -> put("stringValue", value)
                is List<*> -> put("arrayValue", buildJsonObject { put("values", JsonArray(value.map(::encode))) })
                is Map<*, *> -> put("mapValue", buildJsonObject {
                    put("fields", JsonObject(value.entries.associate { it.key.toString() to encode(it.value) }))
                })
                else -> throw IllegalArgumentException("cannot store ${value::class}")
            }
        }

        fun decode(value: JsonElement): Any? {
            val (type, content) = (value as? JsonObject)?.entries?.firstOrNull() ?: return null
            return when (type) {
                "integerValue" -> (content as JsonPrimitive).content.toLong()
                "stringValue", "timestampValue" -> (content as JsonPrimitive).content
                "booleanValue" -> (content as JsonPrimitive).content.toBoolean()
                "mapValue" -> content.obj("fields").orEmpty().mapValues { decode(it.value) }
                "arrayValue" -> ((content as? JsonObject)?.get("values") as? JsonArray).orEmpty().map(::decode)
                else -> null
            }
        }
    }
}
