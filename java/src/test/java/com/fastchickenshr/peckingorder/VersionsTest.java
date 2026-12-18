package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Each Case records the version of the process it started under, and a new version is refused
 * while it would strand a Case: leave it in a phase that is gone, or put it somewhere else.
 */
class VersionsTest {
  static final Path EXAMPLES = Path.of("..", "examples");
  static final ZoneId ZONE = ZoneId.of("Europe/Lisbon");

  static String claimPeck() throws Exception {
    return Files.readString(EXAMPLES.resolve("approving-an-expense-claim.peck"));
  }

  static Definition read(String peck) throws Exception {
    return Peck.readPeck(peck, "test");
  }

  static final String APPROVED = """
      phase Approved
        means: The approver has agreed to pay it
        starts when approver do: Approve the claim
          can refuse: Send it back

      """;

  @Test
  void theVersionIsTheSameForTheSameProcessInEitherForm() throws Exception {
    Runner peck = Runner.of(Peck.read(EXAMPLES.resolve("approving-an-expense-claim.peck")));
    Runner json = Runner.of(Peck.read(EXAMPLES.resolve("approving-an-expense-claim.json")));
    assertEquals(peck.version(), json.version());
    assertEquals(12, peck.version().length());
  }

  @Test
  void anyChangeGivesANewVersion() throws Exception {
    Runner before = Runner.of(read(claimPeck()));
    Runner after = Runner.of(read(claimPeck().replace(
        "means: The claim has been started", "means: The claim is being written")));
    assertNotEquals(before.version(), after.version());
  }

  @Test
  void aCaseRecordsTheVersionItStartedUnder() throws Exception {
    Runner runner = Runner.of(read(claimPeck()));
    CasesTest.TestClock clock = new CasesTest.TestClock();
    InMemoryCaseStore store = new InMemoryCaseStore();
    new Cases(runner, store, clock).start("claim-1", ZONE);
    assertEquals(runner.version(), Runner.startedUnder(store.history("claim-1")));
  }

  /** Four claims, one at each point: drafting, submitted, approved, and discarded. */
  static Cases fourClaims(InMemoryCaseStore store) throws Exception {
    Cases cases = new Cases(Runner.of(read(claimPeck())), store, new CasesTest.TestClock());
    cases.start("drafting", ZONE);
    CasesTest.submit(cases, "submitted");
    CasesTest.submit(cases, "approved");
    cases.take("approved", "Approve the claim", "approver", "ash");
    cases.start("discarded", ZONE);
    cases.take("discarded", "Discard the claim", "claimant", "kim");
    return cases;
  }

  @Test
  void renamingAPhaseThatKeepsItsIdStrandsNobody() throws Exception {
    InMemoryCaseStore store = new InMemoryCaseStore();
    Cases cases = fourClaims(store);
    Definition renamed = read(claimPeck().replace(
        "phase Submitted\n", "phase Waiting for approval [SUBMITTED]\n"));
    assertEquals(List.of(), cases.checkChange(renamed));

    // The submitted claim carries on, under the new name and the version it started under.
    Cases after = new Cases(Runner.of(renamed), store, new CasesTest.TestClock());
    assertEquals("Waiting for approval", after.now("submitted").phase().name());
    assertEquals(Runner.of(read(claimPeck())).version(),
        Runner.startedUnder(store.history("submitted")));
  }

  @Test
  void renamingAPhaseWithoutKeepingItsIdRemovesIt() throws Exception {
    Cases cases = fourClaims(new InMemoryCaseStore());
    Definition renamed = read(claimPeck().replace(
        "phase Submitted\n", "phase Waiting for approval\n"));
    assertEquals(List.of("the Case submitted is in Submitted, which the new version removes"),
        cases.checkChange(renamed));
  }

  @Test
  void removingAPhaseSomeoneIsInIsRefused() throws Exception {
    Cases cases = fourClaims(new InMemoryCaseStore());
    Definition withoutApproved = read(claimPeck().replace(APPROVED, ""));
    assertEquals(List.of("the Case approved is in Approved, which the new version removes"),
        cases.checkChange(withoutApproved));
  }

  @Test
  void removingAPhaseNobodyIsInIsAllowed() throws Exception {
    InMemoryCaseStore store = new InMemoryCaseStore();
    Cases cases = new Cases(Runner.of(read(claimPeck())), store, new CasesTest.TestClock());
    cases.start("drafting", ZONE);
    CasesTest.submit(cases, "submitted");
    assertEquals(List.of(), cases.checkChange(read(claimPeck().replace(APPROVED, ""))));
  }

  @Test
  void aPhaseAddedBeforeWhereSomeoneIsWouldMoveThemBackAndIsRefused() throws Exception {
    Cases cases = fourClaims(new InMemoryCaseStore());
    Definition withChecked = read(claimPeck().replace(APPROVED, """
        phase Checked
          means: Finance has checked the receipts
          starts when finance do: Check the claim

        """ + APPROVED));
    assertEquals(List.of(
            "the Case approved is in Approved, and the new version would put it in Submitted"),
        cases.checkChange(withChecked));
  }

  @Test
  void aCaseThatIsOverIsNeverStranded() throws Exception {
    Cases cases = fourClaims(new InMemoryCaseStore());
    // Drafting gets a new id: the claim still drafting is stranded, the discarded one is not.
    Definition redrafted = read(claimPeck().replace("phase Drafting\n", "phase Drafting [WRITING]\n"));
    assertEquals(List.of("the Case drafting is in Drafting, which the new version removes"),
        cases.checkChange(redrafted));
  }
}
