package io.github.teams4j.teams.profile;

/** Where the card is headed; some rules apply to only one route. */
public enum TeamsContext {

    /** A card posted to a Teams Workflows webhook. */
    WEBHOOK,

    /** A card sent by a bot, which can receive {@code Action.Submit}. */
    BOT
}
