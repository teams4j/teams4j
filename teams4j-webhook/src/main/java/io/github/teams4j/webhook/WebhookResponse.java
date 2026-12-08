package io.github.teams4j.webhook;

/**
 * A successful response from a Workflows webhook.
 *
 * @param statusCode the HTTP status, always 2xx
 * @param body the response body, usually empty
 * @param attempts requests made, including the one that succeeded
 */
public record WebhookResponse(int statusCode, String body, int attempts) {}
