package io.github.teams4j.bot;

import org.jspecify.annotations.Nullable;

/**
 * What the Connector returns for a sent activity.
 *
 * @param id the new activity's id, or null when the Connector sent none (a delete)
 */
public record ResourceResponse(@Nullable String id) {}
