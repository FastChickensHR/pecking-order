package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fastchickenshr.peckingorder.CaseNow.Due;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Cases kept in a store, with the time from a clock; never two answers to one question. */
class CasesTest {
  static final ZoneId ZONE = ZoneId.of("Europe/Lisbon");

  /** A clock a test moves by hand. */
  static final class TestClock extends Clock {
    Instant now = RunnerTest.on(RunnerTest.MONDAY, 9);

    @Override
    public ZoneId getZone() {
      return ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }

    void days(int n) {
      now = now.plus(Duration.ofDays(n));
    }
  }

  static Runner claims() throws Exception {
    return Runner.of(Peck.read(Path.of("..", "examples", "approving-an-expense-claim.peck")));
  }

  static void submit(Cases cases, String id) {
    assertRecorded(cases.start(id, ZONE));
    assertRecorded(cases.checkOff(id, "Attach the receipts"));
    assertRecorded(cases.checkOff(id, "Say what it was for"));
    assertRecorded(cases.take(id, "Submit the claim", "claimant", "kim"));
  }

  static void assertRecorded(Outcome o) {
    assertInstanceOf(Outcome.Recorded.class, o, o::toString);
  }

  @Test
  void aCaseStartsOnce() throws Exception {
    Cases cases = new Cases(claims(), new InMemoryCaseStore(), new TestClock());
    assertRecorded(cases.start("claim-1", ZONE));
    assertEquals(new Outcome.Refused("there is already a Case \"claim-1\""),
        cases.start("claim-1", ZONE));
    assertEquals(new Outcome.Refused("there is no Case \"claim-2\""),
        cases.checkOff("claim-2", "Attach the receipts"));
  }

  @Test
  void aRefusalIsNotRecorded() throws Exception {
    InMemoryCaseStore store = new InMemoryCaseStore();
    Cases cases = new Cases(claims(), store, new TestClock());
    cases.start("claim-1", ZONE);
    Outcome o = cases.take("claim-1", "Pay the claim", "finance", "lou");
    assertInstanceOf(Outcome.Refused.class, o);
    assertEquals(1, store.history("claim-1").size());
  }

  /**
   * Two approvers press Approve at the same moment. Both decide on the same record, so both are
   * allowed; only one can be added, and the other, decided again on the fresh record, is refused.
   */
  @Test
  void twoPeopleApprovingAtOnceAreNotBothRecorded() throws Exception {
    CyclicBarrier bothHaveRead = new CyclicBarrier(2);
    AtomicInteger reads = new AtomicInteger();
    InMemoryCaseStore memory = new InMemoryCaseStore();
    CaseStore store = new CaseStore() {
      @Override
      public List<Happening> history(String caseId) {
        List<Happening> h = memory.history(caseId);
        // The first two reads, one by each approver, wait for each other.
        if (reads.incrementAndGet() <= 2) {
          try {
            bothHaveRead.await();
          } catch (Exception e) {
            throw new IllegalStateException(e);
          }
        }
        return h;
      }

      @Override
      public void append(String caseId, List<Happening> happenings, int expectedLength) {
        memory.append(caseId, happenings, expectedLength);
      }

      @Override
      public List<String> cases() {
        return memory.cases();
      }
    };
    Runner runner = claims();
    submit(new Cases(runner, memory, new TestClock()), "claim-1");
    Cases cases = new Cases(runner, store, new TestClock());

    ExecutorService two = Executors.newFixedThreadPool(2);
    try {
      Future<Outcome> ash = two.submit(() -> cases.take("claim-1", "Approve the claim", "approver", "ash"));
      Future<Outcome> bo = two.submit(() -> cases.take("claim-1", "Approve the claim", "approver", "bo"));
      List<Outcome> answers = List.of(ash.get(), bo.get());

      assertEquals(1, answers.stream().filter(Outcome.Recorded.class::isInstance).count());
      assertEquals(List.of(new Outcome.Refused(
              "\"Approve the claim\" has been taken: the Case is in Approved")),
          answers.stream().filter(Outcome.Refused.class::isInstance).toList());
      assertEquals(1, memory.history("claim-1").stream()
          .filter(h -> h instanceof Happening.Took t && t.step().equals("APPROVE_THE_CLAIM"))
          .count());
    } finally {
      two.shutdownNow();
    }
  }

  @Test
  void approvingAndSendingBackAtOnceRecordsOnlyOne() throws Exception {
    InMemoryCaseStore memory = new InMemoryCaseStore();
    Runner runner = claims();
    Cases cases = new Cases(runner, memory, new TestClock());
    submit(cases, "claim-1");
    // Both read the same record...
    List<Happening> seen = memory.history("claim-1");
    Instant at = RunnerTest.on(RunnerTest.MONDAY, 9);
    Outcome approve = runner.take(seen, at, Act.take("Approve the claim", "approver", "ash"));
    Outcome sendBack = runner.take(seen, at, Act.refuse("Send it back", "approver", "bo", "Too much"));
    // ...the first to add wins, and the second finds the record changed.
    memory.append("claim-1", List.of(((Outcome.Recorded) approve).happening()), seen.size());
    assertTrue(assertThrowsChanged(() -> memory.append("claim-1",
        List.of(((Outcome.Recorded) sendBack).happening()), seen.size())));
    assertEquals("Approved", cases.now("claim-1").phase().name());
  }

  static boolean assertThrowsChanged(Runnable r) {
    try {
      r.run();
      return false;
    } catch (CaseStore.Changed e) {
      return true;
    }
  }

  @Test
  void dueRemindersAcrossEveryCaseAreSentOnce() throws Exception {
    TestClock clock = new TestClock();
    Cases cases = new Cases(claims(), new InMemoryCaseStore(), clock);
    submit(cases, "claim-1");
    submit(cases, "claim-2");
    assertRecorded(cases.start("claim-3", ZONE));
    assertRecorded(cases.take("claim-3", "Discard the claim", "claimant", "kim"));
    assertEquals(List.of("claim-1", "claim-2"), cases.open());

    clock.days(2);
    List<Due> due = cases.due();
    assertEquals(List.of("claim-1", "claim-2"), due.stream().map(Due::caseId).toList());
    assertTrue(cases.reminded(due.get(0)));
    // Recorded once: a second look, or a second sender, finds it no longer due.
    assertFalse(cases.reminded(due.get(0)));
    assertEquals(List.of("claim-2"), cases.due().stream().map(Due::caseId).toList());
  }
}
