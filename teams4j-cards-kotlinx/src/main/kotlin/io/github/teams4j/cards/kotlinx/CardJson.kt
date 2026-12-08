package io.github.teams4j.cards.kotlinx

import io.github.teams4j.cards.AdaptiveCard
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * Reads and writes Adaptive Cards with kotlinx.serialization.
 *
 * Reading skips unknown properties and reads an unrecognised enum value as null; a value of the
 * wrong JSON type is refused.
 */
public object CardJson {
    private const val MAX_NESTING_DEPTH = 128

    /** The configured [Json] instance. */
    @OptIn(ExperimentalSerializationApi::class)
    public val json: Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            prettyPrint = false
            // Explicit: an older kotlinx resolved by the build would have no limit.
            maxNestingDepth = MAX_NESTING_DEPTH
        }

    /** Reads a card. */
    public fun decode(text: String): AdaptiveCard = json.decodeFromString(AdaptiveCardSerializer, text)

    /** Writes a card. */
    public fun encode(card: AdaptiveCard): String = json.encodeToString(AdaptiveCardSerializer, card)
}
