# Running a process

**Status: preview, not yet released.** The Java library can run a process as well as draw it: given what has happened in one Case and the time, it says where the Case stands, whose turn it is, what can be done, and which reminders are due.

A **Case** is one time a process is gone through, from its start to its end: one expense claim, from drafting to paid, is one Case of *Approving an expense claim*.

## What Pecking Order does, and what your program does

Pecking Order keeps the rules. Your program keeps everything else:

- **The record.** A Case is nothing but what has happened in it, oldest first. Your program keeps that list, in its own storage, and adds to it what Pecking Order says to record. Pecking Order keeps nothing between calls.
- **The time.** Every call is given the time. Pecking Order never reads a clock, so a test can run a Case through a year in a second.
- **The reminders.** Pecking Order says which are due. Your program sends them, in its own words and by its own means, then records that it did.
- **Who belongs to a lane.** Pecking Order checks that a step is taken by the right lane; your program decides who is in it.

## In Java

```java
Runner runner = Runner.of(Peck.read(Path.of("approving-an-expense-claim.peck")));

List<Happening> history = new ArrayList<>();
history.add(runner.start("claim-17", ZoneId.of("Europe/Lisbon"), Instant.now()));

CaseNow now = runner.now(history, Instant.now());
now.phase();          // Drafting
now.whoseTurn();      // claimant
now.checklistLeft();  // [Attach the receipts, Say what it was for]
now.canTake();        // [Discard the claim]

Outcome o = runner.take(history, Instant.now(), Act.take("Submit the claim", "claimant", "kim"));
switch (o) {
  case Outcome.Recorded r -> history.add(r.happening());
  case Outcome.Refused r -> show(r.why());
  // "Submit the claim" can't be taken yet: first "Attach the receipts" and "Say what it was for"
}

for (Due d : runner.due(history, Instant.now())) {
  send(d);                                           // your words, your way
  history.addAll(runner.reminded(d, Instant.now()));
}
```

Ask `due` as often as you like: hourly is plenty. A reminder whose reason has passed is simply never due again, so there is nothing to cancel.

## Keeping Cases, the easy way

A program that already keeps what happened in its own tables can build each Case's record from them and call `Runner` directly. One that just wants it to work can use `Cases`, which keeps the records in a `CaseStore` and takes the time from a `Clock`:

```java
Cases cases = new Cases(runner, new InMemoryCaseStore(), Clock.systemUTC());
cases.start("claim-17", ZoneId.of("Europe/Lisbon"));
cases.checkOff("claim-17", "Attach the receipts");
cases.checkOff("claim-17", "Say what it was for");
cases.take("claim-17", "Submit the claim", "claimant", "kim");
cases.refuse("claim-17", "Approve the claim", "approver", "ash", "The taxi receipt is missing");
for (Due d : cases.due()) {
  send(d);
  cases.reminded(d);
}
```

`InMemoryCaseStore` is for tests and small programs; anything else writes its own `CaseStore`, with one rule: `append` adds only if the record is still the length it was when read, and otherwise throws `CaseStore.Changed`. That is what stops two people from both approving at once: `Cases` decides each act on the record as read, and if someone added to it meanwhile, decides again on the fresh record, where the second approval is refused in words.

## What can happen in a Case

| Happening | Recorded when |
|---|---|
| `Started` | the Case begins, with the time zone its days are counted in and the version of the process it started under |
| `Took` | someone in a lane takes a step. A step sent to a party is taken once it has reached them |
| `Refused` | someone refuses a step that `can refuse`, with a reason |
| `HeardFrom` | a party answers, about one of the steps sent to it or heard from it |
| `Done` | a checklist item (a `first` line) is done |
| `DateSet` | the day a phase `starts on` is known |
| `Ended` | an ending nobody chose (`can end with`) has happened |
| `Reminded` | a reminder was sent, or passed over |

Happenings name the parts of the process by their ids, so a phase or step can be renamed in Peck without disturbing a Case.

## The rules

- **The phase is the furthest the record reaches**, with a refusal stepping back one. Nothing is ever written backwards.
- **A step can be taken only when it starts the next phase**, or repeats where it `can repeat`, or is `also` or `stop when` work of the phase the Case is in; **only by its lane**; and **only once its checklist is done**, in order. Otherwise the answer says why, in words a person can read.
- **A phase's days start when the Case enters it**, start again when a refusal sends it back into it, and do not start again when a step is repeated.
- **A reminder is quiet while it is another lane's turn**, is sent at most once a day, and each of its times once. When several times have come due together because nobody asked for a while, only the last is sent, and the earlier ones are recorded as passed over.
- **A party's answer moves the Case only where the process says so** (`starts when ... hear from ...`). Otherwise it is recorded, and nothing moves.
- **A Case is over** when it reaches the last phase, when a `stop when` step is taken, or when an ending nobody chose is recorded.
- **A phase that starts on a date is entered when that day arrives**, in the Case's time zone, once the Case has reached the phase before it. A reminder `before it starts` counts back to that day.

## When the process changes

A process may change while Cases are open in it. Each Case records the version it started under (`runner.version()`, twelve letters and digits worked out from everything the process says), and carries on under the new version, Phase by Phase, as long as nothing is stranded.

Before putting a new version in place, check it against the open Cases:

```java
List<String> problems = cases.checkChange(Peck.read(Path.of("approving-an-expense-claim.peck")));
// [the Case claim-17 is in Approved, which the new version removes]
```

A change is refused, with a line for each Case, when it would leave a Case in a Phase that is gone, or when the Case's own record would put it in a different Phase under the new version. Phases are matched by id, so renaming one changes nothing as long as it keeps its id: write the old id in square brackets after the new name, as in `phase Waiting for approval [SUBMITTED]`. With no problems, run the Cases with the new version; each carries on where it is.

## What your program may change

`Settings` carries three choices, each with a default:

| Setting | Default |
|---|---|
| `withWaits` — how long each reminder waits, for each Case | the process's own `wait` lines. A process that leaves a reminder's waits out cannot be run without this |
| `withWorkingDays` — which days are working days | Monday to Friday |
| `withChecklist` — whether a checklist item is done | a `Done` happening in the record |
