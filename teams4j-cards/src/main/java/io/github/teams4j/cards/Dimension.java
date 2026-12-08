package io.github.teams4j.cards;

import java.math.BigDecimal;
import java.util.Objects;

/** A size that is either a number or a string; {@code 2} and {@code "2"} are distinct. */
public sealed interface Dimension {

    /** The numeric form: a relative weight for a column width, a percentage for a label width. */
    record Numeric(BigDecimal value) implements Dimension {
        public Numeric {
            Objects.requireNonNull(value, "value");
        }
    }

    /** The string form: a keyword such as {@code "auto"}, or a pixel value such as {@code "50px"}. */
    record Text(String value) implements Dimension {
        public Text {
            Objects.requireNonNull(value, "value");
        }
    }

    /** The numeric form. */
    static Dimension of(long value) {
        return new Numeric(BigDecimal.valueOf(value));
    }

    /** The numeric form. */
    static Dimension of(double value) {
        return new Numeric(BigDecimal.valueOf(value));
    }

    /** The string form. */
    static Dimension of(String value) {
        return new Text(value);
    }
}
