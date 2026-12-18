package com.fastchickenshr.peckingorder;

import java.util.List;
import java.util.stream.Collectors;

/**
 * A process that cannot be drawn honestly. Pecking Order refuses it rather than drawing
 * something that is not in it, and says every mistake it found.
 */
public final class NotDrawableException extends Exception {
  private final String where;
  private final List<Problem> problems;

  public NotDrawableException(String where, List<Problem> problems) {
    super(problems.stream()
        .map(p -> where + ":" + (p.line() > 0 ? p.line() + ":" : "") + " " + p.message())
        .collect(Collectors.joining("\n")));
    this.where = where;
    this.problems = List.copyOf(problems);
  }

  /** The file or other place the process was read from. */
  public String where() {
    return where;
  }

  public List<Problem> problems() {
    return problems;
  }
}
