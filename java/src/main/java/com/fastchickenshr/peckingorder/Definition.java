package com.fastchickenshr.peckingorder;

import java.util.List;

/**
 * A process, as Peck writes it: who takes part, the phases in the order the process moves
 * through them, and the reminders. There are no arrows: the process goes from each phase to
 * the next, so every arrow in a picture is worked out from the order.
 *
 * <p>Every part may carry the line it was read from ({@code 0} when there is none), so that a
 * mistake can be pointed to. Lines take no part in what a definition says.
 */
public record Definition(
    String id, String name, Source source, List<Lane> lanes, List<Party> parties,
    List<Phase> phases, List<Reminder> reminders) {

  public Definition {
    lanes = List.copyOf(lanes);
    parties = List.copyOf(parties);
    phases = List.copyOf(phases);
    reminders = List.copyOf(reminders);
  }

  /** Where the process was written down from, or the address a running system publishes it at. */
  public record Source(Kind kind, String from, String asOf, String publishedAt) {
    public enum Kind {
      /** Written down by a person; {@code from} and {@code asOf} say where from and when. */
      WRITTEN_BY_HAND,
      /** Published by the system that runs the process, at {@code publishedAt}. */
      PUBLISHED
    }
  }

  /** Someone whose turn it can be: a person, or a group of people in the same position. */
  public record Lane(String id, String shortName, String name, int line) {}

  /** Someone the process sends to and hears back from, who never takes a turn of their own. */
  public record Party(String id, String shortName, String name, int line) {}

  /** Something with a name and an id: a checklist item, a date, an ending nobody chose. */
  public record Named(String id, String name, int line) {}

  /**
   * A stretch of the process. Every phase but the first is started either by a step
   * ({@code startsWhen}) or by a date arriving ({@code startsOn}).
   */
  public record Phase(
      String id, String name, String means, Step startsWhen, Named startsOn,
      List<Step> also, List<Step> stopWhen, List<Named> canEndWith, int line) {
    public Phase {
      also = List.copyOf(also);
      stopWhen = List.copyOf(stopWhen);
      canEndWith = List.copyOf(canEndWith);
    }
  }

  /** Something a lane does, sends to a party, or hears from a party. */
  public record Step(
      String id, String name, Kind kind, String lane, String party, List<Named> first,
      boolean canRepeat, String refusal, int line) {
    public Step {
      first = List.copyOf(first);
    }

    public enum Kind {
      /** The lane does something. */
      DO,
      /** The lane sends something to a party. */
      SEND_TO,
      /** The lane hears from a party. */
      HEAR_FROM
    }
  }

  /**
   * A reminder to a lane when nothing has happened for a while, counted from the day a phase
   * starts or, {@code beforeItStarts}, back to it; sent {@code times} times. {@code waits} says how
   * long each wait is, or is {@code null} when the process leaves that to whatever runs it.
   */
  public record Reminder(
      String id, String name, String lane, String phase, boolean beforeItStarts, int times,
      Wait waits, int line) {}

  /**
   * How long a reminder waits before each time it is sent, in the order they are sent: days
   * from the day its phase starts, or, for a reminder before it starts, days before that day.
   * {@code workingDays} counts only working days; otherwise every day counts.
   */
  public record Wait(List<Integer> days, boolean workingDays) {
    public Wait {
      days = List.copyOf(days);
    }
  }
}
