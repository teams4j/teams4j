package io.github.teams4j.spring.webhook;

import java.util.Objects;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import io.github.teams4j.cards.CardWriter;
import io.github.teams4j.http.HttpTransport;
import io.github.teams4j.webhook.WorkflowsWebhookClient;

/**
 * Registers a {@link WorkflowsWebhookClient} from {@code teams4j.webhook.*} when the {@code url} is not blank.
 *
 * <p>A {@code WorkflowsWebhookClient} or {@link CardWriter} bean replaces the default; an {@link HttpTransport} bean is
 * used when present.
 */
@AutoConfiguration
@EnableConfigurationProperties(TeamsWebhookProperties.class)
@Conditional(OnWebhookUrlCondition.class)
public class TeamsWebhookAutoConfiguration {

    /** Conditions name the class as a string so the Jackson types load only when present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = JACKSON3)
    static class Jackson3CardWriterConfiguration {

        @Bean
        @ConditionalOnMissingBean(CardWriter.class)
        CardWriter teams4jCardWriter() {
            return new io.github.teams4j.cards.jackson3.JacksonCardWriter();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = JACKSON2)
    @ConditionalOnMissingClass(JACKSON3)
    static class Jackson2CardWriterConfiguration {

        @Bean
        @ConditionalOnMissingBean(CardWriter.class)
        CardWriter teams4jCardWriter() {
            return new io.github.teams4j.cards.jackson2.JacksonCardWriter();
        }
    }

    static final String JACKSON3 = "io.github.teams4j.cards.jackson3.JacksonCardWriter";
    static final String JACKSON2 = "io.github.teams4j.cards.jackson2.JacksonCardWriter";

    @Bean
    @ConditionalOnMissingBean
    public WorkflowsWebhookClient workflowsWebhookClient(
            TeamsWebhookProperties properties,
            ObjectProvider<CardWriter> cardWriter,
            ObjectProvider<HttpTransport> transport) {
        String url = Objects.requireNonNull(properties.getUrl(), "teams4j.webhook.url");
        WorkflowsWebhookClient.Builder builder = WorkflowsWebhookClient.builder(url)
                .validation(properties.getValidation())
                .rateLimit(properties.getRateLimit())
                .permitsPerSecond(properties.getPermitsPerSecond())
                .maxAttempts(properties.getMaxAttempts())
                .initialBackoff(properties.getInitialBackoff())
                .maxBackoff(properties.getMaxBackoff())
                .requestTimeout(properties.getRequestTimeout())
                .connectTimeout(properties.getConnectTimeout());
        if (properties.isAllowPlainHttp()) {
            builder.allowPlainHttp();
        }
        cardWriter.ifAvailable(builder::cardWriter);
        transport.ifAvailable(builder::transport);
        return builder.build();
    }
}
