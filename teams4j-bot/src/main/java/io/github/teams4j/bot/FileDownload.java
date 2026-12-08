package io.github.teams4j.bot;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * A file a user sent the bot in a personal chat; see {@link Activity#fileDownloads()}.
 *
 * @param name as the user's client gave it: untrusted, not a path to write to
 * @param downloadUrl a short-lived URL for a {@code GET} of the bytes
 * @param fileType the extension, without the dot
 * @param tenantId the tenant to request the download token from
 */
public record FileDownload(
        @Nullable String name,
        @Nullable String downloadUrl,
        @Nullable String contentUrl,
        @Nullable String uniqueId,
        @Nullable String fileType,
        @Nullable String tenantId) {

    /** Reads the attachment, or null when it is not a file. */
    public static @Nullable FileDownload of(Attachment attachment) {
        Objects.requireNonNull(attachment, "attachment");
        if (!Attachment.FILE_DOWNLOAD_CONTENT_TYPE.equals(attachment.contentType())) {
            return null;
        }
        return new FileDownload(
                attachment.name(),
                Json.str(attachment.content(), "downloadUrl"),
                attachment.contentUrl(),
                Json.str(attachment.content(), "uniqueId"),
                Json.str(attachment.content(), "fileType"),
                Json.str(attachment.content(), "tenantId"));
    }
}
