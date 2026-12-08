package io.github.teams4j.bot;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * The {@code value} of a {@code message/fetchTask} invoke: a thumb pressed on a message sent with
 * {@link Activity.Builder#customFeedback()}.
 *
 * @param reaction {@code like} or {@code dislike}
 */
public record FeedbackDialogRequest(@Nullable String reaction) {

    /** Reads the invoke, or null when the activity is not a feedback dialog request. */
    public static @Nullable FeedbackDialogRequest parse(Activity activity) {
        Objects.requireNonNull(activity, "activity");
        var data = Json.at(activity.value(), "data");
        if (!activity.isInvoke(InvokeNames.MESSAGE_FETCH_TASK) || !"feedback".equals(Json.str(data, "actionName"))) {
            return null;
        }
        return new FeedbackDialogRequest(Json.str(Json.at(data, "actionValue"), "reaction"));
    }
}
