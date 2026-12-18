package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Processes kept somewhere else, named with {@code -Dmore=<folder>}: each JSON definition
 * there is read, written as Peck, read back and written as JSON, and must come out as the
 * same definition. Skipped when no folder is named.
 *
 * <p>Run it as {@code mvn test -Dmore=/path/to/your/processes} to prove Peck can carry
 * every process you already have.
 */
class MoreProcessesTest {

  @TestFactory
  Stream<DynamicTest> everyProcessSurvivesPeck() throws IOException {
    String more = System.getProperty("more", "");
    assumeTrue(!more.isBlank(), "no folder of more processes was named");
    List<Path> files;
    try (Stream<Path> list = Files.list(Path.of(more))) {
      files = list.filter(f -> f.toString().endsWith(".json")).sorted().toList();
    }
    List<String> unchanged = new ArrayList<>();
    List<DynamicTest> tests = new ArrayList<>();
    for (Path file : files) {
      tests.add(DynamicTest.dynamicTest(file.getFileName().toString(), () -> {
        String original = Files.readString(file);
        Definition d = Peck.read(file);
        String json = Peck.toJson(d);
        String peck = Peck.toPeck(d);
        Definition back = Peck.readPeck(peck, file + " as Peck");
        assertEquals(json, Peck.toJson(back), "through Peck and back, it is the same JSON");
        assertEquals(peck, Peck.toPeck(back), "its Peck, read and written again, is unchanged");
        assertEquals(sameMeaning(Json.read(original)), sameMeaning(Json.read(json)),
            "written out, it says exactly what the file it was read from says");
        if (original.equals(json)) unchanged.add(file.getFileName().toString());
      }));
    }
    tests.add(DynamicTest.dynamicTest("how many come out byte for byte", () ->
        System.out.println(unchanged.size() + " of " + files.size()
            + " come back byte for byte; the rest differ only in the order of keys or in lists"
            + " and numbers left at their defaults")));
    return tests.stream();
  }

  /** The definition with what is left out filled in: no checklist, no parties, one reminder. */
  @SuppressWarnings("unchecked")
  static Object sameMeaning(Object v) {
    if (v instanceof Map<?, ?> m) {
      Map<String, Object> out = new java.util.HashMap<>();
      ((Map<String, Object>) m).forEach((k, x) -> out.put(k, sameMeaning(x)));
      if (out.containsKey("phases")) {
        out.putIfAbsent("parties", List.of());
        out.putIfAbsent("reminders", List.of());
      }
      if (out.containsKey("kind") && out.containsKey("lane")) {
        out.putIfAbsent("checklist", List.of());
        if (Boolean.FALSE.equals(out.get("mayRepeat"))) out.remove("mayRepeat");
      }
      if (out.containsKey("anchor")) out.putIfAbsent("escalation", 1L);
      if (out.containsKey("phase") && "FORWARD".equals(out.get("counts"))) out.remove("counts");
      return out;
    }
    if (v instanceof List<?> l) return l.stream().map(MoreProcessesTest::sameMeaning).toList();
    return v;
  }
}
