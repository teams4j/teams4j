package io.github.teams4j.cards.dsl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.teams4j.cards.AdaptiveCard;
import io.github.teams4j.cards.CardAction;
import io.github.teams4j.cards.CardElement;
import io.github.teams4j.cards.Image;
import io.github.teams4j.cards.TextBlock;
import io.github.teams4j.cards.WebhookAction;

/**
 * Builds an {@link AdaptiveCard}. Obtained from {@link Cards#card()} or {@link Cards#webhookCard()}.
 *
 * <p>{@code A} narrows what {@link #action} and {@link #actions} accept ({@link WebhookAction} rejects
 * {@code Action.Submit}), one level deep only: nested actions are not checked. Not thread-safe.
 * {@link #build()} may be called more than once.
 */
public final class CardBuilder<A extends CardAction> {

    /** The schema version stamped on a card unless {@link #version} says otherwise. */
    public static final String DEFAULT_VERSION = "1.5";

    private final Elements body = new Elements();
    private final List<CardAction> actions = new ArrayList<>();
    private final List<Consumer<AdaptiveCard.Builder>> customizers = new ArrayList<>();
    private String version = DEFAULT_VERSION;

    CardBuilder() {}

    /** Sets the schema version. See {@link #DEFAULT_VERSION}. */
    public CardBuilder<A> version(String version) {
        this.version = version;
        return this;
    }

    /** Appends a wrapping text block. See {@link Elements#text(String)}. */
    public CardBuilder<A> text(String text) {
        body.text(text);
        return this;
    }

    /** Appends a wrapping text block, with the builder handed over for further configuration. */
    public CardBuilder<A> text(String text, Consumer<TextBlock.Builder> customizer) {
        body.text(text, customizer);
        return this;
    }

    /** Appends an image. */
    public CardBuilder<A> image(String url) {
        body.image(url);
        return this;
    }

    /** Appends an image, with the builder handed over for further configuration. */
    public CardBuilder<A> image(String url, Consumer<Image.Builder> customizer) {
        body.image(url, customizer);
        return this;
    }

    /** Appends a fact set. */
    public CardBuilder<A> facts(Consumer<Facts> rows) {
        body.facts(rows);
        return this;
    }

    /** Appends a container. */
    public CardBuilder<A> container(Consumer<Elements> contents) {
        body.container(contents);
        return this;
    }

    /** Appends a column set. */
    public CardBuilder<A> columns(Consumer<Columns> contents) {
        body.columns(contents);
        return this;
    }

    /** Appends already-built elements; the escape hatch to the generated builders. */
    public CardBuilder<A> body(CardElement... elements) {
        body.add(elements);
        return this;
    }

    /** Adds an {@code Action.OpenUrl}. */
    public CardBuilder<A> openUrl(String title, String url) {
        actions.add(Actions.openUrl(title, url));
        return this;
    }

    /** Adds an {@code Action.ShowCard} whose nested card carries the same action restriction. */
    public CardBuilder<A> showCard(String title, Consumer<CardBuilder<A>> card) {
        CardBuilder<A> nested = new CardBuilder<>();
        card.accept(nested);
        actions.add(Actions.showCard(title, nested.build()));
        return this;
    }

    /** Adds an {@code Action.ToggleVisibility} over the given element ids. */
    public CardBuilder<A> toggleVisibility(String title, String... targetElementIds) {
        actions.add(Actions.toggleVisibility(title, targetElementIds));
        return this;
    }

    /** Adds an {@code Action.Execute}. */
    public CardBuilder<A> execute(String title, String verb) {
        actions.add(Actions.execute(title, verb));
        return this;
    }

    /** Adds an action. The type parameter decides which actions are allowed here. */
    public CardBuilder<A> action(A action) {
        actions.add(action);
        return this;
    }

    /** Adds actions. The type parameter decides which actions are allowed here. */
    @SafeVarargs
    public final CardBuilder<A> actions(A... values) {
        // Not List.of(values): that re-raises the heap-pollution warning.
        for (A value : values) {
            actions.add(value);
        }
        return this;
    }

    /** Runs a callback against the generated builder just before the card is built. */
    public CardBuilder<A> customize(Consumer<AdaptiveCard.Builder> customizer) {
        customizers.add(customizer);
        return this;
    }

    /** Builds the card. */
    public AdaptiveCard build() {
        AdaptiveCard.Builder b = AdaptiveCard.builder().version(version);
        if (!body.isEmpty()) {
            b.body(body.items());
        }
        if (!actions.isEmpty()) {
            b.actions(List.copyOf(actions));
        }
        customizers.forEach(c -> c.accept(b));
        return b.build();
    }
}
