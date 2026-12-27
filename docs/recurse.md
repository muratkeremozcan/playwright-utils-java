# Recurse

Repeats a command until its value satisfies a condition, then returns that value. Use it for anything that finishes later: a Kafka event, a background job, a record another service writes.

There are two methods:

| Method | Stops when |
| --- | --- |
| `recurse(command, predicate)` | The predicate returns `true` |
| `recurseUntilAsserted(command, assertions)` | The assertions pass without throwing |

Both take an optional `RecurseOptions` as a third argument.

## Plain use

```java
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurseUntilAsserted;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muratkeremozcan.playwrightutils.recurse.RecurseOptions;
import java.time.Duration;
import java.util.List;

class MovieEvents {

  List<String> waitForOneEvent(int movieId) {
    return recurse(() -> readEvents(movieId), events -> events.size() == 1);
  }

  List<String> waitForCreatedEvent(int movieId) {
    return recurseUntilAsserted(
        () -> readEvents(movieId),
        events -> assertThat(events).containsExactly("movie-created"),
        RecurseOptions.builder()
            .timeout(Duration.ofSeconds(10))
            .interval(Duration.ofMillis(500))
            .log("Waiting for the movie-created event")
            .build());
  }

  private List<String> readEvents(int movieId) {
    return List.of("movie-created"); // read the topic, a log file or an endpoint here
  }
}
```

The command may throw checked exceptions, so file and network calls need no `try` block.

`recurseUntilAsserted` accepts any assertion library that throws `AssertionError`, such as AssertJ, JUnit and Playwright's own assertions. Prefer it when the condition has several parts: after a timeout, the last assertion failure shows what was wrong.

## JUnit use

The methods are static, so a test imports them and needs no extension:

```java
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Playwright;
import org.junit.jupiter.api.Test;

class JobTest {

  @Test
  void finishesTheJob() {
    try (var playwright = Playwright.create()) {
      APIRequestContext request = playwright.request().newContext();

      APIResponse job =
          recurse(
              () -> request.get("http://localhost:3001/jobs/7"),
              response -> response.text().contains("DONE"));

      assertThat(job.status()).isEqualTo(200);
    }
  }
}
```

The command and the condition run on the test's own thread, because Playwright objects are not thread-safe. Tests that run in parallel can poll at the same time.

## Options

| Builder method | Default | Meaning |
| --- | --- | --- |
| `timeout(Duration)` | 30 seconds | How long to keep trying. Zero allows one attempt |
| `interval(Duration)` | 1 second | How long to wait after a failed attempt. Must be longer than zero |
| `log(String)` | none | Message logged at the start and on success |
| `logAttempts()` | off | Logs the outcome and elapsed time of every attempt |
| `errorMessage(String)` | a general text | Opening text of the timeout message |
| `onAttempt(callback)` | none | Called after every attempt |
| `post(callback)` | none | Called once after success |

Without a message, polling logs one entry with the timeout and interval when it starts.

Both callbacks receive a `RecurseAttempt` with `value()`, `iteration()`, `elapsed()`, `timeout()` and `successful()`. Name the value's type on the builder to use it without a cast:

```java
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;

import io.github.muratkeremozcan.playwrightutils.recurse.RecurseOptions;
import java.util.List;

class EventTiming {

  void reportTiming(List<String> events) {
    recurse(
        () -> events,
        found -> !found.isEmpty(),
        RecurseOptions.<List<String>>builder()
            .onAttempt(attempt -> System.out.println("Events so far: " + attempt.value().size()))
            .post(attempt -> System.out.println("Took " + attempt.elapsed().toMillis() + "ms"))
            .build());
  }
}
```

### How the timeout works

The first attempt starts at once. When the remaining time is shorter than the interval, the wait is cut short and the last attempt runs at the deadline. A command that is still running at the deadline is left to finish, and its value counts. Give slow commands their own timeout, for example through Playwright's `RequestOptions.setTimeout`.

## Errors

All exceptions are unchecked.

| Exception | Thrown when | Carries |
| --- | --- | --- |
| `RecurseTimeoutException` | Time ran out | `timeout()`, `iterations()`, `lastValue()`; the cause is the assertion that failed in the last attempt, if one did |
| `RecurseCommandException` | The command threw | `iteration()`; the cause is the original failure |
| `RecursePredicateException` | The condition threw anything except `AssertionError` | `iteration()`, `value()`; the cause is the original failure |
| `RecurseInterruptedException` | The thread was interrupted between attempts, for example by a JUnit `@Timeout` | The original interruption as the cause |

Only a condition that returns `false` or throws `AssertionError` leads to another attempt. The other failures stop the polling at once. To poll through an expected command failure, catch it in the command and return a value that stands for "not yet".

The thread's interrupt flag stays set after an interruption.

```java
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;

import io.github.muratkeremozcan.playwrightutils.recurse.RecurseTimeoutException;
import java.util.concurrent.Callable;

class StatusReport {

  void waitUntilReady(Callable<String> readStatus) {
    try {
      recurse(readStatus, "READY"::equals);
    } catch (RecurseTimeoutException e) {
      System.out.println(e.iterations() + " attempts, last status: " + e.lastValue());
      throw e;
    }
  }
}
```

The timeout message leaves the last value out, because responses can hold tokens. Read it from `lastValue()`.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| One `recurse` takes a boolean predicate or assertions | `recurse` takes a predicate and `recurseUntilAsserted` takes assertions, because Java cannot tell the two lambdas apart |
| A fixture and a function | Static methods only |
| `log: 'message'` | `log("message")` |
| `log: true` | `logAttempts()` |
| `log: (value, data) => ...` | `onAttempt(attempt -> ...)`, which adds no log entries of its own |
| `error` | `errorMessage` |
| `originalError` | `getCause()` |
| A timeout drops the assertion failure | The last assertion failure is the cause of the timeout |
| A timeout of `0` waits for as long as the test may run | A zero timeout allows one attempt |
| Polling ends early when the next wait would pass the deadline | The wait is cut short and a last attempt runs at the deadline |
| The deadline abandons a running command | The running command finishes and its value counts |
| Falsy values such as `0` or `null` end in `RecurseInternalError` | Every value the condition accepts is returned, `null` included |
