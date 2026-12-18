package com.fastchickenshr.peckingorder;

/** The answer to an {@link Act}: the happening to record, or why it can't be. */
public sealed interface Outcome {
  /** The act is allowed; the program adds {@code happening} to the Case. */
  record Recorded(Happening happening) implements Outcome {}

  /** The act is not allowed, and {@code why} says so in words a person can read. */
  record Refused(String why) implements Outcome {}
}
