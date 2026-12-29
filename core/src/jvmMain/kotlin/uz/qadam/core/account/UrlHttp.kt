package uz.qadam.core.account

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** @param headers sent with every request; Android passes its package name and signature here */
class UrlHttp(private val headers: Map<String, String> = emptyMap()) : Http {
    override fun send(url: String, body: String?, headers: Map<String, String>): HttpReply {
        val connection = try {
            URI(url).toURL().openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw CloudException(Problem.NETWORK, e.toString())
        }
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            (this.headers + headers).forEach(connection::setRequestProperty)
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status < 400) connection.inputStream else connection.errorStream
            return HttpReply(status, stream?.use { it.readBytes().decodeToString() }.orEmpty())
        } catch (e: IOException) {
            throw CloudException(Problem.NETWORK, e.toString())
        } finally {
            connection.disconnect()
        }
    }
}
