package io.github.teams4j.bot;

import java.util.concurrent.CompletableFuture;

/** Supplies the bearer token the Connector wants. */
public interface TokenProvider {

    /** A token valid now. Failures complete the future with {@link TokenAcquisitionException}. */
    CompletableFuture<String> accessToken();

    /** Called after a {@code 401}; the next {@link #accessToken()} should not return the same token. */
    default void invalidate() {}

    /** Called after a {@code 401} with the token that was refused; by default {@link #invalidate()}. */
    default void invalidate(String rejected) {
        invalidate();
    }

    /** Development only: sends no {@code Authorization} header; the real Connector answers {@code 401}. */
    static TokenProvider none() {
        return NoToken.INSTANCE;
    }

    /** The one instance {@link #none()} returns, so the client can tell it apart. */
    enum NoToken implements TokenProvider {
        INSTANCE;

        @Override
        public CompletableFuture<String> accessToken() {
            return CompletableFuture.completedFuture("");
        }
    }
}
