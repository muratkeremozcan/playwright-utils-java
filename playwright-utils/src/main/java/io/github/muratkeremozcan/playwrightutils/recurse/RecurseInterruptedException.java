package io.github.muratkeremozcan.playwrightutils.recurse;

/**
 * Thrown when the thread is interrupted while waiting for the next attempt, for example by a JUnit
 * timeout. The thread's interrupt flag is set again before this is thrown.
 */
public final class RecurseInterruptedException extends RuntimeException {

  RecurseInterruptedException(int iteration, InterruptedException cause) {
    super("Polling was interrupted after iteration " + iteration, cause);
  }
}
