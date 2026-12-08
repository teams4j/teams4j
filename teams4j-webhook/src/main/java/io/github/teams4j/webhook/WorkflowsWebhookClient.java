package io.github.teams4j.webhook;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.AdaptiveCard;
import io.github.teams4j.cards.CardWriter;
import io.github.teams4j.cards.WebhookAction;
import io.github.teams4j.cards.dsl.CardBuilder;
import io.github.teams4j.http.HttpExchange;
import io.github.teams4j.http.HttpTransport;
import io.github.teams4j.http.ResponseTooLargeException;
import io.github.teams4j.http.RetryPolicy;
import io.github.teams4j.http.internal.Durations;
import io.github.teams4j.teams.profile.Severity;
import io.github.teams4j.teams.profile.TeamsLimits;
import io.github.teams4j.teams.profile.TeamsProfileValidator;
import io.github.teams4j.teams.profile.ValidationIssue;
import io.github.teams4j.teams.profile.ValidationMode;
import io.github.teams4j.webhook.internal.EnvelopeWriter;
import io.github.teams4j.webhook.internal.TokenBucket;

/**
 * Posts Adaptive Cards to a Microsoft Teams Workflows webhook, with validation, a size check, pacing and retries.
 *
 * <p>Needs a {@link CardWriter} binding on the classpath or from {@link Builder#cardWriter(CardWriter)}; construction
 * fails without one. Immutable and thread-safe; share one instance, since the rate limiter lives on it.
 */
public final class WorkflowsWebhookClient {

    private static final System.Logger LOG = System.getLogger(WorkflowsWebhookClient.class.getName());

    private static final long MAX_RESPONSE_BYTES = 64 * 1024;

    private static final List<String> RETIRED_CONNECTOR_HOSTS =
            List.of("webhook.office.com", "outlook.office.com", "outlook.office365.com");

    private final URI url;
    private final HttpTransport transport;
    private final EnvelopeWriter envelopeWriter;
    private final TeamsProfileValidator validator;
    private final ValidationMode validationMode;
    private final RateLimitMode rateLimitMode;
    private final TokenBucket rateLimiter;
    private final RetryPolicy retryPolicy;
    private final Duration requestTimeout;
    private final int maxPayloadBytes;
    private final Sleeper sleeper;
    private final Delayer delayer;

    private WorkflowsWebhookClient(Builder builder) {
        this.url = builder.url;
        this.transport = builder.transport != null
                ? builder.transport
                : HttpTransport.jdk(
                        HttpClient.newBuilder()
                                .connectTimeout(builder.connectTimeout)
                                .build(),
                        MAX_RESPONSE_BYTES);
        this.envelopeWriter =
                new EnvelopeWriter(builder.cardWriter != null ? builder.cardWriter : CardWriter.discover());
        this.validator = TeamsProfileValidator.forWebhook();
        this.validationMode = builder.validationMode;
        this.rateLimitMode = builder.rateLimitMode;
        this.rateLimiter = new TokenBucket(builder.permitsPerSecond, builder.nanoTime);
        this.retryPolicy = new RetryPolicy(
                builder.maxAttempts, builder.initialBackoff, builder.maxBackoff, builder.random, builder.clock);
        this.requestTimeout = builder.requestTimeout;
        this.maxPayloadBytes = builder.maxPayloadBytes;
        this.sleeper = builder.sleeper;
        this.delayer = builder.delayer;

        warnAboutRetiredConnectorUrl(this.url);
    }

    /** A client for the given webhook URL, with every default in {@link Builder}. */
    public static WorkflowsWebhookClient create(String url) {
        return builder(url).build();
    }

    /** A client for the given webhook URL, with every default in {@link Builder}. */
    public static WorkflowsWebhookClient create(URI url) {
        return builder(url).build();
    }

    /** Starts configuring a client. */
    public static Builder builder(URI url) {
        return new Builder(url);
    }

    /**
     * Starts configuring a client for a URL held as text.
     *
     * @throws IllegalArgumentException if the text is not a URI; the message does not quote it
     */
    public static Builder builder(String url) {
        URI parsed;
        try {
            parsed = new URI(Objects.requireNonNull(url, "url").strip());
        } catch (URISyntaxException e) {
            // Neither the input nor the JDK message that quotes it: the URL is the credential.
            throw new IllegalArgumentException(
                    "the webhook URL is not a valid URI: " + e.getReason() + " at index " + e.getIndex());
        }
        return new Builder(parsed);
    }

    /** The webhook this client posts to. */
    public URI url() {
        return url;
    }

    /** Builds and sends a card. */
    public WebhookResponse send(CardBuilder<WebhookAction> card) {
        return send(Objects.requireNonNull(card, "card").build());
    }

    /** Sends a card. */
    public WebhookResponse send(AdaptiveCard card) {
        return send(WebhookMessage.of(Objects.requireNonNull(card, "card")));
    }

    /** Sends an already-built envelope. */
    public WebhookResponse send(WebhookMessage message) {
        Objects.requireNonNull(message, "message");
        validate(message);
        return post(serialise(message));
    }

    /** Builds and sends a card without blocking. */
    public CompletableFuture<WebhookResponse> sendAsync(CardBuilder<WebhookAction> card) {
        return sendAsync(Objects.requireNonNull(card, "card").build());
    }

    /** Sends a card without blocking. */
    public CompletableFuture<WebhookResponse> sendAsync(AdaptiveCard card) {
        return sendAsync(WebhookMessage.of(Objects.requireNonNull(card, "card")));
    }

    /**
     * Sends an already-built envelope without blocking. Every failure but a null argument arrives through the future;
     * cancelling the future cancels the send. Continuations run on the transport's or the scheduler's thread.
     */
    public CompletableFuture<WebhookResponse> sendAsync(WebhookMessage message) {
        Objects.requireNonNull(message, "message");
        String body;
        try {
            validate(message);
            body = serialise(message);
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
        return postAsync(body);
    }

    /** Serialises a message the way {@link #send} would, without sending it. */
    public String serialise(WebhookMessage message) {
        return envelopeWriter.write(Objects.requireNonNull(message, "message"));
    }

    private void validate(WebhookMessage message) {
        if (validationMode == ValidationMode.OFF || message.attachments() == null) {
            return;
        }
        for (WebhookMessage.Attachment attachment : message.attachments()) {
            if (attachment.content() == null) {
                continue;
            }
            List<ValidationIssue> issues = validator.validate(attachment.content());
            issues.stream()
                    .filter(i -> i.severity() == Severity.WARNING)
                    .forEach(i -> LOG.log(System.Logger.Level.WARNING, "teams4j: {0}", i));
            if (validationMode == ValidationMode.ENFORCE && ValidationIssue.anyError(issues)) {
                throw new CardValidationException(issues);
            }
            issues.stream()
                    .filter(i -> i.severity() == Severity.ERROR)
                    .forEach(i -> LOG.log(System.Logger.Level.WARNING, "teams4j: {0}", i));
        }
    }

    private static void warnAboutRetiredConnectorUrl(URI url) {
        String host = url.getHost();
        if (host == null) {
            return;
        }
        String lower = host.toLowerCase(Locale.ROOT);
        boolean retired =
                RETIRED_CONNECTOR_HOSTS.stream().anyMatch(known -> lower.equals(known) || lower.endsWith("." + known));
        if (retired) {
            LOG.log(
                    System.Logger.Level.WARNING,
                    "teams4j: {0} is a Microsoft 365 connector webhook host. Connectors were retired in May 2026"
                            + " and these URLs no longer deliver. Replace it with a Workflows webhook URL, created"
                            + " from the channel's Workflows menu.",
                    host);
        }
    }

    private WebhookResponse post(String body) {
        HttpExchange.Request request = request(measured(body));

        for (int attempt = 1; ; attempt++) {
            sleep(rateLimitDelay());

            HttpExchange.Response response;
            try {
                response = exchange(request, attempt);
            } catch (IOException e) {
                if (!retryable(e)) {
                    throw new WebhookTransportException("the webhook request failed", e, attempt);
                }
                RetryPolicy.Decision decision = retryPolicy.decideAfterTransportFailure(attempt);
                if (decision instanceof RetryPolicy.Decision.Retry retry) {
                    sleep(retry.delay());
                    continue;
                }
                throw new WebhookTransportException(
                        "the webhook request failed after " + attempt + " attempts", e, attempt);
            }

            RetryPolicy.Decision decision = retryPolicy.decide(
                    attempt,
                    response.statusCode(),
                    response.header("Retry-After").orElse(null));
            if (decision instanceof RetryPolicy.Decision.Deliver) {
                return new WebhookResponse(response.statusCode(), response.body(), attempt);
            }
            if (decision instanceof RetryPolicy.Decision.Retry retry) {
                sleep(retry.delay());
                continue;
            }
            RetryPolicy.Decision.GiveUp giveUp = (RetryPolicy.Decision.GiveUp) decision;
            throw new WebhookResponseException(response.statusCode(), response.body(), attempt, giveUp.retryAfter());
        }
    }

    /** {@code get} rather than {@code join}, so an interrupt is honoured and cancels the request in flight. */
    private HttpExchange.Response exchange(HttpExchange.Request request, int attempt) throws IOException {
        CompletableFuture<HttpExchange.Response> inFlight = transport.send(request);
        try {
            return inFlight.get();
        } catch (InterruptedException e) {
            inFlight.cancel(true);
            Thread.currentThread().interrupt();
            throw new WebhookTransportException("interrupted while sending to the webhook", e, attempt);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof IOException io) {
                throw io;
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new WebhookTransportException("the webhook request failed", cause, attempt);
        }
    }

    private CompletableFuture<WebhookResponse> postAsync(String body) {
        String payload;
        try {
            payload = measured(body);
        } catch (PayloadTooLargeException e) {
            return CompletableFuture.failedFuture(e);
        }
        return new AsyncSend(request(payload)).start();
    }

    private String measured(String body) {
        int size = body.getBytes(StandardCharsets.UTF_8).length;
        if (size > maxPayloadBytes) {
            throw new PayloadTooLargeException(size, maxPayloadBytes);
        }
        return body;
    }

    private HttpExchange.Request request(String payload) {
        // No charset parameter: application/json has none registered.
        return new HttpExchange.Request(
                "POST", url, Map.of("Content-Type", "application/json"), payload, requestTimeout);
    }

    /** The asynchronous driver loop, one instance per send. */
    private final class AsyncSend {

        private final HttpExchange.Request request;
        private final CompletableFuture<WebhookResponse> result = new CompletableFuture<>();

        private final AtomicReference<@Nullable CompletableFuture<?>> waitingOn = new AtomicReference<>();

        // The derived future is dropped on purpose: the listener only cancels what completion orphaned.
        @SuppressWarnings("FutureReturnValueIgnored")
        AsyncSend(HttpExchange.Request request) {
            this.request = request;
            result.whenComplete((response, failure) -> {
                if (result.isCancelled()) {
                    CompletableFuture<?> stage = waitingOn.getAndSet(null);
                    if (stage != null) {
                        stage.cancel(true);
                    }
                }
            });
        }

        CompletableFuture<WebhookResponse> start() {
            attempt(1);
            return result;
        }

        private void attempt(int attempt) {
            Duration pace;
            try {
                pace = rateLimitDelay();
            } catch (RuntimeException e) {
                result.completeExceptionally(e);
                return;
            }
            waitThen(pace, () -> exchange(attempt));
        }

        private void exchange(int attempt) {
            waitOn(transport.send(request), (response, failure) -> {
                if (response != null) {
                    onResponse(attempt, response);
                } else {
                    onFailure(attempt, failure);
                }
            });
        }

        private void onResponse(int attempt, HttpExchange.Response response) {
            RetryPolicy.Decision decision = retryPolicy.decide(
                    attempt,
                    response.statusCode(),
                    response.header("Retry-After").orElse(null));
            if (decision instanceof RetryPolicy.Decision.Deliver) {
                result.complete(new WebhookResponse(response.statusCode(), response.body(), attempt));
            } else if (decision instanceof RetryPolicy.Decision.Retry retry) {
                waitThen(retry.delay(), () -> attempt(attempt + 1));
            } else {
                RetryPolicy.Decision.GiveUp giveUp = (RetryPolicy.Decision.GiveUp) decision;
                result.completeExceptionally(new WebhookResponseException(
                        response.statusCode(), response.body(), attempt, giveUp.retryAfter()));
            }
        }

        private void onFailure(int attempt, @Nullable Throwable failure) {
            Throwable cause = unwrap(failure);
            if (!(cause instanceof IOException io)) {
                result.completeExceptionally(cause);
                return;
            }
            if (!retryable(io)) {
                result.completeExceptionally(
                        new WebhookTransportException("the webhook request failed", cause, attempt));
                return;
            }
            RetryPolicy.Decision decision = retryPolicy.decideAfterTransportFailure(attempt);
            if (decision instanceof RetryPolicy.Decision.Retry retry) {
                waitThen(retry.delay(), () -> attempt(attempt + 1));
            } else {
                result.completeExceptionally(new WebhookTransportException(
                        "the webhook request failed after " + attempt + " attempts", cause, attempt));
            }
        }

        private void waitThen(Duration wait, Runnable next) {
            waitOn(delay(wait), (ignored, failure) -> {
                if (failure != null) {
                    result.completeExceptionally(unwrap(failure));
                } else {
                    next.run();
                }
            });
        }

        /** The catch stops an exception from {@code next} vanishing into the dropped future and hanging the caller. */
        @SuppressWarnings("FutureReturnValueIgnored")
        private <T> void waitOn(CompletableFuture<T> stage, BiConsumer<@Nullable T, @Nullable Throwable> next) {
            waitingOn.set(stage);
            if (result.isDone()) {
                // Cancelled before this set, so the constructor's listener never saw this stage.
                stage.cancel(true);
                return;
            }
            stage.whenComplete((value, failure) -> {
                if (result.isDone()) {
                    return;
                }
                try {
                    next.accept(value, failure);
                } catch (RuntimeException e) {
                    result.completeExceptionally(e);
                }
            });
        }
    }

    /** A timed-out POST may have been delivered; retrying could post the card twice. */
    private static boolean retryable(IOException e) {
        return !(e instanceof HttpTimeoutException) && !(e instanceof ResponseTooLargeException);
    }

    private static Throwable unwrap(@Nullable Throwable failure) {
        if (failure == null) {
            return new IOException("the webhook request produced neither a response nor a failure");
        }
        Throwable cause = failure.getCause();
        return failure instanceof CompletionException && cause != null ? cause : failure;
    }

    private Duration rateLimitDelay() {
        return switch (rateLimitMode) {
            case OFF -> Duration.ZERO;
            case FAIL_FAST -> {
                Duration wait = rateLimiter.tryReserve();
                if (!wait.isZero()) {
                    throw new WebhookRateLimitException(wait);
                }
                yield Duration.ZERO;
            }
            case BLOCK -> rateLimiter.reserve();
        };
    }

    private void sleep(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return;
        }
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WebhookTransportException("interrupted while waiting to send to the webhook", e, 0);
        }
    }

    private CompletableFuture<Void> delay(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return CompletableFuture.completedFuture(null);
        }
        return delayer.delay(duration);
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    @FunctionalInterface
    interface Delayer {
        CompletableFuture<Void> delay(Duration duration);
    }

    /** Configures a {@link WorkflowsWebhookClient}. Every setting has a working default. */
    public static final class Builder {

        private final URI url;
        private @Nullable HttpTransport transport;
        private @Nullable CardWriter cardWriter;
        private ValidationMode validationMode = ValidationMode.ENFORCE;
        private RateLimitMode rateLimitMode = RateLimitMode.BLOCK;
        private double permitsPerSecond = TeamsLimits.WEBHOOK_REQUESTS_PER_SECOND;
        private int maxAttempts = 3;
        private Duration initialBackoff = Duration.ofMillis(500);
        private Duration maxBackoff = Duration.ofSeconds(30);
        private Duration requestTimeout = Duration.ofSeconds(10);
        private Duration connectTimeout = Duration.ofSeconds(10);
        private int maxPayloadBytes = TeamsLimits.WEBHOOK_MAX_PAYLOAD_BYTES;

        private LongSupplier nanoTime = System::nanoTime;
        private DoubleSupplier random = () -> ThreadLocalRandom.current().nextDouble();
        private Clock clock = Clock.systemUTC();
        private Sleeper sleeper = duration -> Thread.sleep(duration.toMillis(), duration.toNanosPart() % 1_000_000);
        private Delayer delayer = duration -> CompletableFuture.runAsync(
                () -> {}, CompletableFuture.delayedExecutor(duration.toNanos(), TimeUnit.NANOSECONDS));
        private boolean allowPlainHttp;

        private Builder(URI url) {
            this.url = Objects.requireNonNull(url, "url");
        }

        /** The HTTP transport. Defaults to the JDK client, created with {@link #connectTimeout}. */
        public Builder transport(HttpTransport transport) {
            this.transport = Objects.requireNonNull(transport, "transport");
            return this;
        }

        /** The JDK client to use, wrapped as a transport. */
        public Builder httpClient(HttpClient httpClient) {
            return transport(HttpTransport.jdk(Objects.requireNonNull(httpClient, "httpClient"), MAX_RESPONSE_BYTES));
        }

        /** The binding that turns a card into JSON. Defaults to {@link CardWriter#discover()}. */
        public Builder cardWriter(CardWriter cardWriter) {
            this.cardWriter = Objects.requireNonNull(cardWriter, "cardWriter");
            return this;
        }

        /** What to do with validation findings. Defaults to {@link ValidationMode#ENFORCE}. */
        public Builder validation(ValidationMode mode) {
            this.validationMode = Objects.requireNonNull(mode, "mode");
            return this;
        }

        /** What to do when sending would exceed the rate. Defaults to {@link RateLimitMode#BLOCK}. */
        public Builder rateLimit(RateLimitMode mode) {
            this.rateLimitMode = Objects.requireNonNull(mode, "mode");
            return this;
        }

        /** The rate to pace requests at. Defaults to {@link TeamsLimits#WEBHOOK_REQUESTS_PER_SECOND}. */
        public Builder permitsPerSecond(double permitsPerSecond) {
            TokenBucket.checkRate(permitsPerSecond);
            this.permitsPerSecond = permitsPerSecond;
            return this;
        }

        /** Total HTTP attempts, the first one included. Defaults to 3; 1 disables retrying. */
        public Builder maxAttempts(int maxAttempts) {
            if (maxAttempts < 1) {
                throw new IllegalArgumentException("maxAttempts must be at least 1 but was " + maxAttempts);
            }
            this.maxAttempts = maxAttempts;
            return this;
        }

        /** The backoff ceiling for the first retry, doubling thereafter. Defaults to 500ms. */
        public Builder initialBackoff(Duration initialBackoff) {
            this.initialBackoff = Durations.backoff("initialBackoff", initialBackoff);
            return this;
        }

        /** The longest wait between attempts. Defaults to 30s; a longer {@code Retry-After} stops the retrying. */
        public Builder maxBackoff(Duration maxBackoff) {
            this.maxBackoff = Durations.backoff("maxBackoff", maxBackoff);
            return this;
        }

        /** Per-request timeout. Defaults to 10s. */
        public Builder requestTimeout(Duration requestTimeout) {
            this.requestTimeout = Durations.timeout("requestTimeout", requestTimeout);
            return this;
        }

        /** Connection timeout for the default transport. Defaults to 10s; ignored with your own. */
        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = Durations.timeout("connectTimeout", connectTimeout);
            return this;
        }

        /**
         * The size a message may not exceed. Defaults to {@link TeamsLimits#WEBHOOK_MAX_PAYLOAD_BYTES}; Teams answers
         * a larger payload {@code 202} and drops it.
         */
        public Builder maxPayloadBytes(int maxPayloadBytes) {
            if (maxPayloadBytes < 1) {
                throw new IllegalArgumentException("maxPayloadBytes must be positive but was " + maxPayloadBytes);
            }
            this.maxPayloadBytes = maxPayloadBytes;
            return this;
        }

        // Test seams, package-private on purpose.

        Builder nanoTime(LongSupplier nanoTime) {
            this.nanoTime = nanoTime;
            return this;
        }

        Builder random(DoubleSupplier random) {
            this.random = random;
            return this;
        }

        Builder clock(Clock clock) {
            this.clock = clock;
            return this;
        }

        Builder sleeper(Sleeper sleeper) {
            this.sleeper = sleeper;
            return this;
        }

        Builder delayer(Delayer delayer) {
            this.delayer = delayer;
            return this;
        }

        /** Lifts the https requirement. For development and testing only: the URL carries its signature. */
        public Builder allowPlainHttp() {
            this.allowPlainHttp = true;
            return this;
        }

        public WorkflowsWebhookClient build() {
            if (!"https".equalsIgnoreCase(url.getScheme())) {
                if (!allowPlainHttp) {
                    throw new IllegalArgumentException("a Teams webhook URL must be https but was " + url.getScheme());
                }
                LOG.log(
                        System.Logger.Level.WARNING,
                        "teams4j: sending to {0} over {1} because allowPlainHttp() was set. A webhook URL carries its"
                                + " signature in the query string, so anything on the path can write into the"
                                + " channel. Never do this outside development.",
                        url.getHost(),
                        url.getScheme());
            }
            // The JDK client would refuse it at send time, quoting the whole URL.
            if (url.getHost() == null) {
                throw new IllegalArgumentException("the webhook URL has no host the HTTP client can use");
            }
            return new WorkflowsWebhookClient(this);
        }
    }
}
