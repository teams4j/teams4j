package io.github.teams4j.bot;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;
import io.github.teams4j.cards.JsonCodec;
import io.github.teams4j.http.HttpExchange;
import io.github.teams4j.http.HttpTransport;

final class ClientCredentialsTokenProvider implements TokenProvider {

    static final Duration REFRESH_MARGIN = Duration.ofSeconds(60);

    private static final long MAX_LIFETIME_SECONDS = 86_400;

    static final int MAX_BODY_IN_MESSAGE = 1000;

    private record Cached(String token, Instant expiresAt) {}

    private final BotCredentials credentials;
    private final HttpTransport transport;
    private final JsonCodec codec;
    private final Clock clock;
    private final Duration timeout;
    private final AtomicReference<@Nullable Cached> cached = new AtomicReference<>();
    private final AtomicReference<@Nullable CompletableFuture<String>> inFlight = new AtomicReference<>();

    ClientCredentialsTokenProvider(
            BotCredentials credentials, HttpTransport transport, JsonCodec codec, Clock clock, Duration timeout) {
        this.credentials = credentials;
        this.transport = transport;
        this.codec = codec;
        this.clock = clock;
        this.timeout = timeout;
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    @Override
    public CompletableFuture<String> accessToken() {
        Cached current = cached.get();
        if (current != null && clock.instant().isBefore(current.expiresAt().minus(REFRESH_MARGIN))) {
            return CompletableFuture.completedFuture(current.token());
        }
        CompletableFuture<String> mine = new CompletableFuture<>();
        CompletableFuture<String> existing = inFlight.compareAndExchange(null, mine);
        if (existing != null) {
            return existing;
        }
        CompletableFuture<String> started;
        try {
            started = fetch();
        } catch (RuntimeException | Error e) {
            // Thrown rather than failed, or `inFlight` is never cleared.
            started = CompletableFuture.failedFuture(e);
        }
        // A transport that ignores the request timeout must not hold `inFlight` forever.
        started.orTimeout(timeout.multipliedBy(2).toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((token, failure) -> {
                    inFlight.set(null);
                    if (failure != null) {
                        mine.completeExceptionally(Retrying.unwrap(failure));
                    } else {
                        mine.complete(token);
                    }
                });
        return mine;
    }

    @Override
    public void invalidate() {
        cached.set(null);
    }

    /** Drops the cache only if it still holds the refused token. */
    @Override
    public void invalidate(String rejected) {
        cached.updateAndGet(c -> c != null && c.token().equals(rejected) ? null : c);
    }

    private CompletableFuture<String> fetch() {
        HttpExchange.Request request = new HttpExchange.Request(
                "POST",
                credentials.tokenEndpoint(),
                Map.of("Content-Type", "application/x-www-form-urlencoded", "Accept", "application/json"),
                credentials.tokenRequestBody(),
                timeout);
        return transport.send(request).thenApply(this::parse);
    }

    private String parse(HttpExchange.Response response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new TokenAcquisitionException(
                    response.statusCode(),
                    "the token endpoint returned " + response.statusCode() + " for app " + credentials.appId()
                            + (response.body().isBlank()
                                    ? ""
                                    : ": " + BotTokenVerifier.quote(response.body(), MAX_BODY_IN_MESSAGE)));
        }
        CardValue body;
        try {
            body = codec.read(response.body());
        } catch (IllegalArgumentException e) {
            throw new TokenAcquisitionException(0, "the token endpoint did not return JSON");
        }
        String token = Json.str(body, "access_token");
        if (token == null || token.isBlank()) {
            throw new TokenAcquisitionException(0, "the token endpoint returned no access_token");
        }
        Long expiresIn = Json.integer(body, "expires_in");
        // Clamped: a hostile endpoint must not make the token immortal or overflow the instant.
        long lifetime = expiresIn == null ? 3600 : Math.max(0, Math.min(expiresIn, MAX_LIFETIME_SECONDS));
        Instant expiresAt = clock.instant().plusSeconds(lifetime);
        cached.set(new Cached(token, expiresAt));
        return token;
    }
}
