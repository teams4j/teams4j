package io.github.teams4j.spring.webhook;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Not {@code @ConditionalOnProperty}: that matches the empty value {@code url: ${TEAMS_WEBHOOK_URL:}} binds to. */
class OnWebhookUrlCondition implements Condition {

    static final String PROPERTY = "teams4j.webhook.url";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String url = context.getEnvironment().getProperty(PROPERTY);
        return url != null && !url.isBlank();
    }
}
