package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The command lays out a folder of processes and keeps each entry's Steps and Reminders up to date. */
class CommandTest {
  @TempDir Path dir;
  Path folder;
  Path laidOut;
  final ByteArrayOutputStream out = new ByteArrayOutputStream();
  final ByteArrayOutputStream err = new ByteArrayOutputStream();

  @BeforeEach
  void copyTheExamples() throws IOException {
    folder = dir.resolve("examples");
    laidOut = dir.resolve("laid-out");
    Files.createDirectories(folder);
    try (Stream<Path> files = Files.list(ExamplesTest.EXAMPLES)) {
      for (Path f : files.filter(Files::isRegularFile).toList()) Files.copy(f, folder.resolve(f.getFileName()));
    }
  }

  int run(String... args) {
    return Command.run(args, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
  }

  String said() {
    return out.toString(StandardCharsets.UTF_8) + err.toString(StandardCharsets.UTF_8);
  }

  @Test
  void theExamplesAreUpToDate() throws IOException {
    assertEquals(0, run(folder.toString(), "--laid-out", laidOut.toString(), "--check"), said());
    assertTrue(said().contains("Every entry is up to date (3 processes)"), said());
    for (String name : ExamplesTest.names()) {
      assertEquals(Files.readString(ExamplesTest.EXAMPLES.resolve("laid-out").resolve(name + ".json")),
          Files.readString(laidOut.resolve(name + ".json")));
    }
  }

  @Test
  void aStaleEntryIsSaidAndThenWritten() throws IOException {
    Path entry = folder.resolve("publishing-an-article.md");
    Files.writeString(entry, Files.readString(entry).replace("**Writing**", "**Drafting**"));
    assertEquals(1, run(folder.toString(), "--laid-out", laidOut.toString(), "--check"));
    assertTrue(said().contains("publishing-an-article.md"), said());
    assertEquals(0, run(folder.toString(), "--laid-out", laidOut.toString()));
    assertEquals(Files.readString(ExamplesTest.EXAMPLES.resolve("publishing-an-article.md")), Files.readString(entry));
  }

  @Test
  void aProcessThatCannotBeDrawnIsRefusedWithItsLine() throws IOException {
    Files.writeString(folder.resolve("broken.peck"), "process Broken\n\nlanes\n  a: A\n\nphase One\n  means: x\n\nphase Two\n  means: y\n");
    Files.writeString(folder.resolve("broken.md"), "<!-- steps:begin -->\n<!-- steps:end -->\n<!-- reminders:begin -->\n<!-- reminders:end -->\n");
    assertEquals(1, run(folder.toString(), "--laid-out", laidOut.toString()));
    assertTrue(said().contains("broken.peck:9: phase \"Two\" has no \"starts\" line"), said());
  }

  @Test
  void twoFormsThatDisagreeAreRefused() throws IOException {
    Path json = folder.resolve("publishing-an-article.json");
    Files.writeString(json, Files.readString(json).replace("The article is out", "The article is printed"));
    assertEquals(1, run(folder.toString(), "--laid-out", laidOut.toString(), "--check"));
    assertTrue(said().contains("say different things"), said());
  }

  @Test
  void anEntryIsNeeded() throws IOException {
    Files.delete(folder.resolve("returning-a-parcel.md"));
    Path settings = dir.resolve("settings.json");
    Files.writeString(settings, "{\"entryTemplate\": \"TEMPLATE.md\"}");
    assertEquals(1, run(folder.toString(), "--laid-out", laidOut.toString(), "--settings", settings.toString()));
    assertTrue(said().contains("has no entry beside it. Copy TEMPLATE.md to returning-a-parcel.md first."), said());
  }

  @Test
  void settingsForBpmnFilesAreRefused() throws IOException {
    Path settings = dir.resolve("settings.json");
    Files.writeString(settings, "{\"targetNamespace\": \"urn:x\"}");
    assertEquals(1, run(folder.toString(), "--laid-out", laidOut.toString(), "--settings", settings.toString()));
    assertTrue(said().contains("no longer writes BPMN files"), said());
  }

  @Test
  void theCornerWordsComeFromTheSettings() throws IOException {
    Path settings = dir.resolve("settings.json");
    Files.writeString(settings, "{\"cornerWords\": \"Drawn from the handbook\", \"colour\": {\"accent\": \"#123456\"}}");
    assertEquals(0, run(folder.toString(), "--laid-out", laidOut.toString(), "--settings", settings.toString(), "--only", "publishing-an-article"));
    assertTrue(Files.readString(laidOut.resolve("publishing-an-article.json")).contains("Drawn from the handbook, as of 2026-12-17"));
    assertEquals(1, Files.list(laidOut).count());
  }

  @Test
  void askedWrongly() {
    assertEquals(2, run(folder.toString()));
    assertTrue(said().contains("--laid-out"), said());
    assertEquals(2, run(folder.toString(), "--laid-out", "x", "--colour"));
  }
}
