package io.github.muratkeremozcan.playwrightutils.recurse;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Repeats a command until its value satisfies a condition.
 *
 * <p>Everything runs on the calling thread, because Playwright objects are not thread-safe. A
 * command that is already running when the timeout passes is therefore left to finish, and its
 * value still counts.
 */
public final class Recurse {

  private Recurse() {}

  /**
   * Polls every second, for up to 30 seconds, until the predicate returns true.
   *
   * @param <T> the type of the command's value
   * @param command produces the value to test
   * @param predicate tests the value
   * @return the first value the predicate accepted
   * @throws RecurseTimeoutException if no value is accepted in time
   * @throws RecurseCommandException if the command throws
   * @throws RecursePredicateException if the predicate throws anything except {@link
   *     AssertionError}, which counts as a failed attempt
   * @throws RecurseInterruptedException if the thread is interrupted between attempts
   */
  public static <T> T recurse(Callable<T> command, Predicate<? super T> predicate) {
    return recurse(command, predicate, RecurseOptions.builder().build());
  }

  /**
   * Polls with the given options until the predicate returns true.
   *
   * @param <T> the type of the command's value
   * @param command produces the value to test
   * @param predicate tests the value
   * @param options timeout, interval, logging and callbacks
   * @return the first value the predicate accepted
   * @throws RecurseTimeoutException if no value is accepted in time
   * @throws RecurseCommandException if the command throws
   * @throws RecursePredicateException if the predicate throws anything except {@link
   *     AssertionError}, which counts as a failed attempt
   * @throws RecurseInterruptedException if the thread is interrupted between attempts
   */
  public static <T> T recurse(
      Callable<T> command, Predicate<? super T> predicate, RecurseOptions<? super T> options) {
    Objects.requireNonNull(command, "command");
    Objects.requireNonNull(predicate, "predicate");
    Objects.requireNonNull(options, "options");
    return new Polling<>(command, predicate, options).run();
  }

  /**
   * Polls every second, for up to 30 seconds, until the assertions pass.
   *
   * @param <T> the type of the command's value
   * @param command produces the value to check
   * @param assertions throws an {@link AssertionError} while the value is not the expected one
   * @return the first value that passed the assertions
   * @throws RecurseTimeoutException if the assertions never pass; its cause is the last failure
   * @throws RecurseCommandException if the command throws
   * @throws RecursePredicateException if the assertions throw anything except {@link
   *     AssertionError}
   * @throws RecurseInterruptedException if the thread is interrupted between attempts
   */
  public static <T> T recurseUntilAsserted(Callable<T> command, Consumer<? super T> assertions) {
    return recurseUntilAsserted(command, assertions, RecurseOptions.builder().build());
  }

  /**
   * Polls with the given options until the assertions pass.
   *
   * @param <T> the type of the command's value
   * @param command produces the value to check
   * @param assertions throws an {@link AssertionError} while the value is not the expected one
   * @param options timeout, interval, logging and callbacks
   * @return the first value that passed the assertions
   * @throws RecurseTimeoutException if the assertions never pass; its cause is the last failure
   * @throws RecurseCommandException if the command throws
   * @throws RecursePredicateException if the assertions throw anything except {@link
   *     AssertionError}
   * @throws RecurseInterruptedException if the thread is interrupted between attempts
   */
  public static <T> T recurseUntilAsserted(
      Callable<T> command, Consumer<? super T> assertions, RecurseOptions<? super T> options) {
    Objects.requireNonNull(assertions, "assertions");
    return recurse(
        command,
        value -> {
          assertions.accept(value);
          return true;
        },
        options);
  }
}
