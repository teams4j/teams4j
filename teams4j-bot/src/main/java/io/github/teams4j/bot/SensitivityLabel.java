package io.github.teams4j.bot;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * A Microsoft Purview sensitivity label, on a message or on a {@link Citation}.
 *
 * @param name shown when Teams cannot resolve the id
 */
public record SensitivityLabel(
        String id, @Nullable String name, @Nullable String description) {

    public SensitivityLabel {
        Objects.requireNonNull(id, "id");
    }

    public static SensitivityLabel of(String id, String name) {
        return new SensitivityLabel(id, Objects.requireNonNull(name, "name"), null);
    }

    CardValue toJson() {
        return new Json.ObjectBuilder()
                .put("@type", "CreativeWork")
                .put("@id", id)
                .put("name", name)
                .put("description", description)
                .build();
    }
}
