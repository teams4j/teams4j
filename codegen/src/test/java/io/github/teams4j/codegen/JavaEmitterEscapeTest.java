package io.github.teams4j.codegen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Schema text lands in generated comments; none of it may end one. */
class JavaEmitterEscapeTest {

    @Test
    void aCommentTerminatorIsNeutralisedHoweverItIsSpelled() {
        assertThat(JavaEmitter.escape("a */ b")).doesNotContain("*/");
        // javac translates unicode escapes before it reads comments.
        assertThat(JavaEmitter.escape("a \\u002a\\u002f b")).doesNotContain("\\");
    }

    @Test
    void aVersionMustBeAVersion() {
        assertThat(JavaEmitter.since("1.5")).isEqualTo("1.5");
        assertThatThrownBy(() -> JavaEmitter.since("1.5 */ int x; /*")).isInstanceOf(IllegalStateException.class);
    }
}
