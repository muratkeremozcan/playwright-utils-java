package io.github.muratkeremozcan.playwrightutils.log;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

/**
 * Logs messages, objects and steps to the console and to files. Use it through {@link #log}:
 *
 * <pre>{@code
 * import static io.github.muratkeremozcan.playwrightutils.log.Log.log;
 *
 * log.step("Create a movie");
 * }</pre>
 *
 * <p>A message can be text or any object. Objects are printed as formatted JSON. It is safe to use
 * from several threads.
 */
public final class Log {

  /** The logger that tests and the other utilities share. */
  // Tests read log.step("..."), as in TypeScript.
  @SuppressWarnings({"PMD.FieldNamingConventions", "PMD.AvoidFieldNameMatchingTypeName"})
  public static final Log log = new Log(System::getenv);

  private static final LogOptions NO_OVERRIDES = LogOptions.builder().build();

  private final UnaryOperator<String> environment;
  private final AtomicReference<LogOptions> configuration =
      new AtomicReference<>(LogOptions.defaults());
  private final LogFiles files = new LogFiles();

  static {
    connectFeatures();
  }

  Log(UnaryOperator<String> environment) {
    this.environment = environment;
  }

  /** Makes the other utilities log through {@link #log}. */
  static void connectFeatures() {
    Loggers.register(new FeatureLogger(log));
  }

  /** Changes the given options for every later call. Options that are not set keep their value. */
  public void configure(LogOptions options) {
    Objects.requireNonNull(options, "options");
    configuration.updateAndGet(current -> current.overriddenBy(options));
  }

  /** Logs general information. */
  public void info(Object message) {
    info(message, NO_OVERRIDES);
  }

  /** Logs general information with options for this call only. */
  public void info(Object message, LogOptions options) {
    write(LogLevel.INFO, message, options);
  }

  /** Logs a step of a test. */
  public void step(Object message) {
    step(message, NO_OVERRIDES);
  }

  /** Logs a step of a test with options for this call only. */
  public void step(Object message, LogOptions options) {
    write(LogLevel.STEP, message, options);
  }

  /**
   * Runs the body as a named step and returns its result. Logs the name before the body runs and
   * the duration after it. If the body throws, logs the failure and rethrows the same exception.
   */
  public <T, E extends Exception> T step(String name, StepFunction<T, E> body) throws E {
    step(name);
    var start = System.nanoTime();
    try {
      var result = body.run();
      step("%s (done in %d ms)".formatted(name, millisSince(start)));
      return result;
    } catch (Throwable failure) {
      // Assertion errors are the most common failures in a test, and they are not exceptions.
      error("Step failed: %s (after %d ms) - %s".formatted(name, millisSince(start), failure));
      throw failure;
    }
  }

  /** Runs the body as a named step, like {@link #step(String, StepFunction)}, without a result. */
  public <E extends Exception> void step(String name, StepAction<E> body) throws E {
    this.<Void, E>step(
        name,
        () -> {
          body.run();
          return null;
        });
  }

  /** Logs a successful outcome. */
  public void success(Object message) {
    success(message, NO_OVERRIDES);
  }

  /** Logs a successful outcome with options for this call only. */
  public void success(Object message, LogOptions options) {
    write(LogLevel.SUCCESS, message, options);
  }

  /** Logs something that may need attention. */
  public void warning(Object message) {
    warning(message, NO_OVERRIDES);
  }

  /** Logs something that may need attention, with options for this call only. */
  public void warning(Object message, LogOptions options) {
    write(LogLevel.WARNING, message, options);
  }

  /** Logs a failure. */
  public void error(Object message) {
    error(message, NO_OVERRIDES);
  }

  /** Logs a failure with options for this call only. */
  public void error(Object message, LogOptions options) {
    write(LogLevel.ERROR, message, options);
  }

  /** Logs details for troubleshooting. */
  public void debug(Object message) {
    debug(message, NO_OVERRIDES);
  }

  /** Logs details for troubleshooting with options for this call only. */
  public void debug(Object message, LogOptions options) {
    write(LogLevel.DEBUG, message, options);
  }

  private static long millisSince(long start) {
    return Duration.ofNanos(System.nanoTime() - start).toMillis();
  }

  private void write(LogLevel level, Object message, LogOptions overrides) {
    var options = configuration.get().overriddenBy(overrides);
    var silent = isOn("SILENT");
    var toConsole = options.console() && !silent && !isOn("DISABLE_CONSOLE_LOGS");
    var toFile = options.file() && !silent && !isOn("DISABLE_FILE_LOGS");
    if (level.compareTo(options.level()) < 0 || !toConsole && !toFile) {
      return;
    }

    var test = ThreadIdentity.get();
    var prefix =
        LogFormat.prefix(
            options, test.map(LoggedTest::worker).orElseGet(ThreadIdentity::threadWorker));
    var text = level.decorate(LogFormat.text(message));
    if (toConsole) {
      System.out.println(prefix + (options.colorize() ? level.colorize(text) : text));
    }
    if (toFile) {
      writeToFile(options, test, prefix, text);
    }
  }

  private void writeToFile(
      LogOptions options, Optional<LoggedTest> test, String prefix, String text) {
    var label = options.consolidated() ? test.map(it -> "[" + it.label() + "] ").orElse("") : "";
    var fileOwner = options.consolidated() ? Optional.<LoggedTest>empty() : test;
    try {
      files.append(options.outputDir(), fileOwner, LogFormat.withoutColors(prefix + label + text));
    } catch (IOException e) {
      // A full disk or a read-only folder must not fail the test.
      System.err.println("Could not write to the log file: " + e);
    }
  }

  private boolean isOn(String variable) {
    return "true".equals(environment.apply(variable));
  }
}
