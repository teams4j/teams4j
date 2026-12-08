package io.github.teams4j.bot;

import org.jspecify.annotations.Nullable;

/**
 * What the Connector returns for a created conversation.
 *
 * @param activityId the id of the first activity, when one was sent with the parameters
 * @param reference where to post from now on
 */
public record ConversationResourceResponse(
        String id, @Nullable String activityId, ConversationReference reference) {}
