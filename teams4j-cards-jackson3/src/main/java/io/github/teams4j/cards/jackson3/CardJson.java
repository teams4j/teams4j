package io.github.teams4j.cards.jackson3;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;

/** Pre-configured {@link ObjectMapper} instances for Adaptive Cards. */
public final class CardJson {

    private CardJson() {}

    /** A mapper that drops unknown properties and reads unknown enum values as null. */
    public static ObjectMapper mapper() {
        return base().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .configure(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true)
                .build();
    }

    /** A mapper that rejects any property the model does not know. */
    public static ObjectMapper strictMapper() {
        return base().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
                .build();
    }

    /** The deepest nesting read. */
    public static final int MAX_NESTING_DEPTH = 128;

    private static JsonMapper.Builder base() {
        JsonFactory factory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder()
                        .maxNestingDepth(MAX_NESTING_DEPTH)
                        .build())
                .build();
        return JsonMapper.builder(factory)
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
                // Jackson 3 sorts by default; the model's declared order is the wire order.
                .disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                // As a Double, 1e400 would be written as "Infinity".
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .addModule(new CardsModule());
    }
}
