# Peck: writing a process down

**Status: preview.** The Java library in [`java/`](../java/) reads, checks and writes Peck, and turns it into the JSON form and back. The drawing command cannot draw from a `.peck` file yet; that comes next. Until the first release, the meaning of a line may still change.

Peck is a way of writing down a process — something people take part in that has a start, an end, and steps in between — so that the people in it can read it and correct it, and so that a picture of it can be drawn from it every time it changes.

Here is a whole process:

```text
process Publishing an article

lanes
  writer: The writer
  editor: The editor

phase Writing
  means: The article has been started

phase In edit
  means: The draft is with the editor
  starts when writer do: Hand in the draft
    first: Write a headline
    can repeat

phase Scheduled
  means: The editor has accepted it and set a day
  starts when editor do: Accept and schedule
    can refuse: Ask for changes
  stop when editor do: Drop the article

phase Published
  means: The article is out
  starts on: The publication day arrives
  remind writer before it starts: Last proofread
    wait: 2 days
```

Read it top to bottom and you have the process. The rest of this guide explains each line.

## The idea underneath: the order is the flow

A process moves through **phases**, one after another, in the order they are written. You never draw or write an arrow: the process goes from each phase to the next. Each phase after the first says what **starts** it — someone doing something, or a date arriving — and what it **means** to be in it.

## The lines

The short snippets below come from the three processes in [`examples/`](../examples/): an expense claim, an article, and a parcel being returned. Read one whole first if a short name in a snippet is unfamiliar.

Every line begins with a short lowercase word that says what the line is. After the colon, a name or a sentence runs to the end of the line, exactly as you want it shown: no quotes, and commas and apostrophes are fine. A line that belongs to the one above is indented under it by two spaces. Blank lines are ignored. A line whose first character (after any spaces) is `#` is a note for the reader and is never drawn; a `#` anywhere else is part of a name, as in `Order #5`.

### The process

```text
process Approving an expense claim
  from: the finance handbook
  as of: 2026-12-18
```

`process` names it. `from` (where it was written down from) and `as of` (when) are optional; a picture of a process with an `as of` says so in its corner.

A process that a running system publishes about itself says where, instead of `from` and `as of`:

```text
process Signing up for the newsletter
  published at: /processes/newsletter
```

### Who takes part

```text
lanes
  claimant: The person claiming
  approver: Their approver

parties
  bank: The bank
```

- A **lane** is someone whose turn it can be: a person, or a group of people in the same position. Each lane is a row in the picture.
- A **party** is someone the process sends to and hears back from who never takes a turn of their own — a bank, a supplier, a courier. A party is a box beneath the lanes.

The word before the colon is a short name you use in the lines below; after it is the name the picture shows. Every process needs at least one lane; parties are optional.

### Phases

```text
phase Submitted
  means: The claim waits for the approver
```

`phase` names a stretch of the process, and `means` says, in a sentence, what is true while the process is in it. The first phase is where the process begins, so it has no `starts` line.

### What starts a phase

Exactly one of these, under every phase but the first:

```text
  starts when claimant do: Submit the claim
  starts when finance send to bank: Pay the claim
  starts when support hear from courier: The parcel arrived back
  starts on: The publication day arrives
```

- `do` — someone in a lane does something.
- `send to` — someone in a lane sends something to a party. The party's answer is drawn coming back. The step is taken once what was sent has reached the party, not when someone pressed send.
- `hear from` — someone in a lane is waiting to hear back from a party, and hearing is what moves things on.
- `starts on` — a date arriving. Nobody makes a date come, so there is no lane and nothing to do first.

The verb is always `do`, `send to` or `hear from`, whatever the short name: `claimant do`, `writer do`.

Indented under a `starts when` line (never under `starts on`):

```text
  starts when claimant do: Submit the claim
    first: Attach the receipts
    first: Say what it was for
    can repeat
```

- `first` — something the same lane must do before, in the order written.
- `can repeat` — it can be done again once the phase has started.
- `can refuse: <name>` — the lane asked to do it can say no instead, by the name given. Saying no moves the process **back from the phase it is waiting in to the one before that**.

An example of `can refuse`, from the expense claim:

```text
phase Drafting
phase Submitted
  starts when claimant do: Submit the claim
phase Approved
  starts when approver do: Approve the claim
    can refuse: Send it back
```

While the claim is *Submitted*, the approver is asked to approve it. If they *Send it back* instead, the claim goes back to *Drafting*, the phase before *Submitted*. Because of that, `can refuse` cannot go under the step into the second phase: the process would be waiting in the first phase, and there is nothing before it.

### Other things that can happen in a phase

```text
  also claimant do: Remind the approver
  stop when claimant do: Discard the claim
  can end with: The courier could not find the address
```

- `also` — something someone can do here that leaves the process where it is: asking again, resending, retrying. Any of `do`, `send to` or `hear from`.
- `stop when` — something someone can do here that ends the process: withdrawing, cancelling. Not on the last phase, which is where the process ends anyway.
- `can end with` — a way the process can end here that nobody chose: refused outright, never answered, lost. It is drawn as an ending in the colour for trouble, so nobody mistakes it for the ending everyone wanted. The last phase cannot have one, because the process already ends there.

A phase may have any number of `also`, `stop when`, `can end with` and `remind` lines, the first phase included. **The last phase is the ending everyone wanted**: the process rests there.

### Reminders

```text
  remind approver 2 times: Not yet approved
    wait: 2 and 5 working days
  remind writer before it starts: Last proofread
    wait: 2 days
```

A **reminder** goes to a lane when nothing has happened for a while. Written under a phase, it counts from the day that phase starts; `2 times` means it repeats, each time after longer than the last (once, if you leave the number out). It is quiet while it is another lane's turn. A phase's days start when the process enters it, start again when a refusal sends the process back into it, and do not start again when a step is repeated.

`wait`, indented under the reminder, says how long it waits before each time: one number for each time, each longer than the last, in `working days` or in `days`. It is a default: whatever runs the process may change it, say for one customer. Leave it out and whatever runs the process must say. The picture does not show it; the steps in words do.

With `before it starts`, a reminder counts back to the day the phase starts instead — a lead time, most useful before a phase that starts on a date — and is drawn on the phase before, where the waiting happens. It can go on any phase but the first, since nothing comes before the first. Its waits count back too, so each is shorter than the last: `wait: 10, 5 and 2 days`.

## Names and ids

Every lane, party, phase and step gets an id, made from its name: `In edit` becomes `IN_EDIT`, the short name `claimant` becomes `CLAIMANT`. You only need to think about ids if another system already knows the process by different ones; then write the id in square brackets after the name:

```text
lanes
  approvers [SIGN_OFF]: The people who sign off
phase Ready to print [READY_FOR_PRESS]
```

Two lanes, parties, phases, reminders or `can end with` endings with the same id are a mistake, and the checker says which.

## When something is wrong

The checker explains a mistake in Peck's own words, with the line:

```text
line 16: "remind approvers" — there is no lane "approvers"; the lanes are claimant, approver, finance
line 16: "can refuse" on the step into the second phase — there is no phase before the first to go back to
line 24: phase "Paid" has no "starts" line; every phase but the first needs one
line 27: "can end with" on the last phase — the process already ends there
```

It says every mistake it finds, not just the first, and refuses a process it cannot draw honestly rather than drawing something that is not in it.

## All the lines on one page

```text
process <name>
  from: <where it was written down from>         optional
  as of: <date>                                  optional
  published at: <address>                        instead of from and as of

lanes
  <short name>: <name>
parties                                          optional
  <short name>: <name>

phase <name>
  means: <what is true in this phase>
  starts when <lane> do: <name>                  every phase but the first:
  starts when <lane> send to <party>: <name>       exactly one of these four
  starts when <lane> hear from <party>: <name>
  starts on: <the date, in words>
    first: <name>                                any number, in order;
    can repeat                                     these three go under a
    can refuse: <name>                             "starts when", never "starts on"
  also <lane> do | send to <party> | hear from <party>: <name>
  stop when <lane> do | send to <party> | hear from <party>: <name>
  can end with: <name>
  remind <lane> [<n> times] [before it starts]: <name>
    wait: <n>, <n> and <n> [working] days        optional; one number for each time
```

Every file in [`examples/`](../examples/) is written in Peck beside its JSON form; the two say the same thing.
