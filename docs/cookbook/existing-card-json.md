# Check the card JSON you already send

You build cards as JSON strings or templates and post them with your own code, and you are not
looking to change that. The validator still works on them, from a test, with nothing added to
production.

## 1. Two test dependencies

```kotlin
testImplementation("io.github.teams4j:teams4j-teams-profile:$version")
testImplementation("io.github.teams4j:teams4j-cards-jackson3:$version")   // or -jackson2, -kotlinx
```

## 2. Read the JSON, validate the card

Feed the test whatever your code sends: a resource file, or the string your template renders with
sample data.

::: code-group

```java [Jackson]
@ParameterizedTest
@ValueSource(strings = {"deploy-failed", "approval-request"})
void cardsRenderInTeams(String name) throws IOException {
    String json = renderCard(name);   // your code

    AdaptiveCard card = CardJson.strictMapper().readValue(json, AdaptiveCard.class);

    assertThat(TeamsProfileValidator.forBot().validate(card)).isEmpty();
    assertThat(json.getBytes(StandardCharsets.UTF_8).length).isLessThan(TeamsLimits.WEBHOOK_MAX_PAYLOAD_BYTES);
}
```

```kotlin [kotlinx.serialization]
@ParameterizedTest
@ValueSource(strings = ["deploy-failed", "approval-request"])
fun cardsRenderInTeams(name: String) {
    val json = renderCard(name)   // your code

    val card = CardJson.decode(json)

    assertThat(TeamsProfileValidator.forBot().validate(card)).isEmpty()
    assertThat(json.toByteArray().size).isLessThan(TeamsLimits.WEBHOOK_MAX_PAYLOAD_BYTES)
}
```

:::

- `forBot()` is for cards a bot sends; `forWebhook()` also refuses `Action.Submit`, which a webhook
  cannot receive.
- `strictMapper()` fails on a property the schema does not have, usually a typo that Teams silently
  ignores. `mapper()` reads past it.
- The size line is the 28 KB limit of a Workflows webhook; drop it for a bot.

## 3. Read the findings

A failure prints each `ValidationIssue`: a rule id, a path into the card and what Teams does about
it. The rules, and what was observed on a real tenant for each, are in the
[validation rules reference](../reference/validation-rules). To accept warnings and fail on errors
only:

```java
assertThat(ValidationIssue.anyError(TeamsProfileValidator.forBot().validate(card))).isFalse();
```

When the cards pass and you want the check at send time too, the next step is the
[webhook client](../guide/webhook) or the [Connector client](../guide/bot), both of which run it
before every send.
