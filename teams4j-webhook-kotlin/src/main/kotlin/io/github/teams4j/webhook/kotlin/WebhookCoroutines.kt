package io.github.teams4j.webhook.kotlin

import io.github.teams4j.cards.AdaptiveCard
import io.github.teams4j.cards.WebhookAction
import io.github.teams4j.cards.dsl.CardBuilder
import io.github.teams4j.webhook.WebhookMessage
import io.github.teams4j.webhook.WebhookResponse
import io.github.teams4j.webhook.WorkflowsWebhookClient
import kotlinx.coroutines.future.await

/**
 * Suspending [WorkflowsWebhookClient.send]: cancelling the coroutine cancels the send. Not named `send`: the blocking
 * member would shadow the extension.
 */
public suspend fun WorkflowsWebhookClient.sendAwait(card: AdaptiveCard): WebhookResponse = sendAsync(card).await()

/** Builds and sends a card from a coroutine. */
public suspend fun WorkflowsWebhookClient.sendAwait(card: CardBuilder<WebhookAction>): WebhookResponse =
    sendAsync(card).await()

/** Sends an already-built envelope from a coroutine. */
public suspend fun WorkflowsWebhookClient.sendAwait(message: WebhookMessage): WebhookResponse =
    sendAsync(message).await()
