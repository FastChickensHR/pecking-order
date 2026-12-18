package com.fastchickenshr.peckingorder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * One thing that happened in a Case. A Case is nothing but its happenings, oldest first: where it
 * stands, whose turn it is and which reminders are due are all worked out from them. Happenings
 * name the parts of the process by id, so renaming a phase or a step never disturbs a Case.
 *
 * <p>The program keeps the happenings, in its own storage; {@link Runner} only reads them, and
 * says which one to add next.
 */
public sealed interface Happening {
  /** When it happened. */
  Instant at();

  /**
   * The Case began, in the first phase. {@code zone} is where its days are counted, and
   * {@code version} is the version of the process it started under ({@link Runner#version}).
   */
  record Started(String caseId, ZoneId zone, String version, Instant at) implements Happening {}

  /** Someone in {@code lane} took the step {@code step}. A step sent to a party is taken once it has reached them. */
  record Took(String step, String lane, String by, Instant at) implements Happening {}

  /** Someone in {@code lane} refused the step {@code step}, for {@code reason}; the Case goes back a phase. */
  record Refused(String step, String lane, String by, String reason, Instant at)
      implements Happening {}

  /** A party answered; {@code about} is the step the answer is about, or {@code null}. */
  record HeardFrom(String party, String about, Instant at) implements Happening {}

  /** A checklist item, one of a step's {@code first} lines, was done. */
  record Done(String item, Instant at) implements Happening {}

  /** The day for a phase that {@code starts on} a date became known, or changed. */
  record DateSet(String date, LocalDate day, Instant at) implements Happening {}

  /** The Case ended with {@code ending}, one of its phase's {@code can end with} lines. */
  record Ended(String ending, Instant at) implements Happening {}

  /**
   * The reminder {@code reminder} was sent for the {@code time}th time, or, not {@code sent}, was
   * passed over because a later time came due with it.
   */
  record Reminded(String reminder, int time, boolean sent, Instant at) implements Happening {}
}
