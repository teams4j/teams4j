package io.github.teams4j.bot;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * The {@code value} of a {@code fileConsent/invoke}: the user's answer to {@link Attachment#fileConsent}.
 *
 * @param action {@code accept} or {@code decline}
 * @param uploadInfo null on a decline
 */
public record FileConsentResponse(
        @Nullable String action,
        @Nullable CardValue context,
        @Nullable UploadInfo uploadInfo) {

    /**
     * Where an accepted file goes.
     *
     * @param uploadUrl takes the bytes in a {@code PUT} with a {@code Content-Range}, sent exactly as received
     * @param tenantId the tenant to request the upload token from
     */
    public record UploadInfo(
            @Nullable String uploadUrl,
            @Nullable String contentUrl,
            @Nullable String name,
            @Nullable String uniqueId,
            @Nullable String fileType,
            @Nullable String tenantId) {

        /** The card to send once the bytes are uploaded, or null when Teams left out a part of it. */
        public @Nullable Attachment fileInfo() {
            if (name == null || contentUrl == null || uniqueId == null || fileType == null) {
                return null;
            }
            return Attachment.fileInfo(name, contentUrl, uniqueId, fileType);
        }
    }

    /** Reads the invoke, or null when the activity is not a file consent answer. */
    public static @Nullable FileConsentResponse parse(Activity activity) {
        Objects.requireNonNull(activity, "activity");
        CardValue value = activity.value();
        if (!activity.isInvoke(InvokeNames.FILE_CONSENT) || value == null) {
            return null;
        }
        CardValue info = Json.at(value, "uploadInfo");
        return new FileConsentResponse(
                Json.str(value, "action"),
                Json.at(value, "context"),
                info == null
                        ? null
                        : new UploadInfo(
                                Json.str(info, "uploadUrl"),
                                Json.str(info, "contentUrl"),
                                Json.str(info, "name"),
                                Json.str(info, "uniqueId"),
                                Json.str(info, "fileType"),
                                Json.str(info, "tenantId")));
    }

    public boolean isAccepted() {
        return "accept".equals(action);
    }
}
