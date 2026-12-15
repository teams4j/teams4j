package io.github.teams4j.http.ktor

import io.github.teams4j.http.HttpExchange
import io.github.teams4j.http.HttpTransport
import io.github.teams4j.http.ResponseTooLargeException
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.takeFrom
import io.ktor.util.toMap
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.future.future
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.net.http.HttpTimeoutException
import java.util.concurrent.CompletableFuture

/**
 * An [HttpTransport] over an application's Ktor [HttpClient]: its engine and its plugins.
 *
 * The request timeout bounds the whole call. Redirects are not followed and `expectSuccess` is off,
 * whatever the client's own configuration: a request carries a token or a secret, and the teams4j
 * clients read the status themselves. A `Logging` plugin at `HEADERS` or above logs those secrets.
 *
 * @param maxResponseBytes a longer response body fails the exchange
 */
public class KtorTransport
    @JvmOverloads
    constructor(
        client: HttpClient,
        private val maxResponseBytes: Long = HttpTransport.DEFAULT_MAX_RESPONSE_BYTES,
    ) : HttpTransport {
        // Shares the engine with the client it was built from.
        private val client =
            client.config {
                followRedirects = false
                expectSuccess = false
            }

        init {
            require(maxResponseBytes in 1..MAX_LIMIT) { "maxResponseBytes must be between 1 and $MAX_LIMIT" }
        }

        override fun send(request: HttpExchange.Request): CompletableFuture<HttpExchange.Response> {
            val built =
                try {
                    build(request)
                } catch (e: IllegalArgumentException) {
                    return CompletableFuture.failedFuture(e)
                }
            val millis = request.timeout().toMillis()
            // Cancelling the future cancels the call.
            return client.future {
                withTimeoutOrNull(millis) {
                    client.prepareRequest(built).execute { response ->
                        HttpExchange.Response(
                            response.status.value,
                            response.headers.toMap(),
                            read(response.bodyAsChannel()),
                        )
                    }
                } ?: throw HttpTimeoutException("no complete response from ${request.uri().host} within $millis ms")
            }
        }

        // Ktor's own messages quote the URI and the header value, and both can carry a secret.
        private fun build(request: HttpExchange.Request): HttpRequestBuilder {
            val builder = HttpRequestBuilder()
            try {
                builder.url.takeFrom(request.uri())
                builder.method = HttpMethod.parse(request.method())
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException(
                    "Ktor cannot send to this URI (scheme ${request.uri().scheme}, host ${request.uri().host})",
                )
            }
            var contentType: ContentType? = null
            for ((name, value) in request.headers()) {
                try {
                    if (name.equals(HttpHeaders.ContentType, ignoreCase = true)) {
                        contentType = ContentType.parse(value)
                    } else {
                        builder.headers.append(name, value)
                    }
                } catch (_: IllegalArgumentException) {
                    val shown = if (NAME.matches(name)) name else "a request"
                    throw IllegalArgumentException("Ktor refuses the $shown header")
                }
            }
            val body = request.body()
            if (body != null || contentType != null) {
                // Bytes, so the Content-Type goes out as given, with no charset appended.
                builder.setBody(ByteArrayContent(body.orEmpty().toByteArray(), contentType))
            }
            return builder
        }

        private suspend fun read(channel: ByteReadChannel): String {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (true) {
                val n = channel.readAvailable(buffer, 0, buffer.size)
                if (n < 0) break
                if (out.size() + n.toLong() > maxResponseBytes) throw ResponseTooLargeException(maxResponseBytes)
                out.write(buffer, 0, n)
            }
            return out.toString(Charsets.UTF_8)
        }

        private companion object {
            const val MAX_LIMIT = Int.MAX_VALUE - 8L
            const val BUFFER = 8192
            val NAME = Regex("[A-Za-z0-9-]{1,64}")
        }
    }
