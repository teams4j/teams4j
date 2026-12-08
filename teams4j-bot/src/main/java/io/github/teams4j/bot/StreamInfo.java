package io.github.teams4j.bot;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * The {@code streaminfo} entity of a streamed reply; {@link MessageStream} writes these.
 *
 * @param streamType {@link #INFORMATIVE}, {@link #STREAMING} or {@link #FINAL}
 * @param streamId the id the Connector returned for the first activity of the stream; null on that first one
 * @param streamSequence 1 on the first activity and one more on each after it; null on the final one
 */
public record StreamInfo(
        String streamType,
        @Nullable String streamId,
        @Nullable Integer streamSequence) {

    /** A status line shown before any content, such as "Searching…". */
    public static final String INFORMATIVE = "informative";

    /** The text so far. */
    public static final String STREAMING = "streaming";

    /** The finished message. */
    public static final String FINAL = "final";

    public CardValue toEntity() {
        Json.ObjectBuilder out = new Json.ObjectBuilder()
                .put("type", "streaminfo")
                .put("streamId", streamId)
                .put("streamType", streamType);
        if (streamSequence != null) {
            out.put("streamSequence", CardValue.of((long) streamSequence));
        }
        return out.build();
    }
}
