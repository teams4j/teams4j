package io.github.teams4j.teams.profile;

import java.util.List;

/** The numeric limits Microsoft Teams puts on Adaptive Cards and on Workflows webhooks. */
public final class TeamsLimits {

    private TeamsLimits() {}

    /** Maximum payload a Workflows webhook accepts; a larger one is answered 202 and silently dropped. */
    public static final int WEBHOOK_MAX_PAYLOAD_BYTES = 28 * 1024;

    /** Requests per second a Workflows webhook accepts, per Microsoft's documentation. */
    public static final int WEBHOOK_REQUESTS_PER_SECOND = 4;

    /** Highest Adaptive Cards schema version Teams renders. */
    public static final String MAX_SUPPORTED_SCHEMA_VERSION = "1.5";

    /** Largest inline card image, in pixels, on each axis. */
    public static final int MAX_IMAGE_PIXELS = 1024;

    /** Image formats Teams renders inline. Animated GIF and SVG are not among them. */
    public static final List<String> SUPPORTED_IMAGE_FORMATS = List.of("png", "jpg", "jpeg", "gif");

    /** Cards in one carousel or list attachment collection. Enforced per message, not per card. */
    public static final int MAX_CARDS_PER_MESSAGE = 10;

    /** Columns in a {@code ColumnSet} beyond which Teams' guidance advises against the layout. */
    public static final int MAX_RECOMMENDED_COLUMNS = 3;

    /** Largest explicit column width Teams' guidance allows: a quarter of the narrowest card. */
    public static final int MAX_EXPLICIT_COLUMN_WIDTH_PX = 48;

    /** Explicitly sized columns allowed in one {@code ColumnSet}. */
    public static final int MAX_EXPLICITLY_SIZED_COLUMNS = 1;

    /** Hosts whose media Teams plays inline. A direct link to a media file elsewhere does not. */
    public static final List<String> SUPPORTED_MEDIA_HOSTS = List.of(
            "sharepoint.com",
            "1drv.ms",
            "onedrive.live.com",
            "youtube.com",
            "youtu.be",
            "dailymotion.com",
            "dai.ly",
            "vimeo.com");
}
