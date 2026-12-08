package io.github.teams4j.cards;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * An open JSON value, held without binding to any JSON library.
 *
 * <p>Immutable. {@link Num} keeps the exact decimal and {@link Obj} keeps insertion order.
 */
public sealed interface CardValue {

    /** The JSON literal {@code null}, which is not the same as a property being absent. */
    CardValue NULL = new Null();

    /** JSON {@code true}. */
    CardValue TRUE = new Bool(true);

    /** JSON {@code false}. */
    CardValue FALSE = new Bool(false);

    /** A JSON string. */
    record Str(String value) implements CardValue {
        public Str {
            Objects.requireNonNull(value, "value");
        }
    }

    /** A JSON number. */
    record Num(BigDecimal value) implements CardValue {
        public Num {
            Objects.requireNonNull(value, "value");
        }
    }

    /** A JSON boolean. */
    record Bool(boolean value) implements CardValue {}

    /** A JSON array. */
    record Arr(List<CardValue> values) implements CardValue {
        public Arr {
            values = List.copyOf(Objects.requireNonNull(values, "values"));
        }
    }

    /** A JSON object, in the order its entries were given. */
    record Obj(Map<String, CardValue> entries) implements CardValue {
        public Obj {
            Objects.requireNonNull(entries, "entries");
            // Not Map.copyOf: that is unordered, and property order is part of round-tripping.
            Map<String, CardValue> copy = new LinkedHashMap<>();
            entries.forEach((key, value) ->
                    copy.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value")));
            entries = Collections.unmodifiableMap(copy);
        }
    }

    /** The JSON literal {@code null}. Use {@link #NULL} rather than constructing one. */
    record Null() implements CardValue {}

    /** A string value. */
    static CardValue of(String value) {
        return new Str(value);
    }

    /** A numeric value. */
    static CardValue of(long value) {
        return new Num(BigDecimal.valueOf(value));
    }

    /** A numeric value. */
    static CardValue of(double value) {
        return new Num(BigDecimal.valueOf(value));
    }

    /** A numeric value. */
    static CardValue of(BigDecimal value) {
        return new Num(value);
    }

    /** A boolean value. */
    static CardValue of(boolean value) {
        return value ? TRUE : FALSE;
    }

    /** An array value. */
    static CardValue array(List<CardValue> values) {
        return new Arr(values);
    }

    /** An object value. */
    static CardValue object(Map<String, CardValue> entries) {
        return new Obj(entries);
    }

    /**
     * Converts {@code null}, a {@link String}, {@link Number}, {@link Boolean}, string-keyed
     * {@link Map}, {@link Iterable}, array or {@code CardValue}, following nesting.
     *
     * <p>An arbitrary object is not handled: convert it with your JSON binding first.
     *
     * @throws IllegalArgumentException if the value is not one of the shapes above
     */
    static CardValue ofJava(@Nullable Object value) {
        if (value == null) {
            return NULL;
        }
        if (value instanceof CardValue already) {
            return already;
        }
        if (value instanceof String string) {
            return new Str(string);
        }
        if (value instanceof Boolean bool) {
            return of(bool.booleanValue());
        }
        if (value instanceof Number number) {
            return new Num(decimalOf(number));
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, CardValue> entries = new LinkedHashMap<>();
            map.forEach((key, entry) -> {
                if (!(key instanceof String name)) {
                    throw new IllegalArgumentException(
                            "a JSON object needs string keys, but this map has a key of type "
                                    + (key == null ? "null" : key.getClass().getName()));
                }
                entries.put(name, ofJava(entry));
            });
            return new Obj(entries);
        }
        if (value instanceof Iterable<?> iterable) {
            List<CardValue> values = new ArrayList<>();
            iterable.forEach(element -> values.add(ofJava(element)));
            return new Arr(values);
        }
        if (value.getClass().isArray()) {
            int length = Array.getLength(value);
            List<CardValue> values = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                values.add(ofJava(Array.get(value, i)));
            }
            return new Arr(values);
        }
        throw new IllegalArgumentException(value.getClass().getName()
                + " is not a plain JSON value. Convert it with your JSON binding first, then pass"
                + " the result to CardValue.ofJava; see its javadoc.");
    }

    private static BigDecimal decimalOf(Number number) {
        if (number instanceof BigDecimal decimal) {
            return decimal;
        }
        if (number instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (number instanceof Integer || number instanceof Long || number instanceof Short || number instanceof Byte) {
            return BigDecimal.valueOf(number.longValue());
        }
        if (number instanceof Double || number instanceof Float) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return new BigDecimal(number.toString());
    }
}
