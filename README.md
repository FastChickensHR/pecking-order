# Pecking Order

**BPMN pictures you keep in your repository, drawn from a definition small enough to write by hand, and checked in your build like everything else.**

You write a short JSON file: who takes part, the Phases a process moves through in order, and the action that enters each one. You write **no arrows**: the order decides the flow, hence the name. One command draws:

- an **SVG picture**, self-contained, with its lettering inside it, so it looks the same in a browser, an editor or a code review;
- a **standard BPMN 2.0 file** with the same coordinates, which opens in bpmn.io, Camunda Modeler or any tool that reads the standard;
- optionally, the **steps in words**, written into a Markdown file between two markers.

Run it with `--check` in a pull request and the build fails the moment a picture no longer matches the definition it was drawn from. A picture is drawn, never drawn on.

![Approving an expense claim](examples/approving-an-expense-claim.svg)

*[`examples/approving-an-expense-claim.json`](examples/approving-an-expense-claim.json), drawn by this command. The BPMN file beside it is [`approving-an-expense-claim.bpmn`](examples/approving-an-expense-claim.bpmn).*

## Peck, the language (preview)

The JSON definition below is being replaced, for people, by **Peck**: a process written in plain lines that the people in it can read and correct. [The guide](docs/peck.md) explains every line, and each example in [`examples/`](examples/) is written in Peck beside its JSON. The Java library in [`java/`](java/) reads, checks and writes Peck and turns it into JSON and back (`mvn -f java test` runs its tests with Java 25). It also lays a process out: it writes the **laid-out process**, one file holding every box, circle, line and word of the picture with its exact place, described by [`docs/laid-out-process.schema.json`](docs/laid-out-process.schema.json). The Java layout writes that file to the last digit as today's JavaScript layout does; [`examples/laid-out/`](examples/laid-out/) holds it for each example, and both sides are tested against it. The picture can now be drawn from that file by the TypeScript drawing in [`drawing/`](drawing/): a pure function, laid-out process and lettering in, SVG out, with nothing to install at run time. Its tests hold every picture to the one the JavaScript command draws today, byte for byte (`cd drawing && npm ci && npm test`, with Node 22.18 or later). The Java library also writes an entry's Steps and Reminders in the very words the JavaScript writes; each example in [`examples/`](examples/) now has its entry, filled in by the command. The JavaScript command is still what draws your folder until the first release.

```text
phase Scheduled
  means: The editor has accepted it and set a day
  starts when editor do: Accept and schedule
    can refuse: Ask for changes
```

## Status

Early. The drawing has been used for real on a catalogue of business processes that is checked on every pull request, and it is being made general here. There is **no npm package yet**. Until the first release, clone the repository and run it with Node 22 or later. There is nothing to install.

## Use, with Peck (before the first release)

Two halves, run one after the other: Java reads, checks and lays out every process in a folder and fills in each entry; the TypeScript drawing draws each picture.

```bash
mvn -f java -DskipTests package                   # once: builds java/target/pecking-order-*.jar
java -jar java/target/pecking-order-*.jar my-processes --laid-out build/laid-out
node drawing/src/cli.ts build/laid-out my-processes
```

Add `--check` to both to write nothing and fail when an entry or a picture is stale. `--only <name>` lays out one process, and `--settings <file>` gives both halves the catalogue's own words and colours. A process is a `<name>.peck` file, or a `<name>.json` one; kept in both forms, the two must say the same thing. The laid-out folder is the command's own: build it anywhere, and leave it out of your repository. The examples' are kept, in [`examples/laid-out/`](examples/laid-out/), only so the tests can hold both halves to them.

## Use, as today

```bash
node draw.mjs --dir my-processes                 # draw every definition in the folder
node draw.mjs --dir my-processes --check         # say what is stale, write nothing, fail if anything is
node draw.mjs --dir my-processes --only signing-up
node draw.mjs --dir my-processes --settings drawing.json
node draw.mjs --self-test                        # prove the command still draws
```

For every `<name>.json` in the folder, it writes `<name>.svg` and `<name>.bpmn`. It also fills in the Steps and Reminders sections of `<name>.md` beside the definition. The entry needs these markers, and everything outside them is yours:

```markdown
<!-- steps:begin -->
<!-- steps:end -->

<!-- reminders:begin -->
<!-- reminders:end -->
```

## The definition

A definition states only what is true of the process. Every arrow in the picture is worked out from the order of the Phases.

- `id`, `displayName`: the process and its name.
- `source`: `kind` is `hand-written` or `code` (taken from a running system). A hand-written one may give `asOf` (a date) and `from` (where it was read from). A hand-written definition is marked in the corner of its picture.
- `lanes`: whose turn it can be, each with `id` and `displayName`. A lane is a row.
- `parties`: who only answers and never acts (a bank, a supplier), each with `id` and `displayName`. A party is a closed box beneath the lanes, reached by message arrows.
- `phases`, in order: each has an `id`, a `displayName`, a `description` (when it is entered, in words) and an `advancingAction` (the action that enters it, or `null` for the first). It may also have `otherWork`, `endingWork` and `outcomes`, or an `advancingDate` instead of an action.
  - An **action** has `id`, `displayName`, `kind` (`TASK`, `SEND` to a party, `RECEIVE` from one), `lane`, `party` for a message, and an ordered `checklist` of `{ id, displayName }`, which is what must be done first. Two optional marks are `refusal`, the name of saying no, which returns the process one Phase back, and `mayRepeat`.
  - **`otherWork`**: work that leaves the process where it is (resend, retry). It is drawn on its own row, joined to nothing.
  - **`endingWork`**: work that ends the process (withdraw, cancel). It is drawn with a way out to an end of its own.
  - **`outcomes`**: ways a Phase can end that nobody chose (refused, never answered). Each says only `id` and `displayName`. It is drawn off the chain, in the colour for trouble.
  - **`advancingDate`**: instead of an action, a Phase entered by a date arriving. It says only `id` and `displayName`, and is drawn as the standard's waiting clock.
- `reminders`: each has `id`, `displayName`, an `anchor` (`{ kind: 'PHASE_START', phase, counts }`, where `counts` is `FORWARD` from the day a Phase begins, or `BACK` to it), a `lane` (who is reminded) and an `escalation` (how many reminders). A reminder is drawn as one clock on the Phase it counts from.

The command refuses a definition it cannot draw honestly, and says why.

In BPMN, a Phase is a Sub-Process, an action is a User Task, Send Task or Receive Task, a party is a second participant reached by message flows, a refusal is an exclusive gateway one Sub-Process back, and a reminder is a non-interrupting boundary timer.

## Settings

A folder of processes can say a few things about itself in a JSON file passed with `--settings`. It names only what it changes:

| Setting | Default | What it is |
|---|---|---|
| `cornerWords` | `Written by hand` | the label on a hand-written definition's picture; `, as of <date>` follows when it gives one |
| `targetNamespace` | `urn:pecking-order:processes` | the namespace written into every BPMN file |
| `entryTemplate` | *(none)* | where a person finds the markers, named when an entry has none |
| `colour` | coop's light palette | any colour in [`theme.mjs`](theme.mjs), by name |

## What this is not

- **Not a canvas modeller.** [bpmn-js](https://bpmn.io) is that, and does it very well. Pecking Order starts from data, not from a drawing.
- **Not a process engine,** yet. Camunda, Flowable and others run token flows. If Pecking Order ever runs anything, it will work out which Phase a case is in from what has happened.
- **Not all of BPMN.** Today the only branch is a refusal back one Phase, because order implies the flow. Reading BPMN files, then decisions and flows (always optional), are next.

## Licence

The code is [MIT](LICENSE). The lettering in [`fonts/`](fonts/) is not: it is Archivo and Public Sans under the SIL Open Font License, as [NOTICE](NOTICE) says, and both licence texts are there. The default colours are from [coop](https://github.com/FastChickensHR/coop), our MIT design system. Names and marks: see [TRADEMARK.md](TRADEMARK.md).

Made by FastChickens HR, beside [edi](https://github.com/FastChickensHR/edi) and [coop](https://github.com/FastChickensHR/coop).
