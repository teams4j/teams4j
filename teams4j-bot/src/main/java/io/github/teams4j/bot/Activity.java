package io.github.teams4j.bot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;
import io.github.teams4j.cards.JsonCodec;

/**
 * One Activity Protocol message: what Teams delivers to a bot's endpoint, and what a bot sends back.
 *
 * <p>Every component is nullable; {@link #raw()} keeps the whole document.
 */
public record Activity(
        @Nullable String type,
        @Nullable String id,
        @Nullable String timestamp,
        @Nullable String localTimestamp,
        @Nullable String localTimezone,
        @Nullable String serviceUrl,
        @Nullable String channelId,
        @Nullable ChannelAccount from,
        @Nullable ChannelAccount recipient,
        @Nullable ConversationAccount conversation,
        @Nullable String text,
        @Nullable String textFormat,
        @Nullable String attachmentLayout,
        @Nullable String locale,
        @Nullable String summary,
        @Nullable String replyToId,
        @Nullable String name,
        @Nullable List<Attachment> attachments,
        @Nullable SuggestedActions suggestedActions,
        @Nullable List<CardValue> entities,
        @Nullable List<ChannelAccount> membersAdded,
        @Nullable List<ChannelAccount> membersRemoved,
        @Nullable List<MessageReaction> reactionsAdded,
        @Nullable List<MessageReaction> reactionsRemoved,
        @Nullable String topicName,
        @Nullable String expiration,
        @Nullable String importance,
        @Nullable CardValue value,
        @Nullable CardValue channelData,
        @Nullable CardValue raw) {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final String MESSAGE_ENTITY = "https://schema.org/Message";
    private static final int MAX_MENTION_TEXTS = 100;
    // Compiling a literal pattern is quadratic in its length for a periodic text.
    private static final int MAX_MENTION_TEXT_LENGTH = 1024;

    public Activity {
        attachments = attachments == null ? null : List.copyOf(attachments);
        entities = entities == null ? null : List.copyOf(entities);
        membersAdded = membersAdded == null ? null : List.copyOf(membersAdded);
        membersRemoved = membersRemoved == null ? null : List.copyOf(membersRemoved);
        reactionsAdded = reactionsAdded == null ? null : List.copyOf(reactionsAdded);
        reactionsRemoved = reactionsRemoved == null ? null : List.copyOf(reactionsRemoved);
    }

    // The canonical constructor of 0.5, kept for binary compatibility.
    public Activity(
            @Nullable String type,
            @Nullable String id,
            @Nullable String timestamp,
            @Nullable String localTimestamp,
            @Nullable String localTimezone,
            @Nullable String serviceUrl,
            @Nullable String channelId,
            @Nullable ChannelAccount from,
            @Nullable ChannelAccount recipient,
            @Nullable ConversationAccount conversation,
            @Nullable String text,
            @Nullable String textFormat,
            @Nullable String attachmentLayout,
            @Nullable String locale,
            @Nullable String summary,
            @Nullable String replyToId,
            @Nullable String name,
            @Nullable List<Attachment> attachments,
            @Nullable List<CardValue> entities,
            @Nullable List<ChannelAccount> membersAdded,
            @Nullable List<ChannelAccount> membersRemoved,
            @Nullable List<MessageReaction> reactionsAdded,
            @Nullable List<MessageReaction> reactionsRemoved,
            @Nullable String topicName,
            @Nullable String expiration,
            @Nullable String importance,
            @Nullable CardValue value,
            @Nullable CardValue channelData,
            @Nullable CardValue raw) {
        this(
                type,
                id,
                timestamp,
                localTimestamp,
                localTimezone,
                serviceUrl,
                channelId,
                from,
                recipient,
                conversation,
                text,
                textFormat,
                attachmentLayout,
                locale,
                summary,
                replyToId,
                name,
                attachments,
                null,
                entities,
                membersAdded,
                membersRemoved,
                reactionsAdded,
                reactionsRemoved,
                topicName,
                expiration,
                importance,
                value,
                channelData,
                raw);
    }

    /** A text message; Teams renders it as markdown. */
    public static Activity message(String text) {
        return builder()
                .type(ActivityTypes.MESSAGE)
                .text(Objects.requireNonNull(text, "text"))
                .build();
    }

    /** A message carrying one Adaptive Card, already written as a JSON tree. */
    public static Activity card(CardValue card) {
        return builder()
                .type(ActivityTypes.MESSAGE)
                .attachments(List.of(Attachment.adaptiveCard(card)))
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Parses the body Teams posted. */
    public static Activity parse(JsonCodec codec, String json) {
        return fromJson(Objects.requireNonNull(codec, "codec").read(Objects.requireNonNull(json, "json")));
    }

    /** Reads an activity from its JSON tree. Anything that is not an object reads as an empty activity. */
    public static Activity fromJson(CardValue tree) {
        Objects.requireNonNull(tree, "tree");
        List<Attachment> attachments = new ArrayList<>();
        for (CardValue element : Json.list(tree, "attachments")) {
            Attachment attachment = Attachment.fromJson(element);
            if (attachment != null) {
                attachments.add(attachment);
            }
        }
        return new Activity(
                Json.str(tree, "type"),
                Json.str(tree, "id"),
                Json.str(tree, "timestamp"),
                Json.str(tree, "localTimestamp"),
                Json.str(tree, "localTimezone"),
                Json.str(tree, "serviceUrl"),
                Json.str(tree, "channelId"),
                ChannelAccount.fromJson(Json.at(tree, "from")),
                ChannelAccount.fromJson(Json.at(tree, "recipient")),
                ConversationAccount.fromJson(Json.at(tree, "conversation")),
                Json.str(tree, "text"),
                Json.str(tree, "textFormat"),
                Json.str(tree, "attachmentLayout"),
                Json.str(tree, "locale"),
                Json.str(tree, "summary"),
                Json.str(tree, "replyToId"),
                Json.str(tree, "name"),
                attachments.isEmpty() ? null : attachments,
                SuggestedActions.fromJson(Json.at(tree, "suggestedActions")),
                nullIfEmpty(Json.list(tree, "entities")),
                accounts(Json.list(tree, "membersAdded")),
                accounts(Json.list(tree, "membersRemoved")),
                reactions(Json.list(tree, "reactionsAdded")),
                reactions(Json.list(tree, "reactionsRemoved")),
                Json.str(tree, "topicName"),
                Json.str(tree, "expiration"),
                Json.str(tree, "importance"),
                Json.at(tree, "value"),
                Json.at(tree, "channelData"),
                tree);
    }

    /** The activity as a JSON tree, with absent properties left out. {@code raw} is not written. */
    public CardValue toJson() {
        Json.ObjectBuilder out = new Json.ObjectBuilder()
                .put("type", type)
                .put("id", id)
                .put("timestamp", timestamp)
                .put("localTimestamp", localTimestamp)
                .put("localTimezone", localTimezone)
                .put("serviceUrl", serviceUrl)
                .put("channelId", channelId)
                .put("from", from == null ? null : from.toJson())
                .put("recipient", recipient == null ? null : recipient.toJson())
                .put("conversation", conversation == null ? null : conversation.toJson())
                .put("text", text)
                .put("textFormat", textFormat)
                .put("attachmentLayout", attachmentLayout)
                .put("locale", locale)
                .put("summary", summary)
                .put("replyToId", replyToId)
                .put("name", name);
        if (attachments != null) {
            out.put("attachments", attachments.stream().map(Attachment::toJson).toList());
        }
        out.put("suggestedActions", suggestedActions == null ? null : suggestedActions.toJson());
        out.put("entities", entities);
        if (membersAdded != null) {
            out.put(
                    "membersAdded",
                    membersAdded.stream().map(ChannelAccount::toJson).toList());
        }
        if (membersRemoved != null) {
            out.put(
                    "membersRemoved",
                    membersRemoved.stream().map(ChannelAccount::toJson).toList());
        }
        if (reactionsAdded != null) {
            out.put(
                    "reactionsAdded",
                    reactionsAdded.stream().map(MessageReaction::toJson).toList());
        }
        if (reactionsRemoved != null) {
            out.put(
                    "reactionsRemoved",
                    reactionsRemoved.stream().map(MessageReaction::toJson).toList());
        }
        return out.put("topicName", topicName)
                .put("expiration", expiration)
                .put("importance", importance)
                .put("value", value)
                .put("channelData", channelData)
                .build();
    }

    public boolean isMessage() {
        return ActivityTypes.MESSAGE.equalsIgnoreCase(type);
    }

    public boolean isConversationUpdate() {
        return ActivityTypes.CONVERSATION_UPDATE.equalsIgnoreCase(type);
    }

    /** Whether Teams is waiting on the HTTP response for an answer; see {@link InvokeResponse}. */
    public boolean isInvoke() {
        return ActivityTypes.INVOKE.equalsIgnoreCase(type);
    }

    /** Whether this is the named invoke; the names are in {@link InvokeNames}. */
    public boolean isInvoke(String name) {
        return isInvoke() && Objects.requireNonNull(name, "name").equals(this.name);
    }

    public boolean isMessageReaction() {
        return ActivityTypes.MESSAGE_REACTION.equalsIgnoreCase(type);
    }

    /** Whether this is an {@code event}; {@link #name()} says which. */
    public boolean isEvent() {
        return ActivityTypes.EVENT.equalsIgnoreCase(type);
    }

    /** {@link #channelData()} read as what Teams puts there, or null when there is none. */
    public @Nullable TeamsChannelData teamsChannelData() {
        return TeamsChannelData.fromJson(channelData);
    }

    /**
     * Whether the user sent this as a targeted (ephemeral) message; reply with
     * {@link ConnectorClient#sendTargetedActivity}.
     */
    public boolean isTargeted() {
        return recipient != null && Boolean.TRUE.equals(recipient.isTargeted());
    }

    /**
     * Whether this is the {@code conversationUpdate} that added the bot itself.
     *
     * @param botId {@code 28:<appId>} or the bare app id
     */
    public boolean isBotAdded(String botId) {
        Objects.requireNonNull(botId, "botId");
        if (!isConversationUpdate() || membersAdded == null) {
            return false;
        }
        // The Agents Playground names the bot by the bare app id.
        String bare = botId.startsWith("28:") ? botId.substring(3) : botId;
        String prefixed = "28:" + bare;
        return membersAdded.stream().anyMatch(m -> bare.equals(m.id()) || prefixed.equals(m.id()));
    }

    /** The Teams tenant, from {@code conversation.tenantId} or {@code channelData.tenant.id}. */
    public @Nullable String tenantId() {
        if (conversation != null && conversation.tenantId() != null) {
            return conversation.tenantId();
        }
        return Json.str(Json.at(channelData, "tenant"), "id");
    }

    /** The {@code mention} entities. */
    public List<Mention> mentions() {
        if (entities == null) {
            return List.of();
        }
        List<Mention> out = new ArrayList<>();
        for (CardValue entity : entities) {
            Mention mention = Mention.fromEntity(entity);
            if (mention != null) {
                out.add(mention);
            }
        }
        return List.copyOf(out);
    }

    /** The files the user attached; inline images are not among them. */
    public List<FileDownload> fileDownloads() {
        if (attachments == null) {
            return List.of();
        }
        return attachments.stream()
                .map(FileDownload::of)
                .filter(Objects::nonNull)
                .toList();
    }

    /** The text with every {@code @mention} and {@code <at>…</at>} tag removed, whitespace collapsed and trimmed. */
    public @Nullable String textWithoutMentions() {
        if (text == null) {
            return null;
        }
        String stripped = text;
        Set<String> seen = new HashSet<>();
        for (Mention mention : mentions()) {
            String m = mention.text();
            if (m == null || m.isEmpty() || m.length() > MAX_MENTION_TEXT_LENGTH || isAtTag(m) || !seen.add(m)) {
                continue;
            }
            if (seen.size() > MAX_MENTION_TEXTS) {
                break;
            }
            // A literal pattern searches in linear time, which String.replace does not promise.
            stripped = Pattern.compile(m, Pattern.LITERAL).matcher(stripped).replaceAll("");
        }
        return WHITESPACE.matcher(stripAtTags(stripped)).replaceAll(" ").trim();
    }

    private static boolean isAtTag(String s) {
        return s.startsWith("<at>") && s.indexOf("</at>") == s.length() - 5;
    }

    // A scan, not a regex: a lazy <at>.*?</at> rescans to the end from every unclosed <at>.
    private static String stripAtTags(String s) {
        StringBuilder out = null;
        int from = 0;
        int open;
        while ((open = s.indexOf("<at>", from)) >= 0) {
            int close = s.indexOf("</at>", open + 4);
            if (close < 0) {
                break;
            }
            if (out == null) {
                out = new StringBuilder(s.length());
            }
            out.append(s, from, open);
            from = close + 5;
        }
        return out == null ? s : out.append(s, from, s.length()).toString();
    }

    /**
     * Where a reply to this conversation goes, or null when Teams sent no parsable {@code serviceUrl} or no
     * {@code conversation.id}.
     */
    public @Nullable ConversationReference conversationReference() {
        if (serviceUrl == null || conversation == null || conversation.id() == null) {
            return null;
        }
        try {
            return ConversationReference.of(serviceUrl, conversation.id());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public Builder toBuilder() {
        Builder b = builder();
        b.type = type;
        b.id = id;
        b.timestamp = timestamp;
        b.localTimestamp = localTimestamp;
        b.localTimezone = localTimezone;
        b.serviceUrl = serviceUrl;
        b.channelId = channelId;
        b.from = from;
        b.recipient = recipient;
        b.conversation = conversation;
        b.text = text;
        b.textFormat = textFormat;
        b.attachmentLayout = attachmentLayout;
        b.locale = locale;
        b.summary = summary;
        b.replyToId = replyToId;
        b.name = name;
        b.attachments = attachments;
        b.suggestedActions = suggestedActions;
        b.entities = entities;
        b.membersAdded = membersAdded;
        b.membersRemoved = membersRemoved;
        b.reactionsAdded = reactionsAdded;
        b.reactionsRemoved = reactionsRemoved;
        b.topicName = topicName;
        b.expiration = expiration;
        b.importance = importance;
        b.value = value;
        b.channelData = channelData;
        return b;
    }

    private static @Nullable List<ChannelAccount> accounts(List<CardValue> values) {
        List<ChannelAccount> out = new ArrayList<>();
        for (CardValue element : values) {
            ChannelAccount account = ChannelAccount.fromJson(element);
            if (account != null) {
                out.add(account);
            }
        }
        return out.isEmpty() ? null : out;
    }

    private static @Nullable List<MessageReaction> reactions(List<CardValue> values) {
        List<MessageReaction> out = new ArrayList<>();
        for (CardValue element : values) {
            MessageReaction reaction = MessageReaction.fromJson(element);
            if (reaction != null) {
                out.add(reaction);
            }
        }
        return out.isEmpty() ? null : out;
    }

    private static <T> @Nullable List<T> nullIfEmpty(List<T> values) {
        return values.isEmpty() ? null : values;
    }

    /** Builds an outbound activity. Only {@code type} is required. */
    public static final class Builder {
        private @Nullable String type;
        private @Nullable String id;
        private @Nullable String timestamp;
        private @Nullable String localTimestamp;
        private @Nullable String localTimezone;
        private @Nullable String serviceUrl;
        private @Nullable String channelId;
        private @Nullable ChannelAccount from;
        private @Nullable ChannelAccount recipient;
        private @Nullable ConversationAccount conversation;
        private @Nullable String text;
        private @Nullable String textFormat;
        private @Nullable String attachmentLayout;
        private @Nullable String locale;
        private @Nullable String summary;
        private @Nullable String replyToId;
        private @Nullable String name;
        private @Nullable List<Attachment> attachments;
        private @Nullable SuggestedActions suggestedActions;
        private @Nullable List<CardValue> entities;
        private @Nullable List<ChannelAccount> membersAdded;
        private @Nullable List<ChannelAccount> membersRemoved;
        private @Nullable List<MessageReaction> reactionsAdded;
        private @Nullable List<MessageReaction> reactionsRemoved;
        private @Nullable String topicName;
        private @Nullable String expiration;
        private @Nullable String importance;
        private @Nullable CardValue value;
        private @Nullable CardValue channelData;
        private boolean aiGenerated;
        private @Nullable List<CardValue> citations;
        private @Nullable SensitivityLabel sensitivityLabel;
        private @Nullable String feedbackLoop;

        private Builder() {}

        public Builder type(String type) {
            this.type = type;
            return this;
        }

        public Builder id(@Nullable String id) {
            this.id = id;
            return this;
        }

        public Builder timestamp(@Nullable String timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder localTimestamp(@Nullable String localTimestamp) {
            this.localTimestamp = localTimestamp;
            return this;
        }

        /** An IANA time zone name, e.g. {@code Asia/Seoul}. */
        public Builder localTimezone(@Nullable String localTimezone) {
            this.localTimezone = localTimezone;
            return this;
        }

        public Builder serviceUrl(@Nullable String serviceUrl) {
            this.serviceUrl = serviceUrl;
            return this;
        }

        public Builder channelId(@Nullable String channelId) {
            this.channelId = channelId;
            return this;
        }

        public Builder from(@Nullable ChannelAccount from) {
            this.from = from;
            return this;
        }

        /** Required for a targeted (ephemeral) message: the one user who sees it. */
        public Builder recipient(@Nullable ChannelAccount recipient) {
            this.recipient = recipient;
            return this;
        }

        public Builder conversation(@Nullable ConversationAccount conversation) {
            this.conversation = conversation;
            return this;
        }

        public Builder text(@Nullable String text) {
            this.text = text;
            return this;
        }

        /** {@code plain}, {@code markdown} or {@code xml}. */
        public Builder textFormat(@Nullable String textFormat) {
            this.textFormat = textFormat;
            return this;
        }

        /** {@code list} or {@code carousel}, for a message with several cards. */
        public Builder attachmentLayout(@Nullable String attachmentLayout) {
            this.attachmentLayout = attachmentLayout;
            return this;
        }

        public Builder locale(@Nullable String locale) {
            this.locale = locale;
            return this;
        }

        /** The notification text for a message that is a card. */
        public Builder summary(@Nullable String summary) {
            this.summary = summary;
            return this;
        }

        public Builder replyToId(@Nullable String replyToId) {
            this.replyToId = replyToId;
            return this;
        }

        public Builder name(@Nullable String name) {
            this.name = name;
            return this;
        }

        public Builder attachments(@Nullable List<Attachment> attachments) {
            this.attachments = attachments;
            return this;
        }

        public Builder attachment(Attachment attachment) {
            List<Attachment> list = attachments == null ? new ArrayList<>() : new ArrayList<>(attachments);
            list.add(Objects.requireNonNull(attachment, "attachment"));
            this.attachments = list;
            return this;
        }

        public Builder suggestedActions(@Nullable SuggestedActions suggestedActions) {
            this.suggestedActions = suggestedActions;
            return this;
        }

        /** Buttons under a text message; Teams shows the first three. */
        public Builder suggestedActions(CardAction... actions) {
            return suggestedActions(SuggestedActions.of(actions));
        }

        public Builder entities(@Nullable List<CardValue> entities) {
            this.entities = entities;
            return this;
        }

        /** Adds a mention entity; the matching {@code <at>…</at>} text is the caller's to write. */
        public Builder mention(Mention mention) {
            List<CardValue> list = entities == null ? new ArrayList<>() : new ArrayList<>(entities);
            list.add(Objects.requireNonNull(mention, "mention").toEntity());
            this.entities = list;
            return this;
        }

        public Builder membersAdded(@Nullable List<ChannelAccount> membersAdded) {
            this.membersAdded = membersAdded;
            return this;
        }

        public Builder membersRemoved(@Nullable List<ChannelAccount> membersRemoved) {
            this.membersRemoved = membersRemoved;
            return this;
        }

        public Builder reactionsAdded(@Nullable List<MessageReaction> reactionsAdded) {
            this.reactionsAdded = reactionsAdded;
            return this;
        }

        public Builder reactionsRemoved(@Nullable List<MessageReaction> reactionsRemoved) {
            this.reactionsRemoved = reactionsRemoved;
            return this;
        }

        public Builder topicName(@Nullable String topicName) {
            this.topicName = topicName;
            return this;
        }

        /** When Teams should stop showing the message, as an ISO-8601 instant. */
        public Builder expiration(@Nullable String expiration) {
            this.expiration = expiration;
            return this;
        }

        /** {@code low}, {@code normal} or {@code high}; {@code high} marks the message important in Teams. */
        public Builder importance(@Nullable String importance) {
            this.importance = importance;
            return this;
        }

        public Builder value(@Nullable CardValue value) {
            this.value = value;
            return this;
        }

        public Builder channelData(@Nullable CardValue channelData) {
            this.channelData = channelData;
            return this;
        }

        /** Teams-specific data, e.g. {@link TeamsChannelData#alert()} to notify the user. */
        public Builder teamsChannelData(TeamsChannelData channelData) {
            this.channelData =
                    Objects.requireNonNull(channelData, "channelData").toJson();
            return this;
        }

        /** Marks the message "AI generated" in Teams. */
        public Builder aiGenerated() {
            this.aiGenerated = true;
            return this;
        }

        /** Adds a source; {@code position} is the number the text cites it by, as {@code [1]}. */
        public Builder citation(int position, Citation citation) {
            List<CardValue> list = citations == null ? new ArrayList<>() : citations;
            list.add(Objects.requireNonNull(citation, "citation").toJson(position));
            this.citations = list;
            return this;
        }

        /** Labels the message with a Purview sensitivity label. */
        public Builder sensitivityLabel(SensitivityLabel label) {
            this.sensitivityLabel = Objects.requireNonNull(label, "label");
            return this;
        }

        /** Shows thumbs up and down under the message; the answer is a {@link FeedbackSubmission}. */
        public Builder feedback() {
            this.feedbackLoop = "default";
            return this;
        }

        /** As {@link #feedback()}, with a dialog of the bot's own: a thumb first sends a {@link FeedbackDialogRequest}. */
        public Builder customFeedback() {
            this.feedbackLoop = "custom";
            return this;
        }

        // Teams refuses a message with two of these.
        private @Nullable List<CardValue> entitiesWithMessageEntity() {
            if (!aiGenerated && citations == null && sensitivityLabel == null) {
                return entities;
            }
            Map<String, CardValue> root = new LinkedHashMap<>();
            root.put("type", CardValue.of(MESSAGE_ENTITY));
            root.put("@type", CardValue.of("Message"));
            root.put("@context", CardValue.of("https://schema.org"));
            root.put("@id", CardValue.of(""));
            List<CardValue> out = new ArrayList<>();
            for (CardValue entity : entities == null ? List.<CardValue>of() : entities) {
                if (entity instanceof CardValue.Obj obj
                        && MESSAGE_ENTITY.equals(Json.str(entity, "type"))
                        && "Message".equals(Json.str(entity, "@type"))) {
                    root.putAll(obj.entries());
                } else {
                    out.add(entity);
                }
            }
            CardValue before = CardValue.object(root);
            if (aiGenerated) {
                List<CardValue> types = new ArrayList<>(Json.list(before, "additionalType"));
                CardValue label = CardValue.of("AIGeneratedContent");
                if (!types.contains(label)) {
                    types.add(label);
                }
                root.put("additionalType", CardValue.array(types));
            }
            if (citations != null) {
                List<CardValue> all = new ArrayList<>(Json.list(before, "citation"));
                all.addAll(citations);
                root.put("citation", CardValue.array(all));
            }
            if (sensitivityLabel != null) {
                root.put("usageInfo", sensitivityLabel.toJson());
            }
            out.add(CardValue.object(root));
            return out;
        }

        private @Nullable CardValue channelDataWithFeedback() {
            if (feedbackLoop == null) {
                return channelData;
            }
            Map<String, CardValue> out = new LinkedHashMap<>();
            if (channelData instanceof CardValue.Obj obj) {
                out.putAll(obj.entries());
            }
            out.put("feedbackLoop", CardValue.object(Map.of("type", CardValue.of(feedbackLoop))));
            return CardValue.object(out);
        }

        public Activity build() {
            Objects.requireNonNull(type, "type");
            return new Activity(
                    type,
                    id,
                    timestamp,
                    localTimestamp,
                    localTimezone,
                    serviceUrl,
                    channelId,
                    from,
                    recipient,
                    conversation,
                    text,
                    textFormat,
                    attachmentLayout,
                    locale,
                    summary,
                    replyToId,
                    name,
                    attachments,
                    suggestedActions,
                    entitiesWithMessageEntity(),
                    membersAdded,
                    membersRemoved,
                    reactionsAdded,
                    reactionsRemoved,
                    topicName,
                    expiration,
                    importance,
                    value,
                    channelDataWithFeedback(),
                    null);
        }
    }
}
