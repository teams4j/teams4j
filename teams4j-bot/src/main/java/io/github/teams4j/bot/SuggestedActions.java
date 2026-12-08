package io.github.teams4j.bot;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import io.github.teams4j.cards.CardValue;

/**
 * Buttons Teams shows with a message, outside any card. Teams shows the first three, and none on a
 * message that has attachments.
 *
 * @param to the ids of the recipients who see the buttons; null for everyone
 */
public record SuggestedActions(@Nullable List<String> to, List<CardAction> actions) {

    public SuggestedActions {
        to = to == null ? null : List.copyOf(to);
        actions = List.copyOf(actions);
    }

    public static SuggestedActions of(CardAction... actions) {
        return new SuggestedActions(null, List.of(actions));
    }

    static @Nullable SuggestedActions fromJson(@Nullable CardValue json) {
        if (!(json instanceof CardValue.Obj)) {
            return null;
        }
        List<CardAction> actions = new ArrayList<>();
        for (CardValue element : Json.list(json, "actions")) {
            CardAction action = CardAction.fromJson(element);
            if (action != null) {
                actions.add(action);
            }
        }
        List<String> to = Json.at(json, "to") == null ? null : Json.strings(json, "to");
        return new SuggestedActions(to, actions);
    }

    CardValue toJson() {
        Json.ObjectBuilder out = new Json.ObjectBuilder();
        if (to != null) {
            out.put("to", to.stream().map(CardValue::of).toList());
        }
        return out.put("actions", actions.stream().map(CardAction::toJson).toList())
                .build();
    }
}
