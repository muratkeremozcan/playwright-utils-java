package io.github.muratkeremozcan.playwrightutils.internal;

import java.util.Objects;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Holds the logger that every feature writes to. It starts with the {@link Logger} service on the
 * classpath, which the {@code log} package provides.
 */
public final class Loggers {

  private static final AtomicReference<Logger> CURRENT = new AtomicReference<>();

  private Loggers() {}

  /** Returns the registered logger, else the one on the classpath, else a console logger. */
  public static Logger get() {
    var registered = CURRENT.get();
    return registered == null ? Default.LOGGER : registered;
  }

  /** Makes every feature log through the given logger. */
  public static void register(Logger logger) {
    CURRENT.set(Objects.requireNonNull(logger, "logger"));
  }

  /** Returns to the default logger. */
  public static void reset() {
    CURRENT.set(null);
  }

  static Logger firstOrConsole(Iterable<Logger> available) {
    var candidates = available.iterator();
    return candidates.hasNext() ? candidates.next() : new ConsoleLogger();
  }

  /** Delays the classpath lookup until a feature logs. */
  private static final class Default {

    private static final Logger LOGGER =
        firstOrConsole(ServiceLoader.load(Logger.class, Loggers.class.getClassLoader()));
  }
}
