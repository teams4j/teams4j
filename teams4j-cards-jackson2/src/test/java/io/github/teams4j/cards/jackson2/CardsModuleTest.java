package io.github.teams4j.cards.jackson2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import io.github.teams4j.cards.CardAction;
import io.github.teams4j.cards.CardElement;
import io.github.teams4j.cards.CardValue;
import io.github.teams4j.cards.Column;
import io.github.teams4j.cards.Dimension;
import io.github.teams4j.cards.FallbackDrop;
import io.github.teams4j.cards.FontWeight;
import io.github.teams4j.cards.TextBlock;

/** The shapes {@link CardsModule} binds by hand: an open value, a size, a fallback, an enum by name. */
class CardsModuleTest {

    private static final ObjectMapper STRICT = CardJson.strictMapper();
    private static final ObjectMapper LENIENT = CardJson.mapper();

    private static String textBlock(String property, String value) {
        return "{\"type\":\"TextBlock\",\"text\":\"a\",\"" + property + "\":" + value + "}";
    }

    private static void roundTrips(String json, Class<?> type) throws Exception {
        String written = STRICT.writeValueAsString(STRICT.readValue(json, type));
        assertThat(STRICT.readTree(written)).isEqualTo(STRICT.readTree(json));
    }

    @Test
    void anOpenValueKeepsEveryShape() throws Exception {
        String json = "{\"s\":\"x\",\"n\":1.50,\"t\":true,\"f\":false,\"z\":null,\"a\":[1,[2]],\"o\":{}}";

        assertThat(STRICT.writeValueAsString(STRICT.readValue(json, CardValue.class)))
                .isEqualTo(json);
    }

    @Test
    void aSizeIsANumberOrAScalarReadAsText() throws Exception {
        assertThat(STRICT.readValue("{\"width\":true}", Column.class).width()).isEqualTo(new Dimension.Text("true"));
        assertThatThrownBy(() -> STRICT.readValue("{\"width\":[1]}", Column.class))
                .hasMessageContaining("Dimension");
    }

    @Test
    void aModelEnumIsReadByNameOnly() throws Exception {
        assertThat(STRICT.readValue(textBlock("weight", "\"BOLDER\""), TextBlock.class)
                        .weight())
                .isEqualTo(FontWeight.BOLDER);
        assertThatThrownBy(() -> STRICT.readValue(textBlock("weight", "1"), TextBlock.class))
                .hasMessageContaining("an enum is read by name");
        assertThatThrownBy(() -> STRICT.readValue(textBlock("weight", "\"heavy\""), TextBlock.class))
                .hasMessageContaining("not one of");
        assertThat(LENIENT.readValue(textBlock("weight", "1"), TextBlock.class).weight())
                .isNull();
        assertThat(LENIENT.readValue(textBlock("weight", "\"heavy\""), TextBlock.class)
                        .weight())
                .isNull();
    }

    @Test
    void anEnumOutsideTheModelIsLeftToJackson() throws Exception {
        assertThat(STRICT.readValue("\"seconds\"", TimeUnit.class)).isEqualTo(TimeUnit.SECONDS);
    }

    @Test
    void aFallbackIsAReplacementOrDrop() throws Exception {
        roundTrips(textBlock("fallback", "{\"type\":\"TextBlock\",\"text\":\"b\"}"), CardElement.class);
        roundTrips(textBlock("fallback", "\"drop\""), CardElement.class);
        roundTrips("{\"type\":\"Action.Submit\",\"fallback\":{\"type\":\"Action.Submit\"}}", CardAction.class);
        roundTrips("{\"type\":\"Action.Submit\",\"fallback\":\"drop\"}", CardAction.class);
        roundTrips("{\"type\":\"Column\",\"fallback\":{\"type\":\"Column\"}}", Column.class);
        roundTrips("{\"type\":\"Column\",\"fallback\":\"drop\"}", Column.class);
    }

    @Test
    void dropIsReadWhateverItsCaseAndAnyOtherStringIsRefused() throws Exception {
        assertThat(STRICT.readValue(textBlock("fallback", "\" Drop \""), TextBlock.class)
                        .fallback())
                .isEqualTo(FallbackDrop.DROP);
        assertThatThrownBy(() -> STRICT.readValue(textBlock("fallback", "\"keep\""), TextBlock.class))
                .hasMessageContaining("expected \"drop\" or an element");
    }
}
