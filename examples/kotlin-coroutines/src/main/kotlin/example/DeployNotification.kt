package example

import io.github.teams4j.cards.Colors
import io.github.teams4j.cards.FontSize
import io.github.teams4j.cards.FontWeight
import io.github.teams4j.cards.kotlin.adaptiveCard
import io.github.teams4j.webhook.WebhookException
import io.github.teams4j.webhook.WorkflowsWebhookClient
import io.github.teams4j.webhook.kotlin.sendAwait
import java.time.Instant
import kotlinx.coroutines.runBlocking

fun main(): Unit = runBlocking {
    val webhookUrl = System.getenv("TEAMS_WEBHOOK_URL")
        ?: error("set TEAMS_WEBHOOK_URL first (and never commit it: the URL is a write credential)")

    val teams = WorkflowsWebhookClient.create(webhookUrl)

    val card = adaptiveCard {
        body {
            textBlock("Deploy failed: api") {
                weight = FontWeight.BOLDER
                size = FontSize.LARGE
                color = Colors.ATTENTION
            }
            factSet {
                fact("Commit", "9f2c1ab")
                fact("Reason", "health check timed out")
                fact("At", Instant.now().toString())
            }
        }
        webhookActions {
            actionOpenUrl("View logs", "https://ci.example.com/builds/4711")
        }
    }

    try {
        val response = teams.sendAwait(card)
        println("HTTP ${response.statusCode()} in ${response.attempts()} attempt(s)")
    } catch (e: WebhookException) {
        System.err.println("could not notify Teams: ${e.message}")
    }
}
