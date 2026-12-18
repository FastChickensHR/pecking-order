# Pecking Order

**Pictures of your processes, kept in your repository, drawn from a few plain lines the people in the process can read, and checked in your build like everything else.**

You write a process in **Peck**: who takes part, the Phases it moves through in order, and what moves it into each one. You write **no arrows**: the order decides the flow, hence the name. One command then draws:

- an **SVG picture**, self-contained, with its lettering inside it, so it looks the same in a browser, an editor or a code review;
- the **steps in words**, written into a Markdown entry between two markers, with everything else in the entry left to you.

Run it with `--check` in a pull request and the build fails the moment a picture or an entry no longer matches the process. A picture is drawn, never drawn on.

![Approving an expense claim](examples/approving-an-expense-claim.svg)

*[`examples/approving-an-expense-claim.peck`](examples/approving-an-expense-claim.peck), drawn by the command, with [its entry](examples/approving-an-expense-claim.md).*

## Peck

```text
phase Scheduled
  means: The editor has accepted it and set a day
  starts when editor do: Accept and schedule
    can refuse: Ask for changes
```

[The guide](docs/peck.md) explains every line. Peck borrows BPMN's ideas (lanes, messages to another party, reminders) and none of its notation.

## Status

Early: version 0.x, so Peck may still change. The examples are drawn again and checked on every pull request. Until the first release is published, build it from this repository with Java 25 and Node 22.18 or later.

## Use

To run a process, not only draw it, see [running a process](docs/running.md).


Two halves, run one after the other. The Java library ([`java/`](java/), `com.fastchickenshr:pecking-order`) reads and checks every process in a folder, fills in each entry, and writes each **laid-out process**: every box, line and word of the picture with its exact place, as [`docs/laid-out-process.schema.json`](docs/laid-out-process.schema.json) describes. The TypeScript drawing ([`drawing/`](drawing/), `@fastchickenshr/pecking-order`) draws each picture from it. It only draws, so it runs the same in Node and in a browser.

```bash
mvn -f java -DskipTests package                   # once: builds java/target/pecking-order-*.jar
(cd drawing && npm ci)                            # once
java -jar java/target/pecking-order-*.jar my-processes --laid-out build/laid-out
node drawing/src/cli.ts build/laid-out my-processes
```

Add `--check` to both to write nothing and fail when an entry or a picture is stale. `--only <name>` lays out one process, and `--settings <file>` gives both halves the catalogue's own words and colours. A process is a `<name>.peck` file, or a `<name>.json` one; kept in both forms, the two must say the same thing. The laid-out folder is the command's own: build it anywhere, and leave it out of your repository. The examples' are kept, in [`examples/laid-out/`](examples/laid-out/), only so the tests can hold both halves to them.

Each process needs an entry, `<name>.md`, beside it, with these markers. Everything outside them is yours:

```markdown
<!-- steps:begin -->
<!-- steps:end -->

<!-- reminders:begin -->
<!-- reminders:end -->
```

The command refuses a process it cannot draw honestly, and says why, with the line.

## Settings

A folder of processes can say a few things about itself in a JSON file passed with `--settings`. It names only what it changes:

| Setting | Default | What it is |
|---|---|---|
| `cornerWords` | `Written by hand` | the label on a hand-written process's picture; `, as of <date>` follows when it gives one |
| `entryTemplate` | *(none)* | where a person finds the markers, named when an entry has none |
| `colour` | coop's light palette | any colour in `COLOUR` in [`drawing/src/svg.ts`](drawing/src/svg.ts), by name |

## The JSON form

A process can also be kept as JSON, for programs that write processes. It says exactly what Peck says; `java -jar pecking-order.jar` reads either, and `Peck.toJson` and `Peck.toPeck` turn one into the other.

- `id`, `displayName`: the process and its name.
- `source`: `kind` is `hand-written` or `code` (taken from a running system). A hand-written one may give `asOf` (a date) and `from` (where it was read from). A hand-written definition is marked in the corner of its picture.
- `lanes`: whose turn it can be, each with `id` and `displayName`. A lane is a row.
- `parties`: who only answers and never acts (a bank, a supplier), each with `id` and `displayName`. A party is a closed box beneath the lanes, reached by message arrows.
- `phases`, in order: each has an `id`, a `displayName`, a `description` (when it is entered, in words) and an `advancingAction` (the action that enters it, or `null` for the first). It may also have `otherWork`, `endingWork` and `outcomes`, or an `advancingDate` instead of an action.
  - An **action** has `id`, `displayName`, `kind` (`TASK`, `SEND` to a party, `RECEIVE` from one), `lane`, `party` for a message, and an ordered `checklist` of `{ id, displayName }`, which is what must be done first. Two optional marks are `refusal`, the name of saying no, which returns the process one Phase back, and `mayRepeat`.
  - **`otherWork`**: work that leaves the process where it is (resend, retry). It is drawn on its own row, joined to nothing.
  - **`endingWork`**: work that ends the process (withdraw, cancel). It is drawn with a way out to an end of its own.
  - **`outcomes`**: ways a Phase can end that nobody chose (refused, never answered). Each says only `id` and `displayName`. It is drawn off the chain, in the colour for trouble.
  - **`advancingDate`**: instead of an action, a Phase entered by a date arriving. It says only `id` and `displayName`, and is drawn as a waiting clock.
- `reminders`: each has `id`, `displayName`, an `anchor` (`{ kind: 'PHASE_START', phase, counts }`, where `counts` is `FORWARD` from the day a Phase begins, or `BACK` to it), a `lane` (who is reminded) and an `escalation` (how many reminders). A reminder is drawn as one clock on the Phase it counts from.

## Tests

```bash
mvn -f java test                  # Java 25
(cd drawing && npm ci && npm test) # Node 22.18 or later
```

Each example's laid-out file, picture and entry is checked on every pull request.

## What this is not

- **Not a canvas modeller.** [bpmn-js](https://bpmn.io) is that, and does it very well. Pecking Order starts from words, not from a drawing.
- **Not a BPMN tool.** It reads and writes no BPMN files.
- **Not a process engine,** yet. If Pecking Order ever runs anything, it will work out which Phase a case is in from what has happened.

## Licence

The code is [MIT](LICENSE). The lettering in [`fonts/`](fonts/) is not: it is Archivo and Public Sans under the SIL Open Font License, as [NOTICE](NOTICE) says, and both licence texts are there. The default colours are from [coop](https://github.com/FastChickensHR/coop), our MIT design system. Names and marks: see [TRADEMARK.md](TRADEMARK.md).

Made by FastChickens HR, beside [edi](https://github.com/FastChickensHR/edi) and [coop](https://github.com/FastChickensHR/coop).
