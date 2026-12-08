package io.github.teams4j.teams.profile;

import java.util.Collection;

/**
 * One thing {@link TeamsProfileValidator} found.
 *
 * @param rule one of the stable {@code RULE_*} constants on {@link TeamsProfileValidator}
 * @param path where in the card, in the shape {@code body[0].columns[2].items[1]}
 */
public record ValidationIssue(Severity severity, String rule, String path, String message) {

    /** True when at least one issue would stop the card from being sent. */
    public static boolean anyError(Collection<ValidationIssue> issues) {
        return issues.stream().anyMatch(i -> i.severity() == Severity.ERROR);
    }

    @Override
    public String toString() {
        return severity + " " + rule + " at " + path + ": " + message;
    }
}
