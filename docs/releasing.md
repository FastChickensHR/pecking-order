# Releasing Pecking Order

A release publishes both halves with one version: the Java library to Maven Central as `com.fastchickenshr:pecking-order`, then the drawing to npm as `@fastchickenshr/pecking-order`. [`release.yml`](../.github/workflows/release.yml) does it all, from a tag.

**A release on Maven Central can never be deleted or replaced.** Check before tagging; a mistake is fixed only by a new version.

## Making a release

1. Make sure `main` holds what is to be released and its checks pass.
2. Tag it, `vMAJOR.MINOR.PATCH`, and push the tag:

   ```bash
   git tag v0.1.0 origin/main && git push origin v0.1.0
   ```

3. The run checks the tag is on `main` and runs every test, then waits. Someone allowed to approve the `release` environment approves it in the run's page on GitHub.
4. It signs the Java library and publishes it to Maven Central, waiting until it is published. Then it publishes the drawing to npm, notes the release on GitHub with the command's jar, and installs both on a clean machine to draw the examples.

The version in `java/pom.xml` and `drawing/package.json` stays `0.0.0`; the run sets each from the tag.

If Maven Central succeeded and npm failed, re-run only the failed jobs: never tag the same version again.

## What the run needs, once

All in the repository's `release` environment, which only named people may approve:

| Secret | What it is |
|---|---|
| `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD` | a publishing token from Maven Central, for the `com.fastchickenshr` name |
| `MAVEN_GPG_KEY`, `MAVEN_GPG_PASSPHRASE` | the release signing key, ASCII-armoured, and its passphrase; its public half is sent to `keyserver.ubuntu.com` |
| `NPM_TOKEN` | only for the first npm release. npm trusts a run only for a package that exists, so once the first version is out, npm is told to trust `release.yml` and this token is deleted |
