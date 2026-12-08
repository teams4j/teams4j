package io.github.teams4j.fuzz;

import java.nio.charset.StandardCharsets;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;
import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;
import io.github.teams4j.cards.JsonCodec;
import io.github.teams4j.cards.jackson2.JacksonJsonCodec;
import io.github.teams4j.cards.kotlinx.KotlinxJsonCodec;

/** Which malformed text each codec refuses is its parser's business; text both accept must agree. */
class JsonCodecAgreementFuzzTest {

    private static final JsonCodec JACKSON = new JacksonJsonCodec();
    private static final JsonCodec KOTLINX = new KotlinxJsonCodec();

    @FuzzTest
    void read(FuzzedDataProvider data) {
        String text = new String(data.consumeRemainingAsBytes(), StandardCharsets.UTF_8);
        CardValue viaJackson = read(JACKSON, text);
        CardValue viaKotlinx = read(KOTLINX, text);
        if (viaJackson == null || viaKotlinx == null) {
            return;
        }
        if (!viaJackson.equals(viaKotlinx)) {
            throw new AssertionError("Jackson read " + viaJackson + ", kotlinx read " + viaKotlinx);
        }
        for (JsonCodec writer : new JsonCodec[] {JACKSON, KOTLINX}) {
            String written = writer.write(viaJackson);
            for (JsonCodec reader : new JsonCodec[] {JACKSON, KOTLINX}) {
                if (!viaJackson.equals(reader.read(written))) {
                    throw new AssertionError(
                            name(writer) + " wrote " + written + ", which " + name(reader) + " reads back differently");
                }
            }
        }
    }

    private static String name(JsonCodec codec) {
        return codec instanceof JacksonJsonCodec ? "Jackson" : "kotlinx";
    }

    private static @Nullable CardValue read(JsonCodec codec, String text) {
        try {
            return codec.read(text);
        } catch (IllegalArgumentException refused) {
            return null;
        }
    }
}
