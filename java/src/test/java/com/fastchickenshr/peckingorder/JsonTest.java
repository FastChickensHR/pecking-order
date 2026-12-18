package com.fastchickenshr.peckingorder;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** JSON is written exactly as JavaScript's {@code JSON.stringify(value, null, 2)} writes it. */
class JsonTest {
  @Test
  void writesAsJavaScriptDoes() {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("words", "a \"quote\", a \\ backslash, a\ttab, a\nbreak, \u0001, é — and 🐔");
    m.put("lone", "\ud800");
    m.put("none", null);
    m.put("empty", List.of());
    m.put("nothing", Map.of());
    m.put("list", List.of(1, true));
    assertEquals("""
        {
          "words": "a \\"quote\\", a \\\\ backslash, a\\ttab, a\\nbreak, \\u0001, é — and 🐔",
          "lone": "\\ud800",
          "none": null,
          "empty": [],
          "nothing": {},
          "list": [
            1,
            true
          ]
        }
        """, Json.write(m));
  }

  @Test
  void readsWhatItWrites() throws Json.Unreadable {
    String text = "{\n  \"a\": [\n    \"xé\\n\",\n    -12,\n    false\n  ]\n}\n";
    assertEquals(text, Json.write(Json.read(text)));
    assertEquals("é", Json.read("\"\\u00e9\""));
  }
}
