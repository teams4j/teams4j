# Inbound token verification

What `teams4j-bot` checks before it believes a request came from Teams, which attack each check
answers, and where to read the code and its tests. For configuration see
[Verifying the request](../guide/bot#verifying-the-request).

## What to read

The whole inbound path is two files with no dependency beyond the JDK:

| File | Lines | What it holds |
|---|---|---|
| [`BotTokenVerifier.java`](https://github.com/teams4j/teams4j/blob/main/teams4j-bot/src/main/java/io/github/teams4j/bot/BotTokenVerifier.java) | ~700 | JWT parsing, the claim checks, the key cache |
| [`ActivityReceiver.java`](https://github.com/teams4j/teams4j/blob/main/teams4j-bot/src/main/java/io/github/teams4j/bot/ActivityReceiver.java) | ~100 | The body limit, and the order: token, then parse, then `serviceUrl` |

The signature is checked by the JDK's `SHA256withRSA`; there is no JWT library and no cryptography of
teams4j's own. The tests are
[`BotTokenVerifierTest.java`](https://github.com/teams4j/teams4j/blob/main/teams4j-bot/src/test/java/io/github/teams4j/bot/BotTokenVerifierTest.java);
the names in the tables below are its methods.

## The checks, in order

Every refusal is a `TokenVerificationException` naming the check, and the endpoint answers a bare `401`.

| Check | What it stops | Test |
|---|---|---|
| The header is `Bearer` and a three-part JWT | Garbage reaching the parser | `theHeaderItselfIsChecked` |
| `alg` is exactly `RS256` | `alg: none`, and HMAC tokens signed with the public key | `theHeaderItselfIsChecked` |
| `iss` equals an accepted issuer, whole string, **before any network call** | Prefix look-alikes; a forged token causing outbound requests | `anotherTenantsIssuerIsRefusedBeforeAnyFetch` |
| The key is the `kid` in *that issuer's* key set | A key valid for one issuer signing for another | `eachIssuerHasItsOwnKeySet` |
| The signature verifies | Forgery | `aForgedSignatureIsRefused` |
| `aud` contains the bot's app id | A token minted for another bot | `theClaimsAreChecked` |
| `exp` is present and not past; `nbf` not ahead (5 min skew) | Replays of old tokens; tokens with no expiry | `theClaimsAreChecked`, `skewIsTolerated` |
| An Entra token's `tid` is the tenant its issuer names | A token from another tenant's issuer | `anEntraTokenIsBoundToItsIssuersTenant` |
| An Entra token's `azp`/`appid` is the bot or an `allowedCallers` entry, and it has no `scp` | Any app or user in the tenant that can ask Entra for a token to the bot's audience | `anEntraTokenMustComeFromTheBotItselfOrAnAllowedCaller` |
| A Bot Framework token's `serviceurl` equals the activity's `serviceUrl`; a token without the claim may only name loopback | A valid token steering the bot's replies, and its Connector token, to another host | `anEntraTokenMayLackTheServiceUrlClaimButABotFrameworkTokenMayNot` |

::: warning The `serviceUrl` check needs the activity
`ActivityReceiver` and the hosted endpoints always pass it. `verify(header, null)` skips it; pass the
activity's `serviceUrl` if you call the verifier yourself.
:::

## The key cache

| Situation | Behaviour | Test |
|---|---|---|
| A `kid` the cached set lacks | One refresh, then no more for an hour, so unknown key ids cannot make the bot fetch per request | `anUnknownKeyIdRefreshesTheSetAtMostOnceAnHour` |
| Concurrent requests during a fetch | They share one fetch | — |
| The key endpoint is down | The expired set serves for up to 24 h; the endpoint is retried no sooner than every 30 s | `aFailingKeyEndpointIsNotFetchedPerRequestAndExpiredKeysServeMeanwhile` |
| A malformed key in the set | Skipped; a set with no usable RSA key is refused | fuzzed, below |
| A transport that throws or never answers | The fetch is released after twice the request timeout | `aTransportThatThrowsDoesNotWedgeTheKeySet` |

## What it does not do

- **No replay cache.** A captured token is good until its `exp`. The protocol has no nonce; TLS is
  what keeps a token from being captured.
- **The body is not signed.** The token says who is calling, not what they sent. The `serviceUrl`
  comparison is the one link between the two.
- **Key `endorsements` are not checked.** The Bot Framework key set marks which channels a key may
  sign for; teams4j speaks to Teams only and accepts any signing key of an accepted issuer.
- **`allowAnonymous`** turns verification off for requests with no header, from loopback only. It is for
  a local emulator and logs a warning at startup.

## Fuzzing

[`teams4j-fuzz`](https://github.com/teams4j/teams4j/tree/main/teams4j-fuzz) runs
[Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) over everything read from outside,
nightly for five minutes a target; every `./gradlew build` replays the saved corpus.

| Target | Input | Must hold |
|---|---|---|
| `BotEndpointFuzzTest.authorizationHeader` | The `Authorization` header | The endpoint answers 200, 400 or 401, and never throws |
| `BotEndpointFuzzTest.body`, `.bodyStream` | The request body, behind a valid token | The same, plus 413 exactly when over the limit |
| `BotKeysFuzzTest.jwks`, `.metadata` | The key set and the OpenID metadata | The only failure is a refusal |
| `ConnectorResponseFuzzTest.response`, `.tokenResponse` | What the Connector and the token endpoint answer | The only failures are teams4j's own exceptions |
| `CardBindingAgreementFuzzTest`, `JsonCodecAgreementFuzzTest` | Card and plain JSON | The Jackson and kotlinx bindings read the same thing |

Found a hole? [Report it privately](https://github.com/teams4j/teams4j/security/advisories/new).
