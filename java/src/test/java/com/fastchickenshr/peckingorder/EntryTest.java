package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** Java writes every entry's Steps and Reminders in the very words the JavaScript writes. */
class EntryTest {
  static final Path EXAMPLES = ExamplesTest.EXAMPLES;

  @TestFactory
  Stream<DynamicTest> eachExamplesEntryIsAlreadyWhatJavaWrites() throws IOException {
    return ExamplesTest.names().stream().map(name -> DynamicTest.dynamicTest(name, () -> {
      String entry = Files.readString(EXAMPLES.resolve(name + ".md"));
      // The command reads the Peck, so the entry names the Peck file.
      String file = name + ".peck";
      assertEquals(entry, Peck.fillEntry(entry, Peck.read(EXAMPLES.resolve(file)), file, name + ".md", ""), "from its Peck");
      assertEquals(entry, Peck.fillEntry(entry, Peck.read(EXAMPLES.resolve(name + ".json")), file, name + ".md", ""), "from its JSON");
    }));
  }

  @Test
  void anEntryWithoutMarkersIsRefused() throws Exception {
    Definition d = Peck.read(EXAMPLES.resolve("publishing-an-article.json"));
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> Peck.fillEntry("# Publishing\n", d, "publishing-an-article.json", "publishing.md", "TEMPLATE.md"));
    assertEquals("publishing.md: no Steps section to write. The entry needs a line \"<!-- steps:begin ... -->\""
        + " and a line \"<!-- steps:end -->\"; copy them from TEMPLATE.md.", e.getMessage());
  }

  @Test
  void aProcessWithNoRemindersSaysSo() throws Exception {
    Definition d = Peck.readPeck("process Saying hello\n\nlanes\n  you: You\n\nphase Said\n  means: Hello was said\n", "test.peck");
    assertEquals(List.of(
        "<!-- reminders:begin — written by the drawing command from x.json; do not edit between the markers -->",
        "This process owns no reminders.",
        "<!-- reminders:end -->"), Peck.remindersInWords(d, "x.json").lines().toList());
  }

  /** With -Dmore=<folder>: every entry beside a definition there is already what Java writes. */
  @TestFactory
  Stream<DynamicTest> moreEntriesAreAlreadyWhatJavaWrites() throws IOException {
    String more = System.getProperty("more", "");
    assumeTrue(!more.isBlank(), "no folder of more processes was named");
    List<Path> files;
    try (Stream<Path> list = Files.list(Path.of(more))) {
      files = list.filter(f -> f.toString().endsWith(".json")).sorted().toList();
    }
    return files.stream().map(file -> DynamicTest.dynamicTest(file.getFileName().toString(), () -> {
      String name = file.getFileName().toString();
      Path entryFile = file.resolveSibling(name.replaceAll("\\.json$", ".md"));
      String entry = Files.readString(entryFile);
      assertEquals(entry, Peck.fillEntry(entry, Peck.read(file), name, entryFile.getFileName().toString(), ""));
    }));
  }
}
