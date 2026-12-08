package io.github.teams4j.cards;

/**
 * Writes a card as JSON. A binding module implements it and registers with
 * {@link java.util.ServiceLoader ServiceLoader}.
 *
 * <p>Bindings may differ in property order.
 */
public interface CardWriter {

    /**
     * Writes the card as a JSON object.
     *
     * @throws IllegalArgumentException if the card cannot be written
     */
    String write(AdaptiveCard card);

    /** Preference when several bindings are on the classpath, 0 to 10; the highest wins. */
    default int priority() {
        return 5;
    }

    /**
     * The {@code CardWriter} on the classpath; among several, the highest {@link #priority()} wins.
     *
     * @throws IllegalStateException if no implementation is on the classpath
     */
    static CardWriter discover() {
        return CardWriterLookup.discover(CardWriter.class.getClassLoader());
    }
}
