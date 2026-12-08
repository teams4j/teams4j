package io.github.teams4j.cards;

import java.util.Objects;

/** What to render in place of an element that cannot be shown: a replacement, or {@link FallbackDrop#DROP}. */
public sealed interface ElementFallback permits ElementFallback.Replacement, FallbackDrop {

    /** Render this in place of the one that could not be shown. */
    record Replacement(CardElement element) implements ElementFallback {
        public Replacement {
            Objects.requireNonNull(element, "element");
        }
    }

    /** A replacement. */
    static ElementFallback of(CardElement element) {
        return new Replacement(element);
    }
}
