package io.github.teams4j.bot;

import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * A source behind an AI answer, shown where the text says {@code [1]}; Teams shows up to 20 on a message.
 *
 * @param name the source's title, up to 80 characters
 * @param summary the {@code abstract}: an excerpt, up to 160 characters
 * @param keywords up to three, of up to 28 characters each
 * @param icon one of Teams' icon names, such as {@code Microsoft Word}, {@code PDF} or {@code Source Code}
 * @param card an Adaptive Card as a JSON string
 */
public record Citation(
        String name,
        @Nullable String url,
        @Nullable String summary,
        @Nullable List<String> keywords,
        @Nullable String icon,
        @Nullable String card,
        @Nullable SensitivityLabel sensitivityLabel) {

    public Citation {
        Objects.requireNonNull(name, "name");
        keywords = keywords == null ? null : List.copyOf(keywords);
    }

    public static Citation of(String name) {
        return new Citation(name, null, null, null, null, null, null);
    }

    public static Citation of(String name, String url) {
        return of(name).withUrl(url);
    }

    public Citation withUrl(@Nullable String url) {
        return new Citation(name, url, summary, keywords, icon, card, sensitivityLabel);
    }

    public Citation withSummary(@Nullable String summary) {
        return new Citation(name, url, summary, keywords, icon, card, sensitivityLabel);
    }

    public Citation withKeywords(String... keywords) {
        return new Citation(name, url, summary, List.of(keywords), icon, card, sensitivityLabel);
    }

    public Citation withIcon(@Nullable String icon) {
        return new Citation(name, url, summary, keywords, icon, card, sensitivityLabel);
    }

    public Citation withCard(@Nullable String card) {
        return new Citation(name, url, summary, keywords, icon, card, sensitivityLabel);
    }

    public Citation withSensitivityLabel(@Nullable SensitivityLabel sensitivityLabel) {
        return new Citation(name, url, summary, keywords, icon, card, sensitivityLabel);
    }

    CardValue toJson(int position) {
        Json.ObjectBuilder appearance = new Json.ObjectBuilder()
                .put("@type", "DigitalDocument")
                .put("name", name)
                .put("url", url)
                .put("abstract", summary)
                .put("text", card)
                .put("encodingFormat", card == null ? null : Attachment.ADAPTIVE_CARD_CONTENT_TYPE)
                .put("usageInfo", sensitivityLabel == null ? null : sensitivityLabel.toJson());
        if (keywords != null) {
            appearance.put("keywords", keywords.stream().map(CardValue::of).toList());
        }
        if (icon != null) {
            appearance.put(
                    "image",
                    new Json.ObjectBuilder()
                            .put("@type", "ImageObject")
                            .put("name", icon)
                            .build());
        }
        return new Json.ObjectBuilder()
                .put("@type", "Claim")
                .put("position", CardValue.of((long) position))
                .put("appearance", appearance.build())
                .build();
    }
}
