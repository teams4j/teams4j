package example.boot;

import java.util.Optional;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import io.github.teams4j.webhook.WorkflowsWebhookClient;

@SpringBootApplication
public class DeployNotificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeployNotificationApplication.class, args);
    }

    @Bean
    DeployNotifier deployNotifier(Optional<WorkflowsWebhookClient> teams) {
        return new DeployNotifier(teams);
    }

    @Bean
    CommandLineRunner demo(DeployNotifier notifier) {
        return args -> notifier.deployFailed("api", "9f2c1ab", "health check timed out",
                "https://ci.example.com/builds/4711");
    }
}
