package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * The Java layout writes the very laid-out file the JavaScript layout writes, and every
 * laid-out file is what docs/laid-out-process.schema.json says it is.
 */
class LayoutTest {
  static final Path EXAMPLES = ExamplesTest.EXAMPLES;
  static final Path LAID_OUT = EXAMPLES.resolve("laid-out");
  static final Path SCHEMA = EXAMPLES.resolveSibling("docs").resolve("laid-out-process.schema.json");

  @TestFactory
  Stream<DynamicTest> eachExampleIsLaidOutAsTheJavaScriptLaysItOut() throws IOException {
    List<String> names = ExamplesTest.names();
    assertFalse(names.isEmpty());
    return names.stream().map(name -> DynamicTest.dynamicTest(name, () -> {
      String want = Files.readString(LAID_OUT.resolve(name + ".json"));
      assertEquals(want, Peck.layOut(Peck.read(EXAMPLES.resolve(name + ".json"))), "from its JSON");
      assertEquals(want, Peck.layOut(Peck.read(EXAMPLES.resolve(name + ".peck"))), "from its Peck");
    }));
  }

  @TestFactory
  Stream<DynamicTest> everyLaidOutFileIsWhatTheSchemaSays() throws Exception {
    Object schema = Json.read(Files.readString(SCHEMA));
    List<Path> files;
    try (Stream<Path> list = Files.list(LAID_OUT)) {
      files = list.sorted().toList();
    }
    assertFalse(files.isEmpty());
    return files.stream().map(file -> DynamicTest.dynamicTest(file.getFileName().toString(), () -> {
      List<String> wrong = new ArrayList<>();
      Schema.check(schema, schema, Json.read(Files.readString(file)), "", wrong);
      assertEquals(List.of(), wrong);
    }));
  }

  @Test
  void theSchemaNoticesAWrongFile() throws Exception {
    Object schema = Json.read(Files.readString(SCHEMA));
    Json.Obj file = (Json.Obj) Json.read(Files.readString(LAID_OUT.resolve("publishing-an-article.json")));
    file.put("colour", "red");
    ((Json.Obj) ((List<?>) file.get("nodes")).getFirst()).put("kind", "triangle");
    List<String> wrong = new ArrayList<>();
    Schema.check(schema, schema, file, "", wrong);
    assertEquals(List.of("/colour is not allowed", "/nodes/0/kind is not one of the values allowed"),
        wrong.stream().sorted().toList());
  }

  @Test
  void aCharacterTheLetteringDoesNotCarry() throws NotDrawableException {
    Definition d = Peck.readPeck("""
        process Sending a parcel ✈

        lanes
          sender: The sender

        phase Sent
          means: It is on its way
        """, "test.peck");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Peck.layOut(d));
    assertTrue(e.getMessage().contains("does not carry \"✈\" (character 9992)"), e.getMessage());
  }

  @Test
  void numbersAreWrittenAsJavaScriptWritesThem() {
    assertEquals("12", Json.number(12.0));
    assertEquals("0", Json.number(-0.0));
    assertEquals("1785.2797500000001", Json.number(1785.2797500000001));
    assertEquals("0.1", Json.number(0.1));
    assertEquals("0.30000000000000004", Json.number(0.1 + 0.2));
    assertEquals("0.000001", Json.number(0.000001));
    assertEquals("1e-7", Json.number(1e-7));
    assertEquals("1.5e-7", Json.number(1.5e-7));
    assertEquals("1e+21", Json.number(1e21));
    assertEquals("123456789012", Json.number(123456789012.0));
    assertEquals("1.23e-18", Json.number(123e-20));
  }

  @TestFactory
  Stream<DynamicTest> moreProcessesAreLaidOutAsTheJavaScriptLaysThemOut() throws IOException {
    String more = System.getProperty("more", "");
    String laidOut = System.getProperty("moreLaidOut", "");
    org.junit.jupiter.api.Assumptions.assumeTrue(!more.isBlank() && !laidOut.isBlank(),
        "no folder of more processes and their laid-out files was named");
    List<Path> files;
    try (Stream<Path> list = Files.list(Path.of(more))) {
      files = list.filter(f -> f.toString().endsWith(".json")).sorted().toList();
    }
    return files.stream().map(file -> DynamicTest.dynamicTest(file.getFileName().toString(), () ->
        assertEquals(Files.readString(Path.of(laidOut).resolve(file.getFileName())),
            Peck.layOut(Peck.read(file)))));
  }

  /** Just enough of JSON Schema to hold a laid-out file to its description. */
  static final class Schema {
    @SuppressWarnings("unchecked")
    static void check(Object root, Object schema, Object value, String at, List<String> wrong) {
      Map<String, Object> s = (Map<String, Object>) schema;
      if (s.containsKey("$ref")) {
        Object target = root;
        for (String part : ((String) s.get("$ref")).substring(2).split("/")) {
          target = ((Map<String, Object>) target).get(part);
        }
        check(root, target, value, at, wrong);
      }
      if (s.containsKey("oneOf")) {
        int fit = 0;
        for (Object option : (List<Object>) s.get("oneOf")) {
          List<String> tried = new ArrayList<>();
          check(root, option, value, at, tried);
          if (tried.isEmpty()) fit++;
        }
        if (fit != 1) wrong.add(at + " fits " + fit + " of the options, not one");
      }
      if (s.containsKey("const") && !s.get("const").equals(value)) wrong.add(at + " is not " + s.get("const"));
      if (s.containsKey("enum") && !((List<Object>) s.get("enum")).contains(value)) {
        wrong.add(at + " is not one of the values allowed");
      }
      String type = (String) s.get("type");
      if (type != null) {
        boolean ok = switch (type) {
          case "object" -> value instanceof Map;
          case "array" -> value instanceof List;
          case "string" -> value instanceof String;
          case "number" -> value instanceof Number;
          case "null" -> value == null;
          default -> throw new IllegalStateException("the schema uses " + type);
        };
        if (!ok) {
          wrong.add(at + " is not " + type);
          return;
        }
      }
      if (value instanceof Map<?, ?> m) {
        Map<String, Object> props = (Map<String, Object>) s.getOrDefault("properties", Map.of());
        for (Object key : (List<Object>) s.getOrDefault("required", List.of())) {
          if (!m.containsKey(key)) wrong.add(at + "/" + key + " is missing");
        }
        for (Map.Entry<?, ?> e : m.entrySet()) {
          Object inner = props.get(e.getKey());
          if (inner != null) check(root, inner, e.getValue(), at + "/" + e.getKey(), wrong);
          else if (Boolean.FALSE.equals(s.get("additionalProperties"))) wrong.add(at + "/" + e.getKey() + " is not allowed");
        }
      }
      if (value instanceof List<?> l) {
        if (s.containsKey("minItems") && l.size() < ((Long) s.get("minItems"))) wrong.add(at + " has too few items");
        if (s.containsKey("maxItems") && l.size() > ((Long) s.get("maxItems"))) wrong.add(at + " has too many items");
        if (s.containsKey("items")) {
          for (int i = 0; i < l.size(); i++) check(root, s.get("items"), l.get(i), at + "/" + i, wrong);
        }
      }
    }
  }
}
