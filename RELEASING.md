# Releasing teams4j

A release is a pushed tag. `release.yml` builds it, writes SLSA provenance, signs, and uploads to
the Central Portal; a maintainer approves the job that holds the secrets and presses Publish.

| Job | Holds | Does |
|---|---|---|
| `build` | nothing | builds and tests the tag, stages every module, hashes the result |
| `provenance` | an OIDC identity of its own | [slsa-framework/actions](https://github.com/slsa-framework/actions) signs a [SLSA Build Level 3](https://slsa.dev/spec/v1.0/levels) provenance over those hashes |
| `sign and upload` | the `release` environment | signs the staged files, uploads them, drafts the GitHub release |

The last job builds nothing and waits for a reviewer, so the code that produces the artifacts never
runs next to the signing key or the Portal token.

## One-time setup

The `release` environment (Settings → Environments), with a required reviewer and these secrets:

| Secret | What |
|---|---|
| `SIGNING_KEY` | the armored private GPG key (`gpg --armor --export-secret-keys <id>`); its public key is on `keys.openpgp.org` |
| `SIGNING_PASSWORD` | its passphrase |
| `JRELEASER_MAVENCENTRAL_USERNAME`, `JRELEASER_MAVENCENTRAL_TOKEN` | a Central Portal user token |

## Version

The version is not in any file. It comes from the nearest `vX.Y.Z` tag (root `build.gradle.kts`,
`com.palantir.git-version`): on the tag with a clean tree it is `X.Y.Z`; one commit later, or with
uncommitted changes, it is `X.Y.(Z+1)-SNAPSHOT`. `./gradlew printVersion` shows it. So a release is a
tag, and there is no release commit and no "back to SNAPSHOT" commit.

## Rehearsal

Run the workflow by hand (Actions → Release → Run workflow) with the version to rehearse. The tag is
made in the runner only, the same three jobs run, and the deployment arrives in the Portal as
VALIDATED: inspect it and press **Drop**. No GitHub release is drafted.

## Release

```bash
# 0. the public ABI must not have broken against the previous release -- or, when it has, the report
#    (build/reports/japicmp/*.txt) is the breaking-changes section of the release notes
./gradlew check -PapiBaseline=<previous version>

# 1. the tag is the release
git tag -a vX.Y.Z -m "X.Y.Z"
git push origin main vX.Y.Z
```

2. Approve the `sign and upload` job when the workflow asks.
3. Portal: inspect the deployment, then **Publish** (cannot be undone).
4. GitHub: the workflow leaves a draft release with the notes, the archive of everything staged, its
   signature and the provenance. The notes are the commits since the previous tag, one section per
   conventional-commit type. Read them: drop the sections a consumer does not care about (Tasks,
   Build, Tests, CI), and add the ABI breaks from step 0 under a heading of their own -- a commit
   type cannot tell a binary break from an addition. Then publish the draft.
5. Set `teams4jVersion` in `examples/gradle.properties` and `-PapiBaseline` in `ci.yml` to the new
   version.

On a failure in the upload, JReleaser's trace is in the job log. A deployment that was uploaded can
be dropped in the Portal and the run started again; a tag that was pushed stays.

Pushing the tag also redeploys the site's API pages from the latest tag (the `github-pages`
environment allows tags `v*`).

## Verifying a release

```bash
# provenance: this jar was built by release.yml from this tag (github.com/slsa-framework/verifier).
# The tag is pinned in the builder: the verifier does not check expected_tag for this provenance.
slsa-verifier build teams4j-X.Y.Z.intoto.jsonl teams4j-webhook-X.Y.Z.jar \
  --param expected_source:github.com/teams4j/teams4j \
  --param 'trusted_builders:[https://github.com/teams4j/teams4j/.github/workflows/release.yml@refs/tags/vX.Y.Z]' \
  --require-signatures --level 3
```

The provenance covers every jar, POM, module file and SBOM, by SHA-256. Each module's CycloneDX SBOM
of its run-time classpath, `<artifact>-X.Y.Z-cyclonedx.json`, is in `teams4j-X.Y.Z.zip` on the GitHub
release; Central gets no SBOMs and no sha256/sha512 files, to stay under its file limits.

[Reproducible Central](https://github.com/jvm-repo-rebuild/reproducible-central) picks up new
versions on its own. If the JDK or the rebuild command changes, copy the previous buildspec to the
new version and open a PR with the `.buildspec` alone; their CI rebuilds it.

## GitHub Packages mirror

Publishing the GitHub release starts `packages-mirror.yml`, which waits for Maven Central to serve
the version and copies every file of it to GitHub Packages, signatures included. That is why the
draft is published after the Portal step. Run by hand with a version, it mirrors one that is missing.

`jreleaserDeploy -PreleaseStage=FULL` publishes without the Portal step. Do not use it.
