package io.github.muratkeremozcan.playwrightutils.recurse;

/**
 * Thrown when the predicate or assertion block throws anything except {@link AssertionError}, with
 * the original failure as the cause.
 */
public final class RecursePredicateException extends RuntimeException {

  private final int iteration;
  // The command's value need not be serializable.
  private final transient Object value;

  RecursePredicateException(int iteration, Object value, Throwable cause) {
    super("Predicate failed on iteration %d: %s".formatted(iteration, cause), cause);
    this.iteration = iteration;
    this.value = value;
  }

  /** Returns the number of the attempt that failed, starting at 1. */
  public int iteration() {
    return iteration;
  }

  /** Returns the value the predicate could not handle, possibly null. */
  public Object value() {
    return value;
  }
}
