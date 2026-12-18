package io.github.teams4j.http.ktor

import io.github.teams4j.http.HttpExchange
import io.github.teams4j.http.ResponseTooLargeException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.net.URI
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

class KtorTransportTest {
    private val seen = CopyOnWriteArrayList<HttpRequestData>()

    private fun client(
        expectSuccess: Boolean = false,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) = HttpClient(
        MockEngine { request ->
            seen += request
            handler(request)
        },
    ) { this.expectSuccess = expectSuccess }

    private fun request(
        method: String = "POST",
        uri: String = "https://smba.example/v3/conversations",
        headers: Map<String, String> = emptyMap(),
        body: String? = "{}",
        timeout: Duration = Duration.ofSeconds(5),
    ) = HttpExchange.Request(method, URI.create(uri), headers, body, timeout)

    @Test
    fun `sends the request as given and reads the answer`() {
        val transport = KtorTransport(client { respond("ok", HttpStatusCode.Created, headersOf("X-Trace", "t1")) })

        val response =
            transport
                .send(
                    request(
                        headers = mapOf("Content-Type" to "application/json", "Authorization" to "Bearer t"),
                        body = """{"text":"héllo"}""",
                    ),
                ).get(10, TimeUnit.SECONDS)

        assertThat(response.statusCode()).isEqualTo(201)
        assertThat(response.body()).isEqualTo("ok")
        assertThat(response.header("X-Trace")).contains("t1")
        val sent = seen.single()
        assertThat(sent.method.value).isEqualTo("POST")
        assertThat(sent.url.toString()).isEqualTo("https://smba.example/v3/conversations")
        assertThat(sent.headers["Authorization"]).isEqualTo("Bearer t")
        val body = sent.body as ByteArrayContent
        assertThat(body.contentType.toString()).isEqualTo("application/json")
        assertThat(body.bytes().toString(Charsets.UTF_8)).isEqualTo("""{"text":"héllo"}""")
    }

    @Test
    fun `an error status is an answer even when the client expects success`() {
        val transport = KtorTransport(client(expectSuccess = true) { respond("busy", HttpStatusCode.TooManyRequests) })

        val response = transport.send(request()).get(10, TimeUnit.SECONDS)

        assertThat(response.statusCode()).isEqualTo(429)
        assertThat(response.body()).isEqualTo("busy")
    }

    @Test
    fun `a redirect is returned, not followed`() {
        val transport =
            KtorTransport(
                client {
                    respond(
                        "",
                        HttpStatusCode.TemporaryRedirect,
                        headersOf("Location", "https://other.example/"),
                    )
                },
            )

        val response = transport.send(request()).get(10, TimeUnit.SECONDS)

        assertThat(response.statusCode()).isEqualTo(307)
        assertThat(seen).hasSize(1)
    }

    @Test
    fun `a response body over the limit fails the exchange`() {
        val transport = KtorTransport(client { respond(ByteArray(4096)) }, 1024)

        assertThatThrownBy { transport.send(request(method = "GET", body = null)).get(10, TimeUnit.SECONDS) }
            .hasCauseInstanceOf(ResponseTooLargeException::class.java)
            .hasMessageContaining("longer than 1024 bytes")
    }

    @Test
    fun `the request timeout bounds the whole call`() {
        val transport = KtorTransport(client { awaitCancellation() })

        assertThatThrownBy { transport.send(request(timeout = Duration.ofMillis(200))).get(10, TimeUnit.SECONDS) }
            .hasCauseInstanceOf(HttpTimeoutException::class.java)
            .hasMessageContaining("smba.example")
    }

    @Test
    fun `cancelling the result cancels the call`() {
        val started = CompletableFuture<Unit>()
        val cancelled = CompletableFuture<Unit>()
        val transport =
            KtorTransport(
                client {
                    started.complete(Unit)
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled.complete(Unit)
                    }
                },
            )

        val sent = transport.send(request(timeout = Duration.ofSeconds(60)))
        started.get(10, TimeUnit.SECONDS)
        sent.cancel(true)

        cancelled.get(10, TimeUnit.SECONDS)
    }

    @Test
    fun `a header Ktor refuses fails without being quoted`() {
        val transport = KtorTransport(client { respond("ok") })

        assertThatThrownBy {
            transport.send(request(headers = mapOf("X-Secret" to "S3CRET\n"))).get(10, TimeUnit.SECONDS)
        }.hasCauseInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("X-Secret")
            .hasMessageNotContaining("S3CRET")
            .cause()
            .hasNoCause()
        assertThat(seen).isEmpty()
    }

    @Test
    fun `the limit is bounded`() {
        assertThatThrownBy { KtorTransport(client { respond("ok") }, 0) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
