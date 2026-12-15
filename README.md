# teams4j

[![Maven Central](https://img.shields.io/maven-central/v/io.github.teams4j/teams4j-cards)](https://central.sonatype.com/namespace/io.github.teams4j)
[![API docs](https://img.shields.io/badge/API_docs-teams4j.github.io-blue)](https://teams4j.github.io/teams4j/reference/javadoc)
[![License](https://img.shields.io/github/license/teams4j/teams4j)](LICENSE)

[![CI](https://github.com/teams4j/teams4j/actions/workflows/ci.yml/badge.svg)](https://github.com/teams4j/teams4j/actions/workflows/ci.yml)
[![CodeQL](https://github.com/teams4j/teams4j/actions/workflows/codeql.yml/badge.svg)](https://github.com/teams4j/teams4j/actions/workflows/codeql.yml)
[![codecov](https://codecov.io/gh/teams4j/teams4j/graph/badge.svg)](https://codecov.io/gh/teams4j/teams4j)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/teams4j/teams4j/badge)](https://scorecard.dev/viewer/?uri=github.com/teams4j/teams4j)
[![OpenSSF Best Practices](https://www.bestpractices.dev/projects/17466/badge)](https://www.bestpractices.dev/projects/17466)
[![SLSA 3](https://slsa.dev/images/gh-badge-level3.svg)](RELEASING.md#verifying-a-release)
[![Reproducible Builds](https://img.shields.io/endpoint?url=https://raw.githubusercontent.com/jvm-repo-rebuild/reproducible-central/master/content/io/github/teams4j/teams4j-cards/badge.json)](https://github.com/jvm-repo-rebuild/reproducible-central/blob/master/content/io/github/teams4j/teams4j-cards/README.md)

Adaptive Cards and Microsoft Teams for the JVM. Build a card in Java or Kotlin, check it against
what Teams actually renders, and post it to a channel through a Workflows webhook.

**Documentation: <https://teams4j.github.io/teams4j/>**

> [!NOTE]
> Unofficial community project. Not affiliated with, sponsored by, or endorsed by Microsoft.

<p align="center">
  <img src="docs/public/screenshots/deploy-failed.png" width="300" alt="A deploy-failure card with three facts and a View logs button, as rendered in Teams">
  <img src="docs/public/screenshots/action-styles.png" width="300" alt="Default, positive and destructive action buttons rendered in Teams">
  <img src="docs/public/screenshots/media-youtube.png" width="300" alt="An embedded YouTube video in a card rendered in Teams">
</p>

```java
WorkflowsWebhookClient teams = WorkflowsWebhookClient.create(System.getenv("TEAMS_WEBHOOK_URL"));

teams.send(Cards.webhookCard()
        .text("Deploy failed: api", t -> t.weight(FontWeight.BOLDER).color(Colors.ATTENTION))
        .facts(f -> f.add("Commit", sha).add("Cause", cause))
        .openUrl("View logs", logUrl));
```

```kotlin
val card = adaptiveCard {
    body {
        textBlock("Deploy failed: api") { weight = FontWeight.BOLDER; color = Colors.ATTENTION }
        factSet { fact("Commit", sha); fact("Cause", cause) }
    }
    webhookActions { actionOpenUrl("View logs", logUrl) }
}
teams.sendAwait(card)
```

Around that one call the client validates the card against the Teams profile, checks the 28 KB
limit, paces to four requests per second, and retries 429 and 5xx with backoff.

When a webhook is not enough -- you need to *receive* -- `teams4j-bot` is the Bot Framework side:
verify what Teams posts, read the activity, answer through the Connector.

```java
Activity activity = receiver.receive(authorizationHeader, body);       // 401 on TokenVerificationException
connector.replyToActivity(activity.conversationReference(), activity.id(),
        connector.cardActivity(Cards.card().text("Got it").action(Actions.submit("Approve"))));
```

## Getting started

Java 17+. Every module is on Maven Central under `io.github.teams4j`; the BOM
(`teams4j-bom`) aligns their versions. `$version` is the current release, the one on the Maven
Central badge above.

```kotlin
// Spring Boot: one dependency, one property (teams4j.webhook.url)
implementation("io.github.teams4j:teams4j-webhook-spring-boot4-starter:$version")   // Boot 3: -spring-boot3-starter

// Plain Java: the client plus the JSON binding you already use
implementation("io.github.teams4j:teams4j-webhook:$version")
implementation("io.github.teams4j:teams4j-cards-jackson3:$version")   // or -jackson2, -kotlinx

// A bot: three properties (teams4j.bot.app-id, app-secret, tenant-id) and one ActivityHandler bean.
// teams4j-bot-ktor is the same endpoint as a Ktor route
implementation("io.github.teams4j:teams4j-bot-spring-boot4-starter:$version")   // Boot 3: -spring-boot3-starter
```

One piece at a time works too; no module needs the ones above it.

```kotlin
// The validator only, in tests: your card JSON and your sending code stay as they are
testImplementation("io.github.teams4j:teams4j-teams-profile:$version")
testImplementation("io.github.teams4j:teams4j-cards-jackson3:$version")

// The cards only: the typed model and DSL, serialized by your Jackson, sent by your code
implementation("io.github.teams4j:teams4j-cards:$version")
implementation("io.github.teams4j:teams4j-cards-jackson3:$version")

// A client only: the webhook client or the bot module, over your OkHttpClient
implementation("io.github.teams4j:teams4j-bot:$version")
implementation("io.github.teams4j:teams4j-http-okhttp:$version")
```

- [Getting started](https://teams4j.github.io/teams4j/guide/getting-started) — webhook URL, dependency, first card
- [Deploy notification in five minutes](https://teams4j.github.io/teams4j/cookbook/deploy-notification) — the Spring Boot walkthrough
- [Logback appender](https://teams4j.github.io/teams4j/guide/logback) · [Log4j 2 appender](https://teams4j.github.io/teams4j/guide/log4j2) — errors to a channel from the logging configuration, no code
- [Building cards](https://teams4j.github.io/teams4j/guide/cards) · [Validation](https://teams4j.github.io/teams4j/guide/validation) · [The webhook client](https://teams4j.github.io/teams4j/guide/webhook) · [Bots](https://teams4j.github.io/teams4j/guide/bot)
- Migrating: [from Office 365 connectors](https://teams4j.github.io/teams4j/migrate/office-365-connectors) (retired May 2026) · [from the Bot Framework Java SDK](https://teams4j.github.io/teams4j/migrate/botbuilder-java) (retired 2023) · [from a hand-written Bot Connector client](https://teams4j.github.io/teams4j/migrate/hand-written-bot)
- [Compatibility](https://teams4j.github.io/teams4j/guide/compatibility) — supported Java, Kotlin and Spring Boot versions, and the module list
- [Inbound token verification](https://teams4j.github.io/teams4j/reference/token-verification) — every check on a bot's endpoint, the attack it answers and its test
- [Check the card JSON you already send](https://teams4j.github.io/teams4j/cookbook/existing-card-json) — the validator from a test, nothing in production
- [Teams limits](https://teams4j.github.io/teams4j/reference/limits) — what the endpoint accepts, measured on a real tenant
- [`examples/`](examples) — runnable Java, Kotlin coroutines, Spring Boot and log appender projects

## Contributing

`./gradlew build` is the whole gate and is what CI runs. [CONTRIBUTING.md](CONTRIBUTING.md) covers
the rest, including the generated model that must not be edited by hand.

## License

Apache License 2.0.
