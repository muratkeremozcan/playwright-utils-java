package io.github.muratkeremozcan.playwrightutils.recurse;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** One polling run. */
final class Polling<T> {

  private final Callable<T> command;
  private final Predicate<? super T> predicate;
  private final RecurseOptions<? super T> options;
  private final long startedAt = System.nanoTime();
  private int iteration;
  private AssertionError lastFailure;

  Polling(Callable<T> command, Predicate<? super T> predicate, RecurseOptions<? super T> options) {
    this.command = command;
    this.predicate = predicate;
    this.options = options;
  }

  T run() {
    logStart();
    while (true) {
      iteration++;
      var value = runCommand();
      var successful = isAccepted(value);
      var elapsed = elapsed();
      logAttempt(successful, elapsed);
      notify(options.onAttempt(), value, elapsed, successful);

      if (successful) {
        logSuccess();
        notify(options.post(), value, elapsed, true);
        return value;
      }

      var remaining = options.timeout().minus(elapsed());
      if (!remaining.isPositive()) {
        throw new RecurseTimeoutException(
            "%s (%s timeout exceeded, attempts: %d)"
                .formatted(options.errorMessage(), readable(options.timeout()), iteration),
            options.timeout(),
            iteration,
            value,
            lastFailure);
      }
      // Waking up at the deadline gives a value that arrived during the last wait its chance.
      pause(remaining.compareTo(options.interval()) < 0 ? remaining : options.interval());
    }
  }

  // The command is user code and can throw anything.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  private T runCommand() {
    try {
      return command.call();
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      throw new RecurseCommandException(iteration, interruption);
    } catch (Throwable failure) {
      throw new RecurseCommandException(iteration, failure);
    }
  }

  // The predicate is user code too. A failure from an earlier attempt must not outlive it.
  @SuppressWarnings({"PMD.AvoidCatchingGenericException", "PMD.NullAssignment"})
  private boolean isAccepted(T value) {
    lastFailure = null;
    try {
      return predicate.test(value);
    } catch (AssertionError failure) {
      lastFailure = failure;
      return false;
    } catch (Throwable failure) {
      throw new RecursePredicateException(iteration, value, failure);
    }
  }

  private void pause(Duration duration) {
    try {
      Thread.sleep(duration);
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      throw new RecurseInterruptedException(iteration, interruption);
    }
  }

  private <S> void notify(
      Consumer<RecurseAttempt<S>> listener, S value, Duration elapsed, boolean successful) {
    listener.accept(new RecurseAttempt<>(value, iteration, elapsed, options.timeout(), successful));
  }

  private Duration elapsed() {
    return Duration.ofNanos(System.nanoTime() - startedAt);
  }

  private void logStart() {
    var subject = options.log().map("Polling: "::concat).orElse("Polling until condition is met");
    Loggers.get()
        .step(
            "%s (timeout: %s, interval: %s)"
                .formatted(subject, readable(options.timeout()), readable(options.interval())));
  }

  private void logAttempt(boolean successful, Duration elapsed) {
    if (options.logAttempts()) {
      var outcome = successful ? "SUCCESS" : "RETRY";
      Loggers.get()
          .info("Attempt #%d (%dms): %s".formatted(iteration, elapsed.toMillis(), outcome));
    }
  }

  private void logSuccess() {
    if (options.log().isPresent() || options.logAttempts()) {
      Loggers.get()
          .success(
              "%s: completed successfully, attempts: %d"
                  .formatted(options.log().orElse("Polling"), iteration));
    }
  }

  /** Turns {@code PT1M30S} into {@code 1m30s}. */
  private static String readable(Duration duration) {
    return duration.toString().substring(2).toLowerCase(Locale.ROOT);
  }
}
