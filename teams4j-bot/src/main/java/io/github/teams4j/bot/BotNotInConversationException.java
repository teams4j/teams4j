package io.github.teams4j.bot;

/** The bot is not (or no longer) a member of the conversation: {@code 403 BotNotInConversationRoster}. Not retried. */
public final class BotNotInConversationException extends ConnectorException {

    private static final long serialVersionUID = 1L;

    /** The {@code error.code} the Connector uses. */
    public static final String ERROR_CODE = "BotNotInConversationRoster";

    BotNotInConversationException(String operation, String body, int attempts) {
        super(operation, 403, body, attempts, null, ERROR_CODE, "");
    }
}
