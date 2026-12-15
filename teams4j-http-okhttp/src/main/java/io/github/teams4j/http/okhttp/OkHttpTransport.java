package io.github.teams4j.http.okhttp;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.jspecify.annotations.Nullable;

import io.github.teams4j.http.HttpExchange;
import io.github.teams4j.http.HttpTransport;
import io.github.teams4j.http.ResponseTooLargeException;

/**
 * An {@link HttpTransport} over an application's {@link OkHttpClient}: its connection pool, dispatcher,
 * interceptors and proxy.
 *
 * <p>The request timeout bounds the whole call. Redirects are not followed, as with the JDK transport's
 * default client: a request carries a token or a secret.
 */
public final class OkHttpTransport implements HttpTransport {

    // OkHttp refuses these without a body.
    private static final Set<String> NEEDS_BODY = Set.of("POST", "PUT", "PATCH");

    private final OkHttpClient client;
    private final long maxResponseBytes;

    private OkHttpTransport(OkHttpClient client, long maxResponseBytes) {
        // Shares the pool and the dispatcher with the client it was built from.
        this.client = Objects.requireNonNull(client, "client")
                .newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
        if (maxResponseBytes < 1 || maxResponseBytes > Integer.MAX_VALUE - 8) {
            throw new IllegalArgumentException("maxResponseBytes must be between 1 and " + (Integer.MAX_VALUE - 8));
        }
        this.maxResponseBytes = maxResponseBytes;
    }

    /** A transport over the client; a body over {@link #DEFAULT_MAX_RESPONSE_BYTES} fails the exchange. */
    public static OkHttpTransport of(OkHttpClient client) {
        return new OkHttpTransport(client, DEFAULT_MAX_RESPONSE_BYTES);
    }

    /** As {@link #of(OkHttpClient)}, with another response body limit in bytes. */
    public static OkHttpTransport of(OkHttpClient client, long maxResponseBytes) {
        return new OkHttpTransport(client, maxResponseBytes);
    }

    // The returned stage is dropped on purpose: it only cancels the call.
    @SuppressWarnings("FutureReturnValueIgnored")
    @Override
    public CompletableFuture<HttpExchange.Response> send(HttpExchange.Request request) {
        okhttp3.Request.Builder builder = new okhttp3.Request.Builder();
        try {
            builder.url(request.uri().toString());
        } catch (IllegalArgumentException e) {
            // A query can carry a secret, so the URI is not quoted.
            return CompletableFuture.failedFuture(new IllegalArgumentException("OkHttp cannot send to this URI (scheme "
                    + request.uri().getScheme() + ", host " + request.uri().getHost() + ")"));
        }
        for (Map.Entry<String, String> header : request.headers().entrySet()) {
            try {
                builder.header(header.getKey(), header.getValue());
            } catch (IllegalArgumentException e) {
                // OkHttp's message can quote the value.
                String name = header.getKey().matches("[A-Za-z0-9-]{1,64}") ? header.getKey() : "a request";
                return CompletableFuture.failedFuture(
                        new IllegalArgumentException("OkHttp refuses the " + name + " header"));
            }
        }
        String method = request.method();
        String text = request.body();
        if (text == null && NEEDS_BODY.contains(method)) {
            text = "";
        }
        Call call;
        try {
            // No media type on the body, so the Content-Type header above is sent as given.
            builder.method(method, text == null ? null : RequestBody.create(text.getBytes(StandardCharsets.UTF_8)));
            call = client.newCall(builder.build());
            call.timeout().timeout(Math.min(request.timeout().toMillis(), Integer.MAX_VALUE), TimeUnit.MILLISECONDS);
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("OkHttp cannot send a " + method + " request", e));
        }
        CompletableFuture<HttpExchange.Response> result = new CompletableFuture<>();
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call failed, IOException e) {
                result.completeExceptionally(e);
            }

            @Override
            public void onResponse(Call answered, Response response) {
                try (response) {
                    result.complete(new HttpExchange.Response(
                            response.code(), response.headers().toMultimap(), read(response.body())));
                } catch (IOException | RuntimeException e) {
                    result.completeExceptionally(e);
                }
            }
        });
        // Cancelling the future ends the call; after an answer this does nothing.
        result.whenComplete((response, failure) -> call.cancel());
        return result;
    }

    private String read(@Nullable ResponseBody body) throws IOException {
        if (body == null) {
            return "";
        }
        try (InputStream in = body.byteStream()) {
            byte[] bytes = in.readNBytes((int) maxResponseBytes + 1);
            if (bytes.length > maxResponseBytes) {
                throw new ResponseTooLargeException(maxResponseBytes);
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
}
