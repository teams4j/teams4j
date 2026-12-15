# From a hand-written Bot Connector client

When the Bot Framework Java SDK was retired, many JVM teams wrote the protocol themselves: a JWT check
on the way in, a token and a few REST calls on the way out. That code usually works. This page lists
what such code tends to leave out, and how to replace one part at a time.

## What a hand-written verifier tends to miss

Common shortcuts in hand-written verifiers. Compare yours.

| The shortcut | What it costs | teams4j |
|---|---|---|
| An unknown `kid` refetches the key set, on every request | Anyone can send forged tokens and make your service call Microsoft per request, until it is throttled | One refresh per hour on a miss; concurrent requests share a fetch |
| The `serviceurl` comparison is skipped when the claim is absent | A token without the claim can point your replies, and your Connector token, at any host | A Bot Framework token must carry the claim; an Entra token without it may only name loopback |
| `iss` is matched by prefix | `https://api.botframework.com.example` passes | Whole-string match, before any network call |
| A failed key fetch fails every request | An outage at the key endpoint is an outage of your bot | The last key set serves for 24 h past its expiry |
| `alg` is read from the token and trusted | `none`, or an HMAC signed with the public key | `RS256` only |
| Entra tokens are accepted on `aud` alone | Any app in the tenant that can get a token for your audience speaks as Teams | The caller must be the bot or an allowed app, with an app token |

The full list, with the test behind each row, is in
[Inbound token verification](../reference/token-verification).

And on the way out:

| The shortcut | What it costs | teams4j |
|---|---|---|
| No retry on `429` and `5xx` | Messages lost whenever the Connector throttles | Backoff with jitter, `Retry-After` honoured |
| The Connector token is sent to whatever `serviceUrl` the activity named | With a weak inbound check, the token leaves for an attacker's host | Sent only to the known Connector hosts |
| Cards are strings, checked by eye | A card over the size limit, or one Teams will not render, fails in the channel | Validated before sending; see [Validation](../guide/validation) |

## One part at a time

None of the parts needs the others. Each step below leaves the rest of your code as it is.

### 1. Only in tests: check the cards you already send

No production dependency. See [Check the card JSON you already send](../cookbook/existing-card-json).

### 2. The verifier

```kotlin
implementation("io.github.teams4j:teams4j-bot:$version")
implementation("io.github.teams4j:teams4j-cards-jackson3:$version")   // or -jackson2, -kotlinx: the JSON you already have
```

```java
BotTokenVerifier verifier = BotTokenVerifier.builder(appId).tenantId(tenantId).build();   // one per application

// in your existing controller, after you have parsed the body your own way
try {
    verifier.verify(request.getHeader("Authorization"), activity.getServiceUrl());
} catch (TokenVerificationException e) {
    return ResponseEntity.status(401).build();
}
```

Pass the activity's `serviceUrl`: with `null` that comparison is skipped. Your activity classes and
your Connector calls stay.

### 3. The Connector client

```java
ConnectorClient connector = ConnectorClient.builder(BotCredentials.singleTenant(appId, secret, tenantId)).build();

connector.sendActivity(ConversationReference.of(serviceUrl, conversationId), Activity.message("Deployed"));
```

This replaces the token cache, the retry loop and the REST calls. A `ConversationReference` is the two
strings you already store.

### 4. The endpoint

`ActivityReceiver` does step 2 and parses the body into an `Activity`; the Spring Boot starter and the
Ktor module host it. See [Bots](../guide/bot).

## Your HTTP client

By default the clients use the JDK `HttpClient`. To send through an `OkHttpClient` you already
configure, with its pool, proxy and interceptors:

```kotlin
implementation("io.github.teams4j:teams4j-http-okhttp:$version")
```

```java
HttpTransport transport = OkHttpTransport.of(okHttpClient);

BotTokenVerifier.builder(appId).transport(transport).build();
ConnectorClient.builder(credentials).transport(transport).build();
```

For a Ktor `HttpClient` it is `teams4j-http-ktor` and `KtorTransport(httpClient)`.
