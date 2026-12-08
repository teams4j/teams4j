package io.github.teams4j.cards;

/** Reads and writes a {@link CardValue} tree as JSON text. A binding module implements it. */
public interface JsonCodec {

    /**
     * Parses one JSON document.
     *
     * @throws IllegalArgumentException if the text is not JSON
     */
    CardValue read(String json);

    /** Writes a value as compact JSON. */
    String write(CardValue value);

    /** As {@link CardWriter#priority()}; a binding should answer the same on both. */
    default int priority() {
        return 5;
    }

    /**
     * The {@code JsonCodec} on the classpath, chosen as {@link CardWriter#discover()} chooses.
     *
     * @throws IllegalStateException if no implementation is on the classpath
     */
    static JsonCodec discover() {
        return BindingLookup.discover(
                JsonCodec.class, JsonCodec.class.getClassLoader(), JsonCodec::priority, "jsonCodec(...)");
    }
}
