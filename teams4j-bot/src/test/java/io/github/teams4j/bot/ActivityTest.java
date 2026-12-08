package io.github.teams4j.bot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.Test;

import io.github.teams4j.cards.CardValue;
import io.github.teams4j.cards.JsonCodec;
import io.github.teams4j.cards.jackson2.JacksonJsonCodec;

class ActivityTest {

    private final JsonCodec codec = new JacksonJsonCodec();

    private static final String CHANNEL_MESSAGE = """
            {
              "type": "message",
              "id": "1693900000000",
              "timestamp": "2026-09-05T01:02:03.456Z",
              "serviceUrl": "https://smba.trafficmanager.net/apac/",
              "channelId": "msteams",
              "from": { "id": "29:1abc", "name": "Vince", "aadObjectId": "aad-1" },
              "conversation": {
                "isGroup": true, "conversationType": "channel", "tenantId": "tenant-1",
                "id": "19:abc@thread.tacv2;messageid=1693"
              },
              "recipient": { "id": "28:app-id", "name": "Bot" },
              "textFormat": "plain",
              "text": "<at>Bot</at> connect  brand-x",
              "attachments": [ { "contentType": "text/html", "content": "<div>connect brand-x</div>" } ],
              "entities": [
                { "mentioned": { "id": "28:app-id", "name": "Bot" }, "text": "<at>Bot</at>", "type": "mention" },
                { "locale": "en-US", "country": "US", "platform": "Web", "type": "clientInfo" }
              ],
              "channelData": {
                "teamsChannelId": "19:abc@thread.tacv2", "teamsTeamId": "19:team",
                "channel": { "id": "19:abc@thread.tacv2" }, "team": { "id": "19:team" }, "tenant": { "id": "tenant-1" }
              },
              "locale": "en-US"
            }
            """;

    @Test
    void readsAChannelMessage() {
        Activity a = Activity.parse(codec, CHANNEL_MESSAGE);

        assertThat(a.isMessage()).isTrue();
        assertThat(a.from()).isEqualTo(new ChannelAccount("29:1abc", "Vince", "aad-1"));
        assertThat(Objects.requireNonNull(a.recipient()).id()).isEqualTo("28:app-id");
        ConversationAccount conversation = Objects.requireNonNull(a.conversation());
        assertThat(conversation.id()).isEqualTo("19:abc@thread.tacv2;messageid=1693");
        assertThat(conversation.isGroup()).isTrue();
        assertThat(a.tenantId()).isEqualTo("tenant-1");
        assertThat(a.attachments()).singleElement().satisfies(att -> {
            assertThat(att.contentType()).isEqualTo("text/html");
            assertThat(att.content()).isEqualTo(CardValue.of("<div>connect brand-x</div>"));
        });
        assertThat(a.mentions())
                .containsExactly(new Mention(new ChannelAccount("28:app-id", "Bot", null), "<at>Bot</at>"));
        assertThat(a.textWithoutMentions())
                .as("the double space the mention left is collapsed")
                .isEqualTo("connect brand-x");
        assertThat(a.text()).isEqualTo("<at>Bot</at> connect  brand-x");
        assertThat(a.isTargeted()).isFalse();
        // The clientInfo entity has no component of its own and is still there.
        assertThat(a.entities()).hasSize(2);
        assertThat(Json.str(Objects.requireNonNull(a.entities()).get(1), "platform"))
                .isEqualTo("Web");
        assertThat(a.raw()).isNotNull();
    }

    @Test
    void theAiLabelCitationsAndSensitivityShareOneMessageEntity() {
        Activity a = Activity.message("Use a proxy [1].").toBuilder()
                .mention(new Mention(ChannelAccount.of("29:1"), "<at>V</at>"))
                .citation(
                        1,
                        Citation.of("Proxy guide", "https://example.com/proxy")
                                .withSummary("How to set a proxy")
                                .withKeywords("proxy")
                                .withIcon("PDF")
                                .withCard("{}")
                                .withSensitivityLabel(SensitivityLabel.of("label-1", "General")))
                .aiGenerated()
                .sensitivityLabel(SensitivityLabel.of("label-2", "Confidential"))
                .customFeedback()
                .teamsChannelData(TeamsChannelData.alert())
                .build();

        assertThat(codec.read(codec.write(a.toJson()))).isEqualTo(codec.read("""
                {"type":"message","text":"Use a proxy [1].",
                 "entities":[
                   {"type":"mention","mentioned":{"id":"29:1"},"text":"<at>V</at>"},
                   {"type":"https://schema.org/Message","@type":"Message","@context":"https://schema.org","@id":"",
                    "additionalType":["AIGeneratedContent"],
                    "citation":[{"@type":"Claim","position":1,"appearance":{
                      "@type":"DigitalDocument","name":"Proxy guide","url":"https://example.com/proxy",
                      "abstract":"How to set a proxy","keywords":["proxy"],
                      "image":{"@type":"ImageObject","name":"PDF"},
                      "text":"{}","encodingFormat":"application/vnd.microsoft.card.adaptive",
                      "usageInfo":{"@type":"CreativeWork","@id":"label-1","name":"General"}}}],
                    "usageInfo":{"@type":"CreativeWork","@id":"label-2","name":"Confidential"}}],
                 "channelData":{"notification":{"alert":true},"feedbackLoop":{"type":"custom"}}}
                """));

        Activity more = a.toBuilder()
                .aiGenerated()
                .citation(2, Citation.of("Second"))
                .feedback()
                .build();
        CardValue root = Objects.requireNonNull(more.entities()).get(1);
        assertThat(more.entities()).hasSize(2);
        assertThat(Json.list(root, "additionalType")).hasSize(1);
        assertThat(Json.list(root, "citation")).hasSize(2);
        assertThat(Json.str(Json.at(more.channelData(), "feedbackLoop"), "type"))
                .isEqualTo("default");
    }

    @Test
    void filesTheUserSentAreReadFromTheirAttachments() {
        Activity a = Activity.parse(codec, """
                {"type":"message","attachments":[
                  {"contentType":"application/vnd.microsoft.teams.file.download.info","name":"notes.txt",
                   "contentUrl":"https://contoso.sharepoint.com/personal/u/Documents/notes.txt",
                   "content":{"downloadUrl":"https://download.example/1","uniqueId":"1150D938","fileType":"txt"}},
                  {"contentType":"text/html","content":"<div>see attached</div>"}]}
                """);

        assertThat(a.fileDownloads())
                .containsExactly(new FileDownload(
                        "notes.txt",
                        "https://download.example/1",
                        "https://contoso.sharepoint.com/personal/u/Documents/notes.txt",
                        "1150D938",
                        "txt",
                        null));
        assertThat(Activity.message("hi").fileDownloads()).isEmpty();
    }

    @Test
    void suggestedActionsAreWrittenAndReadBack() {
        CardValue vote = CardValue.object(Map.of("vote", CardValue.of("approve")));
        Activity a = Activity.message("Ship it?").toBuilder()
                .suggestedActions(
                        CardAction.imBack("Yes"),
                        CardAction.imBack("Later", "remind me"),
                        CardAction.submit("Approve", vote))
                .build();

        String json = codec.write(a.toJson());
        assertThat(codec.read(json)).isEqualTo(codec.read("""
                {"type":"message","text":"Ship it?","suggestedActions":{"actions":[
                  {"type":"imBack","title":"Yes","value":"Yes"},
                  {"type":"imBack","title":"Later","value":"remind me"},
                  {"type":"Action.Submit","title":"Approve","value":{"vote":"approve"}}]}}
                """));
        assertThat(Activity.parse(codec, json).suggestedActions()).isEqualTo(a.suggestedActions());
    }

    @Test
    void suggestedActionsOfTheWrongShapeAreDropped() {
        Activity a = Activity.parse(codec, """
                {"type":"message","suggestedActions":{"to":["29:1",{}],"actions":[{"title":"no type"},7,{"type":"imBack"}]}}
                """);

        assertThat(a.suggestedActions())
                .isEqualTo(new SuggestedActions(List.of("29:1"), List.of(new CardAction("imBack", null, null))));
        assertThat(Activity.parse(codec, "{\"suggestedActions\":[]}").suggestedActions())
                .isNull();
    }

    @Test
    void aNumberWhereAStringBelongsIsReadPlainUnlessItsExponentIsAbsurd() {
        Activity a = Activity.parse(codec, """
                {"type": 1e999999999, "id": 1693900000000, "text": 1e-999999999, "locale": 1e2}
                """);

        assertThat(a.type()).isNull();
        assertThat(a.text()).isNull();
        assertThat(a.id()).isEqualTo("1693900000000");
        assertThat(a.locale()).isEqualTo("100");
    }

    @Test
    void theConversationReferenceDropsTheTrailingSlash() {
        Activity a = Activity.parse(codec, CHANNEL_MESSAGE);

        ConversationReference ref = Objects.requireNonNull(a.conversationReference());

        assertThat(ref.serviceUrl().toString()).isEqualTo("https://smba.trafficmanager.net/apac");
        assertThat(ref.conversationId()).isEqualTo("19:abc@thread.tacv2;messageid=1693");
    }

    @Test
    void aChannelMessageReferenceCanBeReducedToTheChannel() {
        ConversationReference thread =
                Objects.requireNonNull(Activity.parse(codec, CHANNEL_MESSAGE).conversationReference());

        assertThat(thread.isThread()).isTrue();
        ConversationReference channel = thread.withoutMessageId();
        assertThat(channel.isThread()).isFalse();
        assertThat(channel.conversationId()).isEqualTo("19:abc@thread.tacv2");
        assertThat(channel.serviceUrl()).isEqualTo(thread.serviceUrl());
        assertThat(channel.withoutMessageId()).isSameAs(channel);
    }

    @Test
    void noCoordinatesNoReference() {
        assertThat(Activity.parse(codec, "{\"type\":\"message\",\"text\":\"hi\"}")
                        .conversationReference())
                .isNull();
        assertThat(Activity.parse(codec, "{\"type\":\"message\",\"serviceUrl\":\"https://x\"}")
                        .conversationReference())
                .isNull();
    }

    @Test
    void aPaddedServiceUrlIsTrimmedAndAnUnparsableOneIsNoReference() {
        String json = "{\"type\":\"message\",\"serviceUrl\":\"%s\",\"conversation\":{\"id\":\"a:1\"}}";
        assertThat(Objects.requireNonNull(Activity.parse(codec, json.formatted(" https://x/a/ "))
                                .conversationReference())
                        .serviceUrl()
                        .toString())
                .isEqualTo("https://x/a");
        assertThat(Activity.parse(codec, json.formatted("https://x/a b")).conversationReference())
                .isNull();
    }

    @Test
    void theInstallEventIsAConversationUpdateAddingTheBot() {
        Activity installed = Activity.parse(codec, """
                {"type":"conversationUpdate","membersAdded":[{"id":"28:app-id"},{"id":"29:1abc"}],
                 "serviceUrl":"https://smba.trafficmanager.net/apac/","channelId":"msteams",
                 "conversation":{"id":"a:1","conversationType":"personal"},"recipient":{"id":"28:app-id"},
                 "channelData":{"tenant":{"id":"tenant-2"}}}
                """);

        assertThat(installed.isBotAdded("28:app-id")).isTrue();
        assertThat(installed.isBotAdded("app-id"))
                .as("the bare app id is accepted")
                .isTrue();
        assertThat(installed.isBotAdded("28:other")).isFalse();
        assertThat(installed.tenantId())
                .as("from channelData when conversation has none")
                .isEqualTo("tenant-2");

        Activity userJoined =
                Activity.parse(codec, "{\"type\":\"conversationUpdate\",\"membersAdded\":[{\"id\":\"29:1abc\"}]}");
        assertThat(userJoined.isBotAdded("28:app-id")).isFalse();
        Activity playground =
                Activity.parse(codec, "{\"type\":\"conversationUpdate\",\"membersAdded\":[{\"id\":\"app-id\"}]}");
        assertThat(playground.isBotAdded("28:app-id"))
                .as("the Agents Playground names the bot by the bare app id")
                .isTrue();
        assertThat(Activity.parse(codec, CHANNEL_MESSAGE).isBotAdded("28:app-id"))
                .as("a message is never an install")
                .isFalse();
    }

    @Test
    void aSubmitArrivesAsValue() {
        Activity a = Activity.parse(
                codec, "{\"type\":\"message\",\"value\":{\"action\":\"connect\",\"brand\":\"x\",\"n\":3}}");

        assertThat(a.text()).isNull();
        assertThat(a.value())
                .isEqualTo(CardValue.object(
                        Map.of("action", CardValue.of("connect"), "brand", CardValue.of("x"), "n", CardValue.of(3))));
    }

    @Test
    void mentionsWithoutEntitiesAreStrippedByTag() {
        Activity a = Activity.parse(codec, "{\"type\":\"message\",\"text\":\" <at>Bot</at>  status \"}");

        assertThat(a.textWithoutMentions()).isEqualTo("status");
    }

    @Test
    void manyLongMentionTextsCostLinearTime() {
        String text = "a".repeat(500_000);
        StringBuilder entities = new StringBuilder();
        for (int i = 0; i < 1_000; i++) {
            String m = i % 2 == 0 ? "a".repeat(500) + "b" + i : "b" + i + "a".repeat(500);
            entities.append(i == 0 ? "" : ",")
                    .append("{\"type\":\"mention\",\"text\":\"")
                    .append(m)
                    .append("\"}");
        }
        Activity a = Activity.parse(
                codec, "{\"type\":\"message\",\"text\":\"" + text + "\",\"entities\":[" + entities + "]}");

        long start = System.nanoTime();
        assertThat(a.textWithoutMentions()).isEqualTo(text);
        assertThat(System.nanoTime() - start).isLessThan(2_000_000_000L);
        assertThat(Activity.parse(
                                codec,
                                "{\"type\":\"message\",\"text\":\"@Bot (x) hi\",\"entities\":[{\"type\":\"mention\","
                                        + "\"text\":\"@Bot (x)\"}]}")
                        .textWithoutMentions())
                .as("a mention text that is not a tag is still removed, literally")
                .isEqualTo("hi");
    }

    @Test
    void aVeryLongMentionTextIsNotSearchedFor() {
        String m = "ab".repeat(200_000);
        Activity a = Activity.parse(
                codec,
                "{\"type\":\"message\",\"text\":\"" + m + " hi\",\"entities\":[{\"type\":\"mention\",\"text\":\"" + m
                        + "\"}]}");

        long start = System.nanoTime();
        assertThat(a.textWithoutMentions()).isEqualTo(m + " hi");
        assertThat(System.nanoTime() - start).isLessThan(1_000_000_000L);
    }

    @Test
    void unclosedMentionTagsAreLeftInLinearTime() {
        String text = "<at>".repeat(250_000);
        Activity a = Activity.message(text);

        long start = System.nanoTime();
        assertThat(a.textWithoutMentions()).isEqualTo(text);
        assertThat(System.nanoTime() - start).isLessThan(1_000_000_000L);
        assertThat(Activity.message("a <at>x</at> b <at>y</at> c <at>").textWithoutMentions())
                .isEqualTo("a b c <at>");
    }

    @Test
    void aTargetedRequestIsFlaggedOnTheRecipient() {
        Activity a = Activity.parse(
                codec,
                "{\"type\":\"message\",\"text\":\"status\",\"recipient\":{\"id\":\"28:app-id\",\"isTargeted\":true}}");

        assertThat(a.isTargeted()).isTrue();
        assertThat(Objects.requireNonNull(a.recipient()).isTargeted()).isTrue();
        assertThat(codec.write(a.toJson())).as("the flag survives a round trip").contains("\"isTargeted\":true");
        assertThat(Activity.parse(codec, "{\"type\":\"message\",\"recipient\":{\"id\":\"28:app-id\"}}")
                        .isTargeted())
                .isFalse();
    }

    @Test
    void writesOnlyWhatIsSet() {
        Activity reply = Activity.message("done").toBuilder()
                .replyToId("1693")
                .recipient(ChannelAccount.of("29:1abc"))
                .build();

        assertThat(codec.write(reply.toJson()))
                .isEqualTo(
                        "{\"type\":\"message\",\"recipient\":{\"id\":\"29:1abc\"},\"text\":\"done\",\"replyToId\":\"1693\"}");
    }

    @Test
    void aCardActivityIsAnAdaptiveCardAttachment() {
        CardValue card = codec.read("{\"type\":\"AdaptiveCard\",\"version\":\"1.5\",\"body\":[]}");

        Activity a = Activity.card(card);

        assertThat(a.attachments()).singleElement().satisfies(att -> {
            assertThat(att.isAdaptiveCard()).isTrue();
            assertThat(att.contentUrl()).isNull();
            assertThat(att.content()).isEqualTo(card);
        });
        assertThat(codec.write(a.toJson()))
                .isEqualTo(
                        "{\"type\":\"message\",\"attachments\":[{\"contentType\":\"application/vnd.microsoft.card.adaptive\","
                                + "\"content\":{\"type\":\"AdaptiveCard\",\"version\":\"1.5\",\"body\":[]}}]}");
    }

    @Test
    void roundTripsThroughJson() {
        Activity original = Activity.parse(codec, CHANNEL_MESSAGE);

        Activity again = Activity.fromJson(codec.read(codec.write(original.toJson())));

        // raw differs by construction; everything typed survives.
        assertThat(again.toBuilder().build()).isEqualTo(original.toBuilder().build());
        assertThat(again.mentions()).isEqualTo(original.mentions());
    }

    @Test
    void anythingThatIsNotAnObjectReadsAsEmpty() {
        Activity a = Activity.fromJson(CardValue.array(List.of()));

        assertThat(a.type()).isNull();
        assertThat(a.attachments()).isNull();
        assertThat(a.mentions()).isEmpty();
    }

    @Test
    void aReactionNamesTheMessageAndWhatWasAdded() {
        Activity a = Activity.parse(codec, """
                {"type":"messageReaction","replyToId":"1693900000000",
                 "reactionsAdded":[{"type":"like"}],"reactionsRemoved":[{"type":"heart"},{"type":"laugh"}]}
                """);

        assertThat(a.isMessageReaction()).isTrue();
        assertThat(a.replyToId()).isEqualTo("1693900000000");
        assertThat(a.reactionsAdded()).containsExactly(new MessageReaction("like"));
        assertThat(a.reactionsRemoved()).extracting(MessageReaction::type).containsExactly("heart", "laugh");
        assertThat(Activity.parse(codec, "{\"type\":\"message\"}").reactionsAdded())
                .isNull();
    }

    @Test
    void channelDataReadsAsWhatTeamsPutsThere() {
        Activity a = Activity.parse(codec, """
                {"type":"conversationUpdate",
                 "channelData":{
                   "eventType":"channelCreated",
                   "team":{"id":"19:team@thread.tacv2","name":"Ops","aadGroupId":"group-1"},
                   "channel":{"id":"19:chan@thread.tacv2","name":"alerts","type":"standard"},
                   "tenant":{"id":"tenant-1"},
                   "settings":{"selectedChannel":{"id":"19:chan@thread.tacv2"}}}}
                """);

        TeamsChannelData data = Objects.requireNonNull(a.teamsChannelData());
        assertThat(data.eventType()).isEqualTo("channelCreated");
        assertThat(data.team()).isEqualTo(new TeamsChannelData.TeamInfo("19:team@thread.tacv2", "Ops", "group-1"));
        assertThat(data.channel())
                .isEqualTo(new TeamsChannelData.ChannelInfo("19:chan@thread.tacv2", "alerts", "standard"));
        assertThat(data.tenantId()).isEqualTo("tenant-1");
        assertThat(data.meetingId()).isNull();
        assertThat(data.notification()).isNull();
        assertThat(Json.at(data.raw(), "settings"))
                .as("the rest stays reachable")
                .isNotNull();
        assertThat(a.tenantId()).isEqualTo("tenant-1");

        assertThat(Activity.parse(codec, "{\"type\":\"message\"}").teamsChannelData())
                .isNull();
    }

    @Test
    void anOutboundMessageCanAlertAndBeMarkedImportant() {
        Activity a = Activity.message("Deploy failed").toBuilder()
                .summary("Deploy failed")
                .importance("high")
                .attachmentLayout("carousel")
                .expiration("2026-09-10T00:00:00Z")
                .teamsChannelData(TeamsChannelData.alert())
                .build();

        CardValue json = a.toJson();
        assertThat(Json.str(json, "summary")).isEqualTo("Deploy failed");
        assertThat(Json.str(json, "importance")).isEqualTo("high");
        assertThat(Json.str(json, "attachmentLayout")).isEqualTo("carousel");
        assertThat(Json.str(json, "expiration")).isEqualTo("2026-09-10T00:00:00Z");
        assertThat(Json.bool(Json.at(Json.at(json, "channelData"), "notification"), "alert"))
                .isTrue();

        Activity again = Activity.fromJson(codec.read(codec.write(json)));
        assertThat(again.toBuilder().build()).isEqualTo(a);
        assertThat(Objects.requireNonNull(again.teamsChannelData()).notification())
                .isEqualTo(TeamsChannelData.NotificationInfo.ALERT);
    }

    @Test
    void anEventSaysWhatHappenedInItsName() {
        Activity a = Activity.parse(codec, """
                {"type":"event","name":"application/vnd.microsoft.meetingStart",
                 "value":{"id":"m-1","title":"Standup","startTime":"2026-09-09T00:00:00Z"},
                 "channelData":{"meeting":{"id":"m-1"},"tenant":{"id":"tenant-1"}}}
                """);

        assertThat(a.isEvent()).isTrue();
        assertThat(a.isMessage()).isFalse();
        assertThat(a.name()).isEqualTo("application/vnd.microsoft.meetingStart");
        assertThat(Json.str(a.value(), "title")).isEqualTo("Standup");
        assertThat(Objects.requireNonNull(a.teamsChannelData()).meetingId()).isEqualTo("m-1");
    }

    @Test
    void channelDataIsWrittenAsItIsRead() {
        TeamsChannelData data = TeamsChannelData.builder()
                .team(new TeamsChannelData.TeamInfo("19:team", "Ops", "group-1"))
                .channel(new TeamsChannelData.ChannelInfo("19:chan", "alerts", "standard"))
                .tenantId("tenant-1")
                .eventType("channelCreated")
                .meetingId("m-1")
                .notification(new TeamsChannelData.NotificationInfo(null, true, "https://example.com/r"))
                .build();

        CardValue json = codec.read(codec.write(data.toJson()));
        TeamsChannelData again = Objects.requireNonNull(TeamsChannelData.fromJson(json));

        assertThat(again).usingRecursiveComparison().ignoringFields("raw").isEqualTo(data);
        assertThat(again.raw()).isEqualTo(json);
    }

    @Test
    void aMentionIsWrittenAsTheEntityItIsReadFrom() {
        Mention mention = new Mention(new ChannelAccount("29:u", "Vince", null), "<at>Vince</at>");

        assertThat(Mention.fromEntity(mention.toEntity())).isEqualTo(mention);
    }
}
