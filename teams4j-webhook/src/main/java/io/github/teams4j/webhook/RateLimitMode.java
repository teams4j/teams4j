package io.github.teams4j.webhook;

/** What the client does when sending would exceed the webhook's request rate. */
public enum RateLimitMode {

    /** Wait until a slot is free. The default. */
    BLOCK,

    /** Throw {@link WebhookRateLimitException} straight away. */
    FAIL_FAST,

    /** Do not rate limit. Simultaneous requests are answered {@code 202} and partly discarded, so pace them. */
    OFF
}
