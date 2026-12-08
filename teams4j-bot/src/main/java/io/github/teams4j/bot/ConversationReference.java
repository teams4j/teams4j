package io.github.teams4j.bot;

import java.net.URI;
import java.util.Objects;

/**
 * Where to send: the Connector endpoint Teams named for a conversation, and the conversation.
 *
 * @param serviceUrl without a trailing slash
 */
public record ConversationReference(URI serviceUrl, String conversationId) {

    public ConversationReference {
        Objects.requireNonNull(serviceUrl, "serviceUrl");
        Objects.requireNonNull(conversationId, "conversationId");
        serviceUrl = normalise(serviceUrl);
    }

    /** Parses the service URL, surrounding whitespace ignored. */
    public static ConversationReference of(String serviceUrl, String conversationId) {
        return new ConversationReference(
                URI.create(Objects.requireNonNull(serviceUrl, "serviceUrl").trim()), conversationId);
    }

    /**
     * The conversation without the {@code ;messageid=…} suffix: posting to it starts a new post, not a thread reply.
     */
    public ConversationReference withoutMessageId() {
        int at = conversationId.indexOf(";messageid=");
        return at < 0 ? this : new ConversationReference(serviceUrl, conversationId.substring(0, at));
    }

    /** Whether the id points into a message's thread rather than at the conversation itself. */
    public boolean isThread() {
        return conversationId.contains(";messageid=");
    }

    static URI normalise(URI serviceUrl) {
        String text = serviceUrl.toString();
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '/') {
            end--;
        }
        return end == text.length() ? serviceUrl : URI.create(text.substring(0, end));
    }
}
