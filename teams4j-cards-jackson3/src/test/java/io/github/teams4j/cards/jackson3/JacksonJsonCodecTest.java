package io.github.teams4j.cards.jackson3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import io.github.teams4j.cards.CardValue;

class JacksonJsonCodecTest {

    private final JacksonJsonCodec codec = new JacksonJsonCodec();

    @Test
    void readsOneDocumentAndWritesItBack() {
        assertThat(codec.write(codec.read("{\"a\":[1,null]}"))).isEqualTo("{\"a\":[1,null]}");
        assertThat(codec.read("null")).isEqualTo(CardValue.NULL);
        assertThat(codec.priority()).isEqualTo(new JacksonCardWriter().priority());
    }

    @Test
    void anythingButOneDocumentIsRefused() {
        assertThatThrownBy(() -> codec.read("[1]2]"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("not a JSON document");
    }
}
