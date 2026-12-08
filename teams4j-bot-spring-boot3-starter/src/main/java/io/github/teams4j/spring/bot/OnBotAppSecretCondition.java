package io.github.teams4j.spring.bot;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Blank counts as unset, as with the app id. */
class OnBotAppSecretCondition implements Condition {

    static final String PROPERTY = "teams4j.bot.app-secret";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String secret = context.getEnvironment().getProperty(PROPERTY);
        return secret != null && !secret.isBlank();
    }
}
