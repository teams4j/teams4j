package io.github.teams4j.bot;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * A button outside an Adaptive Card.
 *
 * @param type {@code openUrl}, {@code imBack}, {@code messageBack}, {@code signin} or {@code Action.Submit}
 * @param value the URL for {@code openUrl} and {@code signin}, the text for {@code imBack}
 * @param data the {@code value} of an {@code Action.Submit}; written when {@code value} is null
 */
public record CardAction(
        String type,
        @Nullable String title,
        @Nullable String value,
        @Nullable CardValue data) {

    public CardAction {
        Objects.requireNonNull(type, "type");
    }

    public CardAction(String type, @Nullable String title, @Nullable String value) {
        this(type, title, value, null);
    }

    /** A button that opens the URL. */
    public static CardAction openUrl(String title, String url) {
        return new CardAction("openUrl", Objects.requireNonNull(title, "title"), Objects.requireNonNull(url, "url"));
    }

    /** A button that sends its title as the user's message. */
    public static CardAction imBack(String title) {
        return imBack(title, title);
    }

    /** A button that sends {@code text} as the user's message. */
    public static CardAction imBack(String title, String text) {
        return new CardAction("imBack", Objects.requireNonNull(title, "title"), Objects.requireNonNull(text, "text"));
    }

    /**
     * A button that comes back as the {@link InvokeNames#SUGGESTED_ACTION_SUBMIT} invoke, {@code data} as its value.
     * Teams on the web did not show it as a suggested action as of December 2026.
     */
    public static CardAction submit(String title, CardValue data) {
        return new CardAction(
                "Action.Submit", Objects.requireNonNull(title, "title"), null, Objects.requireNonNull(data, "data"));
    }

    static @Nullable CardAction fromJson(@Nullable CardValue json) {
        String type = Json.str(json, "type");
        if (type == null) {
            return null;
        }
        CardValue value = Json.at(json, "value");
        boolean scalar = value instanceof CardValue.Str || value instanceof CardValue.Num;
        return new CardAction(type, Json.str(json, "title"), scalar ? Json.str(value) : null, scalar ? null : value);
    }

    CardValue toJson() {
        Json.ObjectBuilder out = new Json.ObjectBuilder().put("type", type).put("title", title);
        return (value != null ? out.put("value", value) : out.put("value", data)).build();
    }
}
