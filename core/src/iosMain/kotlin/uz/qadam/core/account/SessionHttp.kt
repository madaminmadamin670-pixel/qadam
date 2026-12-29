package uz.qadam.core.account

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataUsingEncoding
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait

/** @param headers sent with every request; the bundle id goes in here, so that the API key can be restricted to this app */
class SessionHttp(private val headers: Map<String, String> = emptyMap()) : Http {
    // Nothing the server says is written to the disk.
    private val session = NSURLSession.sessionWithConfiguration(
        NSURLSessionConfiguration.ephemeralSessionConfiguration.apply {
            timeoutIntervalForRequest = 20.0
            timeoutIntervalForResource = 60.0
        },
    )

    override fun send(url: String, body: String?, headers: Map<String, String>): HttpReply {
        val address = NSURL.URLWithString(url) ?: throw CloudException(Problem.SERVER, "bad address")
        val request = NSMutableURLRequest(uRL = address)
        (this.headers + headers).forEach { (name, value) -> request.setValue(value, forHTTPHeaderField = name) }
        if (body != null) {
            request.setHTTPMethod("POST")
            request.setHTTPBody(body.bytes())
            if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                request.setValue("application/json; charset=utf-8", forHTTPHeaderField = "Content-Type")
            }
        }
        val done = dispatch_semaphore_create(0)
        var reply: HttpReply? = null
        var problem = "no answer"
        session.dataTaskWithRequest(request) { data, response, error ->
            if (error == null && response is NSHTTPURLResponse) {
                reply = HttpReply(response.statusCode.toInt(), data?.text().orEmpty())
            } else {
                problem = error?.localizedDescription ?: problem
            }
            dispatch_semaphore_signal(done)
        }.resume()
        dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
        return reply ?: throw CloudException(Problem.NETWORK, problem)
    }

    @OptIn(BetaInteropApi::class)
    private fun String.bytes(): NSData? = NSString.create(string = this).dataUsingEncoding(NSUTF8StringEncoding)

    @OptIn(BetaInteropApi::class)
    private fun NSData.text(): String? = NSString.create(data = this, encoding = NSUTF8StringEncoding)?.toString()
}
