package io.github.muratkeremozcan.playwrightutils.internal;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/** Holds the logger that every feature writes to. */
public final class Loggers {

  private static final Logger CONSOLE = new ConsoleLogger();
  private static final AtomicReference<Logger> CURRENT = new AtomicReference<>(CONSOLE);

  private Loggers() {}

  /** Returns the registered logger, or a console logger when none is registered. */
  public static Logger get() {
    return CURRENT.get();
  }

  /** Makes every feature log through the given logger. */
  public static void register(Logger logger) {
    CURRENT.set(Objects.requireNonNull(logger, "logger"));
  }

  /** Returns to the console logger. */
  public static void reset() {
    CURRENT.set(CONSOLE);
  }
}
