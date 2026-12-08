package io.github.teams4j.cards.kotlinx

import io.github.teams4j.cards.AdaptiveCard
import io.github.teams4j.cards.CardWriter

/** The kotlinx.serialization binding's [CardWriter]. Registered with `ServiceLoader`. */
public class KotlinxCardWriter : CardWriter {
    override fun write(card: AdaptiveCard): String = CardJson.encode(card)
}
