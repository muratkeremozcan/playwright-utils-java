package io.github.muratkeremozcan.playwrightutils.recurse;

/** Thrown when the command throws, with the original failure as the cause. */
public final class RecurseCommandException extends RuntimeException {

  private final int iteration;

  RecurseCommandException(int iteration, Throwable cause) {
    super("Command failed on iteration %d: %s".formatted(iteration, cause), cause);
    this.iteration = iteration;
  }

  /** Returns the number of the attempt that failed, starting at 1. */
  public int iteration() {
    return iteration;
  }
}
