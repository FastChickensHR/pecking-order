package com.fastchickenshr.peckingorder;

import com.fastchickenshr.peckingorder.Definition.Lane;
import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Party;
import com.fastchickenshr.peckingorder.Definition.Phase;
import com.fastchickenshr.peckingorder.Definition.Reminder;
import com.fastchickenshr.peckingorder.Definition.Wait;
import com.fastchickenshr.peckingorder.Definition.Source;
import com.fastchickenshr.peckingorder.Definition.Step;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The JSON form of a process: the form programs read and write. Its words are the ones the
 * drawing command has read since before Peck: {@code displayName}, {@code advancingAction},
 * {@code otherWork}, {@code endingWork}, {@code outcomes}, {@code checklist}.
 *
 * <p>Written out, every process has one layout: the same keys in the same order, so a
 * process read from Peck and one read from JSON come out as the same file.
 */
final class JsonForm {
  private JsonForm() {}

  private static final Set<String> TOP =
      Set.of("id", "displayName", "source", "lanes", "parties", "phases", "reminders");
  private static final Set<String> SOURCE = Set.of("kind", "asOf", "from", "publishedAt");
  private static final Set<String> NAMED = Set.of("id", "displayName");
  private static final Set<String> PHASE = Set.of("id", "displayName", "description",
      "advancingAction", "advancingDate", "otherWork", "endingWork", "outcomes");
  private static final Set<String> STEP =
      Set.of("id", "displayName", "kind", "lane", "party", "checklist", "mayRepeat", "refusal");
  private static final Set<String> REMINDER =
      Set.of("id", "displayName", "anchor", "lane", "escalation", "wait");
  private static final Set<String> WAIT = Set.of("days", "counting");
  private static final Set<String> ANCHOR = Set.of("kind", "phase", "counts");

  /** Reads the JSON text, adding every mistake in its shape to {@code problems}. */
  static Definition read(String text, List<Problem> problems) {
    Object root;
    try {
      root = Json.read(text);
    } catch (Json.Unreadable e) {
      problems.add(new Problem(e.line, "not readable as JSON: " + e.getMessage()));
      return null;
    }
    if (!(root instanceof Json.Obj top)) {
      problems.add(new Problem(1, "a process is a JSON object, in { }"));
      return null;
    }
    return new JsonForm.Reading(problems).definition(top);
  }

  private record Reading(List<Problem> problems) {
    void problem(Json.Obj at, String message) {
      problems.add(new Problem(at.line, message));
    }

    void only(Json.Obj obj, Set<String> allowed, String what) {
      for (String key : obj.keySet()) {
        if (!allowed.contains(key)) {
          problem(obj, "\"" + key + "\" is not something " + what + " says");
        }
      }
    }

    String text(Json.Obj obj, String key) {
      Object v = obj.get(key);
      if (v == null || v instanceof String) return (String) v;
      problem(obj, "\"" + key + "\" should be words, in quotes");
      return null;
    }

    List<Json.Obj> objects(Json.Obj obj, String key) {
      Object v = obj.get(key);
      List<Json.Obj> out = new ArrayList<>();
      if (v == null) return out;
      if (!(v instanceof List<?> list)) {
        problem(obj, "\"" + key + "\" should be a list, in [ ]");
        return out;
      }
      for (Object item : list) {
        if (item instanceof Json.Obj o) out.add(o);
        else problem(obj, "every item of \"" + key + "\" should be an object, in { }");
      }
      return out;
    }

    Json.Obj object(Json.Obj obj, String key) {
      Object v = obj.get(key);
      if (v == null || v instanceof Json.Obj) return (Json.Obj) v;
      problem(obj, "\"" + key + "\" should be an object, in { }");
      return null;
    }

    Definition definition(Json.Obj top) {
      only(top, TOP, "a process");
      Json.Obj source = object(top, "source");
      Source src = null;
      if (source == null) {
        problem(top, "\"source\" is missing: it says whether the process was written by hand or is published by a running system");
      } else {
        only(source, SOURCE, "\"source\"");
        String kind = text(source, "kind");
        Source.Kind k = switch (kind == null ? "" : kind) {
          case "hand-written" -> Source.Kind.WRITTEN_BY_HAND;
          case "code" -> Source.Kind.PUBLISHED;
          default -> {
            problem(source, "\"source\" needs a \"kind\" of \"hand-written\" or \"code\"");
            yield null;
          }
        };
        src = new Source(k, text(source, "from"), text(source, "asOf"), text(source, "publishedAt"));
      }
      List<Lane> lanes = new ArrayList<>();
      for (Json.Obj l : objects(top, "lanes")) {
        only(l, NAMED, "a lane");
        lanes.add(new Lane(text(l, "id"), null, text(l, "displayName"), l.line));
      }
      List<Party> parties = new ArrayList<>();
      for (Json.Obj p : objects(top, "parties")) {
        only(p, NAMED, "a party");
        parties.add(new Party(text(p, "id"), null, text(p, "displayName"), p.line));
      }
      List<Phase> phases = new ArrayList<>();
      for (Json.Obj p : objects(top, "phases")) phases.add(phase(p));
      List<Reminder> reminders = new ArrayList<>();
      for (Json.Obj r : objects(top, "reminders")) reminders.add(reminder(r));
      return new Definition(text(top, "id"), text(top, "displayName"), src, lanes, parties,
          phases, reminders);
    }

    Phase phase(Json.Obj p) {
      only(p, PHASE, "a phase");
      Json.Obj action = object(p, "advancingAction");
      Json.Obj date = object(p, "advancingDate");
      Named startsOn = null;
      if (date != null) {
        String name = text(date, "displayName");
        for (String key : date.keySet()) {
          if (STEP.contains(key) && !NAMED.contains(key)) {
            problem(date, "\"" + name + "\" is a date arriving: nobody does it, so it cannot say \"" + key + "\"");
          } else if (!NAMED.contains(key)) {
            problem(date, "\"" + key + "\" is not something a date says");
          }
        }
        startsOn = new Named(text(date, "id"), name, date.line);
      }
      List<Step> also = new ArrayList<>();
      for (Json.Obj w : objects(p, "otherWork")) also.add(step(w));
      List<Step> stopWhen = new ArrayList<>();
      for (Json.Obj w : objects(p, "endingWork")) stopWhen.add(step(w));
      List<Named> endings = new ArrayList<>();
      for (Json.Obj o : objects(p, "outcomes")) {
        String name = text(o, "displayName");
        for (String key : o.keySet()) {
          if (STEP.contains(key) && !NAMED.contains(key)) {
            problem(o, "\"" + name + "\" is an ending nobody chose, so it cannot say \"" + key + "\"");
          } else if (!NAMED.contains(key)) {
            problem(o, "\"" + key + "\" is not something an ending says");
          }
        }
        endings.add(new Named(text(o, "id"), name, o.line));
      }
      return new Phase(text(p, "id"), text(p, "displayName"), text(p, "description"),
          action == null ? null : step(action), startsOn, also, stopWhen, endings, p.line);
    }

    Step step(Json.Obj s) {
      only(s, STEP, "a step");
      String name = text(s, "displayName");
      String kind = text(s, "kind");
      Step.Kind k = switch (kind == null ? "" : kind) {
        case "TASK" -> Step.Kind.DO;
        case "SEND" -> Step.Kind.SEND_TO;
        case "RECEIVE" -> Step.Kind.HEAR_FROM;
        default -> {
          problem(s, "\"" + name + "\" needs a \"kind\" of \"TASK\", \"SEND\" or \"RECEIVE\"");
          yield null;
        }
      };
      List<Named> first = new ArrayList<>();
      for (Json.Obj c : objects(s, "checklist")) {
        only(c, NAMED, "a checklist item");
        first.add(new Named(text(c, "id"), text(c, "displayName"), c.line));
      }
      Object repeat = s.get("mayRepeat");
      if (repeat != null && !(repeat instanceof Boolean)) {
        problem(s, "\"mayRepeat\" should be true or false");
      }
      return new Step(text(s, "id"), name, k, text(s, "lane"), text(s, "party"), first,
          Boolean.TRUE.equals(repeat), text(s, "refusal"), s.line);
    }

    Reminder reminder(Json.Obj r) {
      only(r, REMINDER, "a reminder");
      String name = text(r, "displayName");
      Json.Obj anchor = object(r, "anchor");
      String phase = null;
      boolean back = false;
      if (anchor == null) {
        problem(r, "the reminder \"" + name + "\" needs an \"anchor\": the phase it counts from");
      } else {
        only(anchor, ANCHOR, "an anchor");
        if (!"PHASE_START".equals(anchor.get("kind"))) {
          problem(anchor, "the reminder \"" + name + "\" needs an \"anchor\" of kind \"PHASE_START\": the only one a picture can draw");
        }
        phase = text(anchor, "phase");
        String counts = text(anchor, "counts");
        if (counts != null && !counts.equals("FORWARD") && !counts.equals("BACK")) {
          problem(anchor, "the reminder \"" + name + "\" counts either \"FORWARD\" from a phase or \"BACK\" to one");
        }
        back = "BACK".equals(counts);
      }
      int times = 1;
      Object escalation = r.get("escalation");
      if (escalation != null) {
        if (escalation instanceof Long n && n >= 1 && n <= Integer.MAX_VALUE) times = n.intValue();
        else {
          problem(r, "the reminder \"" + name + "\" has an \"escalation\" that is not a whole number of reminders");
          times = 0;
        }
      }
      return new Reminder(text(r, "id"), name, text(r, "lane"), phase, back, times, wait(r, name), r.line);
    }

    Wait wait(Json.Obj r, String name) {
      Object w = r.get("wait");
      if (w == null) return null;
      if (!(w instanceof Json.Obj o)) {
        problem(r, "the reminder \"" + name + "\" has a \"wait\" that is not { \"days\": [...], \"counting\": ... }");
        return null;
      }
      only(o, WAIT, "a reminder's wait");
      List<Integer> days = new ArrayList<>();
      if (o.get("days") instanceof List<?> list) {
        for (Object n : list) {
          if (n instanceof Long d && d >= 0 && d <= Integer.MAX_VALUE) days.add(d.intValue());
          else problem(o, "the reminder \"" + name + "\" waits a number of days that is not a whole number");
        }
      } else {
        problem(o, "the reminder \"" + name + "\" has a \"wait\" without its \"days\"");
      }
      Object counting = o.get("counting");
      if (!"WORKING_DAYS".equals(counting) && !"DAYS".equals(counting)) {
        problem(o, "the reminder \"" + name + "\" counts its wait in \"WORKING_DAYS\" or \"DAYS\"");
      }
      return new Wait(days, "WORKING_DAYS".equals(counting));
    }
  }

  /** The process as JSON, in the one layout every process is written in. */
  static String write(Definition d) {
    Map<String, Object> top = new LinkedHashMap<>();
    top.put("id", d.id());
    top.put("displayName", d.name());
    Map<String, Object> source = new LinkedHashMap<>();
    Source s = d.source();
    source.put("kind", s.kind() == Source.Kind.PUBLISHED ? "code" : "hand-written");
    if (s.asOf() != null) source.put("asOf", s.asOf());
    if (s.from() != null) source.put("from", s.from());
    if (s.publishedAt() != null) source.put("publishedAt", s.publishedAt());
    top.put("source", source);
    top.put("lanes", d.lanes().stream().map(l -> named(l.id(), l.name())).toList());
    top.put("parties", d.parties().stream().map(p -> named(p.id(), p.name())).toList());
    List<Object> phases = new ArrayList<>();
    for (Phase p : d.phases()) {
      Map<String, Object> phase = new LinkedHashMap<>();
      phase.put("id", p.id());
      phase.put("displayName", p.name());
      if (p.means() != null) phase.put("description", p.means());
      if (p.startsOn() != null && p.startsWhen() == null) {
        phase.put("advancingDate", named(p.startsOn().id(), p.startsOn().name()));
      } else {
        phase.put("advancingAction", p.startsWhen() == null ? null : step(p.startsWhen()));
        if (p.startsOn() != null) {
          phase.put("advancingDate", named(p.startsOn().id(), p.startsOn().name()));
        }
      }
      if (!p.also().isEmpty()) phase.put("otherWork", p.also().stream().map(JsonForm::step).toList());
      if (!p.stopWhen().isEmpty()) {
        phase.put("endingWork", p.stopWhen().stream().map(JsonForm::step).toList());
      }
      if (!p.canEndWith().isEmpty()) {
        phase.put("outcomes", p.canEndWith().stream().map(o -> named(o.id(), o.name())).toList());
      }
      phases.add(phase);
    }
    top.put("phases", phases);
    List<String> order = d.phases().stream().map(Phase::id).toList();
    List<Object> reminders = new ArrayList<>();
    d.reminders().stream()
        .sorted(Comparator.comparingInt(r -> {
          int at = order.indexOf(r.phase());
          return at < 0 ? Integer.MAX_VALUE : at;
        }))
        .forEach(r -> {
          Map<String, Object> reminder = new LinkedHashMap<>();
          reminder.put("id", r.id());
          reminder.put("displayName", r.name());
          Map<String, Object> anchor = new LinkedHashMap<>();
          anchor.put("kind", "PHASE_START");
          anchor.put("phase", r.phase());
          if (r.beforeItStarts()) anchor.put("counts", "BACK");
          reminder.put("anchor", anchor);
          reminder.put("lane", r.lane());
          reminder.put("escalation", r.times());
          if (r.waits() != null) {
            Map<String, Object> wait = new LinkedHashMap<>();
            wait.put("days", r.waits().days().stream().map(Long::valueOf).toList());
            wait.put("counting", r.waits().workingDays() ? "WORKING_DAYS" : "DAYS");
            reminder.put("wait", wait);
          }
          reminders.add(reminder);
        });
    top.put("reminders", reminders);
    return Json.write(top);
  }

  private static Map<String, Object> named(String id, String name) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", id);
    m.put("displayName", name);
    return m;
  }

  private static Map<String, Object> step(Step s) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", s.id());
    m.put("displayName", s.name());
    m.put("kind", switch (s.kind()) {
      case DO -> "TASK";
      case SEND_TO -> "SEND";
      case HEAR_FROM -> "RECEIVE";
    });
    m.put("lane", s.lane());
    if (s.party() != null) m.put("party", s.party());
    m.put("checklist", s.first().stream().map(c -> named(c.id(), c.name())).toList());
    if (s.canRepeat()) m.put("mayRepeat", true);
    if (s.refusal() != null) m.put("refusal", s.refusal());
    return m;
  }
}
