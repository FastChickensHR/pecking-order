package com.fastchickenshr.peckingorder;

import com.fastchickenshr.peckingorder.Definition.Lane;
import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Party;
import com.fastchickenshr.peckingorder.Definition.Phase;
import com.fastchickenshr.peckingorder.Definition.Reminder;
import com.fastchickenshr.peckingorder.Definition.Step;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds every reason a process cannot be drawn honestly, in Peck's own words. A process with
 * none of these mistakes can be drawn; one with any is refused rather than drawn as something
 * it is not.
 */
final class Checker {
  private Checker() {}

  static List<Problem> check(Definition d) {
    List<Problem> problems = new ArrayList<>();
    new Checking(d, problems).run();
    return problems;
  }

  private record Checking(Definition d, List<Problem> problems) {
    void problem(int line, String message) {
      problems.add(new Problem(line, message));
    }

    static boolean blank(String s) {
      return s == null || s.isBlank();
    }

    String lanesAre() {
      List<String> names = d.lanes().stream()
          .map(l -> l.shortName() != null ? l.shortName() : l.id()).toList();
      return names.isEmpty() ? "there are no lanes" : "the lanes are " + String.join(", ", names);
    }

    String partiesAre() {
      List<String> names = d.parties().stream()
          .map(p -> p.shortName() != null ? p.shortName() : p.id()).toList();
      return names.isEmpty() ? "there are no parties" : "the parties are " + String.join(", ", names);
    }

    void run() {
      if (blank(d.id())) problem(0, "the process needs an id");
      if (blank(d.name())) problem(0, "the process needs a name");
      if (d.lanes().isEmpty()) problem(0, "a process needs at least one lane: someone whose turn it can be");
      if (d.phases().isEmpty()) problem(0, "a process needs at least one phase");

      Set<String> laneIds = new HashSet<>();
      for (Lane l : d.lanes()) {
        if (blank(l.id()) || blank(l.name())) problem(l.line(), "every lane needs a name");
        else if (!laneIds.add(l.id())) problem(l.line(), "two lanes share the id \"" + l.id() + "\"");
      }
      Set<String> partyIds = new HashSet<>();
      for (Party p : d.parties()) {
        if (blank(p.id()) || blank(p.name())) problem(p.line(), "every party needs a name");
        else if (!partyIds.add(p.id())) problem(p.line(), "two parties share the id \"" + p.id() + "\"");
      }

      Set<String> phaseIds = new HashSet<>();
      Set<String> endingIds = new HashSet<>();
      List<Phase> phases = d.phases();
      for (int i = 0; i < phases.size(); i++) {
        Phase p = phases.get(i);
        boolean first = i == 0;
        boolean last = i == phases.size() - 1;
        String called = "phase \"" + p.name() + "\"";
        if (blank(p.id()) || blank(p.name())) {
          problem(p.line(), "every phase needs a name");
        } else if (!phaseIds.add(p.id())) {
          problem(p.line(), "two phases share the id \"" + p.id() + "\"");
        }
        if (blank(p.means())) {
          problem(p.line(), called + " needs a \"means\" line: what is true while the process is in it");
        }

        for (Step w : p.also()) step(w, laneIds, partyIds, false);
        for (Step w : p.stopWhen()) {
          step(w, laneIds, partyIds, false);
          if (last) {
            problem(w.line(), "\"stop when\" on the last phase — the process already ends there");
          }
        }
        for (Named e : p.canEndWith()) {
          if (blank(e.id()) || blank(e.name())) problem(e.line(), "every \"can end with\" needs a name");
          else if (!endingIds.add(e.id())) problem(e.line(), "two endings share the id \"" + e.id() + "\"");
          if (last) problem(e.line(), "\"can end with\" on the last phase — the process already ends there");
        }

        Step starts = p.startsWhen();
        Named date = p.startsOn();
        if (first) {
          if (starts != null || date != null) {
            int at = starts != null ? starts.line() : date.line();
            problem(at, called + " is the first, where the process begins, so nothing starts it; take out its \"starts\" line");
          }
          continue;
        }
        if (starts != null && date != null) {
          problem(p.line(), called + " has two \"starts\" lines; a phase starts one way");
        }
        if (date != null && (blank(date.id()) || blank(date.name()))) {
          problem(date.line(), "\"starts on\" in " + called + " needs a name");
        }
        if (starts == null && date == null) {
          problem(p.line(), called + " has no \"starts\" line; every phase but the first needs one");
        }
        if (starts != null) {
          step(starts, laneIds, partyIds, true);
          if (starts.refusal() != null && i < 2) {
            problem(starts.line(), "\"can refuse\" on the step into the second phase — there is no phase before the first to go back to");
          }
        }
      }

      Set<String> reminderIds = new HashSet<>();
      for (Reminder r : d.reminders()) {
        if (blank(r.id()) || blank(r.name())) problem(r.line(), "every reminder needs a name");
        else if (!reminderIds.add(r.id())) problem(r.line(), "two reminders share the id \"" + r.id() + "\"");
        if (!laneIds.contains(r.lane())) {
          problem(r.line(), "the reminder \"" + r.name() + "\" goes to a lane, \"" + r.lane() + "\", that is not in the process; " + lanesAre());
        }
        if (!phaseIds.contains(r.phase())) {
          problem(r.line(), "the reminder \"" + r.name() + "\" counts from a phase, \"" + r.phase() + "\", that is not in the process");
        } else if (r.beforeItStarts() && phases.getFirst().id().equals(r.phase())) {
          problem(r.line(), "\"before it starts\" on the first phase — nothing comes before the first");
        }
        if (r.times() < 1) problem(r.line(), "a reminder is sent at least once");
        if (r.waits() != null) waits(r);
      }
    }

    /** One wait for each time it is sent, each further from the day it counts from than the last. */
    void waits(Reminder r) {
      List<Integer> days = r.waits().days();
      String called = "the reminder \"" + r.name() + "\"";
      if (days.size() != r.times()) {
        problem(r.line(), called + " is sent " + r.times() + (r.times() == 1 ? " time" : " times") + ", so it waits "
            + r.times() + (r.times() == 1 ? " time" : " times") + ", not " + days.size());
        return;
      }
      for (int i = 1; i < days.size(); i++) {
        boolean inOrder = r.beforeItStarts() ? days.get(i) < days.get(i - 1) : days.get(i) > days.get(i - 1);
        if (!inOrder) {
          problem(r.line(), r.beforeItStarts()
              ? called + " counts back, so each wait is shorter than the last, as in \"wait: 10, 5 and 2 days\""
              : called + " waits longer each time, as in \"wait: 2, 5 and 10 days\"");
          return;
        }
      }
      if (days.stream().anyMatch(d -> d < 0)) problem(r.line(), called + " cannot wait less than no days");
    }

    void step(Step w, Set<String> laneIds, Set<String> partyIds, boolean startsPhase) {
      String called = "\"" + w.name() + "\"";
      if (blank(w.id()) || blank(w.name())) problem(w.line(), "every step needs a name");
      if (w.lane() != null && !laneIds.contains(w.lane())) {
        problem(w.line(), called + " — there is no lane \"" + w.lane() + "\"; " + lanesAre());
      } else if (w.lane() == null) {
        problem(w.line(), called + " needs the lane that does it");
      }
      if (w.kind() == Step.Kind.DO) {
        if (w.party() != null) problem(w.line(), called + " is something done, not sent or heard, so it names no party");
      } else if (w.kind() != null) {
        if (w.party() == null) {
          problem(w.line(), called + " sends to or hears from a party, so it needs one; " + partiesAre());
        } else if (!partyIds.contains(w.party())) {
          problem(w.line(), called + " — there is no party \"" + w.party() + "\"; " + partiesAre());
        }
      }
      for (Named f : w.first()) {
        if (blank(f.id()) || blank(f.name())) problem(f.line(), "every \"first\" under " + called + " needs a name");
      }
      if (w.refusal() != null && w.refusal().isBlank()) {
        problem(w.line(), "\"can refuse\" under " + called + " needs a name");
      }
      if (!startsPhase) {
        if (w.refusal() != null) {
          problem(w.line(), called + " leaves the process where it is, so there is nothing for anyone to refuse back a phase");
        }
        if (w.canRepeat()) {
          problem(w.line(), called + " leaves the process where it is, so it can already be done again");
        }
      }
    }
  }
}
