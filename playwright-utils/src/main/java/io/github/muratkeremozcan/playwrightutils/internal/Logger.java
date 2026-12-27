package io.github.muratkeremozcan.playwrightutils.internal;

/** What features need from a logger. The {@code log} package supplies the full implementation. */
public interface Logger {

  /** Logs general information. */
  void info(String message);

  /** Logs a step of a test. */
  void step(String message);

  /** Logs a successful outcome. */
  void success(String message);

  /** Logs something that may need attention. */
  void warning(String message);

  /** Logs a failure. */
  void error(String message);

  /** Logs details for troubleshooting. */
  void debug(String message);
}
