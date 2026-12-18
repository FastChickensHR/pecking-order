# Contributing to Pecking Order

Thanks for caring about Pecking Order. This repository is where the project lives, so issues and pull requests are both welcome here.

## Reporting a bug

Please include:

- **The definition** that draws badly, cut down to the smallest one that still shows it.
- **What you expected** and **what you got**: the picture, the entry, or the message the command printed.
- **Your Node version** (`node --version`) and the commit you are on.

A picture drawn wrongly is the most useful report there is. The layout has so far been tuned against only a few processes, and yours will find cases it has not seen.

## Proposing a change

For anything bigger than a fix, open an issue first and say what a reader of the picture would see differently. The project has a few firm ideas:

- **Order implies the flow.** A process states no arrows. Anything that adds them must stay optional, so a process without them keeps drawing exactly as before.
- **A picture is drawn, never drawn on.** Nothing is added to a picture by hand. A thin picture is a sign that the process needs to say more.
- **Nothing to install at run time.** The Java library and the drawing have no dependencies, so `--check` runs in seconds in a build.

Then open a pull request. Run `mvn -f java test` and `cd drawing && npm test` first, and add a test for whatever proves your change. A change to how a process runs may change the diaries of a year of Cases in `java/src/test/resources/a-year/`: write them afresh with `mvn -f java test -Da-year.write`, and read every changed line before keeping it.

**Licensing:** by submitting a change you agree it is MIT-licensed (inbound = outbound). No DCO, no CLA.

## Security issues

**Never open a public issue for a vulnerability.** Use GitHub's private vulnerability reporting. See [SECURITY.md](./SECURITY.md).

## Conduct

Everyone taking part follows the [Code of Conduct](./CODE_OF_CONDUCT.md).
