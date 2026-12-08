package io.github.teams4j.cards.kotlin

import io.github.teams4j.cards.AdaptiveCard
import io.github.teams4j.cards.dsl.CardBuilder

/** Confines a nested DSL block's receiver to its own scope. */
@DslMarker
public annotation class CardDsl

/**
 * Builds an [AdaptiveCard].
 *
 * @throws NullPointerException if a required property is missing
 */
public fun adaptiveCard(
    version: String = CardBuilder.DEFAULT_VERSION,
    block: AdaptiveCardDsl.() -> Unit,
): AdaptiveCard {
    val dsl = AdaptiveCardDsl()
    dsl.version = version
    dsl.block()
    return dsl.build()
}
