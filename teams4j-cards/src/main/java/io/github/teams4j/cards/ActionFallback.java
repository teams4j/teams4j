package io.github.teams4j.cards;

import java.util.Objects;

/** What to render in place of an action that cannot be shown: a replacement, or {@link FallbackDrop#DROP}. */
public sealed interface ActionFallback permits ActionFallback.Replacement, FallbackDrop {

    /** Render this in place of the one that could not be shown. */
    record Replacement(CardAction action) implements ActionFallback {
        public Replacement {
            Objects.requireNonNull(action, "action");
        }
    }

    /** A replacement. */
    static ActionFallback of(CardAction action) {
        return new Replacement(action);
    }
}
