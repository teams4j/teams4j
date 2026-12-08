package io.github.teams4j.teams.profile;

/** How much a {@link ValidationIssue} matters. */
public enum Severity {

    /** Teams will reject the card, or the offending part cannot work at all. */
    ERROR,

    /** The card renders, but something is ignored, degraded or against Microsoft's guidance. */
    WARNING
}
