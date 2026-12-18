package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/** A process that cannot be drawn honestly is refused, and every mistake is said with its line. */
class MistakesTest {
  static final String CLAIM = """
      process Approving an expense claim

      lanes
        claimant: The person claiming
        approver: Their approver
        finance: Finance

      parties
        bank: The bank

      phase Drafting
        means: The claim has been started

      phase Submitted
        means: The claim waits for the approver
        starts when claimant do: Submit the claim
          first: Attach the receipts

      phase Approved
        means: The approver has agreed to pay it
        starts when approver do: Approve the claim
          can refuse: Send it back

      phase Paid
        means: The bank has confirmed the payment
        starts when finance send to bank: Pay the claim
      """;

  static List<String> mistakes(String peck) {
    NotDrawableException e =
        assertThrows(NotDrawableException.class, () -> Peck.readPeck(peck, "test.peck"));
    return e.problems().stream().map(Problem::toString).toList();
  }

  static String with(String after, String added) {
    return CLAIM.replace(after, after + added);
  }

  @Test
  void theClaimIsAccepted() throws NotDrawableException {
    assertEquals(CLAIM, Peck.toPeck(Peck.readPeck(CLAIM, "test.peck")));
  }

  @Test
  void aLaneThatIsNotThere() {
    assertEquals(
        List.of("line 16: \"remind approvers\" — there is no lane \"approvers\"; the lanes are claimant, approver, finance"),
        mistakes(with("  means: The claim waits for the approver\n", "  remind approvers 2 times: Not yet approved\n")));
  }

  @Test
  void aPartyThatIsNotThere() {
    assertEquals(
        List.of("line 26: \"Pay the claim\" — there is no party \"banks\"; the parties are bank"),
        mistakes(CLAIM.replace("send to bank", "send to banks")));
  }

  @Test
  void aPhaseNobodyStarts() {
    assertEquals(
        List.of("line 24: phase \"Paid\" has no \"starts\" line; every phase but the first needs one"),
        mistakes(CLAIM.replace("  starts when finance send to bank: Pay the claim\n", "")));
  }

  @Test
  void anEndingNobodyChoseOnTheLastPhase() {
    assertEquals(
        List.of("line 27: \"can end with\" on the last phase — the process already ends there"),
        mistakes(CLAIM + "  can end with: The bank refused\n"));
  }

  @Test
  void stoppingOnTheLastPhase() {
    assertEquals(
        List.of("line 27: \"stop when\" on the last phase — the process already ends there"),
        mistakes(CLAIM + "  stop when finance do: Cancel the payment\n"));
  }

  @Test
  void refusingIntoTheSecondPhase() {
    assertEquals(
        List.of("line 16: \"can refuse\" on the step into the second phase — there is no phase before the first to go back to"),
        mistakes(with("    first: Attach the receipts\n", "    can refuse: Send it back\n")));
  }

  @Test
  void startingTheFirstPhase() {
    assertEquals(
        List.of("line 13: phase \"Drafting\" is the first, where the process begins, so nothing starts it; take out its \"starts\" line"),
        mistakes(with("  means: The claim has been started\n", "  starts when claimant do: Start a claim\n")));
  }

  @Test
  void twoWaysToStart() {
    assertEquals(
        List.of("line 27: phase \"Paid\" has two \"starts\" lines; a phase starts one way"),
        mistakes(CLAIM + "  starts on: Pay day\n"));
  }

  @Test
  void firstUnderADate() {
    assertEquals(
        List.of("line 27: \"first\", \"can repeat\" and \"can refuse\" go under a \"starts when\" line; nobody does anything when a date arrives"),
        mistakes(CLAIM.replace("  starts when finance send to bank: Pay the claim\n", "  starts on: Pay day\n")
            + "    first: Check the account\n"));
  }

  @Test
  void aReminderBeforeTheFirstPhase() {
    assertEquals(
        List.of("line 13: \"before it starts\" on the first phase — nothing comes before the first"),
        mistakes(with("  means: The claim has been started\n", "  remind claimant before it starts: Get ready\n")));
  }

  @Test
  void aPhaseWithoutMeaning() {
    assertEquals(
        List.of("line 24: phase \"Paid\" needs a \"means\" line: what is true while the process is in it"),
        mistakes(CLAIM.replace("  means: The bank has confirmed the payment\n", "")));
  }

  @Test
  void twoPhasesOfTheSameName() {
    assertEquals(
        List.of("line 24: two phases share the id \"APPROVED\""),
        mistakes(CLAIM.replace("phase Paid", "phase Approved")));
  }

  @Test
  void lineByLineMistakesAreAllSaid() {
    assertEquals(
        List.of(
            "line 4: indent by two spaces at a time; this line has 3",
            "line 12: \"meaning: The claim has been started\" is not a line Peck knows under a phase",
            "line 16: \"Submit the claim\" — there is no lane \"claimant\"; the lanes are approver, finance",
            "line 17: \"first\" goes under a \"starts when\" line, indented by two more spaces"),
        mistakes(CLAIM
            .replace("  claimant: The person claiming", "   claimant: The person claiming")
            .replace("means: The claim has been started", "meaning: The claim has been started")
            .replace("    first: Attach the receipts", "  first: Attach the receipts")));
  }

  @Test
  void aFileWithNoProcess() {
    assertEquals(
        List.of("line 1: the file needs a \"process\" line naming the process, as in \"process Returning a parcel\""),
        mistakes("lanes\n  claimant: The person claiming\n"));
  }

  @Test
  void notesAndBlankLinesAreNotRead() throws NotDrawableException {
    String noted = "# Written with finance, December\n" + CLAIM.replace(
        "phase Paid\n", "# Paid is the last phase\nphase Paid\n");
    assertEquals(CLAIM, Peck.toPeck(Peck.readPeck(noted, "test.peck")));
  }

  @Test
  void aHashInsideANameIsPartOfIt() throws NotDrawableException {
    Definition d = Peck.readPeck(CLAIM.replace("Submit the claim", "Submit claim #5"), "test.peck");
    assertEquals("Submit claim #5", d.phases().get(1).startsWhen().name());
  }

  @Test
  void idsInSquareBracketsAreKept() throws NotDrawableException {
    String given = CLAIM
        .replace("approver: Their approver", "approver [SIGN_OFF]: Their approver")
        .replace("phase Approved", "phase Approved [AWAITING_PAYMENT]")
        .replace("approver do", "approver do");
    Definition d = Peck.readPeck(given, "test.peck");
    assertEquals("SIGN_OFF", d.lanes().get(1).id());
    assertEquals("AWAITING_PAYMENT", d.phases().get(2).id());
    assertEquals("SIGN_OFF", d.phases().get(2).startsWhen().lane());
    assertEquals(given, Peck.toPeck(d));
  }

  @Test
  void jsonMistakesAreSaidWithTheirLine() {
    String json = """
        {
          "id": "x",
          "displayName": "X",
          "source": { "kind": "hand-written" },
          "lanes": [{ "id": "A", "displayName": "A" }],
          "phases": [
            { "id": "ONE", "displayName": "One", "description": "d", "advancingAction": null },
            {
              "id": "TWO", "displayName": "Two", "description": "d",
              "advancingDate": { "id": "DAY", "displayName": "The day", "lane": "A" },
              "colour": "red"
            }
          ]
        }
        """;
    NotDrawableException e =
        assertThrows(NotDrawableException.class, () -> Peck.readJson(json, "test.json"));
    assertEquals(
        List.of(
            "line 8: \"colour\" is not something a phase says",
            "line 10: \"The day\" is a date arriving: nobody does it, so it cannot say \"lane\""),
        e.problems().stream().map(Problem::toString).toList());
  }

  @Test
  void jsonThatIsNotJson() {
    NotDrawableException e =
        assertThrows(NotDrawableException.class, () -> Peck.readJson("{\n  \"id\": \"x\",\n}", "test.json"));
    assertEquals(List.of("line 3: not readable as JSON: expected a name in quotes"),
        e.problems().stream().map(Problem::toString).toList());
  }

  static final String WAITS_UNDER = "  means: The claim waits for the approver\n";

  @Test
  void aReminderSaysHowLongItWaits() throws NotDrawableException {
    String peck = with("    first: Attach the receipts\n", "  remind approver 3 times: Not yet approved\n    wait: 2, 5 and 10 working days\n");
    Definition d = Peck.readPeck(peck, "test.peck");
    assertEquals(new Definition.Wait(List.of(2, 5, 10), true), d.reminders().getFirst().waits());
    assertEquals(peck, Peck.toPeck(d));
    assertEquals(d.reminders(), Peck.readJson(Peck.toJson(d), "test.json").reminders().stream()
        .map(r -> new Definition.Reminder(r.id(), r.name(), r.lane(), r.phase(), r.beforeItStarts(), r.times(), r.waits(), d.reminders().getFirst().line()))
        .toList());
  }

  @Test
  void oneDayIsWrittenAsADay() throws NotDrawableException {
    String peck = with("    first: Attach the receipts\n", "  remind approver: Not yet approved\n    wait: 1 day\n");
    assertEquals(peck, Peck.toPeck(Peck.readPeck(peck, "test.peck")));
  }

  @Test
  void oneWaitForEachTime() {
    assertEquals(List.of("line 16: the reminder \"Not yet approved\" is sent 3 times, so it waits 3 times, not 2"),
        mistakes(with(WAITS_UNDER, "  remind approver 3 times: Not yet approved\n    wait: 2 and 4 days\n")));
  }

  @Test
  void eachWaitIsLongerThanTheLast() {
    assertEquals(List.of("line 16: the reminder \"Not yet approved\" waits longer each time, as in \"wait: 2, 5 and 10 days\""),
        mistakes(with(WAITS_UNDER, "  remind approver 2 times: Not yet approved\n    wait: 6 and 2 days\n")));
  }

  @Test
  void countingBackEachWaitIsShorter() {
    String peck = with("  starts when approver do: Approve the claim\n    can refuse: Send it back\n",
        "  remind finance 2 times before it starts: Payment due\n    wait: 2 and 4 days\n");
    assertEquals(List.of("line 23: the reminder \"Payment due\" counts back, so each wait is shorter than the last, as in \"wait: 10, 5 and 2 days\""),
        mistakes(peck));
  }

  @Test
  void waitGoesUnderAReminder() {
    assertEquals(List.of("line 16: \"wait\" goes under a \"remind\" line, indented by two more spaces"),
        mistakes(with(WAITS_UNDER, "  wait: 4 days\n")));
    assertEquals(List.of("line 18: under a \"starts when\" line go \"first:\", \"can repeat\" or \"can refuse:\""),
        mistakes(with("    first: Attach the receipts\n", "    wait: 4 days\n")));
    assertEquals(List.of("line 17: under a \"remind\" line goes only \"wait:\""),
        mistakes(with(WAITS_UNDER, "  remind approver: Not yet approved\n    first: Sign it\n")));
  }

  @Test
  void aWaitIsWrittenInDays() {
    assertEquals(List.of("line 17: \"wait\" is written \"wait: 2, 5 and 10 working days\", or in days, one number for each time the reminder is sent"),
        mistakes(with(WAITS_UNDER, "  remind approver: Not yet approved\n    wait: a week\n")));
    assertEquals(List.of("line 18: \"wait\" is given twice"),
        mistakes(with(WAITS_UNDER, "  remind approver: Not yet approved\n    wait: 4 days\n    wait: 6 days\n")));
  }
}
