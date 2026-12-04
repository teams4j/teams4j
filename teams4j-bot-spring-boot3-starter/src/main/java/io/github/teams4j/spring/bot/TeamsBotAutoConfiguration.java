package io.github.teams4j.spring.bot;

import java.util.Objects;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import io.github.teams4j.bot.ActivityEndpoint;
import io.github.teams4j.bot.ActivityHandler;
import io.github.teams4j.bot.ActivityReceiver;
import io.github.teams4j.bot.BotCredentials;
import io.github.teams4j.bot.BotTokenVerifier;
import io.github.teams4j.bot.ConnectorClient;
import io.github.teams4j.bot.TokenProvider;
import io.github.teams4j.cards.CardWriter;
import io.github.teams4j.cards.JsonCodec;
import io.github.teams4j.http.HttpTransport;

/**
 * Registers a bot from {@code teams4j.bot.*}: the credentials, the token verifier, the receiver,
 * the Connector client, and -- in a Spring MVC application that declares an {@link ActivityHandler}
 * bean -- the messaging endpoint itself.
 *
 * <pre>{@code
 * teams4j:
 *   bot:
 *     app-id: ${TEAMS_BOT_APP_ID}
 *     app-secret: ${TEAMS_BOT_APP_SECRET}
 *     tenant-id: ${TEAMS_BOT_TENANT_ID:}   # single-tenant registrations only
 * }</pre>
 *
 * <p>Nothing is created until {@code teams4j.bot.app-id} is set; blank counts as unset. Every bean
 * gives way to one of the application's own through {@code @ConditionalOnMissingBean}, and an
 * {@link HttpTransport} bean, when there is one, carries every teams4j client's HTTP.
 *
 * <p>An app id without a secret fails startup, except under {@code teams4j.bot.allow-anonymous},
 * the local-emulator mode: then there are no {@link BotCredentials}, the verifier lets a request
 * without a token through, and the Connector client sends none.
 *
 * <p>The endpoint is a {@code @RestController} on {@code teams4j.bot.path}, {@code /api/messages}
 * by default. It appears only when the application has Spring MVC and an {@code ActivityHandler}
 * bean, which is where the application's logic goes; without a handler the beans are there for a
 * controller of the application's own, built on {@link ActivityEndpoint}.
 *
 * <p>The Jackson binding is registered as in the webhook starter (Jackson 3 over 2); a
 * {@code CardWriter} or {@code JsonCodec} bean of the application's own wins.
 */
@AutoConfiguration
@EnableConfigurationProperties(TeamsBotProperties.class)
@Conditional(OnBotAppIdCondition.class)
public class TeamsBotAutoConfiguration {

    /** The Jackson 3 binding, by class name so the Jackson types load only when present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = JACKSON3)
    static class Jackson3BindingConfiguration {

        @Bean
        @ConditionalOnMissingBean(CardWriter.class)
        CardWriter teams4jCardWriter() {
            return new io.github.teams4j.cards.jackson3.JacksonCardWriter();
        }

        @Bean
        @ConditionalOnMissingBean(JsonCodec.class)
        JsonCodec teams4jJsonCodec() {
            return new io.github.teams4j.cards.jackson3.JacksonJsonCodec();
        }
    }

    /** The Jackson 2 binding, when Jackson 3's is absent. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = JACKSON2)
    @ConditionalOnMissingClass(JACKSON3)
    static class Jackson2BindingConfiguration {

        @Bean
        @ConditionalOnMissingBean(CardWriter.class)
        CardWriter teams4jCardWriter() {
            return new io.github.teams4j.cards.jackson2.JacksonCardWriter();
        }

        @Bean
        @ConditionalOnMissingBean(JsonCodec.class)
        JsonCodec teams4jJsonCodec() {
            return new io.github.teams4j.cards.jackson2.JacksonJsonCodec();
        }
    }

    static final String JACKSON3 = "io.github.teams4j.cards.jackson3.JacksonCardWriter";
    static final String JACKSON2 = "io.github.teams4j.cards.jackson2.JacksonCardWriter";

    /** The credentials, once there is a secret to mint tokens from. */
    @Configuration(proxyBeanMethods = false)
    @Conditional(OnBotAppSecretCondition.class)
    static class CredentialsConfiguration {

        @Bean
        @ConditionalOnMissingBean
        BotCredentials botCredentials(TeamsBotProperties properties) {
            // Non-null because of the conditions; checked so that removing one fails here with a
            // sentence rather than at the first request.
            String appId = Objects.requireNonNull(properties.getAppId(), "teams4j.bot.app-id");
            String secret = Objects.requireNonNull(properties.getAppSecret(), "teams4j.bot.app-secret");
            String tenant = properties.getTenantId();
            return tenant == null || tenant.isBlank()
                    ? BotCredentials.of(appId, secret)
                    : BotCredentials.singleTenant(appId, secret, tenant);
        }
    }

    @Bean
    @ConditionalOnMissingBean
    public BotTokenVerifier botTokenVerifier(
            TeamsBotProperties properties, ObjectProvider<JsonCodec> codec, ObjectProvider<HttpTransport> transport) {
        String tenant = properties.getTenantId();
        BotTokenVerifier.Builder builder = BotTokenVerifier.builder(
                        Objects.requireNonNull(properties.getAppId(), "teams4j.bot.app-id"))
                .tenantId(tenant == null || tenant.isBlank() ? null : tenant)
                .clockSkew(properties.getClockSkew())
                .keyCacheTtl(properties.getKeyCacheTtl())
                .requestTimeout(properties.getRequestTimeout());
        if (properties.isAllowAnonymous()) {
            builder.allowAnonymous();
        }
        builder.allowedCallers(properties.getAllowedCallers());
        codec.ifAvailable(builder::jsonCodec);
        transport.ifAvailable(builder::transport);
        return builder.build();
    }

    /**
     * Refuses anonymous inbound next to a client that sends a token, whichever beans supply either: a
     * request without a token would get a reply carrying the bot's real one.
     */
    @Bean
    static SmartInitializingSingleton teams4jBotAnonymousGuard(
            ObjectProvider<BotTokenVerifier> verifiers,
            ObjectProvider<ActivityReceiver> receivers,
            ObjectProvider<ActivityEndpoint> endpoints,
            ObjectProvider<BotCredentials> credentials,
            ObjectProvider<ConnectorClient> connectors) {
        return () -> {
            boolean anonymous = verifiers.stream().anyMatch(BotTokenVerifier::allowsAnonymous)
                    || receivers.stream().anyMatch(ActivityReceiver::allowsAnonymous)
                    || endpoints.stream().anyMatch(ActivityEndpoint::allowsAnonymous);
            boolean credentialed = credentials.stream().findAny().isPresent()
                    || connectors.stream().anyMatch(ConnectorClient::sendsToken);
            if (anonymous && credentialed) {
                throw new IllegalStateException("teams4j.bot.allow-anonymous (or a BotTokenVerifier,"
                        + " ActivityReceiver or ActivityEndpoint that allows anonymous requests) cannot be combined with credentials"
                        + " (teams4j.bot.app-secret, a BotCredentials bean, or a ConnectorClient that sends a"
                        + " token): remove the secret for local emulator runs");
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean
    public ActivityReceiver activityReceiver(
            BotTokenVerifier verifier, TeamsBotProperties properties, ObjectProvider<JsonCodec> codec) {
        return new ActivityReceiver(verifier, codec.getIfAvailable(JsonCodec::discover), properties.getMaxBodyLength());
    }

    @Bean
    @ConditionalOnMissingBean
    public ConnectorClient connectorClient(
            ObjectProvider<BotCredentials> credentials,
            TeamsBotProperties properties,
            ObjectProvider<JsonCodec> codec,
            ObjectProvider<CardWriter> cardWriter,
            ObjectProvider<HttpTransport> transport) {
        BotCredentials chosen = credentials.getIfAvailable();
        ConnectorClient.Builder builder;
        if (chosen != null) {
            builder = ConnectorClient.builder(chosen);
        } else if (properties.isAllowAnonymous()) {
            // No secret and a local emulator: the client sends no token.
            builder = ConnectorClient.builder(Objects.requireNonNull(properties.getAppId(), "teams4j.bot.app-id"))
                    .tokenProvider(TokenProvider.none());
        } else {
            throw new IllegalStateException(
                    "teams4j.bot.app-secret is required once teams4j.bot.app-id is set (unless allow-anonymous is on)");
        }
        builder.validation(properties.getValidation())
                .maxAttempts(properties.getMaxAttempts())
                .initialBackoff(properties.getInitialBackoff())
                .maxBackoff(properties.getMaxBackoff())
                .requestTimeout(properties.getRequestTimeout())
                .connectTimeout(properties.getConnectTimeout())
                .serviceUrlHosts(properties.getServiceUrlHosts());
        codec.ifAvailable(builder::jsonCodec);
        cardWriter.ifAvailable(builder::cardWriter);
        transport.ifAvailable(builder::transport);
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    public ActivityEndpoint activityEndpoint(ActivityReceiver receiver, ObjectProvider<JsonCodec> codec) {
        JsonCodec chosen = codec.getIfAvailable();
        return chosen == null ? new ActivityEndpoint(receiver) : new ActivityEndpoint(receiver, chosen);
    }

    /**
     * The endpoint, for a Spring MVC application with a handler. Conditional on the class by name so
     * that spring-web stays a compile-only dependency of the starter.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
    @ConditionalOnBean(ActivityHandler.class)
    static class EndpointConfiguration {

        @Bean
        @ConditionalOnMissingBean
        TeamsBotController teamsBotController(ActivityEndpoint endpoint, ActivityHandler handler) {
            return new TeamsBotController(endpoint, handler);
        }
    }
}
