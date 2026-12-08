package io.github.teams4j.cards;

/** Test seam for {@link CardWriter#discover()}. */
final class CardWriterLookup {

    private CardWriterLookup() {}

    static CardWriter discover(ClassLoader loader) {
        return BindingLookup.discover(CardWriter.class, loader, CardWriter::priority, "cardWriter(...)");
    }
}
