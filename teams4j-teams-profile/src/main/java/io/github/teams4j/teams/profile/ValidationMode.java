package io.github.teams4j.teams.profile;

/** What a client does with the findings of {@link TeamsProfileValidator} before sending. */
public enum ValidationMode {

    /** Refuse to send on an error, log warnings. The default. */
    ENFORCE,

    /** Log everything, send regardless. */
    WARN,

    /** Do not validate. */
    OFF
}
