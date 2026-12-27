package io.github.muratkeremozcan.playwrightutils.log;

/**
 * The body of a step that returns nothing.
 *
 * @param <E> the checked exception the body can throw; the compiler infers it
 */
@FunctionalInterface
public interface StepAction<E extends Exception> {

  /** Runs the body. */
  void run() throws E;
}
