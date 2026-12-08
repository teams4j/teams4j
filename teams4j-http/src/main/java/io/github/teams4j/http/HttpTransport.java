package io.github.teams4j.http;

import java.net.http.HttpClient;
import java.util.concurrent.CompletableFuture;

/**
 * The one HTTP operation a teams4j client needs; implementations are asynchronous.
 *
 * <p>A custom implementation must bound the response body size and the overall deadline itself, and
 * must not log {@link HttpExchange.Request} header values or bodies: they carry secrets.
 */
@FunctionalInterface
public interface HttpTransport {

    /** Performs one exchange; the future fails only when no response arrived, whatever the status. */
    CompletableFuture<HttpExchange.Response> send(HttpExchange.Request request);

    /** The default response body limit of {@link #jdk(HttpClient)}: 16 MiB. */
    long DEFAULT_MAX_RESPONSE_BYTES = 16L * 1024 * 1024;

    /**
     * A transport over the JDK client. A body over {@link #DEFAULT_MAX_RESPONSE_BYTES} fails with an
     * {@link java.io.IOException}; the whole exchange is bounded by twice the request timeout.
     */
    static HttpTransport jdk(HttpClient client) {
        return new JdkHttpTransport(client, DEFAULT_MAX_RESPONSE_BYTES);
    }

    /** As {@link #jdk(HttpClient)}, with another response body limit in bytes. */
    static HttpTransport jdk(HttpClient client, long maxResponseBytes) {
        return new JdkHttpTransport(client, maxResponseBytes);
    }
}
