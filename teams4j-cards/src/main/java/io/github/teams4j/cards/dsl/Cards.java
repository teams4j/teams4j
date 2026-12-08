package io.github.teams4j.cards.dsl;

import io.github.teams4j.cards.CardAction;
import io.github.teams4j.cards.WebhookAction;

/** Entry point for the Adaptive Cards builder DSL. */
public final class Cards {

    private Cards() {}

    /** A card that may carry any action. */
    public static CardBuilder<CardAction> card() {
        return new CardBuilder<>();
    }

    /** A card for a Teams Workflows webhook: a top-level {@code Action.Submit} does not compile. */
    public static CardBuilder<WebhookAction> webhookCard() {
        return new CardBuilder<>();
    }
}
