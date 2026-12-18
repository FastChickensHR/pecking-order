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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Peck, the language a process is written in for people: one thing to a line, each line
 * beginning with a short word that says what it is, and a line that belongs to the one above
 * indented under it by two spaces. {@code docs/peck.md} explains every line.
 */
final class PeckForm {
  private PeckForm() {}

  private static final String VERB = "(do|send to (\\S+)|hear from (\\S+))";
  private static final Pattern NAME_AND_ID = Pattern.compile("^(.*?) \\[([A-Za-z0-9_.-]+)\\]$");
  private static final Pattern TAKING_PART =
      Pattern.compile("^([^\\s:\\[\\]#]+)(?: \\[([A-Za-z0-9_.-]+)\\])?: (\\S.*)$");
  private static final Pattern STARTS_WHEN = Pattern.compile("^starts when (\\S+) " + VERB + ": (\\S.*)$");
  private static final Pattern ALSO = Pattern.compile("^also (\\S+) " + VERB + ": (\\S.*)$");
  private static final Pattern STOP_WHEN = Pattern.compile("^stop when (\\S+) " + VERB + ": (\\S.*)$");
  private static final Pattern REMIND = Pattern.compile(
      "^remind (\\S+)(?: ([0-9]+) times?)?( before it starts)?: (\\S.*)$");
  private static final Pattern WAIT = Pattern.compile(
      "^wait: ([0-9]+(?:, [0-9]+)*(?: and [0-9]+)?) (working )?days?$");
  private static final Pattern SAID = Pattern.compile("^([a-z][a-z ]*?): (\\S.*)$");

  /** An id made from a name: {@code In edit} becomes {@code IN_EDIT}. */
  static String idOf(String name) {
    return name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
  }

  /** A process's id made from its name: {@code Publishing an article} becomes {@code publishing-an-article}. */
  static String processIdOf(String name) {
    return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
  }

  // ---------------------------------------------------------------- reading

  /** Reads Peck, adding every mistake to {@code problems}. */
  static Definition read(String text, List<Problem> problems) {
    return new Reading(problems).read(text);
  }

  /** A step as written, before its short names are looked up. */
  private record Written(String id, String name, Step.Kind kind, String lane, String party,
      List<Named> first, boolean[] canRepeat, String[] refusal, int line) {
    Written(String[] nameAndId, Step.Kind kind, String lane, String party, int line) {
      this(nameAndId[1], nameAndId[0], kind, lane, party, new ArrayList<>(), new boolean[1],
          new String[1], line);
    }
  }

  private static final class WrittenPhase {
    String id;
    String name;
    String means;
    Written startsWhen;
    Named startsOn;
    final List<Written> also = new ArrayList<>();
    final List<Written> stopWhen = new ArrayList<>();
    final List<Named> canEndWith = new ArrayList<>();
    int line;
  }

  private record WrittenReminder(String id, String name, String lane, int phase,
      boolean beforeItStarts, int times, Wait[] waits, int line) {}

  private static final class Reading {
    final List<Problem> problems;
    String id;
    String name;
    String from;
    String asOf;
    String publishedAt;
    final List<Lane> lanes = new ArrayList<>();
    final List<Party> parties = new ArrayList<>();
    final List<WrittenPhase> phases = new ArrayList<>();
    final List<WrittenReminder> reminders = new ArrayList<>();
    String block = "";
    Written underStarts;
    boolean underStartsOn;
    WrittenReminder underRemind;
    int line;

    Reading(List<Problem> problems) {
      this.problems = problems;
    }

    void problem(String message) {
      problems.add(new Problem(line, message));
    }

    Definition read(String text) {
      String[] lines = text.split("\n", -1);
      for (int i = 0; i < lines.length; i++) {
        line = i + 1;
        String raw = lines[i].endsWith("\r") ? lines[i].substring(0, lines[i].length() - 1) : lines[i];
        int indent = 0;
        while (indent < raw.length() && raw.charAt(indent) == ' ') indent++;
        String content = raw.substring(indent).stripTrailing();
        if (content.isEmpty() || content.startsWith("#")) continue;
        if (content.startsWith("\t")) {
          problem("indent with spaces, two at a time, not tabs");
          continue;
        }
        if (indent % 2 != 0) {
          problem("indent by two spaces at a time; this line has " + indent);
          continue;
        }
        switch (indent / 2) {
          case 0 -> top(content);
          case 1 -> second(content);
          case 2 -> third(content);
          default -> problem("this line is indented further than any line in Peck goes");
        }
      }
      line = 0;
      if (name == null) {
        problems.add(new Problem(1, "the file needs a \"process\" line naming the process, as in \"process Returning a parcel\""));
        return null;
      }
      return definition();
    }

    void top(String content) {
      underStarts = null;
      underStartsOn = false;
      underRemind = null;
      Matcher m;
      if ((m = Pattern.compile("^process (\\S.*)$").matcher(content)).matches()) {
        if (name != null) {
          problem("a file holds one process; there is already a \"process\" line");
          return;
        }
        Matcher id = NAME_AND_ID.matcher(m.group(1));
        name = id.matches() ? id.group(1).strip() : m.group(1);
        this.id = id.matches() ? id.group(2) : processIdOf(name);
        block = "process";
      } else if (content.equals("lanes") || content.equals("parties")) {
        block = content;
      } else if ((m = Pattern.compile("^phase (\\S.*)$").matcher(content)).matches()) {
        WrittenPhase p = new WrittenPhase();
        String[] n = nameAndId(m.group(1));
        p.name = n[0];
        p.id = n[1];
        p.line = line;
        phases.add(p);
        block = "phase";
      } else {
        problem("\"" + content + "\" is not a line Peck knows; a line at the left edge is \"process\", \"lanes\", \"parties\" or \"phase\"");
        block = "";
      }
    }

    void second(String content) {
      underStarts = null;
      underStartsOn = false;
      underRemind = null;
      switch (block) {
        case "process" -> processLine(content);
        case "lanes", "parties" -> takingPart(content);
        case "phase" -> phaseLine(content, phases.getLast());
        default -> problem("this line is indented, but there is nothing above it for it to belong to");
      }
    }

    void processLine(String content) {
      Matcher m = SAID.matcher(content);
      if (!m.matches()) {
        problem("under \"process\" go \"from:\", \"as of:\" or \"published at:\"");
        return;
      }
      String value = m.group(2);
      switch (m.group(1)) {
        case "from" -> from = once("from", from, value);
        case "as of" -> asOf = once("as of", asOf, value);
        case "published at" -> publishedAt = once("published at", publishedAt, value);
        default -> problem("under \"process\" go \"from:\", \"as of:\" or \"published at:\"");
      }
    }

    String once(String word, String had, String value) {
      if (had != null) problem("\"" + word + "\" is given twice");
      return value;
    }

    void takingPart(String content) {
      boolean lane = block.equals("lanes");
      Matcher m = TAKING_PART.matcher(content);
      if (!m.matches()) {
        problem(lane
            ? "a lane is written \"short name: name\", as in \"claimant: The person claiming\""
            : "a party is written \"short name: name\", as in \"bank: The bank\"");
        return;
      }
      String shortName = m.group(1);
      String id = m.group(2) != null ? m.group(2) : idOf(shortName);
      for (Lane l : lanes) {
        if (l.shortName().equals(shortName)) problem("\"" + shortName + "\" is already the short name of a lane");
      }
      for (Party p : parties) {
        if (p.shortName().equals(shortName)) problem("\"" + shortName + "\" is already the short name of a party");
      }
      if (lane) lanes.add(new Lane(id, shortName, m.group(3), line));
      else parties.add(new Party(id, shortName, m.group(3), line));
    }

    void phaseLine(String content, WrittenPhase p) {
      Matcher m;
      if ((m = Pattern.compile("^means: (\\S.*)$").matcher(content)).matches()) {
        if (p.means != null) problem("phase \"" + p.name + "\" has two \"means\" lines");
        p.means = m.group(1);
      } else if ((m = STARTS_WHEN.matcher(content)).matches()) {
        if (p.startsWhen != null || p.startsOn != null) {
          problem("phase \"" + p.name + "\" has two \"starts\" lines; a phase starts one way");
        }
        p.startsWhen = written(m);
        underStarts = p.startsWhen;
      } else if ((m = Pattern.compile("^starts on: (\\S.*)$").matcher(content)).matches()) {
        if (p.startsWhen != null || p.startsOn != null) {
          problem("phase \"" + p.name + "\" has two \"starts\" lines; a phase starts one way");
        }
        String[] n = nameAndId(m.group(1));
        p.startsOn = new Named(n[1], n[0], line);
        underStartsOn = true;
      } else if ((m = ALSO.matcher(content)).matches()) {
        p.also.add(written(m));
      } else if ((m = STOP_WHEN.matcher(content)).matches()) {
        p.stopWhen.add(written(m));
      } else if ((m = Pattern.compile("^can end with: (\\S.*)$").matcher(content)).matches()) {
        String[] n = nameAndId(m.group(1));
        p.canEndWith.add(new Named(n[1], n[0], line));
      } else if ((m = REMIND.matcher(content)).matches()) {
        String[] n = nameAndId(m.group(4));
        int times = 1;
        if (m.group(2) != null) {
          try {
            times = Integer.parseInt(m.group(2));
          } catch (NumberFormatException e) {
            times = 0;
          }
          if (times < 1) problem("a reminder is sent at least once");
        }
        underRemind = new WrittenReminder(n[1], n[0], m.group(1), phases.size() - 1,
            m.group(3) != null, Math.max(times, 1), new Wait[1], line);
        reminders.add(underRemind);
      } else {
        problem(usage(content));
      }
    }

    Written written(Matcher m) {
      String lane = m.group(1);
      String verb = m.group(2);
      Step.Kind kind = verb.equals("do") ? Step.Kind.DO
          : verb.startsWith("send to ") ? Step.Kind.SEND_TO : Step.Kind.HEAR_FROM;
      String party = m.group(3) != null ? m.group(3) : m.group(4);
      return new Written(nameAndId(m.group(5)), kind, lane, party, line);
    }

    void third(String content) {
      if (underRemind != null) {
        waitLine(content, underRemind);
        return;
      }
      if (underStarts == null) {
        problem(underStartsOn
            ? "\"first\", \"can repeat\" and \"can refuse\" go under a \"starts when\" line; nobody does anything when a date arrives"
            : "\"first\", \"can repeat\" and \"can refuse\" go under a \"starts when\" line");
        return;
      }
      Matcher m;
      if ((m = Pattern.compile("^first: (\\S.*)$").matcher(content)).matches()) {
        String[] n = nameAndId(m.group(1));
        underStarts.first().add(new Named(n[1], n[0], line));
      } else if (content.equals("can repeat")) {
        underStarts.canRepeat()[0] = true;
      } else if ((m = Pattern.compile("^can refuse: (\\S.*)$").matcher(content)).matches()) {
        if (underStarts.refusal()[0] != null) problem("\"can refuse\" is given twice");
        underStarts.refusal()[0] = m.group(1);
      } else {
        problem("under a \"starts when\" line go \"first:\", \"can repeat\" or \"can refuse:\"");
      }
    }

    void waitLine(String content, WrittenReminder r) {
      Matcher m = WAIT.matcher(content);
      if (!m.matches()) {
        problem(content.startsWith("wait")
            ? "\"wait\" is written \"wait: 2, 5 and 10 working days\", or in days, one number for each time the reminder is sent"
            : "under a \"remind\" line goes only \"wait:\"");
        return;
      }
      if (r.waits()[0] != null) {
        problem("\"wait\" is given twice");
        return;
      }
      List<Integer> days = new ArrayList<>();
      for (String n : m.group(1).split(", | and ")) {
        try {
          days.add(Integer.parseInt(n));
        } catch (NumberFormatException e) {
          problem("\"" + n + "\" is not a whole number of days");
          return;
        }
      }
      r.waits()[0] = new Wait(days, m.group(2) != null);
    }

    static String usage(String content) {
      String word = content.split("[ :]", 2)[0];
      return switch (word) {
        case "means" -> "\"means\" is written \"means: <what is true in this phase>\"";
        case "starts" -> content.startsWith("starts on")
            ? "\"starts on\" is written \"starts on: <the date, in words>\""
            : "\"starts when\" is written \"starts when <lane> do: <name>\", or with \"send to <party>\" or \"hear from <party>\" in place of \"do\"";
        case "also" -> "\"also\" is written \"also <lane> do: <name>\", or with \"send to <party>\" or \"hear from <party>\" in place of \"do\"";
        case "stop" -> "\"stop when\" is written \"stop when <lane> do: <name>\", or with \"send to <party>\" or \"hear from <party>\" in place of \"do\"";
        case "can" -> "\"can end with\" is written \"can end with: <name>\"; \"can repeat\" and \"can refuse\" go under a \"starts when\" line";
        case "remind" -> "\"remind\" is written \"remind <lane> [<n> times] [before it starts]: <name>\"";
        case "first" -> "\"first\" goes under a \"starts when\" line, indented by two more spaces";
        case "wait" -> "\"wait\" goes under a \"remind\" line, indented by two more spaces";
        default -> "\"" + content + "\" is not a line Peck knows under a phase";
      };
    }

    /** Looks up every short name, then builds the process. */
    Definition definition() {
      Map<String, Lane> laneBy = new LinkedHashMap<>();
      for (Lane l : lanes) laneBy.putIfAbsent(l.shortName(), l);
      Map<String, Party> partyBy = new LinkedHashMap<>();
      for (Party p : parties) partyBy.putIfAbsent(p.shortName(), p);
      List<Phase> built = new ArrayList<>();
      for (WrittenPhase p : phases) {
        built.add(new Phase(p.id, p.name, p.means,
            p.startsWhen == null ? null : step(p.startsWhen, laneBy, partyBy), p.startsOn,
            p.also.stream().map(s -> step(s, laneBy, partyBy)).toList(),
            p.stopWhen.stream().map(s -> step(s, laneBy, partyBy)).toList(),
            p.canEndWith, p.line));
      }
      List<Reminder> built2 = new ArrayList<>();
      for (WrittenReminder r : reminders) {
        Lane lane = laneBy.get(r.lane());
        if (lane == null) {
          problems.add(new Problem(r.line(), "\"remind " + r.lane() + "\" — " + noSuch("lane", r.lane(), laneBy.keySet())));
        }
        built2.add(new Reminder(r.id(), r.name(), lane == null ? null : lane.id(),
            phases.get(r.phase()).id, r.beforeItStarts(), r.times(), r.waits()[0], r.line()));
      }
      Source.Kind kind = publishedAt != null ? Source.Kind.PUBLISHED : Source.Kind.WRITTEN_BY_HAND;
      if (publishedAt != null && (from != null || asOf != null)) {
        problems.add(new Problem(0, "a process published by a running system is not written down from anywhere, so it has \"published at\" without \"from\" or \"as of\""));
      }
      return new Definition(id, name, new Source(kind, from, asOf, publishedAt),
          lanes, parties, built, built2);
    }

    Step step(Written w, Map<String, Lane> laneBy, Map<String, Party> partyBy) {
      Lane lane = laneBy.get(w.lane());
      if (lane == null) {
        problems.add(new Problem(w.line(), "\"" + w.name() + "\" — " + noSuch("lane", w.lane(), laneBy.keySet())));
      }
      Party party = null;
      if (w.party() != null) {
        party = partyBy.get(w.party());
        if (party == null) {
          problems.add(new Problem(w.line(), "\"" + w.name() + "\" — " + noSuch("party", w.party(), partyBy.keySet())));
        }
      }
      return new Step(w.id(), w.name(), w.kind(), lane == null ? null : lane.id(),
          party == null ? null : party.id(), w.first(), w.canRepeat()[0], w.refusal()[0],
          w.line());
    }

    static String noSuch(String what, String shortName, Set<String> known) {
      String plural = what.equals("lane") ? "lanes" : "parties";
      return "there is no " + what + " \"" + shortName + "\"; "
          + (known.isEmpty() ? "there are no " + plural : "the " + plural + " are " + String.join(", ", known));
    }
  }

  /** {@code Name [ID]} as {name, id}, the id made from the name when none is written. */
  private static String[] nameAndId(String written) {
    Matcher m = NAME_AND_ID.matcher(written);
    if (m.matches() && !m.group(1).isBlank()) return new String[] {m.group(1).strip(), m.group(2)};
    return new String[] {written, idOf(written)};
  }

  // ---------------------------------------------------------------- writing

  /**
   * The process in Peck. An id is written in square brackets only where it is not the one
   * Peck would make from the name.
   *
   * @throws IllegalArgumentException when something in it cannot be written on one line
   */
  static String write(Definition d) {
    StringBuilder b = new StringBuilder();
    b.append("process ").append(text(d.name()));
    if (!processIdOf(d.name()).equals(d.id()) || NAME_AND_ID.matcher(d.name()).matches()) {
      b.append(" [").append(id(d.id())).append(']');
    }
    b.append('\n');
    Source s = d.source();
    if (s.from() != null) b.append("  from: ").append(text(s.from())).append('\n');
    if (s.asOf() != null) b.append("  as of: ").append(text(s.asOf())).append('\n');
    if (s.publishedAt() != null) b.append("  published at: ").append(text(s.publishedAt())).append('\n');
    if (s.kind() == Source.Kind.PUBLISHED && s.publishedAt() == null) {
      throw new IllegalArgumentException("a published process needs the address it is published at");
    }
    if (s.kind() == Source.Kind.WRITTEN_BY_HAND && s.publishedAt() != null) {
      throw new IllegalArgumentException("a process written by hand has no address it is published at");
    }

    Set<String> taken = new HashSet<>();
    Map<String, String> laneShort = new LinkedHashMap<>();
    b.append("\nlanes\n");
    for (Lane l : d.lanes()) {
      String shortName = shortName(l.shortName(), l.id(), taken);
      laneShort.put(l.id(), shortName);
      takingPart(b, shortName, l.id(), l.name());
    }
    Map<String, String> partyShort = new LinkedHashMap<>();
    if (!d.parties().isEmpty()) {
      b.append("\nparties\n");
      for (Party p : d.parties()) {
        String shortName = shortName(p.shortName(), p.id(), taken);
        partyShort.put(p.id(), shortName);
        takingPart(b, shortName, p.id(), p.name());
      }
    }

    for (Reminder r : d.reminders()) {
      if (d.phases().stream().noneMatch(p -> p.id().equals(r.phase()))) {
        throw new IllegalArgumentException("the reminder \"" + r.name() + "\" counts from a phase that is not in the process");
      }
    }
    for (Phase p : d.phases()) {
      b.append("\nphase ").append(named(p.name(), p.id())).append('\n');
      if (p.means() != null) b.append("  means: ").append(text(p.means())).append('\n');
      if (p.startsWhen() != null && p.startsOn() != null) {
        throw new IllegalArgumentException("phase \"" + p.name() + "\" starts two ways");
      }
      if (p.startsWhen() != null) {
        Step w = p.startsWhen();
        b.append("  starts when ").append(step(w, laneShort, partyShort)).append('\n');
        for (Named f : w.first()) b.append("    first: ").append(named(f.name(), f.id())).append('\n');
        if (w.canRepeat()) b.append("    can repeat\n");
        if (w.refusal() != null) b.append("    can refuse: ").append(text(w.refusal())).append('\n');
      }
      if (p.startsOn() != null) {
        b.append("  starts on: ").append(named(p.startsOn().name(), p.startsOn().id())).append('\n');
      }
      for (Step w : p.also()) b.append("  also ").append(other(w, laneShort, partyShort)).append('\n');
      for (Step w : p.stopWhen()) b.append("  stop when ").append(other(w, laneShort, partyShort)).append('\n');
      for (Named e : p.canEndWith()) b.append("  can end with: ").append(named(e.name(), e.id())).append('\n');
      for (Reminder r : d.reminders()) {
        if (!r.phase().equals(p.id())) continue;
        b.append("  remind ").append(shortOf(laneShort, r.lane(), "lane"));
        if (r.times() != 1) b.append(' ').append(r.times()).append(" times");
        if (r.beforeItStarts()) b.append(" before it starts");
        b.append(": ").append(named(r.name(), r.id())).append('\n');
        if (r.waits() != null) b.append("    wait: ").append(waitWords(r.waits())).append('\n');
      }
    }
    return b.toString();
  }

  /** {@code 2, 5 and 10 working days}; {@code 1 day}. */
  static String waitWords(Wait w) {
    List<String> n = w.days().stream().map(String::valueOf).toList();
    String numbers = n.size() == 1 ? n.getFirst()
        : String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.getLast();
    boolean one = n.size() == 1 && w.days().getFirst() == 1;
    return numbers + (w.workingDays() ? " working" : "") + (one ? " day" : " days");
  }

  private static void takingPart(StringBuilder b, String shortName, String id, String name) {
    b.append("  ").append(shortName);
    if (!idOf(shortName).equals(id)) b.append(" [").append(id(id)).append(']');
    b.append(": ").append(text(name)).append('\n');
  }

  /** The short name a lane or party is written with: its own, or one made from its id. */
  private static String shortName(String given, String id, Set<String> taken) {
    String base = given != null ? given : id(id).toLowerCase(Locale.ROOT).replace('_', '-');
    if (!base.matches("[^\\s:\\[\\]#]+")) base = "someone";
    String shortName = base;
    for (int n = 2; !taken.add(shortName); n++) shortName = base + "-" + n;
    return shortName;
  }

  private static String step(Step w, Map<String, String> laneShort, Map<String, String> partyShort) {
    if (w.refusal() != null && w.refusal().isBlank()) {
      throw new IllegalArgumentException("\"" + w.name() + "\" names a refusal without a name");
    }
    return verb(w, laneShort, partyShort) + ": " + named(w.name(), w.id());
  }

  private static String other(Step w, Map<String, String> laneShort, Map<String, String> partyShort) {
    if (!w.first().isEmpty() || w.canRepeat() || w.refusal() != null) {
      throw new IllegalArgumentException("\"" + w.name() + "\" leaves the process where it is, so it has no \"first\", \"can repeat\" or \"can refuse\"");
    }
    return step(w, laneShort, partyShort);
  }

  private static String verb(Step w, Map<String, String> laneShort, Map<String, String> partyShort) {
    String lane = shortOf(laneShort, w.lane(), "lane");
    return switch (w.kind()) {
      case DO -> lane + " do";
      case SEND_TO -> lane + " send to " + shortOf(partyShort, w.party(), "party");
      case HEAR_FROM -> lane + " hear from " + shortOf(partyShort, w.party(), "party");
    };
  }

  private static String shortOf(Map<String, String> shortNames, String id, String what) {
    String s = shortNames.get(id);
    if (s == null) throw new IllegalArgumentException("there is no " + what + " \"" + id + "\"");
    return s;
  }

  private static String named(String name, String id) {
    String written = text(name);
    if (!idOf(name).equals(id) || NAME_AND_ID.matcher(name).matches()) {
      written += " [" + id(id) + "]";
    }
    return written;
  }

  private static String id(String id) {
    if (id == null || !id.matches("[A-Za-z0-9_.-]+")) {
      throw new IllegalArgumentException("the id \"" + id + "\" cannot be written in Peck: an id is letters, digits, \"_\", \".\" and \"-\"");
    }
    return id;
  }

  /** Words that run to the end of a line: never empty, never a line break, no spaces at either end. */
  private static String text(String s) {
    if (s == null || s.isEmpty() || !s.equals(s.strip()) || s.contains("\n") || s.contains("\r")) {
      throw new IllegalArgumentException("\"" + s + "\" cannot be written on one Peck line");
    }
    return s;
  }
}
