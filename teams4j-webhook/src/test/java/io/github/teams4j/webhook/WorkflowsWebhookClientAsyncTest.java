package io.github.teams4j.webhook;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.github.teams4j.cards.AdaptiveCard;
import io.github.teams4j.cards.dsl.Actions;
import io.github.teams4j.cards.dsl.Cards;
import io.github.teams4j.http.HttpExchange;
import io.github.teams4j.http.HttpTransport;
import io.github.teams4j.teams.profile.TeamsLimits;

class WorkflowsWebhookClientAsyncTest {

    private static final String PATH = "/workflows/abc/triggers/manual/paths/invoke";

    private WireMockServer server;

    @BeforeEach
    void startServer() {
        server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop();
    }

    private static AdaptiveCard card() {
        return Cards.webhookCard().text("Deploy failed").build();
    }

    private WorkflowsWebhookClient.Builder recording(AtomicLong nanos, List<Duration> waits) {
        return WorkflowsWebhookClient.builder(URI.create(server.baseUrl() + PATH))
                .allowPlainHttp()
                .nanoTime(nanos::get)
                .random(() -> 1.0)
                .sleeper(duration -> {
                    waits.add(duration);
                    nanos.addAndGet(duration.toNanos());
                })
                .delayer(duration -> {
                    waits.add(duration);
                    nanos.addAndGet(duration.toNanos());
                    return completed();
                });
    }

    private static CompletableFuture<Void> completed() {
        CompletableFuture<Void> done = new CompletableFuture<>();
        done.complete(null);
        return done;
    }

    private WorkflowsWebhookClient.Builder stubbed() {
        return recording(new AtomicLong(), new ArrayList<>());
    }

    private static Throwable failureOf(CompletableFuture<?> future) {
        Throwable thrown = catchThrowable(future::join);
        assertThat(thrown).as("the send should have failed").isInstanceOf(CompletionException.class);
        return Objects.requireNonNull(thrown.getCause(), "a CompletionException always has a cause");
    }

    @Nested
    class TransportFailures {

        private WorkflowsWebhookClient.Builder failing(Throwable failure) {
            return stubbed().transport(request -> CompletableFuture.failedFuture(failure));
        }

        @Test
        void aConnectionFailureIsRetriedUntilTheAttemptsAreSpent() {
            assertThat(failureOf(failing(new IOException("reset")).build().sendAsync(card())))
                    .isInstanceOf(WebhookTransportException.class)
                    .hasMessage("the webhook request failed after 3 attempts");
        }

        @Test
        void aTransportsOwnRuntimeFailureComesOutAsItIs() {
            IllegalStateException broken = new IllegalStateException("pool closed");

            assertThat(failureOf(failing(broken).build().sendAsync(card()))).isSameAs(broken);
        }

        @Test
        void aTransportThatThrowsInsteadOfFailingItsFutureEndsTheSendToo() {
            IllegalStateException broken = new IllegalStateException("pool closed");
            WorkflowsWebhookClient client = stubbed()
                    .transport(request -> {
                        throw broken;
                    })
                    .build();

            assertThat(failureOf(client.sendAsync(card()))).isSameAs(broken);
        }

        @Test
        void aSchedulerThatFailsEndsTheSend() {
            IllegalStateException stopped = new IllegalStateException("scheduler stopped");
            WorkflowsWebhookClient client = failing(new IOException("reset"))
                    .delayer(duration -> CompletableFuture.failedFuture(stopped))
                    .build();

            assertThat(failureOf(client.sendAsync(card()))).isSameAs(stopped);
        }
    }

    @Test
    void sendsTheSameEnvelopeTheBlockingPathWouldAndCompletesWithTheResponse() {
        server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(202)));

        WebhookResponse response = stubbed().build().sendAsync(card()).join();

        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.attempts()).isEqualTo(1);
        server.verify(postRequestedFor(urlEqualTo(PATH))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(matchingJsonPath(
                        "$.attachments[0].contentType", equalTo("application/vnd.microsoft.card.adaptive"))));
    }

    @Test
    void acceptsAWebhookBoundBuilderDirectly() {
        server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200)));

        stubbed()
                .build()
                .sendAsync(Cards.webhookCard().text("hi").openUrl("Logs", "https://example.com"))
                .join();

        server.verify(postRequestedFor(urlEqualTo(PATH))
                .withRequestBody(
                        matchingJsonPath("$.attachments[0].content.actions[0].type", equalTo("Action.OpenUrl"))));
    }

    @Nested
    class FailuresArriveThroughTheFuture {

        @Test
        void aRefusedCardDoesNotThrowAtTheCallSite() {
            AdaptiveCard card = Cards.card()
                    .showCard("More", inner -> inner.action(Actions.submit("Approve")))
                    .build();

            CompletableFuture<WebhookResponse> sending = stubbed().build().sendAsync(card);

            assertThat(sending).isCompletedExceptionally();
            assertThat(failureOf(sending)).isInstanceOf(CardValidationException.class);
            server.verify(0, postRequestedFor(urlEqualTo(PATH)));
        }

        @Test
        void anOversizedMessageDoesNotThrowAtTheCallSite() {
            AdaptiveCard big = Cards.webhookCard().text("x".repeat(40_000)).build();

            CompletableFuture<WebhookResponse> sending = stubbed().build().sendAsync(big);

            assertThat(failureOf(sending))
                    .isInstanceOf(PayloadTooLargeException.class)
                    .hasMessageContaining(String.valueOf(TeamsLimits.WEBHOOK_MAX_PAYLOAD_BYTES));
            server.verify(0, postRequestedFor(urlEqualTo(PATH)));
        }

        @Test
        @SuppressWarnings("NullAway") // Deliberately breaks the non-null contract, which is the case under test.
        void aNullCardStillThrowsWhereItIsPassed() {
            assertThatThrownBy(() -> stubbed().build().sendAsync((AdaptiveCard) null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Test
    void cancellingStopsTheLoopAndTheStageItWasWaitingOn() throws InterruptedException {
        server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(503)));
        CompletableFuture<Void> backoff = new CompletableFuture<>();
        CountDownLatch waiting = new CountDownLatch(1);

        CompletableFuture<WebhookResponse> sending = stubbed()
                .rateLimit(RateLimitMode.OFF)
                .delayer(duration -> {
                    waiting.countDown();
                    return backoff;
                })
                .build()
                .sendAsync(card());

        assertThat(waiting.await(10, TimeUnit.SECONDS))
                .as("the first attempt failed and the retry is waiting on the backoff")
                .isTrue();
        assertThat(sending.cancel(true)).isTrue();

        assertThat(backoff).as("the pending wait is cancelled with the send").isCancelled();
        server.verify(1, postRequestedFor(urlEqualTo(PATH)));
    }

    @Test
    void aBlockingSendAndAnAsynchronousOneArePacedAgainstEachOther() {
        server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200)));
        List<Duration> waits = new ArrayList<>();
        WorkflowsWebhookClient client = recording(new AtomicLong(), waits).build();

        client.send(card());
        client.sendAsync(card()).join();

        assertThat(waits)
                .as("the blocking send took the free permit, so the asynchronous one waits its turn")
                .containsExactly(Duration.ofMillis(250));
    }

    @Test
    void aLongRetryChainStillEndsAtMaxAttempts() {
        server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(503)));

        Throwable failure = failureOf(
                stubbed().rateLimit(RateLimitMode.OFF).maxAttempts(50).build().sendAsync(card()));

        assertThat(failure).isInstanceOf(WebhookResponseException.class);
        assertThat(((WebhookResponseException) failure).attempts()).isEqualTo(50);
        server.verify(50, postRequestedFor(urlEqualTo(PATH)));
    }

    @Nested
    class SameDecisions {

        @Test
        void a429WithARetryAfterIsWaitedOutAndRetried() {
            Outcome agreed = agreed(() -> throttleThenAccept("2"), builder -> builder.rateLimit(RateLimitMode.OFF), 1);

            assertThat(agreed.kind()).isEqualTo("ok");
            assertThat(agreed.statusCode()).isEqualTo(200);
            assertThat(agreed.attempts()).isEqualTo(2);
            assertThat(agreed.waits()).containsExactly(Duration.ofSeconds(2));
        }

        @Test
        void aServerErrorIsRetriedWithGrowingBackoffUntilTheAttemptsAreSpent() {
            Outcome agreed = agreed(
                    () -> server.stubFor(
                            post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(500))),
                    builder -> builder.rateLimit(RateLimitMode.OFF),
                    1);

            assertThat(agreed.kind()).isEqualTo("WebhookResponseException");
            assertThat(agreed.statusCode()).isEqualTo(500);
            assertThat(agreed.attempts()).isEqualTo(3);
            assertThat(agreed.requests()).isEqualTo(3);
            assertThat(agreed.waits()).containsExactly(Duration.ofMillis(500), Duration.ofSeconds(1));
        }

        @Test
        void aRetryAfterLongerThanMaxBackoffEndsTheSendRatherThanWaiting() {
            Outcome agreed = agreed(
                    () -> server.stubFor(post(urlEqualTo(PATH))
                            .willReturn(aResponse().withStatus(429).withHeader("Retry-After", "600"))),
                    builder -> builder.rateLimit(RateLimitMode.OFF),
                    1);

            assertThat(agreed.kind()).isEqualTo("WebhookResponseException");
            assertThat(agreed.retryAfter()).isEqualTo(Duration.ofMinutes(10));
            assertThat(agreed.attempts()).isEqualTo(1);
            assertThat(agreed.requests()).isEqualTo(1);
            assertThat(agreed.waits()).isEmpty();
        }

        @Test
        void failFastRefusesTheSecondSendInsteadOfPacingIt() {
            Outcome agreed = agreed(
                    () -> server.stubFor(
                            post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200))),
                    builder -> builder.rateLimit(RateLimitMode.FAIL_FAST),
                    2);

            assertThat(agreed.kind()).isEqualTo("WebhookRateLimitException");
            assertThat(agreed.retryAfter()).isEqualTo(Duration.ofMillis(250));
            assertThat(agreed.requests())
                    .as("only the first send reached the wire")
                    .isEqualTo(1);
        }

        @Test
        void aClientErrorIsNotRetriedByEitherPath() {
            Outcome agreed = agreed(
                    () -> server.stubFor(post(urlEqualTo(PATH))
                            .willReturn(aResponse().withStatus(404).withBody("no such workflow"))),
                    UnaryOperator.identity(),
                    1);

            assertThat(agreed.kind()).isEqualTo("WebhookResponseException");
            assertThat(agreed.statusCode()).isEqualTo(404);
            assertThat(agreed.attempts()).isEqualTo(1);
            assertThat(agreed.requests()).isEqualTo(1);
        }

        @Test
        void theLimiterIsConsultedBeforeARetryToo() {
            Outcome agreed =
                    agreed(() -> throttleThenAccept(null), builder -> builder.initialBackoff(Duration.ofMillis(10)), 1);

            assertThat(agreed.kind()).isEqualTo("ok");
            assertThat(agreed.attempts()).isEqualTo(2);
            assertThat(agreed.waits())
                    .as("the backoff, then the rest of the limiter's interval")
                    .containsExactly(Duration.ofMillis(10), Duration.ofMillis(240));
        }

        @Test
        void aBackoffLongerThanThePacingIntervalAbsorbsIt() {
            Outcome agreed = agreed(() -> throttleThenAccept(null), UnaryOperator.identity(), 1);

            assertThat(agreed.kind()).isEqualTo("ok");
            assertThat(agreed.attempts()).isEqualTo(2);
            assertThat(agreed.waits())
                    .as("the 500ms backoff already covered the 250ms slot")
                    .containsExactly(Duration.ofMillis(500));
        }

        private void throttleThenAccept(@Nullable String retryAfter) {
            var throttled = aResponse().withStatus(429);
            if (retryAfter != null) {
                throttled = throttled.withHeader("Retry-After", retryAfter);
            }
            server.stubFor(post(urlEqualTo(PATH))
                    .inScenario("throttle")
                    .whenScenarioStateIs(Scenario.STARTED)
                    .willReturn(throttled)
                    .willSetStateTo("ok"));
            server.stubFor(post(urlEqualTo(PATH))
                    .inScenario("throttle")
                    .whenScenarioStateIs("ok")
                    .willReturn(aResponse().withStatus(200)));
        }

        private Outcome agreed(Runnable stub, UnaryOperator<WorkflowsWebhookClient.Builder> config, int sends) {
            Outcome blocking = run(stub, config, sends, client -> client.send(card()));
            Outcome async =
                    run(stub, config, sends, client -> client.sendAsync(card()).join());

            assertThat(async)
                    .as("send and sendAsync must reach the same outcome by the same route")
                    .isEqualTo(blocking);
            return blocking;
        }

        private Outcome run(
                Runnable stub,
                UnaryOperator<WorkflowsWebhookClient.Builder> config,
                int sends,
                Function<WorkflowsWebhookClient, WebhookResponse> send) {
            server.resetAll();
            stub.run();

            List<Duration> waits = new ArrayList<>();
            WorkflowsWebhookClient client =
                    config.apply(recording(new AtomicLong(), waits)).build();

            Outcome last = null;
            for (int i = 0; i < sends; i++) {
                last = outcomeOf(client, send, waits);
            }
            return Objects.requireNonNull(last, "sends must be at least 1");
        }

        private Outcome outcomeOf(
                WorkflowsWebhookClient client,
                Function<WorkflowsWebhookClient, WebhookResponse> send,
                List<Duration> waits) {
            try {
                WebhookResponse response = send.apply(client);
                return new Outcome("ok", response.statusCode(), response.attempts(), null, List.copyOf(waits), count());
            } catch (CompletionException wrapped) {
                return describe(Objects.requireNonNull(wrapped.getCause()), waits);
            } catch (RuntimeException thrown) {
                return describe(thrown, waits);
            }
        }

        private int count() {
            return server.countRequestsMatching(
                            postRequestedFor(urlEqualTo(PATH)).build())
                    .getCount();
        }

        private Outcome describe(Throwable failure, List<Duration> waits) {
            String kind = failure.getClass().getSimpleName();
            if (failure instanceof WebhookResponseException response) {
                return new Outcome(
                        kind,
                        response.statusCode(),
                        response.attempts(),
                        response.retryAfter(),
                        List.copyOf(waits),
                        count());
            }
            if (failure instanceof WebhookRateLimitException limited) {
                return new Outcome(kind, 0, 0, limited.retryAfter(), List.copyOf(waits), count());
            }
            if (failure instanceof WebhookTransportException transport) {
                return new Outcome(kind, 0, transport.attempts(), null, List.copyOf(waits), count());
            }
            return new Outcome(kind, 0, 0, null, List.copyOf(waits), count());
        }
    }

    /** The recording seams cannot tell a sleep from a delay, so here the blocking seams throw instead. */
    @Nested
    class TheAsynchronousPathNeverBlocks {

        private WorkflowsWebhookClient.Builder refusingToBlock(AtomicLong nanos, List<Duration> waits) {
            return sleepIsForbidden(nanos)
                    .transport(new RefusesToBeWaitedOn(HttpTransport.jdk(java.net.http.HttpClient.newHttpClient())))
                    .delayer(duration -> {
                        waits.add(duration);
                        nanos.addAndGet(duration.toNanos());
                        return completed();
                    });
        }

        private WorkflowsWebhookClient.Builder sleepIsForbidden(AtomicLong nanos) {
            return WorkflowsWebhookClient.builder(URI.create(server.baseUrl() + PATH))
                    .allowPlainHttp()
                    .nanoTime(nanos::get)
                    .random(() -> 1.0)
                    .sleeper(duration -> {
                        throw new AssertionError("blocked in Thread.sleep for " + duration);
                    });
        }

        private void stubWarmupThenOneRetry() {
            server.stubFor(post(urlEqualTo(PATH))
                    .inScenario("guard")
                    .whenScenarioStateIs(Scenario.STARTED)
                    .willReturn(aResponse().withStatus(200))
                    .willSetStateTo("warmed"));
            server.stubFor(post(urlEqualTo(PATH))
                    .inScenario("guard")
                    .whenScenarioStateIs("warmed")
                    .willReturn(aResponse().withStatus(429))
                    .willSetStateTo("retried"));
            server.stubFor(post(urlEqualTo(PATH))
                    .inScenario("guard")
                    .whenScenarioStateIs("retried")
                    .willReturn(aResponse().withStatus(200)));
        }

        @Test
        void pacingAndBackoffAreWaitedOnWithoutBlocking() {
            stubWarmupThenOneRetry();
            AtomicLong nanos = new AtomicLong();
            List<Duration> waits = new ArrayList<>();
            WorkflowsWebhookClient client = refusingToBlock(nanos, waits).build();

            client.sendAsync(card()).join(); // takes the free permit, so the next send owes a pace
            WebhookResponse response = client.sendAsync(card()).join();

            assertThat(response.attempts()).as("the 429 was retried").isEqualTo(2);
            assertThat(waits)
                    .as("the pace and the backoff were both waited on, and both on the scheduler")
                    .hasSize(2);
            assertThat(waits.get(0)).as("four per second is one every 250ms").isEqualTo(Duration.ofMillis(250));
            assertThat(waits.get(1)).as("the backoff after the 429").isPositive();
        }

        @Test
        void theBlockingPathTripsTheHttpGuard() {
            server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200)));
            WorkflowsWebhookClient client =
                    refusingToBlock(new AtomicLong(), new ArrayList<>()).build();

            assertThatThrownBy(() -> client.send(card()))
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("blocked in CompletableFuture.get");
        }

        @Test
        void theBlockingPathTripsTheSleepGuard() {
            server.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200)));
            WorkflowsWebhookClient client = sleepIsForbidden(new AtomicLong()).build();

            client.send(card()); // the free permit, owing no wait
            assertThatThrownBy(() -> client.send(card()))
                    .as("the second send owes a pace, and the blocking path sleeps it")
                    .isInstanceOf(AssertionError.class)
                    .hasMessageContaining("blocked in Thread.sleep");
        }
    }

    private record Outcome(
            String kind,
            int statusCode,
            int attempts,
            @Nullable Duration retryAfter,
            List<Duration> waits,
            int requests) {}

    /** A real transport whose futures throw on {@code get} and {@code join}. */
    private static final class RefusesToBeWaitedOn implements HttpTransport {

        private final HttpTransport delegate;

        RefusesToBeWaitedOn(HttpTransport delegate) {
            this.delegate = delegate;
        }

        @Override
        @SuppressWarnings("FutureReturnValueIgnored")
        public CompletableFuture<HttpExchange.Response> send(HttpExchange.Request request) {
            // Derived futures are plain, so only waiting on the one handed out trips the guard.
            CompletableFuture<HttpExchange.Response> guarded = new CompletableFuture<>() {
                @Override
                public HttpExchange.Response join() {
                    throw new AssertionError("the asynchronous path blocked in CompletableFuture.join");
                }

                @Override
                public HttpExchange.Response get() {
                    throw new AssertionError("the asynchronous path blocked in CompletableFuture.get");
                }

                @Override
                public HttpExchange.Response get(long timeout, TimeUnit unit) {
                    throw new AssertionError("the asynchronous path blocked in CompletableFuture.get");
                }
            };
            CompletableFuture<HttpExchange.Response> real = delegate.send(request);
            real.whenComplete((response, failure) -> {
                if (failure != null) {
                    guarded.completeExceptionally(failure);
                } else {
                    guarded.complete(response);
                }
            });
            guarded.whenComplete((response, failure) -> {
                if (guarded.isCancelled()) {
                    real.cancel(true);
                }
            });
            return guarded;
        }
    }
}
