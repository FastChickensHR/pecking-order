package com.fastchickenshr.peckingorder;

import com.fastchickenshr.peckingorder.CaseNow.Due;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs Cases kept in a {@link CaseStore}, with the time from a {@link Clock}: a convenience
 * around {@link Runner} for programs that just want it to work.
 *
 * <p>Each act is decided on the record as it is read, and added only if nobody added to the record
 * meanwhile. If somebody did, it is decided again on the fresh record. So when two people approve
 * at once, one approval is recorded and the other is refused in words, never both.
 */
public final class Cases {
  private static final int TRIES = 10;

  private final Runner runner;
  private final CaseStore store;
  private final Clock clock;

  public Cases(Runner runner, CaseStore store, Clock clock) {
    this.runner = runner;
    this.store = store;
    this.clock = clock;
  }

  /** Starts a Case, its days counted in {@code zone}. */
  public Outcome start(String caseId, ZoneId zone) {
    Happening started = runner.start(caseId, zone, clock.instant());
    try {
      store.append(caseId, List.of(started), 0);
      return new Outcome.Recorded(started);
    } catch (CaseStore.Changed e) {
      return new Outcome.Refused("there is already a Case " + quoted(caseId));
    }
  }

  /** Where the Case stands now. */
  public CaseNow now(String caseId) {
    return runner.now(existing(caseId), clock.instant());
  }

  /** Someone in {@code lane} takes a step. */
  public Outcome take(String caseId, String step, String lane, String by) {
    return act(caseId, Act.take(step, lane, by));
  }

  /** Someone in {@code lane} refuses a step, for {@code reason}. */
  public Outcome refuse(String caseId, String step, String lane, String by, String reason) {
    return act(caseId, Act.refuse(step, lane, by, reason));
  }

  /** A party answered, about the step {@code about}, or {@code null}. */
  public Outcome heardFrom(String caseId, String party, String about) {
    return act(caseId, Act.hearFrom(party, about));
  }

  /** A checklist item is done. */
  public Outcome checkOff(String caseId, String item) {
    return act(caseId, Act.checkOff(item));
  }

  /** The day for a phase that starts on a date is known. */
  public Outcome setDate(String caseId, String date, LocalDate day) {
    return act(caseId, Act.setDate(date, day));
  }

  /** An ending nobody chose has happened. */
  public Outcome end(String caseId, String ending) {
    return act(caseId, Act.end(ending));
  }

  /** Decides {@code act} on the Case's record and, if allowed, adds it. */
  public Outcome act(String caseId, Act act) {
    for (int i = 0; i < TRIES; i++) {
      List<Happening> history = store.history(caseId);
      if (history.isEmpty()) return new Outcome.Refused("there is no Case " + quoted(caseId));
      Outcome o = runner.take(history, clock.instant(), act);
      if (!(o instanceof Outcome.Recorded r)) return o;
      try {
        store.append(caseId, List.of(r.happening()), history.size());
        return o;
      } catch (CaseStore.Changed changed) {
        // Somebody else added first: decide again on what they added.
      }
    }
    throw new IllegalStateException("the Case " + caseId + " kept changing; tried " + TRIES + " times");
  }

  /** Every Case not yet over. */
  public List<String> open() {
    Instant at = clock.instant();
    return store.cases().stream()
        .filter(id -> !runner.now(store.history(id), at).over())
        .toList();
  }

  /**
   * Why {@code newer} can't take the place of the process these Cases run, as {@link
   * Runner#checkChange} says, for every open Case. None means it can: run the Cases with a new
   * {@code Cases} for the newer version, and each carries on where it is.
   */
  public List<String> checkChange(Definition newer) {
    Instant at = clock.instant();
    Map<String, List<Happening>> open = new LinkedHashMap<>();
    for (String id : open()) open.put(id, store.history(id));
    return runner.checkChange(newer, open, at);
  }

  /** The reminders due now, in every open Case. */
  public List<Due> due() {
    Instant at = clock.instant();
    List<Due> due = new ArrayList<>();
    for (String id : store.cases()) due.addAll(runner.due(store.history(id), at));
    return due;
  }

  /**
   * Records that a due reminder was sent. If, meanwhile, it was recorded by someone else or is no
   * longer due, nothing is added, and the answer says so.
   */
  public boolean reminded(Due due) {
    for (int i = 0; i < TRIES; i++) {
      List<Happening> history = store.history(due.caseId());
      Instant at = clock.instant();
      if (!runner.due(history, at).contains(due)) return false;
      try {
        store.append(due.caseId(), runner.reminded(due, at), history.size());
        return true;
      } catch (CaseStore.Changed changed) {
        // Decide again on the fresh record.
      }
    }
    throw new IllegalStateException(
        "the Case " + due.caseId() + " kept changing; tried " + TRIES + " times");
  }

  private List<Happening> existing(String caseId) {
    List<Happening> history = store.history(caseId);
    if (history.isEmpty()) throw new IllegalArgumentException("there is no Case " + quoted(caseId));
    return history;
  }

  private static String quoted(String s) {
    return "\"" + s + "\"";
  }
}
