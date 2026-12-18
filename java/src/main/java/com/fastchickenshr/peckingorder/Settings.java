package com.fastchickenshr.peckingorder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * What the program running a process decides, each with a default: how long reminders wait, which
 * days are working days, and whether checklist items are kept in the record or by the program.
 */
public record Settings(Waits waits, WorkingDays workingDays, Checklist checklist) {
  public Settings {
    Objects.requireNonNull(waits, "waits");
    Objects.requireNonNull(workingDays, "workingDays");
  }

  /** How long a reminder waits in a Case; {@code null} when there is no answer. */
  @FunctionalInterface
  public interface Waits {
    Definition.Wait waits(String caseId, Definition.Reminder reminder);
  }

  /** Whether a day is a working day where the Case is. */
  @FunctionalInterface
  public interface WorkingDays {
    boolean isWorkingDay(LocalDate day, ZoneId zone);
  }

  /** Whether a checklist item is done in a Case, when the program keeps the checklist itself. */
  @FunctionalInterface
  public interface Checklist {
    boolean done(String caseId, Definition.Named item);
  }

  /** The waits the process itself says, in its {@code wait} lines. */
  public static final Waits FROM_THE_PROCESS = (caseId, reminder) -> reminder.waits();

  /** Monday to Friday, everywhere. */
  public static final WorkingDays MONDAY_TO_FRIDAY =
      (day, zone) -> day.getDayOfWeek() != DayOfWeek.SATURDAY
          && day.getDayOfWeek() != DayOfWeek.SUNDAY;

  /**
   * The waits from the process, Monday to Friday, and checklist items kept in the record as
   * {@link Happening.Done}.
   */
  public static Settings defaults() {
    return new Settings(FROM_THE_PROCESS, MONDAY_TO_FRIDAY, null);
  }

  public Settings withWaits(Waits waits) {
    return new Settings(waits, workingDays, checklist);
  }

  public Settings withWorkingDays(WorkingDays workingDays) {
    return new Settings(waits, workingDays, checklist);
  }

  /** The program keeps the checklist; {@link Act#checkOff} is then refused. */
  public Settings withChecklist(Checklist checklist) {
    return new Settings(waits, workingDays, checklist);
  }
}
