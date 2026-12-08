package io.github.teams4j.webhook;

/** The serialised message is larger than a webhook accepts, and was not sent. */
public final class PayloadTooLargeException extends WebhookException {

    private static final long serialVersionUID = 1L;

    private final int sizeBytes;
    private final int limitBytes;

    PayloadTooLargeException(int sizeBytes, int limitBytes) {
        super("message is " + sizeBytes + " bytes, above the " + limitBytes + " byte limit a Teams webhook accepts");
        this.sizeBytes = sizeBytes;
        this.limitBytes = limitBytes;
    }

    /** Size of the serialised message, in UTF-8 bytes. */
    public int sizeBytes() {
        return sizeBytes;
    }

    public int limitBytes() {
        return limitBytes;
    }
}
