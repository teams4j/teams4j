package io.github.teams4j.bot;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * A reply Teams shows while it is being written; from {@link ConnectorClient#stream(Activity)}, inside the
 * handler of the message being answered.
 *
 * <p>Teams takes one request a second, so {@link #append} sends at most that often; a stream ends ten
 * minutes after its first request. Calls block; the methods are synchronized.
 */
public final class MessageStream {

    static final Duration MIN_INTERVAL = Duration.ofSeconds(1);

    private final ConnectorClient connector;
    private final ConversationReference to;
    private final @Nullable String replyToId;
    private final Clock clock;
    private final StringBuilder text = new StringBuilder();
    private @Nullable String streamId;
    private int sequence;
    private long lastSentAt;
    private boolean closed;

    MessageStream(ConnectorClient connector, ConversationReference to, @Nullable String replyToId, Clock clock) {
        this.connector = connector;
        this.to = Objects.requireNonNull(to, "to");
        this.replyToId = replyToId;
        this.clock = clock;
    }

    /**
     * Shows a status line of up to 1000 characters in place of the previous one.
     *
     * @throws IllegalStateException once text has been appended
     */
    public synchronized MessageStream inform(String status) {
        Objects.requireNonNull(status, "status");
        requireOpen();
        if (!text.isEmpty()) {
            throw new IllegalStateException("a status line cannot follow the text of the message");
        }
        send(StreamInfo.INFORMATIVE, status);
        return this;
    }

    /** Adds to the text, and sends all of it so far unless the last request was under a second ago. */
    public synchronized MessageStream append(String delta) {
        Objects.requireNonNull(delta, "delta");
        requireOpen();
        text.append(delta);
        if (!text.isEmpty() && (streamId == null || clock.millis() - lastSentAt >= MIN_INTERVAL.toMillis())) {
            send(StreamInfo.STREAMING, text.toString());
        }
        return this;
    }

    /** The text appended so far. */
    public synchronized String text() {
        return text.toString();
    }

    /** Ends the stream with the appended text as the message. */
    public synchronized ResourceResponse close() {
        return close(Activity.message(text.toString()));
    }

    /** Ends the stream with this message; without text of its own it carries the appended text. */
    public synchronized ResourceResponse close(Activity last) {
        Objects.requireNonNull(last, "last");
        requireOpen();
        Activity.Builder message = last.toBuilder().type(ActivityTypes.MESSAGE);
        if (last.text() == null && !text.isEmpty()) {
            message.text(text.toString());
        }
        if (last.replyToId() == null) {
            message.replyToId(replyToId);
        }
        if (streamId != null) {
            List<CardValue> entities = new ArrayList<>(last.entities() == null ? List.of() : last.entities());
            entities.add(new StreamInfo(StreamInfo.FINAL, streamId, null).toEntity());
            message.entities(entities);
        }
        closed = true;
        return connector.sendActivity(to, message.build());
    }

    private void send(String streamType, String content) {
        Activity chunk = Activity.builder()
                .type(ActivityTypes.TYPING)
                .text(content)
                .replyToId(replyToId)
                .entities(List.of(new StreamInfo(streamType, streamId, ++sequence).toEntity()))
                .build();
        String id = connector.sendActivity(to, chunk).id();
        if (streamId == null) {
            if (id == null) {
                throw new IllegalStateException("the Connector returned no id for the first activity of the stream");
            }
            streamId = id;
        }
        lastSentAt = clock.millis();
    }

    private void requireOpen() {
        if (closed) {
            throw new IllegalStateException("the stream is closed");
        }
    }
}
