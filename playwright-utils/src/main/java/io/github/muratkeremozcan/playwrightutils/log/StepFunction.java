package io.github.muratkeremozcan.playwrightutils.log;

/**
 * The body of a step that returns a value.
 *
 * @param <T> the type of the value
 * @param <E> the checked exception the body can throw; the compiler infers it
 */
@FunctionalInterface
public interface StepFunction<T, E extends Exception> {

  /** Runs the body. */
  T run() throws E;
}
