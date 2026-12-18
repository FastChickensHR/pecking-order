package com.fastchickenshr.peckingorder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Measuring and breaking words, with no browser. Every box in a picture is sized to the words
 * inside it, so the layout has to know how wide words are before anything is drawn. Each face
 * the picture carries has a table of how wide every character it holds is; those are the very
 * numbers a reader's browser uses, because it is given the same face inside the picture.
 *
 * <p>A character the faces do not carry stops the layout and says which, and where, rather than
 * drawing a blank box.
 */
final class Lettering {
  private Lettering() {}

  /** The faces, by the name of their width table. */
  static final String DISPLAY = "archivo-700";
  static final String BODY = "public-sans-400";
  static final String BODY_STRONG = "public-sans-600";

  /** The sizes, in pixels, of each kind of words in a picture. */
  static final double PROCESS_NAME = 15;
  static final double LANE_NAME = 12;
  static final double PHASE_NAME = 13;
  static final double NODE = 12;
  static final double EDGE = 10.5;
  static final double CORNER = 11;

  private record Face(int unitsPerEm, Map<Integer, Integer> widths) {}

  private static final Map<String, Face> FACES = new ConcurrentHashMap<>();

  private static Face face(String name) {
    return FACES.computeIfAbsent(name, n -> {
      try (InputStream in = Lettering.class.getResourceAsStream("/fonts/" + n + ".json")) {
        if (in == null) throw new IllegalStateException("the width table " + n + ".json is missing");
        Json.Obj table = (Json.Obj) Json.read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        Map<Integer, Integer> widths = new HashMap<>();
        ((Json.Obj) table.get("widths")).forEach((cp, w) -> widths.put(Integer.parseInt(cp), ((Long) w).intValue()));
        return new Face(((Long) table.get("unitsPerEm")).intValue(), widths);
      } catch (IOException | Json.Unreadable e) {
        throw new IllegalStateException("the width table " + n + ".json cannot be read", e);
      }
    });
  }

  /** How wide {@code text} is, in pixels, at {@code size} in {@code faceName}. */
  static double measure(String text, String faceName, double size, String where) {
    Face f = face(faceName);
    long units = 0;
    for (int cp : text.codePoints().toArray()) {
      Integer w = f.widths().get(cp);
      if (w == null) {
        throw new IllegalArgumentException("The picture cannot be drawn: the lettering does not carry \""
            + Character.toString(cp) + "\" (character " + cp + ")"
            + (where.isEmpty() ? "" : " in \"" + where + "\"")
            + ". Write the words with characters the faces carry.");
      }
      units += w;
    }
    return ((double) units / f.unitsPerEm()) * size;
  }

  static double measure(String text, String faceName, double size) {
    return measure(text, faceName, size, "");
  }

  /** The white space JavaScript's {@code \s} means. */
  private static final String SPACE =
      "[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+";

  /**
   * {@code text} broken into as few lines as fit inside {@code maxWidth}, never breaking a
   * word. A single word wider than that is left on a line of its own.
   */
  static List<String> wrap(String text, String faceName, double size, double maxWidth) {
    List<String> lines = new ArrayList<>();
    String line = "";
    for (String word : text.split(SPACE)) {
      if (word.isEmpty()) continue;
      String next = line.isEmpty() ? word : line + " " + word;
      if (!line.isEmpty() && measure(next, faceName, size, text) > maxWidth) {
        lines.add(line);
        line = word;
      } else {
        line = next;
      }
    }
    if (!line.isEmpty()) lines.add(line);
    return lines.isEmpty() ? List.of("") : lines;
  }

  /** How wide the widest of the lines is. */
  static double widest(List<String> lines, String faceName, double size) {
    double w = 0;
    for (String line : lines) w = Math.max(w, measure(line, faceName, size));
    return w;
  }
}
