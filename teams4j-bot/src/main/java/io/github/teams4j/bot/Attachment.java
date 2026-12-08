package io.github.teams4j.bot;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/** One attachment on an activity. */
public record Attachment(
        String contentType,
        @Nullable String contentUrl,
        @Nullable String name,
        @Nullable CardValue content) {

    /** The content type that marks an Adaptive Card. */
    public static final String ADAPTIVE_CARD_CONTENT_TYPE = "application/vnd.microsoft.card.adaptive";

    /** The card that asks a user to accept a file from the bot. */
    public static final String FILE_CONSENT_CONTENT_TYPE = "application/vnd.microsoft.teams.card.file.consent";

    /** The card that shows a file the bot uploaded. */
    public static final String FILE_INFO_CONTENT_TYPE = "application/vnd.microsoft.teams.card.file.info";

    /** A file a user sent the bot; see {@link FileDownload}. */
    public static final String FILE_DOWNLOAD_CONTENT_TYPE = "application/vnd.microsoft.teams.file.download.info";

    public Attachment {
        Objects.requireNonNull(contentType, "contentType");
    }

    /** An Adaptive Card attachment around a card already written as a JSON tree. */
    public static Attachment adaptiveCard(CardValue card) {
        return new Attachment(ADAPTIVE_CARD_CONTENT_TYPE, null, null, Objects.requireNonNull(card, "card"));
    }

    /**
     * A card offering the user a file, in a personal chat; the answer is a {@link FileConsentResponse}.
     *
     * @param sizeInBytes the exact size of the file
     * @param context comes back with the answer
     */
    public static Attachment fileConsent(
            String name, String description, long sizeInBytes, @Nullable CardValue context) {
        CardValue content = new Json.ObjectBuilder()
                .put("description", Objects.requireNonNull(description, "description"))
                .put("sizeInBytes", CardValue.of(sizeInBytes))
                .put("acceptContext", context)
                .put("declineContext", context)
                .build();
        return new Attachment(FILE_CONSENT_CONTENT_TYPE, null, Objects.requireNonNull(name, "name"), content);
    }

    /**
     * A card showing a file uploaded after consent.
     *
     * @param uniqueId the drive item's id
     * @param fileType the extension, without the dot
     */
    public static Attachment fileInfo(String name, String contentUrl, String uniqueId, String fileType) {
        CardValue content = new Json.ObjectBuilder()
                .put("uniqueId", Objects.requireNonNull(uniqueId, "uniqueId"))
                .put("fileType", Objects.requireNonNull(fileType, "fileType"))
                .build();
        return new Attachment(
                FILE_INFO_CONTENT_TYPE,
                Objects.requireNonNull(contentUrl, "contentUrl"),
                Objects.requireNonNull(name, "name"),
                content);
    }

    /** Whether this is an Adaptive Card. */
    public boolean isAdaptiveCard() {
        return ADAPTIVE_CARD_CONTENT_TYPE.equals(contentType);
    }

    static @Nullable Attachment fromJson(@Nullable CardValue value) {
        String contentType = Json.str(value, "contentType");
        if (contentType == null) {
            return null;
        }
        return new Attachment(
                contentType, Json.str(value, "contentUrl"), Json.str(value, "name"), Json.at(value, "content"));
    }

    CardValue toJson() {
        return new Json.ObjectBuilder()
                .put("contentType", contentType)
                .put("contentUrl", contentUrl)
                .put("name", name)
                .put("content", content)
                .build();
    }
}
