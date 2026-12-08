package io.github.teams4j.bot;

import org.jspecify.annotations.Nullable;

/**
 * What an application does with a verified activity.
 *
 * <p>Return an {@link InvokeResponse} to an {@code invoke} and null otherwise. An exception propagates to
 * the framework, and Teams redelivers. Teams also redelivers after about 15 seconds without an answer,
 * so long work belongs on another executor.
 */
@FunctionalInterface
public interface ActivityHandler {

    @Nullable
    InvokeResponse handle(Activity activity);
}
