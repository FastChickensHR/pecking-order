package com.fastchickenshr.peckingorder;

import com.fastchickenshr.peckingorder.CaseNow.Due;
import com.fastchickenshr.peckingorder.Definition.Lane;
import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Party;
import com.fastchickenshr.peckingorder.Definition.Phase;
import com.fastchickenshr.peckingorder.Definition.Reminder;
import com.fastchickenshr.peckingorder.Definition.Step;
import com.fastchickenshr.peckingorder.Definition.Wait;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Runs a process: from a Case's happenings and the time, says where the Case stands, which
 * reminders are due, and whether an act may be recorded.
 *
 * <p>It keeps nothing and reads no clock. The program keeps each Case's happenings, gives the time
 * on every call, sends the reminders, and adds what it is told to record. So the same happenings
 * and the same time always give the same answer, and a test can run a Case through a year at
 * once.
 *
 * <p>The rules it follows:
 *
 * <ul>
 *   <li>The phase is the furthest the record reaches, with a refusal stepping back one. Nothing is
 *       ever written backwards.
 *   <li>A step can be taken only when it starts the next phase (or repeats where it may, or is
 *       {@code also} or {@code stop when} work of the phase the Case is in), only by its lane, and
 *       only once its checklist is done. Otherwise the answer says why.
 *   <li>A phase's days are counted from the day the Case enters it, again after a refusal sends it
 *       back, and not again when a step is repeated.
 *   <li>A reminder is quiet while it is another lane's turn, is sent at most once a day, and each
 *       of its times once. When several times have come due together, only the last is sent, and
 *       the earlier ones are recorded as passed over.
 *   <li>A party's answer moves the Case only where the process says it does ({@code starts when
 *       ... hear from ...}).
 *   <li>A phase that starts on a date is entered when that day arrives, in the Case's time zone.
 *       A reminder {@code before it starts} counts back to that day.
 * </ul>
 */
public final class Runner {
  private final Definition process;
  private final Settings settings;
  private final List<Phase> phases;
  private final String version;

  private Runner(Definition process, Settings settings) {
    this.process = process;
    this.settings = settings;
    this.phases = process.phases();
    this.version = versionOf(process);
  }

  /** Runs {@code process} with the default settings. */
  public static Runner of(Definition process) {
    return of(process, Settings.defaults());
  }

  /**
   * Runs {@code process} with {@code settings}. Refused when the process leaves a reminder's waits
   * to the program and the program gives none.
   */
  public static Runner of(Definition process, Settings settings) {
    if (settings.waits() == Settings.FROM_THE_PROCESS) {
      List<String> silent = process.reminders().stream()
          .filter(r -> r.waits() == null)
          .map(r -> quoted(r.name()))
          .toList();
      if (!silent.isEmpty()) {
        throw new IllegalArgumentException(process.name() + " does not say how long "
            + and(silent) + (silent.size() == 1 ? " waits" : " wait")
            + ", so whatever runs it must say, with Settings.withWaits");
      }
    }
    return new Runner(process, settings);
  }

  public Definition process() {
    return process;
  }

  /**
   * The version of the process: twelve letters and digits worked out from everything it says, so
   * any change to it, and only a change, gives a new version.
   */
  public String version() {
    return version;
  }

  /** The first happening of a new Case, in the first phase, under this version of the process. */
  public Happening.Started start(String caseId, ZoneId zone, Instant at) {
    return new Happening.Started(caseId, zone, version, at);
  }

  /** The version of the process the Case started under. */
  public static String startedUnder(List<Happening> history) {
    if (history.isEmpty() || !(history.getFirst() instanceof Happening.Started started)) {
      throw new IllegalArgumentException("a Case's record begins with the happening that started it");
    }
    return started.version();
  }

  /**
   * Why {@code newer} can't take this process's place while {@code openCases} are running: each
   * Case that is in a phase the newer version removes, or that the newer version would put in a
   * different phase from the one it is in. None means every open Case carries on, phase by phase.
   *
   * <p>Phases are matched by id, so renaming a phase, or rewording anything, never stands in the
   * way; give a renamed phase its old id in square brackets to keep it the same phase.
   */
  public List<String> checkChange(Definition newer, Map<String, List<Happening>> openCases,
      Instant at) {
    Runner next = new Runner(newer, settings);
    List<String> problems = new ArrayList<>();
    for (Map.Entry<String, List<Happening>> c : openCases.entrySet()) {
      State before = replay(c.getValue(), at);
      if (before.over) continue;
      Phase in = phases.get(before.phase);
      boolean kept = newer.phases().stream().anyMatch(p -> p.id().equals(in.id()));
      if (!kept) {
        problems.add("the Case " + c.getKey() + " is in " + in.name()
            + ", which the new version removes");
        continue;
      }
      State after = next.replay(c.getValue(), at);
      Phase there = newer.phases().get(after.phase);
      if (!there.id().equals(in.id()) || after.over) {
        problems.add("the Case " + c.getKey() + " is in " + in.name()
            + ", and the new version would put it in " + there.name()
            + (after.over ? ", over" : ""));
      }
    }
    return problems;
  }

  private static String versionOf(Definition process) {
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256")
          .digest(JsonForm.write(process).getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder();
      for (int i = 0; i < 6; i++) hex.append(String.format("%02x", hash[i]));
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Where the Case stands at {@code at}. */
  public CaseNow now(List<Happening> history, Instant at) {
    State s = replay(history, at);
    Phase current = phases.get(s.phase);
    Phase next = s.over ? null : s.next();
    Step into = next == null ? null : next.startsWhen();

    Optional<Lane> whoseTurn = into == null ? Optional.empty() : Optional.of(lane(into.lane()));
    List<Named> left = into == null ? List.of() : left(s, into);

    List<Step> canTake = new ArrayList<>();
    List<Step> canRefuse = new ArrayList<>();
    if (!s.over) {
      if (into != null && into.kind() != Step.Kind.HEAR_FROM && left.isEmpty()) canTake.add(into);
      if (current.startsWhen() != null && current.startsWhen().canRepeat()
          && current.startsWhen().kind() != Step.Kind.HEAR_FROM) {
        canTake.add(current.startsWhen());
      }
      for (Step st : current.also()) if (st.kind() != Step.Kind.HEAR_FROM) canTake.add(st);
      for (Step st : current.stopWhen()) if (st.kind() != Step.Kind.HEAR_FROM) canTake.add(st);
      if (into != null && into.refusal() != null) canRefuse.add(into);
    }
    return new CaseNow(current, s.day(s.enteredAt), whoseTurn, canTake, canRefuse, left,
        due(s, at, whoseTurn), s.over, Optional.ofNullable(s.endedWith));
  }

  /** The reminders to send at {@code at}. */
  public List<Due> due(List<Happening> history, Instant at) {
    return now(history, at).due();
  }

  /**
   * What to record once a due reminder has been sent: first each time it passed over, then the
   * time it sent.
   */
  public List<Happening> reminded(Due due, Instant at) {
    List<Happening> out = new ArrayList<>();
    for (int time : due.passedOver()) {
      out.add(new Happening.Reminded(due.reminder().id(), time, false, at));
    }
    out.add(new Happening.Reminded(due.reminder().id(), due.time(), true, at));
    return out;
  }

  /** Whether {@code act} may be recorded at {@code at}: the happening to add, or why not. */
  public Outcome take(List<Happening> history, Instant at, Act act) {
    if (history.isEmpty()) return refused("the Case has not started");
    State s = replay(history, at);
    if (s.over) return refused(overWords(s));
    return switch (act) {
      case Act.Take t -> take(s, t, at);
      case Act.Refuse r -> refuse(s, r, at);
      case Act.HearFrom h -> hearFrom(h, at);
      case Act.CheckOff c -> checkOff(s, c, at);
      case Act.SetDate d -> setDate(s, d, at);
      case Act.End e -> end(s, e, at);
    };
  }

  // ---- acts ----

  private Outcome take(State s, Act.Take t, Instant at) {
    Lane lane = findLane(t.lane());
    if (lane == null) return refused(noLane(t.lane()));
    Phase current = phases.get(s.phase);
    Phase next = s.next();
    Step into = next == null ? null : next.startsWhen();

    List<Step> now = new ArrayList<>();
    if (into != null) now.add(into);
    if (current.startsWhen() != null && current.startsWhen().canRepeat()) {
      now.add(current.startsWhen());
    }
    now.addAll(current.also());
    now.addAll(current.stopWhen());
    Step step = now.stream().filter(st -> matches(t.step(), st.id(), st.name())).findFirst()
        .orElse(null);
    if (step == null) return refused(whyNot(s, t.step()));

    if (step.kind() == Step.Kind.HEAR_FROM) {
      return refused(quoted(step.name()) + " is heard from " + party(step.party()).shortName()
          + ", not taken");
    }
    if (!step.lane().equals(lane.id())) {
      return refused(quoted(step.name()) + " is taken by " + lane(step.lane()).shortName()
          + ", not " + lane.shortName());
    }
    if (step == into) {
      List<Named> left = left(s, into);
      if (!left.isEmpty()) {
        return refused(quoted(step.name()) + " can't be taken yet: first "
            + and(left.stream().map(n -> quoted(n.name())).toList()));
      }
    }
    return new Outcome.Recorded(new Happening.Took(step.id(), lane.id(), t.by(), at));
  }

  private Outcome refuse(State s, Act.Refuse r, Instant at) {
    Lane lane = findLane(r.lane());
    if (lane == null) return refused(noLane(r.lane()));
    Phase next = s.next();
    Step into = next == null ? null : next.startsWhen();
    boolean named = into != null && (matches(r.step(), into.id(), into.name())
        || (into.refusal() != null && r.step().equalsIgnoreCase(into.refusal())));
    if (!named) {
      Step elsewhere = anyStep(r.step());
      if (elsewhere == null) return refused(noStep(r.step()));
      if (elsewhere.refusal() == null) return refused(quoted(elsewhere.name()) + " can't be refused");
      return refused(quoted(elsewhere.name()) + " can't be refused now: the Case is in "
          + phases.get(s.phase).name());
    }
    if (into.refusal() == null) return refused(quoted(into.name()) + " can't be refused");
    if (!into.lane().equals(lane.id())) {
      return refused(quoted(into.name()) + " is refused by " + lane(into.lane()).shortName()
          + ", not " + lane.shortName());
    }
    if (r.reason() == null || r.reason().isBlank()) return refused("a refusal needs a reason");
    return new Outcome.Recorded(
        new Happening.Refused(into.id(), lane.id(), r.by(), r.reason(), at));
  }

  private Outcome hearFrom(Act.HearFrom h, Instant at) {
    Party party = process.parties().stream()
        .filter(p -> matches(h.party(), p.id(), p.name()) || h.party().equalsIgnoreCase(p.shortName()))
        .findFirst().orElse(null);
    if (party == null) {
      if (process.parties().isEmpty()) return refused(process.name() + " has no parties");
      return refused("there is no party " + quoted(h.party()) + "; the parties are "
          + process.parties().stream().map(Party::shortName).collect(Collectors.joining(", ")));
    }
    String about = null;
    if (h.about() != null) {
      Step step = allSteps().stream()
          .filter(st -> party.id().equals(st.party()) && matches(h.about(), st.id(), st.name()))
          .findFirst().orElse(null);
      if (step == null) {
        return refused(quoted(h.about()) + " is not sent to or heard from " + party.shortName());
      }
      about = step.id();
    }
    return new Outcome.Recorded(new Happening.HeardFrom(party.id(), about, at));
  }

  private Outcome checkOff(State s, Act.CheckOff c, Instant at) {
    if (settings.checklist() != null) {
      return refused("the checklist is kept by the program running the process, not in the Case");
    }
    for (Step st : allSteps()) {
      for (int i = 0; i < st.first().size(); i++) {
        Named item = st.first().get(i);
        if (!matches(c.item(), item.id(), item.name())) continue;
        if (s.done.contains(item.id())) return refused(quoted(item.name()) + " is already done");
        for (int j = 0; j < i; j++) {
          Named before = st.first().get(j);
          if (!s.done.contains(before.id())) {
            return refused(quoted(item.name()) + " comes after " + quoted(before.name()));
          }
        }
        return new Outcome.Recorded(new Happening.Done(item.id(), at));
      }
    }
    return refused("there is no checklist item " + quoted(c.item()));
  }

  private Outcome setDate(State s, Act.SetDate d, Instant at) {
    if (d.day() == null) throw new IllegalArgumentException("a date needs its day");
    for (int i = 0; i < phases.size(); i++) {
      Named date = phases.get(i).startsOn();
      if (date == null || !matches(d.date(), date.id(), date.name())) continue;
      if (i <= s.phase) {
        return refused(quoted(date.name()) + " has passed: the Case is in "
            + phases.get(s.phase).name());
      }
      return new Outcome.Recorded(new Happening.DateSet(date.id(), d.day(), at));
    }
    return refused("there is no date " + quoted(d.date()));
  }

  private Outcome end(State s, Act.End e, Instant at) {
    for (int i = 0; i < phases.size(); i++) {
      for (Named ending : phases.get(i).canEndWith()) {
        if (!matches(e.ending(), ending.id(), ending.name())) continue;
        if (i != s.phase) {
          return refused(quoted(ending.name()) + " can end the Case only in "
              + phases.get(i).name() + ", and the Case is in " + phases.get(s.phase).name());
        }
        return new Outcome.Recorded(new Happening.Ended(ending.id(), at));
      }
    }
    return refused("there is no ending " + quoted(e.ending()));
  }

  /** Why a step that is not one of those that can be taken now can't be. */
  private String whyNot(State s, String given) {
    Phase current = phases.get(s.phase);
    for (int i = 0; i < phases.size(); i++) {
      Phase p = phases.get(i);
      Step st = p.startsWhen();
      if (st != null && matches(given, st.id(), st.name())) {
        if (i <= s.phase) {
          return quoted(st.name()) + " has been taken: the Case is in " + current.name();
        }
        Phase next = s.next();
        String first = next.startsWhen() != null
            ? quoted(next.startsWhen().name()) + " comes first"
            : next.name() + " starts on " + quoted(next.startsOn().name()) + " first";
        return quoted(st.name()) + " can't be taken yet: the Case is in " + current.name()
            + ", and " + first;
      }
      for (Step other : concat(p.also(), p.stopWhen())) {
        if (matches(given, other.id(), other.name())) {
          return quoted(other.name()) + " can be taken only in " + p.name()
              + ", and the Case is in " + current.name();
        }
      }
    }
    return noStep(given);
  }

  // ---- the Case's record, replayed ----

  private final class State {
    String caseId;
    ZoneId zone;
    int phase;
    Instant enteredAt;
    boolean over;
    String endedWith;
    final Map<String, LocalDate> dates = new HashMap<>();
    final Set<String> done = new HashSet<>();
    final List<Happening.Reminded> reminded = new ArrayList<>();

    Phase next() {
      return phase + 1 < phases.size() ? phases.get(phase + 1) : null;
    }

    LocalDate day(Instant i) {
      return i.atZone(zone).toLocalDate();
    }

    void enter(int i, Instant at) {
      phase = i;
      enteredAt = at;
      reminded.clear();
      if (i == phases.size() - 1) over = true;
    }

    void end(String id) {
      over = true;
      endedWith = id;
    }

    /** Enters each phase that starts on a date, once its day has arrived by {@code upTo}. */
    void datesUpTo(Instant upTo) {
      while (!over) {
        Phase n = next();
        if (n == null || n.startsOn() == null) return;
        LocalDate day = dates.get(n.startsOn().id());
        if (day == null) return;
        Instant start = day.atStartOfDay(zone).toInstant();
        if (start.isAfter(upTo)) return;
        enter(phase + 1, start.isBefore(enteredAt) ? enteredAt : start);
      }
    }

    void apply(Happening h) {
      Phase current = phases.get(phase);
      Phase next = next();
      Step into = next == null ? null : next.startsWhen();
      switch (h) {
        case Happening.Started st ->
            throw new IllegalArgumentException("a Case starts only once, at its first happening");
        case Happening.Took t -> {
          if (over) return;
          if (into != null && into.kind() != Step.Kind.HEAR_FROM && into.id().equals(t.step())) {
            enter(phase + 1, t.at());
          } else if (current.stopWhen().stream().anyMatch(st -> st.id().equals(t.step()))) {
            end(t.step());
          }
        }
        case Happening.Refused r -> {
          if (!over && into != null && into.id().equals(r.step()) && phase > 0) {
            enter(phase - 1, r.at());
          }
        }
        case Happening.HeardFrom hf -> {
          if (!over && into != null && into.kind() == Step.Kind.HEAR_FROM
              && into.id().equals(hf.about()) && into.party().equals(hf.party())) {
            enter(phase + 1, hf.at());
          }
        }
        case Happening.Done d -> done.add(d.item());
        case Happening.DateSet d -> dates.put(d.date(), d.day());
        case Happening.Ended e -> {
          if (!over) end(e.ending());
        }
        case Happening.Reminded r -> reminded.add(r);
      }
    }
  }

  private State replay(List<Happening> history, Instant at) {
    if (history.isEmpty() || !(history.getFirst() instanceof Happening.Started started)) {
      throw new IllegalArgumentException("a Case's record begins with the happening that started it");
    }
    State s = new State();
    s.caseId = started.caseId();
    s.zone = started.zone();
    s.enter(0, started.at());
    Instant last = started.at();
    for (Happening h : history.subList(1, history.size())) {
      if (h.at().isBefore(last)) {
        throw new IllegalArgumentException("the record goes back in time at " + h);
      }
      last = h.at();
      s.datesUpTo(h.at());
      s.apply(h);
    }
    if (at.isBefore(last)) {
      throw new IllegalArgumentException(
          "asked about " + at + ", before the last thing recorded, at " + last);
    }
    s.datesUpTo(at);
    return s;
  }

  // ---- reminders ----

  private List<Due> due(State s, Instant at, Optional<Lane> whoseTurn) {
    if (s.over) return List.of();
    Phase current = phases.get(s.phase);
    Phase next = s.next();
    LocalDate today = s.day(at);
    LocalDate since = s.day(s.enteredAt);
    List<Due> out = new ArrayList<>();
    for (Reminder r : process.reminders()) {
      LocalDate startDay = null;
      if (!r.beforeItStarts()) {
        if (!r.phase().equals(current.id())) continue;
      } else {
        if (next == null || !r.phase().equals(next.id()) || next.startsOn() == null) continue;
        startDay = s.dates.get(next.startsOn().id());
        if (startDay == null) continue;
      }
      if (whoseTurn.isPresent() && !whoseTurn.get().id().equals(r.lane())) continue;

      Wait wait = settings.waits().waits(s.caseId, r);
      if (wait == null || wait.days().size() != r.times()) {
        throw new IllegalStateException("the reminder " + quoted(r.name()) + " is sent "
            + r.times() + (r.times() == 1 ? " time" : " times") + ", and needs as many waits, not "
            + (wait == null ? "none" : wait.days()));
      }
      int handled = 0;
      boolean sentToday = false;
      for (Happening.Reminded h : s.reminded) {
        if (!h.reminder().equals(r.id())) continue;
        handled = Math.max(handled, h.time());
        if (h.sent() && s.day(h.at()).equals(today)) sentToday = true;
      }
      if (sentToday) continue;

      int reached = 0;
      for (int k = 1; k <= r.times(); k++) {
        int days = wait.days().get(k - 1);
        boolean come = startDay == null
            ? count(since, today, wait.workingDays(), s.zone) >= days
            : count(today, startDay, wait.workingDays(), s.zone) <= days;
        if (come) reached = k;
      }
      if (reached > handled) {
        List<Integer> passed = new ArrayList<>();
        for (int k = handled + 1; k < reached; k++) passed.add(k);
        out.add(new Due(s.caseId, r, reached, passed));
      }
    }
    return out;
  }

  /** The days after {@code from}, up to and including {@code to}; only working days, if asked. */
  private int count(LocalDate from, LocalDate to, boolean workingDays, ZoneId zone) {
    if (!to.isAfter(from)) return 0;
    if (!workingDays) return (int) ChronoUnit.DAYS.between(from, to);
    int n = 0;
    for (LocalDate d = from.plusDays(1); !d.isAfter(to); d = d.plusDays(1)) {
      if (settings.workingDays().isWorkingDay(d, zone)) n++;
    }
    return n;
  }

  // ---- looking things up ----

  private List<Named> left(State s, Step step) {
    return step.first().stream().filter(item -> !done(s, item)).toList();
  }

  private boolean done(State s, Named item) {
    return settings.checklist() != null
        ? settings.checklist().done(s.caseId, item)
        : s.done.contains(item.id());
  }

  private Lane lane(String id) {
    return process.lanes().stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow();
  }

  private Party party(String id) {
    return process.parties().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
  }

  private Lane findLane(String given) {
    if (given == null) return null;
    return process.lanes().stream()
        .filter(l -> matches(given, l.id(), l.name()) || given.equalsIgnoreCase(l.shortName()))
        .findFirst().orElse(null);
  }

  private List<Step> allSteps() {
    List<Step> all = new ArrayList<>();
    for (Phase p : phases) {
      if (p.startsWhen() != null) all.add(p.startsWhen());
      all.addAll(p.also());
      all.addAll(p.stopWhen());
    }
    return all;
  }

  private Step anyStep(String given) {
    return allSteps().stream().filter(st -> matches(given, st.id(), st.name())).findFirst()
        .orElse(null);
  }

  private String overWords(State s) {
    if (s.endedWith == null) return "the Case is over: it reached " + phases.get(s.phase).name();
    String name = s.endedWith;
    for (Step st : allSteps()) if (st.id().equals(s.endedWith)) name = st.name();
    for (Phase p : phases) {
      for (Named n : p.canEndWith()) if (n.id().equals(s.endedWith)) name = n.name();
    }
    return "the Case is over: it ended with " + quoted(name);
  }

  private String noLane(String given) {
    return "there is no lane " + quoted(given) + "; the lanes are "
        + process.lanes().stream().map(Lane::shortName).collect(Collectors.joining(", "));
  }

  private String noStep(String given) {
    return "there is no step " + quoted(given) + " in " + process.name();
  }

  private static boolean matches(String given, String id, String name) {
    return given != null && (given.equals(id) || given.equalsIgnoreCase(name));
  }

  private static <T> List<T> concat(List<T> a, List<T> b) {
    List<T> all = new ArrayList<>(a);
    all.addAll(b);
    return all;
  }

  private static Outcome refused(String why) {
    return new Outcome.Refused(why);
  }

  private static String quoted(String s) {
    return "\"" + s + "\"";
  }

  private static String and(List<String> items) {
    if (items.size() == 1) return items.getFirst();
    return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.getLast();
  }
}
