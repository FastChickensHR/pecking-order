package com.fastchickenshr.peckingorder;

import java.util.List;

/**
 * Where a program keeps its Cases' records, for {@link Cases}. A program that already keeps what
 * happened in its own tables can skip this and {@link Cases}, and call {@link Runner} with a
 * record it builds itself.
 */
public interface CaseStore {
  /** The Case's record, oldest first; empty when there is no such Case. */
  List<Happening> history(String caseId);

  /**
   * Adds {@code happenings} to the end of the Case's record, all or none, but only if the record is
   * still {@code expectedLength} long: that is, only if nobody else added to it since it was read.
   *
   * @throws Changed if somebody did
   */
  void append(String caseId, List<Happening> happenings, int expectedLength);

  /** Every Case kept, open or over. */
  List<String> cases();

  /** Somebody else added to a Case's record since it was read. */
  final class Changed extends RuntimeException {
    public Changed(String caseId, int expected, int actual) {
      super("the Case " + caseId + " has " + actual + " happenings, not " + expected
          + ": somebody else added to it");
    }
  }
}
