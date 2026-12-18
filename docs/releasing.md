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
| `MAVEN_GPG_KEY`, `MAVEN_GPG_PASSPHRASE` | the release signing key, ASCII-armoured, and its passphrase; its public half is on `keys.openpgp.org` and `keyserver.ubuntu.com`, where Maven Central checks signatures. [Making the signing key](#making-the-signing-key) says how |
| `NPM_TOKEN` | only for the first npm release. npm trusts a run only for a package that exists, so once the first version is out, npm is told to trust `release.yml` and this token is deleted |

## Making the signing key

Maven Central refuses a release that is not signed, and checks each signature against the public half of the key, which it finds on a public key server. These steps make the key on your own Mac, publish its public half, and put the private half into the `release` environment without it ever being shown in a terminal or kept in the shell's history. They take about ten minutes. Create the `release` environment on GitHub first.

Nothing below contains a real key or passphrase. Choose the passphrase yourself and keep it in your password manager.

**1. Install GnuPG**, if `gpg --version` says it is missing:

```bash
brew install gnupg
```

**2. Make the key.** The name is whatever you want releases signed as; the address must be one someone reads. GnuPG asks for the passphrase twice, in a window of its own:

```bash
gpg --quick-generate-key "Pecking Order Publisher <contact@fastchickenshr.com>" rsa4096 sign 3y
```

The key lasts three years. Before then, `gpg --quick-set-expire` extends it, and the public half is sent again (step 3).

**3. Publish the public half.** First find the key's fingerprint, which the next steps use:

```bash
FPR=$(gpg --list-keys --with-colons contact@fastchickenshr.com | awk -F: '/^fpr/ {print $10; exit}'); echo "$FPR"
```

Then send it to both key servers. `keys.openpgp.org` prints a link: open it and ask for the verification email. The key server sends it to the address in the key. Click the link in that email, so the key server shows the address with the key:

```bash
gpg --export "$FPR" | curl -T - https://keys.openpgp.org
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys "$FPR"
```

**4. Put the private half and its passphrase into the `release` environment.** The private half goes straight from GnuPG into GitHub through a pipe. GnuPG asks for the passphrase in its own window first. For the passphrase, `gh` asks you to paste it and does not show what you paste:

```bash
gpg --armor --export-secret-keys "$FPR" | gh secret set MAVEN_GPG_KEY --env release -R FastChickensHR/pecking-order
gh secret set MAVEN_GPG_PASSPHRASE --env release -R FastChickensHR/pecking-order
```

`gh secret list --env release -R FastChickensHR/pecking-order` then shows both names; GitHub never shows a secret's value again.

**5. Keep a backup, then delete the exported file.** Without the key, a later release has to be signed with a new one. Export it to a file only you can read, store that file and the passphrase in your password manager, and then delete the file:

```bash
(umask 077 && gpg --armor --export-secret-keys "$FPR" > ~/Desktop/pecking-order-signing-key.asc)
# store ~/Desktop/pecking-order-signing-key.asc in your password manager, then:
rm ~/Desktop/pecking-order-signing-key.asc
```

Store this one too: GnuPG made it with the key, and it lets you withdraw the key if it is ever lost or stolen. It holds no secret part of the key, so the copy can stay where it is:

```bash
ls ~/.gnupg/openpgp-revocs.d/"$FPR".rev
```

Check the Desktop and the Bin for any other copy of a `.asc` file before you finish.
