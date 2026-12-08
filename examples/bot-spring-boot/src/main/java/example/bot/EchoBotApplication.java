package example.bot;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import io.github.teams4j.bot.Activity;
import io.github.teams4j.bot.ActivityHandler;
import io.github.teams4j.bot.ConnectorClient;
import io.github.teams4j.bot.ConversationReference;
import io.github.teams4j.bot.InvokeResponse;
import io.github.teams4j.cards.dsl.Actions;
import io.github.teams4j.cards.dsl.Cards;

@SpringBootApplication
public class EchoBotApplication {

    private static final Logger log = LoggerFactory.getLogger(EchoBotApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(EchoBotApplication.class, args);
    }

    @Bean
    ActivityHandler echo(ConnectorClient connector) {
        return activity -> {
            ConversationReference where = activity.conversationReference();
            if (where == null) {
                return null;
            }
            if (activity.isBotAdded(connector.botId())) {
                connector.sendActivity(where, Activity.message("Hello! Say something and I will echo it."));
            } else if (activity.isInvoke()) {
                // Before the value check: an Action.Execute invoke carries a value too.
                return InvokeResponse.message("Received " + activity.name());
            } else if (activity.value() != null) {
                connector.replyToActivity(where, activity.id(), Activity.message("You pressed: " + activity.value()));
            } else if (activity.isMessage()) {
                connector.replyToActivity(where, activity.id(), connector.cardActivity(Cards.card()
                        .text("You said: " + activity.textWithoutMentions())
                        .action(Actions.submit("Press me", Map.of("pressed", true)))));
            } else {
                log.info("ignoring a {} activity", activity.type());
            }
            return null;
        };
    }
}
