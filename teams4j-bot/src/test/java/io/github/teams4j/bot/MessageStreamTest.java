package io.github.teams4j.bot;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MessageStreamTest {

    private static final String ACTIVITIES = "/v3/conversations/a%3A1/activities";

    private WireMockServer server;
    private long now = 1_000_000;

    private final Clock clock = new Clock() {
        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(now);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    };

    @BeforeEach
    void start() {
        server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        server.start();
        server.stubFor(post(anyUrl())
                .inScenario("stream")
                .whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("open")
                .willReturn(aResponse().withStatus(201).withBody("{\"id\":\"s-1\"}")));
        server.stubFor(post(anyUrl())
                .inScenario("stream")
                .whenScenarioStateIs("open")
                .willReturn(aResponse().withStatus(202).withBody("{}")));
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private MessageStream stream() {
        ConnectorClient connector = ConnectorClient.builder("app-id")
                .tokenProvider(TokenProvider.none())
                .clock(clock)
                .build();
        return connector.stream(Activity.builder()
                .type(ActivityTypes.MESSAGE)
                .id("m-1")
                .serviceUrl(server.baseUrl())
                .conversation(new ConversationAccount("a:1", null, "personal", null, null))
                .build());
    }

    private void sent(String json) {
        server.verify(1, postRequestedFor(urlEqualTo(ACTIVITIES)).withRequestBody(equalToJson(json)));
    }

    @Test
    void statusThenTextThenTheMessage() {
        MessageStream stream = stream();

        stream.inform("Searching…");
        now += 1000;
        stream.append("A brown fox");
        stream.append(" jumped");
        now += 1000;
        stream.append(" over");
        stream.close();

        sent("""
                {"type":"typing","text":"Searching…","replyToId":"m-1",
                 "entities":[{"type":"streaminfo","streamType":"informative","streamSequence":1}]}""");
        sent("""
                {"type":"typing","text":"A brown fox","replyToId":"m-1",
                 "entities":[{"type":"streaminfo","streamId":"s-1","streamType":"streaming","streamSequence":2}]}""");
        sent("""
                {"type":"typing","text":"A brown fox jumped over","replyToId":"m-1",
                 "entities":[{"type":"streaminfo","streamId":"s-1","streamType":"streaming","streamSequence":3}]}""");
        sent("""
                {"type":"message","text":"A brown fox jumped over","replyToId":"m-1",
                 "entities":[{"type":"streaminfo","streamId":"s-1","streamType":"final"}]}""");
        assertThat(server.getAllServeEvents()).hasSize(4);
    }

    @Test
    void theClosingMessageKeepsItsOwnPartsAndTakesTheStreamedText() {
        MessageStream stream = stream();
        stream.append("Done.");

        stream.close(Activity.builder()
                .type(ActivityTypes.MESSAGE)
                .suggestedActions(CardAction.imBack("Again"))
                .build());

        sent("""
                {"type":"message","text":"Done.","replyToId":"m-1",
                 "suggestedActions":{"actions":[{"type":"imBack","title":"Again","value":"Again"}]},
                 "entities":[{"type":"streaminfo","streamId":"s-1","streamType":"final"}]}""");
    }

    @Test
    void aStreamNeverWrittenToClosesAsAPlainReply() {
        stream().close(Activity.message("Nothing to stream."));

        sent("{\"type\":\"message\",\"text\":\"Nothing to stream.\",\"replyToId\":\"m-1\"}");
    }

    @Test
    void refusesAStatusAfterTextAndAnythingAfterClose() {
        MessageStream stream = stream();
        stream.append("text");

        assertThatThrownBy(() -> stream.inform("late")).isInstanceOf(IllegalStateException.class);
        stream.close();
        assertThatThrownBy(() -> stream.append("more")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(stream::close).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anActivityWithoutAConversationCannotBeStreamedTo() {
        ConnectorClient connector = ConnectorClient.builder("app-id")
                .tokenProvider(TokenProvider.none())
                .build();

        assertThatThrownBy(() -> connector.stream(Activity.message("hi"))).isInstanceOf(IllegalArgumentException.class);
    }
}
