# Security Policy

## Reporting a security issue

Please report security issues privately through GitHub's private vulnerability reporting:
<https://github.com/teams4j/teams4j/security/advisories/new>

Do not use the public issue tracker for security issues.

Please allow up to 90 days to remediate a vulnerability before public disclosure.

## How inbound requests are verified

[Inbound token verification](https://teams4j.github.io/teams4j/reference/token-verification) lists
every check on a bot's endpoint, the attack it answers, the test behind it and the fuzz targets.

## Supported versions

Only the latest release receives security fixes.

## Verifying artifacts

Every artifact on Maven Central is signed with the maintainer's GPG key. A CycloneDX SBOM of each
module is in the release zip on the GitHub release. Releases are built by `release.yml` from the tag, with
[SLSA Build Level 3](https://slsa.dev/spec/v1.0/levels) provenance attached to the GitHub release;
the signing key and the publishing token are held by an environment that a maintainer approves per
release. [RELEASING.md](RELEASING.md) says how to verify one.
