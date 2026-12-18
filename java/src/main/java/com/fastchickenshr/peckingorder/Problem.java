package com.fastchickenshr.peckingorder;

/** One mistake in a process, with the line it is on ({@code 0} when there is no line to point to). */
public record Problem(int line, String message) {
  @Override
  public String toString() {
    return line > 0 ? "line " + line + ": " + message : message;
  }
}
