# Log

Leveled log messages, named steps and per-test log files. Entries go to the console by default, and to files when you turn file logging on.

## Quick start

```java
import static io.github.muratkeremozcan.playwrightutils.log.Log.log;

log.info("Starting the test");
log.step("Create a movie");
log.success("Movie created");
log.warning("Kafka is off, skipping the event checks");
log.error("The movie was not saved");
log.debug("Response took 120 ms");
```

```text
[09:41:07] [W0] Starting the test
[09:41:07] [W0] ==== Create a movie ====
[09:41:07] [W0] ✓ Movie created
[09:41:07] [W0] ⚠ Kafka is off, skipping the event checks
[09:41:07] [W0] ✖ The movie was not saved
[09:41:07] [W0] 🔍 Response took 120 ms
```

Each entry starts with the UTC time and the id of the worker that logged it. A worker is a thread. Two tests that run at the same time have different ids.

The logger needs no JUnit. Call it from a `main` method, a helper or a test.

## Objects

Every method accepts an object and prints it as formatted JSON:

```java
record Movie(String name, int year) {}

log.info(new Movie("Inception", 2010));
```

```text
[09:41:07] [W0]
{
  "name" : "Inception",
  "year" : 2010
}
```

An object that has no JSON form, or that holds one, is printed with its `toString()`. This includes objects of a class without getters, such as `ApiResponse`.

## Steps

Pass a function to run it as a named step. The step returns the function's result:

```java
int movieId = log.step("Create a movie", () -> createMovie("Inception"));

log.step(
    "Check the movie",
    () -> {
      log.info("Reading movie " + movieId);
      assertThat(readMovie(movieId).name()).isEqualTo("Inception");
    });
```

```text
[09:41:07] [W0] ==== Create a movie ====
[09:41:07] [W0] ==== Create a movie (done in 85 ms) ====
[09:41:07] [W0] ==== Check the movie ====
[09:41:07] [W0] Reading movie 7
[09:41:07] [W0] ==== Check the movie (done in 12 ms) ====
```

If the function throws, the step logs an error with its name and rethrows the same exception, checked or unchecked. A failure inside nested steps logs one error for each step around it.

```text
[09:41:07] [W0] ✖ Step failed: Create a movie (after 85 ms): java.io.IOException: disk is full
```

## Log files with JUnit

Turn file logging on, and add `LogExtension` so the logger knows which test is running:

```java
@ExtendWith(LogExtension.class)
class MovieTest {

  @BeforeAll
  static void logToFiles() {
    log.configure(LogOptions.builder().file(true).build());
  }

  @Test
  void createsMovie() {
    log.step("Create a movie");
  }
}
```

Each test gets a file named after it, in a folder for the day and the class:

```text
playwright-logs/2026-01-31/com.example.MovieTest/createsMovie.log
```

- Repeated, parameterized and dynamic tests get one file for each invocation, such as `rejectsYear-1-1899.log`. This includes dynamic tests inside containers.
- Running a test again on the same day replaces its file.
- `@BeforeEach` and `@AfterEach` entries go to the test's file.
- Entries without a test go to the shared file `playwright-logs/<date>/test-logs.log`. These come from `@BeforeAll`, `@AfterAll`, constructors, code outside JUnit, and threads that a test starts itself.
- Files hold no color codes.
- Add `playwright-logs/` to `.gitignore`.

Put the extension first when you combine several in one annotation, so that messages from the others reach the test's file:

```java
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(LogExtension.class)
@ExtendWith(MyOtherExtension.class)
@interface MovieApiTest {}
```

When you run tests in parallel, add the extension to every test class. JUnit can run one test on the thread of another test that is waiting, and the logger recognizes only tests that have the extension.

### One file for all tests

```java
log.configure(LogOptions.builder().file(true).consolidated(true).build());
```

All entries go to `test-logs.log`, each with its test's name:

```text
[09:41:07] [W0] [MovieTest.createsMovie] ==== Create a movie ====
```

This file is never cleared. Each test JVM appends a header and its entries.

## Options

`log.configure(...)` changes the options you set for every later call, in all tests, and leaves the others as they are. `log.configure(LogOptions.defaults())` restores the defaults.

| Option | Default | Effect |
| --- | --- | --- |
| `level(LogLevel)` | `DEBUG` | Drops entries below this level |
| `console(boolean)` | `true` | Prints entries to standard output |
| `colorize(boolean)` | `true` | Colors console entries by level |
| `timestamps(boolean)` | `true` | Starts entries with the UTC time |
| `workerId(boolean)` | `true` | Adds the worker id |
| `file(boolean)` | `false` | Writes entries to files |
| `consolidated(boolean)` | `false` | Writes all tests to one file while `file` is on |
| `outputDir(Path)` | `playwright-logs` | Sets the folder for log files |

The levels, from lowest to highest, are `DEBUG`, `INFO`, `STEP`, `SUCCESS`, `WARNING` and `ERROR`.

Pass options to a single call to change that call only:

```java
log.error("Payment failed", LogOptions.builder().file(true).build());
log.info(response, LogOptions.builder().console(false).build());
```

### Environment variables

Set a variable to `true` to switch an output off. Variables win over every option.

| Variable | Switches off |
| --- | --- |
| `SILENT` | Console and files |
| `DISABLE_CONSOLE_LOGS` | Console |
| `DISABLE_FILE_LOGS` | Files |

## Messages from the other utilities

The other utilities log through `log` and follow the same options. This needs no setup.

## Errors

Logging never fails a test. If a file cannot be written, the logger prints the reason to standard error and continues.

## Differences from TypeScript

- Every method is synchronous, so there is nothing to await and there are no `infoSync` variants.
- `log.step(name, function)` replaces `functionTestStep` and runs the function at once. `methodTestStep` has no Java equivalent.
- Playwright Java has no `test.step`. A step is a log entry with its duration.
- `LogExtension` replaces `captureTestContext`.
- Options come from a builder. `file` and `consolidated` replace `fileLogging.enabled` and `fileLogging.forceConsolidated`.
- The library reads `SILENT`, `DISABLE_CONSOLE_LOGS` and `DISABLE_FILE_LOGS` itself.
- All levels print to standard output, which keeps them in order.
- Long entries are not shortened.
- File names have no worker number. The folder has the full class name.
