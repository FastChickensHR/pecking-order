package com.fastchickenshr.peckingorder;

import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Phase;
import com.fastchickenshr.peckingorder.Definition.Reminder;
import com.fastchickenshr.peckingorder.Definition.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writing the parts of a process's entry that the process already says, from the same process
 * the picture is drawn from, so the words and the picture never drift apart: its Steps, and the
 * Reminders it owns. Everything else in the entry is a person's to write.
 *
 * <p>Ported line for line from the JavaScript that first wrote these words; each example's entry
 * holds it to them.
 */
final class Entry {
  private Entry() {}

  static final Pattern BEGIN = Pattern.compile("<!-- steps:begin[\\s\\S]*?-->");
  static final String END = "<!-- steps:end -->";
  static final Pattern REMINDERS_BEGIN = Pattern.compile("<!-- reminders:begin[\\s\\S]*?-->");
  static final String REMINDERS_END = "<!-- reminders:end -->";

  /** The Steps section: each phase in order, what is true in it, and what moves it on. */
  static String steps(Definition d, String definitionFile) {
    List<String> lines = new ArrayList<>();
    lines.add("<!-- steps:begin — written by the drawing command from " + definitionFile
        + "; do not edit between the markers -->");
    List<Phase> phases = d.phases();
    for (int i = 0; i < phases.size(); i++) {
      Phase phase = phases.get(i);
      Phase next = i + 1 < phases.size() ? phases.get(i + 1) : null;
      lines.add((i + 1) + ". **" + phase.name() + "** — " + sentence(phase.means()));
      Step entering = phase.startsWhen();
      if (entering != null && entering.kind() == Step.Kind.SEND_TO) {
        lines.add("   - " + partyName(d, entering.party()) + " answers here.");
      }
      for (Step work : phase.also()) {
        lines.add("   - **" + work.name() + "**" + how(d, work) + " can be done here and leaves the process in **" + phase.name() + "**.");
      }
      for (Step work : phase.stopWhen()) {
        lines.add("   - **" + work.name() + "**" + how(d, work) + " can be done here and ends the process.");
      }
      for (Named outcome : phase.canEndWith()) {
        lines.add("   - It can also end here, in a way nobody chose: **" + outcome.name() + "**.");
      }
      if (next == null) {
        lines.add("   - The end of this process.");
        continue;
      }
      if (next.startsOn() != null) {
        lines.add("   - Nobody's turn: **" + next.startsOn().name() + "** arrives, and the process enters **" + next.name() + "**.");
        continue;
      }
      Step action = next.startsWhen();
      lines.add("   - Whose turn: " + laneName(d, action.lane()) + ".");
      if (!action.first().isEmpty()) {
        lines.add("   - Checklist, in order: "
            + String.join(" → ", action.first().stream().map(Named::name).toList()) + ".");
      }
      lines.add("   - **" + action.name() + "**" + how(d, action) + " enters **" + next.name() + "**."
          + (action.canRepeat() ? " It may be taken again." : ""));
      if (action.refusal() != null && !action.refusal().isEmpty()) {
        lines.add("   - Refusing — **" + action.refusal() + "** — returns the process to **" + phases.get(i - 1).name() + "**.");
      }
    }
    lines.add(END);
    return String.join("\n", lines);
  }

  /** The Reminders section: one line for each reminder the process owns. */
  static String reminders(Definition d, String definitionFile) {
    List<String> lines = new ArrayList<>();
    lines.add("<!-- reminders:begin — written by the drawing command from " + definitionFile
        + "; do not edit between the markers -->");
    if (d.reminders().isEmpty()) lines.add("This process owns no reminders.");
    for (Reminder r : d.reminders()) {
      Phase phase = d.phases().stream().filter(p -> p.id().equals(r.phase())).findFirst().orElseThrow();
      String counting = r.beforeItStarts()
          ? "counts back to the day **" + phase.name() + "** begins"
          : "counts from the day **" + phase.name() + "** begins";
      lines.add("- **" + r.name() + "** — " + counting + "; " + laneName(d, r.lane()) + " "
          + (r.waits() == null ? heard(r.times()) : heard(r)) + ".");
    }
    lines.add(REMINDERS_END);
    return String.join("\n", lines);
  }

  /**
   * The entry with its Steps and Reminders written between their markers, everything else left
   * as it is.
   *
   * @throws IllegalArgumentException when the entry has no markers for one of them
   */
  static String fill(String markdown, Definition d, String definitionFile, String entryFile, String entryTemplate) {
    String withSteps = between(markdown, steps(d, definitionFile), entryFile, BEGIN, END, "Steps", "steps", entryTemplate);
    return between(withSteps, reminders(d, definitionFile), entryFile, REMINDERS_BEGIN, REMINDERS_END,
        "Reminders", "reminders", entryTemplate);
  }

  private static String between(String markdown, String block, String entryFile, Pattern begin, String end,
      String section, String marker, String entryTemplate) {
    Matcher m = begin.matcher(markdown);
    int start = m.find() ? m.start() : -1;
    int stop = markdown.indexOf(end);
    if (start == -1 || stop == -1 || stop < start) {
      throw new IllegalArgumentException(entryFile + ": no " + section + " section to write. The entry needs a line \"<!-- "
          + marker + ":begin ... -->\" and a line \"" + end + "\""
          + (entryTemplate == null || entryTemplate.isEmpty() ? "" : "; copy them from " + entryTemplate) + ".");
    }
    return markdown.substring(0, start) + block + markdown.substring(stop + end.length());
  }

  /** A lane is a group of people, so it is always "are reminded". */
  private static String heard(int n) {
    if (n <= 1) return "are reminded once";
    List<String> words = List.of("once", "twice", "three times", "four times", "five times", "six times",
        "seven times", "eight times", "nine times");
    return "are reminded " + (n - 1 < words.size() ? words.get(n - 1) : n + " times") + ", each after longer than the last";
  }

  /** With its waits: "are reminded three times: after 2, 5 and 10 working days". */
  private static String heard(Reminder r) {
    String times = r.times() == 1 ? "once" : heard(r.times()).replace("are reminded ", "").replace(", each after longer than the last", "");
    String waits = PeckForm.waitWords(r.waits());
    return "are reminded " + times + (r.beforeItStarts() ? ": " + waits + " before" : ": after " + waits);
  }

  private static String how(Definition d, Step step) {
    return switch (step.kind()) {
      case SEND_TO -> " — a message to " + lowerLead(partyName(d, step.party())) + " —";
      case HEAR_FROM -> " — an answer from " + lowerLead(partyName(d, step.party())) + " —";
      case DO -> "";
    };
  }

  private static final Pattern EDGES = Pattern.compile(
      "^[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+"
          + "|[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+$");

  /** The words as a sentence: a full stop added unless they already end in one. */
  private static String sentence(String text) {
    String t = EDGES.matcher(text).replaceAll("");
    return t.matches("[\\s\\S]*[.!?]") ? t : t + ".";
  }

  private static String laneName(Definition d, String id) {
    return lowerLead(d.lanes().stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow().name());
  }

  private static String partyName(Definition d, String id) {
    return d.parties().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().name();
  }

  private static String lowerLead(String name) {
    return name.matches("^(The|A|An) [\\s\\S]*") ? Character.toLowerCase(name.charAt(0)) + name.substring(1) : name;
  }
}
