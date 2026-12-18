package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fastchickenshr.peckingorder.CaseNow.Due;
import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Step;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A Case runs by the rules its process says, worked out from its record and the time alone. */
class RunnerTest {
  static final Path EXAMPLES = Path.of("..", "examples");
  static final ZoneId ZONE = ZoneId.of("Europe/Lisbon");
  // A Monday.
  static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

  static Instant on(LocalDate day, int hour) {
    return day.atTime(LocalTime.of(hour, 0)).atZone(ZONE).toInstant();
  }

  static Definition example(String name) throws Exception {
    return Peck.read(EXAMPLES.resolve(name + ".peck"));
  }

  /** One Case, kept the way a program would keep it: a list it appends what it is told to. */
  static final class Case {
    final Runner runner;
    final List<Happening> history = new ArrayList<>();

    Case(Runner runner, Instant at) {
      this.runner = runner;
      history.add(runner.start("case-1", ZONE, at));
    }

    /** Records the act, which must be allowed. */
    Case does(Instant at, Act act) {
      Outcome o = runner.take(history, at, act);
      if (o instanceof Outcome.Refused(String why)) throw new AssertionError(act + ": " + why);
      history.add(((Outcome.Recorded) o).happening());
      return this;
    }

    /** Why the act is refused; it must be. */
    String refused(Instant at, Act act) {
      return assertInstanceOf(Outcome.Refused.class, runner.take(history, at, act)).why();
    }

    CaseNow now(Instant at) {
      return runner.now(history, at);
    }

    /** Sends every due reminder, recording each. */
    List<Due> remind(Instant at) {
      List<Due> due = runner.due(history, at);
      for (Due d : due) history.addAll(runner.reminded(d, at));
      return due;
    }
  }

  static List<String> names(List<Step> steps) {
    return steps.stream().map(Step::name).toList();
  }

  static List<String> items(List<Named> items) {
    return items.stream().map(Named::name).toList();
  }

  static String dueWords(List<Due> due) {
    return String.join("; ", due.stream()
        .map(d -> d.reminder().name() + " #" + d.time()
            + (d.passedOver().isEmpty() ? "" : " passing over " + d.passedOver()))
        .toList());
  }

  /**
   * The expense claim, from start to paid, day by day. Each line of the story is a rule of
   * {@link Runner}.
   */
  @Test
  void anExpenseClaimFromStartToPaid() throws Exception {
    Runner runner = Runner.of(example("approving-an-expense-claim"));
    LocalDate mon = MONDAY;
    Case c = new Case(runner, on(mon, 9));

    // Day 0. Drafting, the claimant's turn. Before submitting there is a checklist.
    CaseNow now = c.now(on(mon, 9));
    assertEquals("Drafting", now.phase().name());
    assertEquals("claimant", now.whoseTurn().orElseThrow().shortName());
    assertEquals(List.of("Attach the receipts", "Say what it was for"), items(now.checklistLeft()));
    assertEquals(List.of("Discard the claim"), names(now.canTake()));
    assertEquals("\"Submit the claim\" can't be taken yet: first \"Attach the receipts\" and"
            + " \"Say what it was for\"",
        c.refused(on(mon, 10), Act.take("Submit the claim", "claimant", "kim")));
    assertEquals("\"Say what it was for\" comes after \"Attach the receipts\"",
        c.refused(on(mon, 10), Act.checkOff("Say what it was for")));

    c.does(on(mon, 10), Act.checkOff("Attach the receipts"))
        .does(on(mon, 10), Act.checkOff("Say what it was for"))
        .does(on(mon, 11), Act.take("Submit the claim", "claimant", "kim"));

    // Submitted: the approver's turn. Nothing can be skipped, and nobody takes another's step.
    now = c.now(on(mon, 11));
    assertEquals("Submitted", now.phase().name());
    assertEquals("approver", now.whoseTurn().orElseThrow().shortName());
    assertEquals(List.of("Approve the claim", "Remind the approver"), names(now.canTake()));
    assertEquals(List.of("Approve the claim"), names(now.canRefuse()));
    LocalDate tue = mon.plusDays(1);
    assertEquals("\"Pay the claim\" can't be taken yet: the Case is in Submitted, and"
            + " \"Approve the claim\" comes first",
        c.refused(on(tue, 9), Act.take("Pay the claim", "finance", "lou")));
    assertEquals("\"Approve the claim\" is taken by approver, not claimant",
        c.refused(on(tue, 9), Act.take("Approve the claim", "claimant", "kim")));
    assertEquals("\"Submit the claim\" has been taken: the Case is in Submitted",
        c.refused(on(tue, 9), Act.take("Submit the claim", "claimant", "kim")));

    // Day 1: nothing due. Day 2, two working days on: the first reminder, once that day.
    assertEquals("", dueWords(c.remind(on(tue, 9))));
    LocalDate wed = mon.plusDays(2);
    assertEquals("Not yet approved #1", dueWords(c.remind(on(wed, 9))));
    assertEquals("", dueWords(c.remind(on(wed, 15))));

    // Work the phase carries leaves it where it is, and its days still count from Monday.
    c.does(on(wed, 16), Act.take("Remind the approver", "claimant", "kim"));
    assertEquals(mon, c.now(on(wed, 16)).since());

    // Day 3: sent back, with a reason. Drafting again, the claimant's turn, the checklist done.
    LocalDate thu = mon.plusDays(3);
    assertEquals("a refusal needs a reason",
        c.refused(on(thu, 9), Act.refuse("Approve the claim", "approver", "ash", " ")));
    c.does(on(thu, 9), Act.refuse("Send it back", "approver", "ash", "The taxi receipt is missing"));
    now = c.now(on(thu, 9));
    assertEquals("Drafting", now.phase().name());
    assertEquals(List.of("Submit the claim", "Discard the claim"), names(now.canTake()));

    // Day 4, a Friday: submitted again. Submitted's days start again from Friday, and the
    // reminders with them.
    LocalDate fri = mon.plusDays(4);
    c.does(on(fri, 9), Act.take("Submit the claim", "claimant", "kim"));
    assertEquals(fri, c.now(on(fri, 9)).since());
    // The weekend does not count: Monday is one working day on, Tuesday two.
    assertEquals("", dueWords(runner.due(c.history, on(fri.plusDays(3), 9))));
    assertEquals("Not yet approved #1", dueWords(runner.due(c.history, on(fri.plusDays(4), 9))));
    // Nobody looked until five working days on: only the second is sent, the first passed over.
    LocalDate nextFri = fri.plusDays(7);
    assertEquals("Not yet approved #2 passing over [1]", dueWords(c.remind(on(nextFri, 9))));
    assertEquals(List.of(
            new Happening.Reminded("NOT_YET_APPROVED", 1, false, on(nextFri, 9)),
            new Happening.Reminded("NOT_YET_APPROVED", 2, true, on(nextFri, 9))),
        c.history.subList(c.history.size() - 2, c.history.size()));
    // Each time once: nothing more, ever, in this stay in Submitted.
    assertEquals("", dueWords(c.remind(on(nextFri.plusDays(30), 9))));

    // Approved, then paid: finance sends to the bank. Paid is the end.
    LocalDate later = nextFri.plusDays(31);
    c.does(on(later, 9), Act.take("Approve the claim", "approver", "ash"));
    now = c.now(on(later, 9));
    assertEquals("Approved", now.phase().name());
    assertEquals("finance", now.whoseTurn().orElseThrow().shortName());
    c.does(on(later, 10), Act.take("Pay the claim", "finance", "lou"));
    now = c.now(on(later, 10));
    assertEquals("Paid", now.phase().name());
    assertTrue(now.over());
    assertTrue(now.whoseTurn().isEmpty());
    assertTrue(now.canTake().isEmpty());
    assertTrue(now.endedWith().isEmpty());
    assertEquals("the Case is over: it reached Paid",
        c.refused(on(later, 11), Act.take("Discard the claim", "claimant", "kim")));
  }

  @Test
  void aStopWhenStepEndsTheCase() throws Exception {
    Case c = new Case(Runner.of(example("approving-an-expense-claim")), on(MONDAY, 9));
    c.does(on(MONDAY, 10), Act.take("Discard the claim", "claimant", "kim"));
    CaseNow now = c.now(on(MONDAY, 10));
    assertTrue(now.over());
    assertEquals("DISCARD_THE_CLAIM", now.endedWith().orElseThrow());
    assertEquals("the Case is over: it ended with \"Discard the claim\"",
        c.refused(on(MONDAY, 11), Act.checkOff("Attach the receipts")));
  }

  @Test
  void repeatingAStepDoesNotStartThePhaseAgain() throws Exception {
    Runner runner = Runner.of(Peck.readPeck("""
        process Publishing an article

        lanes
          writer: The writer
          editor: The editor

        phase Writing
          means: The article has been started

        phase In edit
          means: The draft is with the editor
          starts when writer do: Hand in the draft
            can repeat
          remind editor: Not yet read
            wait: 4 days

        phase Scheduled
          means: The editor has accepted it
          starts when editor do: Accept and schedule
        """, "test"));
    Case c = new Case(runner, on(MONDAY, 9));
    c.does(on(MONDAY, 10), Act.take("Hand in the draft", "writer", "sam"));
    assertEquals(List.of("Accept and schedule", "Hand in the draft"),
        names(c.now(on(MONDAY, 10)).canTake()));
    c.does(on(MONDAY.plusDays(2), 10), Act.take("Hand in the draft", "writer", "sam"));
    assertEquals(MONDAY, c.now(on(MONDAY.plusDays(2), 10)).since());
    // Four days from Monday, not from Wednesday.
    assertEquals("Not yet read #1", dueWords(c.remind(on(MONDAY.plusDays(4), 9))));
  }

  @Test
  void aReminderIsQuietWhileItIsAnotherLanesTurn() throws Exception {
    String claim = Files.readString(EXAMPLES.resolve("approving-an-expense-claim.peck"))
        .replace("remind approver 2 times", "remind claimant 2 times");
    Case c = new Case(Runner.of(Peck.readPeck(claim, "test")), on(MONDAY, 9));
    c.does(on(MONDAY, 9), Act.checkOff("Attach the receipts"))
        .does(on(MONDAY, 9), Act.checkOff("Say what it was for"))
        .does(on(MONDAY, 9), Act.take("Submit the claim", "claimant", "kim"));
    // Submitted waits for the approver, so a reminder to the claimant never speaks there.
    assertEquals("", dueWords(c.remind(on(MONDAY.plusDays(30), 9))));
  }

  @Test
  void aPartysAnswerMovesTheCaseOnlyWhereTheProcessSays() throws Exception {
    Case c = new Case(Runner.of(example("returning-a-parcel")), on(MONDAY, 9));
    c.does(on(MONDAY, 9), Act.checkOff("Check it was bought in the last 30 days"))
        .does(on(MONDAY, 10), Act.take("Approve the return", "support", "jo"))
        .does(on(MONDAY, 11), Act.take("Book a collection", "support", "jo"));
    CaseNow now = c.now(on(MONDAY, 11));
    assertEquals("Collection booked", now.phase().name());
    assertEquals("support", now.whoseTurn().orElseThrow().shortName());
    assertEquals(List.of("Change the collection day"), names(now.canTake()));
    assertEquals("\"The parcel arrived back\" is heard from courier, not taken",
        c.refused(on(MONDAY, 12), Act.take("The parcel arrived back", "support", "jo")));

    // The courier confirms the booking: recorded, and nothing moves.
    c.does(on(MONDAY, 12), Act.hearFrom("courier", "Book a collection"));
    assertEquals("Collection booked", c.now(on(MONDAY, 12)).phase().name());
    assertEquals("there is no party \"bank\"; the parties are courier",
        c.refused(on(MONDAY, 12), Act.hearFrom("bank", null)));
    assertEquals("\"Approve the return\" is not sent to or heard from courier",
        c.refused(on(MONDAY, 12), Act.hearFrom("courier", "Approve the return")));

    // The parcel arrives back: this answer is the one that starts Refunded.
    LocalDate thu = MONDAY.plusDays(3);
    c.does(on(thu, 9), Act.hearFrom("courier", "The parcel arrived back"));
    assertEquals("Refunded", c.now(on(thu, 9)).phase().name());
    assertTrue(c.now(on(thu, 9)).over());
  }

  @Test
  void anEndingNobodyChoseEndsTheCaseWhereItCan() throws Exception {
    Case c = new Case(Runner.of(example("returning-a-parcel")), on(MONDAY, 9));
    assertEquals("\"The courier could not find the address\" can end the Case only in"
            + " Collection booked, and the Case is in Asked",
        c.refused(on(MONDAY, 9), Act.end("The courier could not find the address")));
    c.does(on(MONDAY, 9), Act.checkOff("Check it was bought in the last 30 days"))
        .does(on(MONDAY, 10), Act.take("Approve the return", "support", "jo"))
        .does(on(MONDAY, 11), Act.take("Book a collection", "support", "jo"))
        .does(on(MONDAY, 15), Act.end("The courier could not find the address"));
    CaseNow now = c.now(on(MONDAY, 15));
    assertTrue(now.over());
    assertEquals("THE_COURIER_COULD_NOT_FIND_THE_ADDRESS", now.endedWith().orElseThrow());
    assertTrue(now.due().isEmpty());
  }

  @Test
  void aPhaseThatStartsOnADateIsEnteredWhenTheDayArrives() throws Exception {
    Case c = new Case(Runner.of(example("publishing-an-article")), on(MONDAY, 9));
    LocalDate friday = MONDAY.plusDays(11);
    c.does(on(MONDAY, 9), Act.checkOff("Write a headline"))
        .does(on(MONDAY, 10), Act.take("Hand in the draft", "writer", "sam"))
        .does(on(MONDAY, 11), Act.take("Accept and schedule", "editor", "eli"))
        .does(on(MONDAY, 11), Act.setDate("The publication day arrives", friday));

    CaseNow now = c.now(on(MONDAY, 11));
    assertEquals("Scheduled", now.phase().name());
    // Nobody's turn: the process waits for a day.
    assertTrue(now.whoseTurn().isEmpty());
    // Counting back two days to Friday, the 15th: due on Wednesday the 13th, not before.
    assertEquals("", dueWords(c.remind(on(friday.minusDays(3), 9))));
    assertEquals("Last proofread #1", dueWords(c.remind(on(friday.minusDays(2), 9))));
    assertEquals("Scheduled", c.now(on(friday.minusDays(1), 23)).phase().name());
    now = c.now(on(friday, 0));
    assertEquals("Published", now.phase().name());
    assertEquals(friday, now.since());
    assertTrue(now.over());
  }

  @Test
  void aDateThatHasPassedCannotBeSet() throws Exception {
    Case c = new Case(Runner.of(example("publishing-an-article")), on(MONDAY, 9));
    assertEquals("there is no date \"Tomorrow\"",
        c.refused(on(MONDAY, 9), Act.setDate("Tomorrow", MONDAY)));
    c.does(on(MONDAY, 9), Act.setDate("The publication day arrives", MONDAY.plusDays(1)));
    c.does(on(MONDAY, 9), Act.checkOff("Write a headline"))
        .does(on(MONDAY, 10), Act.take("Hand in the draft", "writer", "sam"));
    // The day came while the article was still in edit: it is published only once scheduled.
    LocalDate later = MONDAY.plusDays(5);
    assertEquals("In edit", c.now(on(later, 9)).phase().name());
    c.does(on(later, 9), Act.take("Accept and schedule", "editor", "eli"));
    assertEquals("Published", c.now(on(later, 9)).phase().name());
  }

  @Test
  void aProcessThatSaysNoWaitNeedsTheProgramToSayThem() throws Exception {
    String claim = Files.readString(EXAMPLES.resolve("approving-an-expense-claim.peck"))
        .replace("    wait: 2 and 5 working days\n", "");
    Definition d = Peck.readPeck(claim, "test");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Runner.of(d));
    assertEquals("Approving an expense claim does not say how long \"Not yet approved\" waits,"
        + " so whatever runs it must say, with Settings.withWaits", e.getMessage());

    Runner runner = Runner.of(d, Settings.defaults()
        .withWaits((caseId, r) -> new Definition.Wait(List.of(1, 2), false)));
    Case c = new Case(runner, on(MONDAY, 9));
    c.does(on(MONDAY, 9), Act.checkOff("Attach the receipts"))
        .does(on(MONDAY, 9), Act.checkOff("Say what it was for"))
        .does(on(MONDAY, 9), Act.take("Submit the claim", "claimant", "kim"));
    assertEquals("Not yet approved #1", dueWords(c.remind(on(MONDAY.plusDays(1), 9))));
  }

  @Test
  void theProgramMaySayWhichDaysAreWorkingDays() throws Exception {
    // Every day a working day: two days from Friday is Sunday.
    Runner runner = Runner.of(example("approving-an-expense-claim"),
        Settings.defaults().withWorkingDays((day, zone) -> true));
    LocalDate fri = MONDAY.plusDays(4);
    Case c = new Case(runner, on(fri, 9));
    c.does(on(fri, 9), Act.checkOff("Attach the receipts"))
        .does(on(fri, 9), Act.checkOff("Say what it was for"))
        .does(on(fri, 9), Act.take("Submit the claim", "claimant", "kim"));
    assertEquals("Not yet approved #1", dueWords(c.remind(on(fri.plusDays(2), 9))));
  }

  @Test
  void theProgramMayKeepTheChecklist() throws Exception {
    List<String> done = new ArrayList<>();
    Runner runner = Runner.of(example("approving-an-expense-claim"),
        Settings.defaults().withChecklist((caseId, item) -> done.contains(item.name())));
    Case c = new Case(runner, on(MONDAY, 9));
    assertEquals("the checklist is kept by the program running the process, not in the Case",
        c.refused(on(MONDAY, 9), Act.checkOff("Attach the receipts")));
    done.add("Attach the receipts");
    assertEquals(List.of("Say what it was for"), items(c.now(on(MONDAY, 9)).checklistLeft()));
    done.add("Say what it was for");
    c.does(on(MONDAY, 10), Act.take("Submit the claim", "claimant", "kim"));
  }

  @Test
  void wordsForWhatCannotBeDone() throws Exception {
    Case c = new Case(Runner.of(example("approving-an-expense-claim")), on(MONDAY, 9));
    Instant at = on(MONDAY, 9);
    assertEquals("there is no step \"Fly\" in Approving an expense claim",
        c.refused(at, Act.take("Fly", "claimant", "kim")));
    assertEquals("there is no lane \"sales\"; the lanes are claimant, approver, finance",
        c.refused(at, Act.take("Discard the claim", "sales", "kim")));
    assertEquals("\"Remind the approver\" can be taken only in Submitted, and the Case is in"
            + " Drafting",
        c.refused(at, Act.take("Remind the approver", "claimant", "kim")));
    assertEquals("\"Pay the claim\" can't be refused",
        c.refused(at, Act.refuse("Pay the claim", "finance", "lou", "No")));
    assertEquals("\"Approve the claim\" can't be refused now: the Case is in Drafting",
        c.refused(at, Act.refuse("Approve the claim", "approver", "ash", "No")));
    assertEquals("there is no checklist item \"Smile\"", c.refused(at, Act.checkOff("Smile")));
    assertEquals("Publishing an article has no parties",
        new Case(Runner.of(example("publishing-an-article")), at)
            .refused(at, Act.hearFrom("bank", null)));
    assertEquals("the Case has not started",
        assertInstanceOf(Outcome.Refused.class,
            c.runner.take(List.of(), at, Act.checkOff("Attach the receipts"))).why());
  }

  @Test
  void theRecordOnlyGoesForward() throws Exception {
    Case c = new Case(Runner.of(example("approving-an-expense-claim")), on(MONDAY, 9));
    c.does(on(MONDAY, 10), Act.checkOff("Attach the receipts"));
    assertThrows(IllegalArgumentException.class, () -> c.now(on(MONDAY, 9)));
    c.history.add(new Happening.Done("SAY_WHAT_IT_WAS_FOR", on(MONDAY, 8)));
    assertThrows(IllegalArgumentException.class, () -> c.now(on(MONDAY, 11)));
    assertThrows(IllegalArgumentException.class,
        () -> c.runner.now(List.of(new Happening.Done("X", on(MONDAY, 8))), on(MONDAY, 9)));
  }

  @Test
  void theSameRecordAndTimeAlwaysGiveTheSameAnswer() throws Exception {
    Runner runner = Runner.of(example("approving-an-expense-claim"));
    Case c = new Case(runner, on(MONDAY, 9));
    c.does(on(MONDAY, 9), Act.checkOff("Attach the receipts"));
    assertEquals(c.now(on(MONDAY, 12)), c.now(on(MONDAY, 12)));
    assertFalse(c.now(on(MONDAY, 12)).over());
  }
}
