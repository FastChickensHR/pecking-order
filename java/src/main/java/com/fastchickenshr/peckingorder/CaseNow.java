package com.fastchickenshr.peckingorder;

import com.fastchickenshr.peckingorder.Definition.Lane;
import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Phase;
import com.fastchickenshr.peckingorder.Definition.Reminder;
import com.fastchickenshr.peckingorder.Definition.Step;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Where a Case stands at one moment, worked out from its happenings.
 *
 * @param phase the phase it is in: the furthest its record reaches, a refusal stepping back one
 * @param since the day it entered that phase, where its days are counted
 * @param whoseTurn the lane the next step belongs to; empty when the next phase starts on a date,
 *     or the Case is over
 * @param canTake the steps that can be taken now: the step into the next phase once its checklist
 *     is done, the current phase's step again if it can repeat, and its {@code also} and
 *     {@code stop when} steps
 * @param canRefuse the steps that can be refused now
 * @param checklistLeft what is still to do before the step into the next phase, in order
 * @param due the reminders to send now
 * @param over whether the Case has ended: by reaching the last phase, by a {@code stop when}
 *     step, or by an ending nobody chose
 * @param endedWith the id of the step or ending it ended with; empty while it runs, and when it
 *     reached the last phase
 */
public record CaseNow(
    Phase phase, LocalDate since, Optional<Lane> whoseTurn, List<Step> canTake,
    List<Step> canRefuse, List<Named> checklistLeft, List<Due> due, boolean over,
    Optional<String> endedWith) {
  public CaseNow {
    canTake = List.copyOf(canTake);
    canRefuse = List.copyOf(canRefuse);
    checklistLeft = List.copyOf(checklistLeft);
    due = List.copyOf(due);
  }

  /**
   * A reminder to send now, for the {@code time}th time. Earlier times that came due with it are
   * {@code passedOver}: they are recorded, but not sent.
   */
  public record Due(String caseId, Reminder reminder, int time, List<Integer> passedOver) {
    public Due {
      passedOver = List.copyOf(passedOver);
    }
  }
}
