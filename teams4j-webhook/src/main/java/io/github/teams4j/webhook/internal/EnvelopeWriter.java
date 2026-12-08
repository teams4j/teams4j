package io.github.teams4j.webhook.internal;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardWriter;
import io.github.teams4j.webhook.WebhookMessage;

/** Writes the webhook envelope around a card without a JSON library; output stays byte-identical to Jackson's. */
public final class EnvelopeWriter {

    private final CardWriter cards;

    public EnvelopeWriter(CardWriter cards) {
        this.cards = Objects.requireNonNull(cards, "cards");
    }

    public String write(WebhookMessage message) {
        Objects.requireNonNull(message, "message");
        StringBuilder out = new StringBuilder(256);
        out.append("{\"type\":");
        escape(out, message.type());
        out.append(",\"attachments\":");
        List<WebhookMessage.Attachment> attachments = message.attachments();
        if (attachments == null) {
            // JSON null rather than omitted, as Jackson did.
            out.append("null");
        } else {
            out.append('[');
            for (int i = 0; i < attachments.size(); i++) {
                if (i > 0) {
                    out.append(',');
                }
                attachment(out, attachments.get(i));
            }
            out.append(']');
        }
        return out.append('}').toString();
    }

    private void attachment(StringBuilder out, WebhookMessage.Attachment attachment) {
        out.append("{\"contentType\":");
        escape(out, attachment.contentType());
        // Always present: the documented envelope carries the key explicitly.
        out.append(",\"contentUrl\":");
        String contentUrl = attachment.contentUrl();
        if (contentUrl == null) {
            out.append("null");
        } else {
            escape(out, contentUrl);
        }
        out.append(",\"content\":").append(cards.write(attachment.content())).append('}');
    }

    /** Appends a JSON string literal, escaping only what RFC 8259 requires. */
    public static void escape(StringBuilder out, @Nullable String value) {
        if (value == null) {
            out.append("null");
            return;
        }
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        // Upper-case hex, as Jackson emits.
                        out.append(String.format(Locale.ROOT, "\\u%04X", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
