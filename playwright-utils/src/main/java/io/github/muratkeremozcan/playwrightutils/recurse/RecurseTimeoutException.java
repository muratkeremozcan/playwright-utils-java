package io.github.muratkeremozcan.playwrightutils.recurse;

import java.time.Duration;

/**
 * Thrown when no value satisfied the condition in time. When the last attempt failed on an
 * assertion, that {@link AssertionError} is the cause.
 */
public final class RecurseTimeoutException extends RuntimeException {

  private final Duration timeout;
  private final int iterations;
  // The command's value need not be serializable.
  private final transient Object lastValue;

  RecurseTimeoutException(
      String message,
      Duration timeout,
      int iterations,
      Object lastValue,
      AssertionError lastFailure) {
    super(message, lastFailure);
    this.timeout = timeout;
    this.iterations = iterations;
    this.lastValue = lastValue;
  }

  /** Returns the timeout that passed. */
  public Duration timeout() {
    return timeout;
  }

  /** Returns how many times the command ran. */
  public int iterations() {
    return iterations;
  }

  /** Returns the value of the last attempt, which is null if the command returned null. */
  public Object lastValue() {
    return lastValue;
  }
}
