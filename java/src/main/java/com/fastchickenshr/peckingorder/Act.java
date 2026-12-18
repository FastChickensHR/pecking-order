package com.fastchickenshr.peckingorder;

import java.time.LocalDate;

/**
 * Something a program asks to add to a Case. {@link Runner#take} answers with the happening to
 * record, or a refusal in words. Steps, lanes, parties, items, dates and endings may be given by
 * their name or their id; lanes and parties by their short name too.
 */
public sealed interface Act {
  /** Someone in {@code lane} takes a step. */
  static Act take(String step, String lane, String by) {
    return new Take(step, lane, by);
  }

  /** Someone in {@code lane} refuses a step that {@code can refuse}, for {@code reason}. */
  static Act refuse(String step, String lane, String by, String reason) {
    return new Refuse(step, lane, by, reason);
  }

  /** A party answered, about the step {@code about}, or about nothing in particular ({@code null}). */
  static Act hearFrom(String party, String about) {
    return new HearFrom(party, about);
  }

  /** A checklist item is done. */
  static Act checkOff(String item) {
    return new CheckOff(item);
  }

  /** The day for a phase that starts on a date is known. */
  static Act setDate(String date, LocalDate day) {
    return new SetDate(date, day);
  }

  /** An ending nobody chose has happened. */
  static Act end(String ending) {
    return new End(ending);
  }

  record Take(String step, String lane, String by) implements Act {}

  record Refuse(String step, String lane, String by, String reason) implements Act {}

  record HearFrom(String party, String about) implements Act {}

  record CheckOff(String item) implements Act {}

  record SetDate(String date, LocalDate day) implements Act {}

  record End(String ending) implements Act {}
}
