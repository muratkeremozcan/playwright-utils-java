package io.github.muratkeremozcan.playwrightutils.recurse;

import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurseUntilAsserted;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class RecurseTest {

  private static final Duration SHORT_INTERVAL = Duration.ofMillis(5);
  private static final Duration SHORT_TIMEOUT = Duration.ofMillis(200);

  private final AtomicInteger counter = new AtomicInteger();
  private final List<String> logged = new ArrayList<>();

  @BeforeEach
  void recordLogs() {
    Loggers.register(
        (Logger)
            Proxy.newProxyInstance(
                Logger.class.getClassLoader(),
                new Class<?>[] {Logger.class},
                (proxy, method, arguments) -> {
                  logged.add(method.getName() + " " + arguments[0]);
                  return null;
                }));
  }

  @AfterEach
  void restoreState() {
    Loggers.reset();
    // A failed interruption test must not leak the flag into the next test.
    Thread.interrupted();
  }

  @Test
  void returnsTheFirstValueThePredicateAccepts() {
    assertThat(recurse(counter::incrementAndGet, count -> count == 3, fast().build())).isEqualTo(3);
    assertThat(counter).hasValue(3);
  }

  @Test
  void waitsTheIntervalBetweenAttempts() {
    var start = System.nanoTime();

    recurse(
        counter::incrementAndGet,
        count -> count == 3,
        RecurseOptions.builder().interval(Duration.ofMillis(40)).build());

    assertThat(Duration.ofNanos(System.nanoTime() - start))
        .isBetween(Duration.ofMillis(75), Duration.ofSeconds(10));
  }

  @Test
  void returnsTheValueThatPassesTheAssertions() {
    var events =
        recurseUntilAsserted(() -> List.of("created"), found -> assertThat(found).hasSize(1));

    assertThat(events).containsExactly("created");
  }

  @Test
  void retriesWhileTheAssertionsFail() {
    var value =
        recurseUntilAsserted(
            counter::incrementAndGet, count -> assertThat(count).isEqualTo(3), fast().build());

    assertThat(value).isEqualTo(3);
    assertThat(counter).hasValue(3);
  }

  @Test
  void logsTheDefaultTimeoutAndIntervalWithoutOptions() {
    recurse(() -> "ready", "ready"::equals);

    assertThat(logged)
        .containsExactly("step Polling until condition is met (timeout: 30s, interval: 1s)");
  }

  @Test
  void reportsTimeoutIterationsAndLastValue() {
    var exception =
        catchThrowableOfType(
            RecurseTimeoutException.class,
            () -> recurse(counter::incrementAndGet, count -> false, impossible().build()));

    assertThat(exception.timeout()).isEqualTo(SHORT_TIMEOUT);
    assertThat(exception.iterations()).isEqualTo(counter.get()).isGreaterThan(1);
    assertThat(exception.lastValue()).isEqualTo(counter.get());
    assertThat(exception)
        .hasMessage(
            "Polling timed out before the condition was met (0.2s timeout exceeded, attempts: %d)",
            counter.get())
        .hasNoCause();
  }

  @Test
  void opensTheTimeoutMessageWithTheCustomText() {
    var options = impossible().errorMessage("Movie 7 never became ready").build();

    assertThatThrownBy(() -> recurse(() -> 7, value -> false, options))
        .isInstanceOf(RecurseTimeoutException.class)
        .hasMessageStartingWith("Movie 7 never became ready (0.2s timeout exceeded");
  }

  @Test
  void carriesTheLastAssertionErrorAsTheTimeoutCause() {
    var failures = new ArrayList<AssertionError>();

    var exception =
        catchThrowableOfType(
            RecurseTimeoutException.class,
            () ->
                recurseUntilAsserted(
                    counter::incrementAndGet,
                    count -> failAndRecord(count, failures),
                    impossible().build()));

    assertThat(failures).hasSizeGreaterThan(1);
    assertThat(exception.getCause()).isSameAs(failures.getLast());
    assertThat(exception.lastValue()).isEqualTo(counter.get());
  }

  @Test
  void retriesWhenThePredicateThrowsAnAssertionError() {
    var value =
        recurse(
            counter::incrementAndGet,
            count -> {
              assertThat(count).isGreaterThan(1);
              return true;
            },
            fast().build());

    assertThat(value).isEqualTo(2);
  }

  @Test
  void dropsAnAssertionErrorThatTheLastAttemptDidNotRaise() {
    assertThatThrownBy(() ->
            recurse(
                counter::incrementAndGet,
                count -> {
                  assertThat(count).isGreaterThan(1);
                  return false;
                },
                impossible().build()))
        .isInstanceOf(RecurseTimeoutException.class)
        .hasNoCause();
  }

  @Test
  void stopsWhenTheCommandThrowsAndNamesTheIteration() {
    var original = new IOException("connection reset");
    var calls = List.<Callable<Integer>>of(() -> 1, throwing(original)).iterator();

    var exception =
        catchThrowableOfType(
            RecurseCommandException.class,
            () -> recurse(() -> calls.next().call(), count -> false, fast().build()));

    assertThat(exception.iteration()).isEqualTo(2);
    assertThat(exception)
        .hasMessage("Command failed on iteration 2: java.io.IOException: connection reset");
    assertThat(exception.getCause()).isSameAs(original);
  }

  @Test
  void treatsAnyAssertionErrorFromTheCommandAsCommandFailure() {
    var command = throwing(new AssertionError("unexpected status"));

    var exception =
        catchThrowableOfType(
            RecurseCommandException.class,
            () -> recurseUntilAsserted(command, value -> {}, fast().build()));

    assertThat(exception.iteration()).isEqualTo(1);
    assertThat(exception).hasCauseInstanceOf(AssertionError.class);
  }

  @Test
  void stopsWhenThePredicateThrowsAndKeepsTheValue() {
    var movie = new Movie(null);

    var exception =
        catchThrowableOfType(
            RecursePredicateException.class,
            () -> recurse(() -> movie, found -> found.name().isEmpty(), fast().build()));

    assertThat(exception.iteration()).isEqualTo(1);
    assertThat(exception.value()).isSameAs(movie);
    assertThat(exception).hasCauseInstanceOf(NullPointerException.class);
  }

  @Test
  void stopsWhenTheAssertionBlockThrowsSomethingElse() {
    var options = fast().build();

    assertThatThrownBy(() ->
            recurseUntilAsserted(
                () -> new Movie(null), found -> assertThat(found.name().length()), options))
        .isInstanceOf(RecursePredicateException.class)
        .hasCauseInstanceOf(NullPointerException.class);
  }

  @Test
  void logsTheMessageAtStartAndSuccess() {
    recurse(
        counter::incrementAndGet, count -> count == 3, fast().log("Waiting for the event").build());

    assertThat(logged)
        .containsExactly(
            "step Polling: Waiting for the event (timeout: 10s, interval: 0.005s)",
            "success Waiting for the event: completed successfully, attempts: 3");
  }

  @Test
  void logsNoSuccessAfterTimingOut() {
    var options = impossible().log("Waiting for the event").build();

    assertThatThrownBy(() -> recurse(() -> 1, value -> false, options))
        .isInstanceOf(RecurseTimeoutException.class);
    assertThat(logged).hasSize(1);
  }

  @Test
  void logsEveryAttemptOnRequest() {
    recurse(counter::incrementAndGet, count -> count == 2, fast().logAttempts().build());

    assertThat(logged).hasSize(4);
    assertThat(logged.get(1)).matches("info Attempt #1 \\(\\d+ms\\): RETRY");
    assertThat(logged.get(2)).matches("info Attempt #2 \\(\\d+ms\\): SUCCESS");
    assertThat(logged.get(3)).isEqualTo("success Polling: completed successfully, attempts: 2");
  }

  @Test
  void callsThePostCallbackOnceWithTheSuccessfulAttempt() {
    var calls = new ArrayList<RecurseAttempt<Integer>>();
    var options =
        RecurseOptions.<Integer>builder().interval(SHORT_INTERVAL).post(calls::add).build();

    recurse(counter::incrementAndGet, count -> count == 3, options);

    assertThat(calls).hasSize(1);
    var attempt = calls.getFirst();
    assertThat(attempt.value()).isEqualTo(3);
    assertThat(attempt.iteration()).isEqualTo(3);
    assertThat(attempt.elapsed()).isBetween(SHORT_INTERVAL.multipliedBy(2), Duration.ofSeconds(10));
    assertThat(attempt.timeout()).isEqualTo(Duration.ofSeconds(30));
    assertThat(attempt.successful()).isTrue();
  }

  @Test
  void skipsThePostCallbackAfterTimingOut() {
    var calls = new ArrayList<RecurseAttempt<Object>>();
    var options = impossible().post(calls::add).build();

    assertThatThrownBy(() -> recurse(() -> 1, value -> false, options))
        .isInstanceOf(RecurseTimeoutException.class);
    assertThat(calls).isEmpty();
  }

  @Test
  void callsBackAfterEveryAttempt() {
    var outcomes = new ArrayList<String>();
    var options =
        RecurseOptions.<Integer>builder()
            .interval(SHORT_INTERVAL)
            .onAttempt(attempt -> outcomes.add(attempt.value() + " " + attempt.successful()))
            .build();

    recurse(counter::incrementAndGet, count -> count == 2, options);

    assertThat(outcomes).containsExactly("1 false", "2 true");
  }

  @Test
  void acceptsNullValues() {
    var calls = new ArrayList<RecurseAttempt<Object>>();

    String value = recurse(() -> null, found -> found == null, fast().post(calls::add).build());

    assertThat(value).isNull();
    assertThat(calls).hasSize(1);
  }

  @Test
  void triesOnceMoreAtTheDeadlineWhenTheIntervalIsLonger() {
    var options =
        RecurseOptions.builder().timeout(SHORT_TIMEOUT).interval(Duration.ofMinutes(5)).build();

    assertThat(recurse(counter::incrementAndGet, count -> count == 2, options)).isEqualTo(2);
  }

  @Test
  void triesExactlyOnceWhenTheTimeoutIsZero() {
    var options = RecurseOptions.builder().timeout(Duration.ZERO).build();

    assertThatThrownBy(() -> recurse(counter::incrementAndGet, count -> false, options))
        .isInstanceOf(RecurseTimeoutException.class);
    assertThat(counter).hasValue(1);
  }

  @Test
  void acceptsValuesWhoseCommandOutlastedTheTimeout() {
    Callable<String> slowCommand =
        () -> {
          Thread.sleep(20);
          return "ready";
        };
    var options = RecurseOptions.builder().timeout(Duration.ofMillis(1)).build();

    assertThat(recurse(slowCommand, "ready"::equals, options)).isEqualTo("ready");
  }

  @Test
  void supportsTimeoutsBeyondTheRangeOfMilliseconds() {
    var options = fast().timeout(ChronoUnit.FOREVER.getDuration()).build();

    assertThat(recurse(counter::incrementAndGet, count -> count == 2, options)).isEqualTo(2);
  }

  @Test
  void rejectsInvalidDurations() {
    var builder = RecurseOptions.builder();

    assertThatThrownBy(() -> builder.timeout(Duration.ofMillis(-1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> builder.interval(Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void restoresTheInterruptFlagWhenWaitingIsInterrupted() {
    Callable<Integer> command =
        () -> {
          Thread.currentThread().interrupt();
          return counter.incrementAndGet();
        };

    assertThatThrownBy(() -> recurse(command, count -> false))
        .isInstanceOf(RecurseInterruptedException.class)
        .hasCauseInstanceOf(InterruptedException.class);
    assertThat(Thread.interrupted()).isTrue();
    assertThat(counter).hasValue(1);
  }

  @Test
  void restoresTheInterruptFlagWhenTheCommandIsInterrupted() {
    var command = throwing(new InterruptedException("stopped"));

    assertThatThrownBy(() -> recurse(command, value -> true))
        .isInstanceOf(RecurseCommandException.class)
        .hasCauseInstanceOf(InterruptedException.class);
    assertThat(Thread.interrupted()).isTrue();
  }

  @Test
  void keepsParallelRunsApartAndOnTheirOwnThreads() throws Exception {
    Loggers.reset();
    var bothPolling = new CyclicBarrier(2);
    // Shared by both runs on purpose.
    var options = fast().build();
    Callable<Integer> run =
        () -> {
          var caller = Thread.currentThread();
          var attempts = new AtomicInteger();
          return recurse(
              () -> {
                bothPolling.await();
                assertThat(Thread.currentThread()).isSameAs(caller);
                return attempts.incrementAndGet();
              },
              count -> {
                assertThat(Thread.currentThread()).isSameAs(caller);
                return count == 5;
              },
              options);
        };

    try (var executor = Executors.newFixedThreadPool(2)) {
      for (var result : executor.invokeAll(List.of(run, run))) {
        assertThat(result.get()).isEqualTo(5);
      }
    }
  }

  private static Callable<Integer> throwing(Exception failure) {
    return () -> {
      throw failure;
    };
  }

  private static Callable<Integer> throwing(Error failure) {
    return () -> {
      throw failure;
    };
  }

  private static void failAndRecord(int count, List<AssertionError> failures) {
    failures.add(new AssertionError("attempt " + count));
    throw failures.getLast();
  }

  private static RecurseOptions.Builder<Object> fast() {
    return RecurseOptions.builder().timeout(Duration.ofSeconds(10)).interval(SHORT_INTERVAL);
  }

  private static RecurseOptions.Builder<Object> impossible() {
    return RecurseOptions.builder().timeout(SHORT_TIMEOUT).interval(SHORT_INTERVAL);
  }

  private record Movie(String name) {}
}
