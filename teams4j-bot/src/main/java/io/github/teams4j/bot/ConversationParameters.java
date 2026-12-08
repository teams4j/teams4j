package io.github.teams4j.bot;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * What {@link ConnectorClient#createConversation} asks the Connector for; see {@link #personal} and {@link #channel}.
 *
 * @param members for a personal chat exactly one
 * @param tenantId required by Teams in both shapes
 * @param activity the first post, required for a channel and optional for a chat
 */
public record ConversationParameters(
        @Nullable Boolean isGroup,
        @Nullable ChannelAccount bot,
        @Nullable List<ChannelAccount> members,
        @Nullable String topicName,
        @Nullable String tenantId,
        @Nullable String channelId,
        @Nullable Activity activity) {

    public ConversationParameters {
        members = members == null ? null : List.copyOf(members);
    }

    /** A one-to-one chat with the user; Teams returns the existing one when the bot already has it. */
    public static ConversationParameters personal(String userId, String tenantId) {
        return new ConversationParameters(
                false,
                null,
                List.of(ChannelAccount.of(Objects.requireNonNull(userId, "userId"))),
                null,
                Objects.requireNonNull(tenantId, "tenantId"),
                null,
                null);
    }

    /** A new post in the channel, starting with the activity. */
    public static ConversationParameters channel(String channelId, String tenantId, Activity activity) {
        return new ConversationParameters(
                true,
                null,
                null,
                null,
                Objects.requireNonNull(tenantId, "tenantId"),
                Objects.requireNonNull(channelId, "channelId"),
                Objects.requireNonNull(activity, "activity"));
    }

    /** With the bot's account, when the parameters name none. */
    public ConversationParameters withBot(ChannelAccount account) {
        return bot != null
                ? this
                : new ConversationParameters(isGroup, account, members, topicName, tenantId, channelId, activity);
    }

    /** The request body. */
    public CardValue toJson() {
        Json.ObjectBuilder out = new Json.ObjectBuilder()
                .put("isGroup", isGroup)
                .put("bot", bot == null ? null : bot.toJson())
                .put("topicName", topicName)
                .put("tenantId", tenantId);
        if (members != null) {
            out.put("members", members.stream().map(ChannelAccount::toJson).toList());
        }
        Json.ObjectBuilder channelData = new Json.ObjectBuilder();
        if (tenantId != null) {
            channelData.put("tenant", CardValue.object(Map.of("id", CardValue.of(tenantId))));
        }
        if (channelId != null) {
            channelData.put("channel", CardValue.object(Map.of("id", CardValue.of(channelId))));
        }
        if (tenantId != null || channelId != null) {
            out.put("channelData", channelData.build());
        }
        return out.put("activity", activity == null ? null : activity.toJson()).build();
    }
}
