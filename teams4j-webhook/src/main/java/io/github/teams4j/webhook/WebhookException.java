package io.github.teams4j.webhook;

/** Base class for everything {@link WorkflowsWebhookClient#send} throws. */
public abstract class WebhookException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected WebhookException(String message) {
        super(message);
    }

    protected WebhookException(String message, Throwable cause) {
        super(message, cause);
    }
}
