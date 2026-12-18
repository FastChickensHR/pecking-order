package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** Every example is written in Peck beside its JSON, and the two say the same thing. */
class ExamplesTest {
  static final Path EXAMPLES = Path.of(System.getProperty("examples", "../examples"));

  static List<String> names() throws IOException {
    try (Stream<Path> files = Files.list(EXAMPLES)) {
      return files.map(f -> f.getFileName().toString())
          .filter(f -> f.endsWith(".peck") || f.endsWith(".json"))
          .map(f -> f.substring(0, f.lastIndexOf('.')))
          .distinct().sorted().toList();
    }
  }

  @TestFactory
  Stream<DynamicTest> eachExampleSaysTheSameInBothForms() throws IOException {
    List<String> names = names();
    assertFalse(names.isEmpty(), "there are examples");
    return names.stream().map(name -> DynamicTest.dynamicTest(name, () -> {
      Path peck = EXAMPLES.resolve(name + ".peck");
      Path json = EXAMPLES.resolve(name + ".json");
      assertTrue(Files.exists(peck), name + " is written in Peck");
      assertTrue(Files.exists(json), name + " is written in JSON");
      String peckText = Files.readString(peck);
      String jsonText = Files.readString(json);
      assertEquals(jsonText, Peck.toJson(Peck.read(peck)), "its Peck, written as JSON, is its JSON file");
      assertEquals(peckText, Peck.toPeck(Peck.read(json)), "its JSON, written as Peck, is its Peck file");
    }));
  }

  @TestFactory
  Stream<DynamicTest> theGuidesWholeProcessIsAccepted() throws IOException {
    String guide = Files.readString(EXAMPLES.resolveSibling("docs").resolve("peck.md"));
    int start = guide.indexOf("```text\nprocess ") + "```text\n".length();
    String opening = guide.substring(start, guide.indexOf("```", start));
    return Stream.of(DynamicTest.dynamicTest("the guide's opening process", () -> {
      Definition d = Peck.readPeck(opening, "the guide");
      assertEquals(opening, Peck.toPeck(d), "written back as Peck, it is unchanged");
    }));
  }
}
