# Contributing to teams4j

Thanks for taking a look. This file covers what you need to build the project, what the
build checks, and the few places where the obvious edit is the wrong one.

## Prerequisites

A **Java 21** toolchain; published bytecode targets **Java 17**, and the examples need a JDK 17.
Gradle will not download a JDK for you, so either have them installed or use
[mise](https://mise.jdx.dev) — `mise.toml` in the repository root selects 21.

Nothing else. The Gradle wrapper brings its own Gradle.

## Build and test

```bash
./gradlew build          # compile, test, Spotless, NullAway — the whole gate
./gradlew test           # tests only
./gradlew spotlessApply  # fix formatting rather than being told about it
./gradlew testCodeCoverageReport  # coverage of the whole build: build/reports/jacoco/testCodeCoverageReport/html
```

`build` is what CI runs, so if it passes locally the build job will too.

### The starters

Each starter has a `-boot3` and a `-boot4` module. The sources live in the `-boot3` one; the
`-boot4` module compiles the same sources against Boot 4 and Jackson 3.

### Ktor, against the newest 3.x

`teams4j-bot-ktor` and `teams4j-http-ktor` compile and test against the Ktor baseline in the catalog; CI also runs their
tests with the newest 3.x on the classpath, the way `-PjacksonLine=latest` probes Jackson:

```bash
./gradlew :teams4j-bot-ktor:test :teams4j-http-ktor:test -PktorLine=latest
```

`teams4j-http-okhttp` does the same against OkHttp, whose baseline is 4.12:

```bash
./gradlew :teams4j-http-okhttp:test -PokhttpLine=latest
```

### The examples

`examples/` is **a separate Gradle build** that resolves teams4j from a repository, so publish
first:

```bash
./gradlew publishToMavenLocal
cd examples && ./gradlew build -Pteams4jVersion="$(../gradlew -q -p .. printVersion)"
```

Without the property the examples resolve the released version from Central, which is what a
reader gets and not what you just changed.

`examples/README.md` covers running them, including how to point the Spring example at a
loopback stub when you have no Teams channel to hand.

### The smoke repository

[teams4j-smoke](https://github.com/teams4j/teams4j-smoke) is a second consumer build, outside this
repository, that sends real cards to a real tenant. It resolves the published artifacts from
Central, or from `mavenLocal` with `-Pteams4jVersion`, like the examples do, and it is not in CI
because it needs a channel. **A change to the
public API, the DSL, a module's coordinates or the Kotlin baseline has to be carried into it in the
same sitting**, or it rots silently: nothing here compiles it. `cd ../teams4j-smoke && ./gradlew build`
after `publishToMavenLocal` is the check.

### Fuzzing

`teams4j-fuzz` holds [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) tests over what
teams4j reads from outside: the bot endpoint's body and `Authorization` header, and the two JSON
bindings, which must agree. `./gradlew build` runs them in regression mode over the inputs committed
under `src/test/resources/**/<Class>Inputs/<method>/`. To fuzz one, as `fuzz.yml` does nightly for
five minutes each:

```bash
./gradlew :teams4j-fuzz:fuzz --tests '*BotEndpointFuzzTest.body' -PfuzzDuration=5m
```

A finding is written into that inputs directory as `crash-<sha1>`. Fix the bug, rename the file to
say what it is, and commit it: it is the regression test.

## Do not hand-edit generated sources

The Adaptive Cards model is **generated from the official schema**, not written by hand:

| Tree | Contents |
|---|---|
| `teams4j-cards/src/generated/java` | the Java model — `AdaptiveCard`, `TextBlock`, `Table`, … |
| `teams4j-cards-kotlin/src/generated/kotlin` | the Kotlin type-safe DSL |
| `teams4j-cards-kotlinx/src/generated/kotlin` | the kotlinx.serialization binding |

All three are committed, and CI regenerates them and fails on any diff. An edit made directly
in one of those trees will be reverted by the next generator run, and CI will catch it first.

The source of truth is `codegen/schemas/adaptive-card-1.6.0.json` plus
`codegen/overrides.json`. To change the model, change the generator or the overrides and
regenerate:

```bash
./gradlew :codegen:generateModel
```

Before reaching for an override, run the diagnostic — it says what the schema actually yields,
which properties could not be narrowed, and which overrides no longer match anything:

```bash
./gradlew :codegen:report
```

### Schema coverage is measured, not asserted

`teams4j-cards-jackson2/src/test/resources/samples/` holds the official sample cards, and
`SampleRoundTripTest` parses and re-serialises every one of them with a strict mapper.
`samples/UNSUPPORTED.txt` lists the ones the model cannot round-trip, with a reason each.

That file is an **expected-failure list, not a skip list**: a sample on it that starts passing
fails the build and the entry has to be deleted. Its length is the coverage metric. If your
change makes an entry pass, deleting it is part of the change.

### Golden files, and the docs that quote them

The DSL has golden-file snapshots: `DocumentedCardsTest` in `teams4j-cards-jackson2` pins the JSON each
Java DSL shape produces, and its namesake in `teams4j-cards-kotlin` builds the same cases with the
Kotlin DSL and compares them against the same files, read-only. After an intended change to what the
DSL emits:

```bash
./gradlew :teams4j-cards-jackson2:test -PgoldenUpdate=true
```

Read the resulting diff before committing it. Without the flag a difference is a test failure,
which is the point; if the Kotlin test then disagrees, the Kotlin DSL has drifted, and that is the
finding.

Those two tests are also the source of every DSL snippet on the docs site: each case is fenced with
`// #region <name>` markers and included by name, next to its golden file, so the site quotes code CI
compiles rather than a copy. Renaming a case, a region or a golden file breaks the docs build, which
the `docs` CI job runs on every pull request.

## The docs site

`docs/` is a [VitePress](https://vitepress.dev) site, published to
<https://teams4j.github.io/teams4j/> from `main`. Node is pinned in `mise.toml` alongside the JDK.

```bash
cd docs
npm ci
npm run dev      # live preview
npm run build    # what CI runs; fails on a dead link or a missing snippet
```

Code samples on the site are `<<<` includes of files CI compiles (see above), never pasted code.

## Code style and static analysis

Formatting is applied, not reviewed: `./gradlew spotlessApply` runs **palantir-java-format**
(4-space, 120 columns) on Java and **ktlint** on Kotlin, plus the import order
`java`, `javax`, everything else, `io.github.teams4j`. Generated sources are not targets —
the emitter owns their layout. `.editorconfig` carries the same 120-column limit for editors.

What the build enforces beyond formatting:

- **Warnings are errors**, in both languages (`-Werror`, `allWarningsAsErrors`).
- **Error Prone runs with its default checks**, plus NullAway as an error. Every module is
  JSpecify `@NullMarked`, and `@Nullable` is a type-use annotation. Generated sources and
  `codegen` are excluded, because a finding there is a codegen bug. `CanonicalDuration` is disabled
  project-wide.
- **detekt covers Kotlin** with deltas in `config/detekt.yml`, each carrying its reason.
- **The public ABI is guarded twice.** Kotlin modules dump theirs to committed `api/*.api`
  files — after an intended API change, run `./gradlew updateKotlinAbi` and read the diff before
  committing it. Java modules are compared against the previous release with japicmp:
  `./gradlew check -PapiBaseline=<last release>`.
- **Comments are in English.** This is a public project; the working language of the code is
  English regardless of the language a discussion happens in.

Suppressing a finding is fine when the tool is wrong about the specific case, but the
suppression carries the argument: every `@Suppress` in the tree says why the rule does not
apply there.

Comments explain *why* in a line or two; a comment restating the line below it is worse than none.

## Tests

**New behaviour comes with its tests, in the same pull request**: a feature with tests of what it
does, a fix with a regression test that fails without it. `./gradlew test` runs them all.

Prefer a test that would have caught the bug over one that describes the fix. The suite leans
on a few patterns worth knowing before adding to it:

- The webhook tests run against a **WireMock loopback stub**, which speaks plain http. The
  client requires https, so `WorkflowsWebhookClient.Builder.allowPlainHttp()` lifts that for
  the stub. The https check itself is covered by its own test, so lifting it in the fixtures
  does not lose coverage.
- Time is injected — `Clock`, `Sleeper`, `Delayer`, a nanosecond source. Retry and rate-limit
  tests assert on recorded waits rather than sleeping.
- Anything claiming Teams platform behaviour needs a source: Microsoft's documentation or a run on a
  real tenant.

## Pull requests

Every job in `ci.yml` has to be green. Alongside it, a few security checks run on every pull request: CodeQL (`codeql.yml`), Trivy and
Semgrep (`security.yml`), zizmor on the workflow files themselves, and a dependency review that
compares the Gradle dependency graph with `main` and rejects a newly introduced vulnerable package.
Actions are pinned to commit SHAs; `pinact run` updates them.

Beyond that:

- One concern per pull request. A formatting sweep mixed into a behaviour change hides the
  behaviour change.
- Pull requests are squashed, and the squashed message is a [conventional
  commit](https://www.conventionalcommits.org): `feat:`, `fix:`, `docs:`, `build:`, ... with `!`
  for a change a consumer has to act on (`feat!: ...`). The release notes are generated from these
  subjects (`RELEASING.md`), so write what changed for a consumer, not what was done to the tree.
- If you change something a reader of the README or the cookbook would then find wrong, update
  it in the same pull request.
- New public API needs Javadoc that says what the caller has to know, including the failure
  mode.

## Reporting bugs

A card that does not render, or renders differently than teams4j predicted, is the most useful
report this project can get — include the JSON teams4j produced (`CardWriter.write(card)`) and
what Teams did with it. Redact the webhook URL: **it carries its own signature, so the URL is
write access to the channel.**

For anything that looks like a security issue, use GitHub's **Report a vulnerability** button
under the repository's Security tab rather than opening a public issue.

## Licence

teams4j is Apache-2.0. By contributing you agree that your contribution is licensed under it.
There is no CLA.
