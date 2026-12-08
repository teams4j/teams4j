package io.github.teams4j.cards;

/**
 * The {@code "drop"} fallback, shared by every fallback position.
 *
 * @see ElementFallback
 * @see ActionFallback
 * @see ColumnFallback
 */
public enum FallbackDrop implements ElementFallback, ActionFallback, ColumnFallback {

    /** Remove the element when it cannot be rendered. */
    DROP;

    /** The wire form, {@code "drop"}. */
    public static final String JSON = "drop";

    @Override
    public String toString() {
        return JSON;
    }
}
