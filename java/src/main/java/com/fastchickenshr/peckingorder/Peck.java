package com.fastchickenshr.peckingorder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reading, checking and writing a process, in either of its two forms: Peck, for people, and
 * JSON, for programs. Both say the same things, so either can be turned into the other.
 *
 * <p>Reading always checks: a process that cannot be drawn honestly is refused with every
 * mistake found, each with its line.
 */
public final class Peck {
  private Peck() {}

  /** Reads a {@code .peck} or {@code .json} file, by its ending. */
  public static Definition read(Path file) throws IOException, NotDrawableException {
    String text = Files.readString(file, StandardCharsets.UTF_8);
    String name = file.getFileName().toString();
    if (name.endsWith(".peck")) return readPeck(text, file.toString());
    if (name.endsWith(".json")) return readJson(text, file.toString());
    throw new IllegalArgumentException(file + ": a process is a .peck or a .json file");
  }

  /** Reads Peck; {@code where} names the text in any mistakes found. */
  public static Definition readPeck(String text, String where) throws NotDrawableException {
    List<Problem> problems = new ArrayList<>();
    return checked(PeckForm.read(text, problems), problems, where);
  }

  /** Reads JSON; {@code where} names the text in any mistakes found. */
  public static Definition readJson(String text, String where) throws NotDrawableException {
    List<Problem> problems = new ArrayList<>();
    return checked(JsonForm.read(text, problems), problems, where);
  }

  private static Definition checked(Definition d, List<Problem> problems, String where)
      throws NotDrawableException {
    // Mistakes in how the file is written come first; until they are put right, what it
    // says cannot be trusted enough to check.
    if (problems.isEmpty() && d != null) problems.addAll(Checker.check(d));
    if (!problems.isEmpty()) {
      List<Problem> sorted = new ArrayList<>(problems);
      sorted.sort((a, b) -> Integer.compare(a.line(), b.line()));
      throw new NotDrawableException(where, sorted);
    }
    return d;
  }

  /** Every reason the process cannot be drawn honestly; none means it can be. */
  public static List<Problem> check(Definition d) {
    return Checker.check(d);
  }

  /** The process in Peck. */
  public static String toPeck(Definition d) {
    return PeckForm.write(d);
  }

  /** The process as JSON, in the one layout every process is written in. */
  public static String toJson(Definition d) {
    return JsonForm.write(d);
  }

  /** The words on the corner of a picture of a process written by hand, unless others are given. */
  public static final String CORNER_WORDS = "Written by hand";

  /**
   * The laid-out process: everything its picture is drawn from, as the text of its file
   * (described by {@code docs/laid-out-process.schema.json}).
   *
   * @throws IllegalArgumentException when the lettering does not carry a character in its words
   */
  public static String layOut(Definition d) {
    return layOut(d, CORNER_WORDS);
  }

  /** As {@link #layOut(Definition)}, with other words on the corner of a process written by hand. */
  public static String layOut(Definition d, String cornerWords) {
    return Layout.file(Layout.of(d, cornerWords));
  }
}
