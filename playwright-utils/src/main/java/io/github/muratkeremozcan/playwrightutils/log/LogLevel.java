package io.github.muratkeremozcan.playwrightutils.log;

/** The levels of a log entry, from least to most severe. */
public enum LogLevel {
  /** Details for troubleshooting. */
  DEBUG("🔍 ", "", "\u001B[90m"),
  /** General information. */
  INFO("", "", "\u001B[37m"),
  /** A step of a test. */
  STEP("==== ", " ====", "\u001B[36m"),
  /** A successful outcome. */
  SUCCESS("✓ ", "", "\u001B[32m"),
  /** Something that may need attention. */
  WARNING("⚠ ", "", "\u001B[33m"),
  /** A failure. */
  ERROR("✖ ", "", "\u001B[31m");

  private static final String BOLD = "\u001B[1m";
  private static final String RESET = "\u001B[0m";

  private final String prefix;
  private final String suffix;
  private final String color;

  LogLevel(String prefix, String suffix, String color) {
    this.prefix = prefix;
    this.suffix = suffix;
    this.color = color;
  }

  String decorate(String text) {
    return prefix + text + suffix;
  }

  String colorize(String text) {
    return BOLD + color + text + RESET;
  }
}
