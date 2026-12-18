package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fastchickenshr.peckingorder.CaseNow.Due;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * A year of days on each example, as a program would run it: people act on the days the story
 * says, and every morning the program asks what is due, sends it and records it. What happened is
 * written as a diary, and held to the diary in {@code src/test/resources/a-year/}, written out by
 * hand from the process.
 *
 * <p>Run with {@code -Da-year.write} to write the diaries afresh, then read every line before
 * keeping them.
 */
class AYearTest {
  static final ZoneId ZONE = ZoneId.of("Europe/Lisbon");
  static final LocalDate FIRST = LocalDate.of(2027, 1, 4); // a Monday
  static final Path DIARIES = Path.of("src", "test", "resources", "a-year");

  /** What people do, by day of the year (0 is the first), each for one Case. */
  static final class Story {
    final Map<Integer, List<Object[]>> days = new TreeMap<>();

    Story on(int day, String caseId, Act act) {
      days.computeIfAbsent(day, d -> new ArrayList<>()).add(new Object[] {caseId, act});
      return this;
    }

    Story start(int day, String caseId) {
      days.computeIfAbsent(day, d -> new ArrayList<>()).add(new Object[] {caseId, null});
      return this;
    }
  }

  static String diary(String example, Story story) throws Exception {
    Runner runner = Runner.of(Peck.read(Path.of("..", "examples", example + ".peck")));
    CasesTest.TestClock clock = new CasesTest.TestClock();
    InMemoryCaseStore store = new InMemoryCaseStore();
    Cases cases = new Cases(runner, store, clock);
    StringBuilder out = new StringBuilder();
    Map<String, String> was = new LinkedHashMap<>();

    for (int day = 0; day < 365; day++) {
      LocalDate date = FIRST.plusDays(day);
      List<String> lines = new ArrayList<>();
      clock.now = at(date, 9);
      for (Object[] a : story.days.getOrDefault(day, List.of())) {
        String id = (String) a[0];
        Act act = (Act) a[1];
        Outcome o = act == null ? cases.start(id, ZONE) : cases.act(id, act);
        lines.add(id + ": " + words(act) + switch (o) {
          case Outcome.Recorded r -> "";
          case Outcome.Refused r -> " — refused: " + r.why();
        });
      }
      clock.now = at(date, 10);
      for (Due d : cases.due()) {
        cases.reminded(d);
        String lane = runner.process().lanes().stream()
            .filter(l -> l.id().equals(d.reminder().lane())).findFirst().orElseThrow().shortName();
        lines.add(d.caseId() + ": reminded " + lane
            + ", \"" + d.reminder().name() + "\", " + d.time() + " of " + d.reminder().times()
            + (d.passedOver().isEmpty() ? "" : ", passing over " + d.passedOver()));
      }
      for (String id : store.cases()) {
        CaseNow now = cases.now(id);
        String state = now.phase().name()
            + (now.over() ? now.endedWith().map(e -> ", ended with \"" + nameOf(runner.process(), e) + "\"").orElse(", the end")
                : now.whoseTurn().map(l -> ", " + l.shortName() + "'s turn").orElse(""));
        if (!state.equals(was.get(id))) lines.add(id + " is in " + state);
        was.put(id, state);
      }
      if (lines.isEmpty()) continue;
      out.append(date).append(' ')
          .append(date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)).append('\n');
      for (String line : lines) out.append("  ").append(line).append('\n');
    }
    return out.toString();
  }

  static String nameOf(Definition d, String id) {
    for (Definition.Phase p : d.phases()) {
      List<Definition.Step> steps = new ArrayList<>(p.also());
      steps.addAll(p.stopWhen());
      for (Definition.Step st : steps) if (st.id().equals(id)) return st.name();
      for (Definition.Named n : p.canEndWith()) if (n.id().equals(id)) return n.name();
    }
    return id;
  }

  static Instant at(LocalDate day, int hour) {
    return day.atTime(LocalTime.of(hour, 0)).atZone(ZONE).toInstant();
  }

  static String words(Act act) {
    return switch (act) {
      case null -> "started";
      case Act.Take t -> t.by() + " (" + t.lane() + ") took \"" + t.step() + "\"";
      case Act.Refuse r -> r.by() + " (" + r.lane() + ") refused \"" + r.step() + "\": " + r.reason();
      case Act.HearFrom h -> "heard from " + h.party() + (h.about() == null ? "" : " about \"" + h.about() + "\"");
      case Act.CheckOff c -> "checked off \"" + c.item() + "\"";
      case Act.SetDate d -> "\"" + d.date() + "\" set for " + d.day();
      case Act.End e -> "ended: \"" + e.ending() + "\"";
    };
  }

  static void check(String example, Story story) throws Exception {
    String diary = diary(example, story);
    Path file = DIARIES.resolve(example + ".txt");
    if (System.getProperty("a-year.write") != null) {
      Files.createDirectories(DIARIES);
      Files.writeString(file, diary, StandardCharsets.UTF_8);
    }
    assertEquals(Files.readString(file, StandardCharsets.UTF_8), diary, example);
  }

  @Test
  void aYearOfExpenseClaims() throws Exception {
    check("approving-an-expense-claim", new Story()
        // claim-1: submitted, sent back, submitted again, approved after a reminder, paid.
        .start(0, "claim-1")
        .on(0, "claim-1", Act.take("Submit the claim", "claimant", "kim"))
        .on(0, "claim-1", Act.checkOff("Attach the receipts"))
        .on(1, "claim-1", Act.checkOff("Say what it was for"))
        .on(1, "claim-1", Act.take("Submit the claim", "claimant", "kim"))
        .on(4, "claim-1", Act.take("Remind the approver", "claimant", "kim"))
        .on(7, "claim-1", Act.refuse("Approve the claim", "approver", "ash", "The taxi receipt is missing"))
        .on(8, "claim-1", Act.take("Submit the claim", "claimant", "kim"))
        .on(11, "claim-1", Act.take("Pay the claim", "finance", "lou"))
        .on(14, "claim-1", Act.take("Approve the claim", "approver", "ash"))
        .on(15, "claim-1", Act.take("Pay the claim", "finance", "lou"))
        // claim-2: discarded while drafting.
        .start(30, "claim-2")
        .on(31, "claim-2", Act.take("Discard the claim", "claimant", "kim"))
        .on(32, "claim-2", Act.checkOff("Attach the receipts"))
        // claim-3: submitted, and the approver never answers: two reminders, then quiet all year.
        .start(60, "claim-3")
        .on(60, "claim-3", Act.checkOff("Attach the receipts"))
        .on(60, "claim-3", Act.checkOff("Say what it was for"))
        .on(60, "claim-3", Act.take("Submit the claim", "claimant", "kim")));
  }

  @Test
  void aYearOfArticles() throws Exception {
    check("publishing-an-article", new Story()
        // article-1: handed in twice, scheduled for a day, the day moved, the proofread
        // reminder moving with it, published.
        .start(0, "article-1")
        .on(0, "article-1", Act.checkOff("Write a headline"))
        .on(0, "article-1", Act.take("Hand in the draft", "writer", "sam"))
        .on(2, "article-1", Act.take("Hand in the draft", "writer", "sam"))
        .on(3, "article-1", Act.setDate("The publication day arrives", FIRST.plusDays(11)))
        .on(3, "article-1", Act.take("Accept and schedule", "editor", "eli"))
        .on(4, "article-1", Act.setDate("The publication day arrives", FIRST.plusDays(18)))
        // article-2: sent back for changes, handed in again, scheduled, then dropped.
        .start(40, "article-2")
        .on(40, "article-2", Act.checkOff("Write a headline"))
        .on(41, "article-2", Act.take("Hand in the draft", "writer", "sam"))
        .on(43, "article-2", Act.refuse("Accept and schedule", "editor", "eli", "Too long"))
        .on(44, "article-2", Act.take("Drop the article", "editor", "eli"))
        .on(45, "article-2", Act.take("Hand in the draft", "writer", "sam"))
        .on(46, "article-2", Act.take("Accept and schedule", "editor", "eli"))
        .on(47, "article-2", Act.take("Drop the article", "editor", "eli")));
  }

  @Test
  void aYearOfParcelReturns() throws Exception {
    check("returning-a-parcel", new Story()
        // parcel-1: approved, collection booked, a quiet courier, then the parcel arrives back.
        .start(0, "parcel-1")
        .on(0, "parcel-1", Act.take("Approve the return", "support", "jo"))
        .on(0, "parcel-1", Act.checkOff("Check it was bought in the last 30 days"))
        .on(0, "parcel-1", Act.take("Approve the return", "support", "jo"))
        .on(1, "parcel-1", Act.take("Book a collection", "support", "jo"))
        .on(2, "parcel-1", Act.hearFrom("courier", "Book a collection"))
        .on(4, "parcel-1", Act.take("Change the collection day", "customer", "pat"))
        .on(9, "parcel-1", Act.hearFrom("courier", "The parcel arrived back"))
        // parcel-2: the courier cannot find the address.
        .start(100, "parcel-2")
        .on(100, "parcel-2", Act.checkOff("Check it was bought in the last 30 days"))
        .on(100, "parcel-2", Act.take("Approve the return", "support", "jo"))
        .on(101, "parcel-2", Act.take("Book a collection", "support", "jo"))
        .on(102, "parcel-2", Act.end("The courier could not find the address"))
        // parcel-3: the customer cancels.
        .start(200, "parcel-3")
        .on(200, "parcel-3", Act.take("Cancel the return", "customer", "pat")));
  }
}
