package io.github.muratkeremozcan.playwrightutils.log;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Settings for {@link Log#configure}, or for one log call. An option that is not set keeps the
 * value that is already in effect.
 */
public final class LogOptions {

  private static final LogOptions DEFAULTS =
      builder()
          .level(LogLevel.DEBUG)
          .console(true)
          .colorize(true)
          .timestamps(true)
          .workerId(true)
          .file(false)
          .consolidated(false)
          .outputDir(Path.of("playwright-logs"))
          .build();

  // Null means "not set".
  private final LogLevel level;
  private final Boolean console;
  private final Boolean colorize;
  private final Boolean timestamps;
  private final Boolean workerId;
  private final Boolean file;
  private final Boolean consolidated;
  private final Path outputDir;

  private LogOptions(Builder builder) {
    level = builder.level;
    console = builder.console;
    colorize = builder.colorize;
    timestamps = builder.timestamps;
    workerId = builder.workerId;
    file = builder.file;
    consolidated = builder.consolidated;
    outputDir = builder.outputDir;
  }

  /** Starts a set of options with nothing set. */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Returns the settings a new run starts with. Every option is set, so passing them to {@link
   * Log#configure} undoes earlier configuration.
   */
  public static LogOptions defaults() {
    return DEFAULTS;
  }

  LogOptions overriddenBy(LogOptions other) {
    var merged = new Builder();
    merged.level = firstSet(other.level, level);
    merged.console = firstSet(other.console, console);
    merged.colorize = firstSet(other.colorize, colorize);
    merged.timestamps = firstSet(other.timestamps, timestamps);
    merged.workerId = firstSet(other.workerId, workerId);
    merged.file = firstSet(other.file, file);
    merged.consolidated = firstSet(other.consolidated, consolidated);
    merged.outputDir = firstSet(other.outputDir, outputDir);
    return merged.build();
  }

  private static <T> T firstSet(T preferred, T fallback) {
    return preferred == null ? fallback : preferred;
  }

  LogLevel level() {
    return level;
  }

  boolean console() {
    return console;
  }

  boolean colorize() {
    return colorize;
  }

  boolean timestamps() {
    return timestamps;
  }

  boolean workerId() {
    return workerId;
  }

  boolean file() {
    return file;
  }

  boolean consolidated() {
    return consolidated;
  }

  Path outputDir() {
    return outputDir;
  }

  /** Builds {@link LogOptions}. */
  public static final class Builder {

    private LogLevel level;
    private Boolean console;
    private Boolean colorize;
    private Boolean timestamps;
    private Boolean workerId;
    private Boolean file;
    private Boolean consolidated;
    private Path outputDir;

    private Builder() {}

    /** Drops entries below this level. The default, {@code DEBUG}, keeps them all. */
    public Builder level(LogLevel minimum) {
      level = Objects.requireNonNull(minimum, "minimum");
      return this;
    }

    /** Prints entries to standard output. On by default. */
    public Builder console(boolean enabled) {
      console = enabled;
      return this;
    }

    /** Colors console entries by level. On by default. Files never hold color codes. */
    public Builder colorize(boolean enabled) {
      colorize = enabled;
      return this;
    }

    /** Starts each entry with the UTC time. On by default. */
    public Builder timestamps(boolean enabled) {
      timestamps = enabled;
      return this;
    }

    /** Prefixes each entry with the id of the worker that logged it. On by default. */
    public Builder workerId(boolean enabled) {
      workerId = enabled;
      return this;
    }

    /** Writes entries to log files. Off by default. */
    public Builder file(boolean enabled) {
      file = enabled;
      return this;
    }

    /**
     * Writes the entries of all tests to one file. Off by default, which gives each test its own.
     * It takes effect while {@link #file} is on.
     */
    public Builder consolidated(boolean enabled) {
      consolidated = enabled;
      return this;
    }

    /** Sets the folder for log files. The default is {@code playwright-logs}. */
    public Builder outputDir(Path directory) {
      outputDir = Objects.requireNonNull(directory, "directory");
      return this;
    }

    /** Creates the options. */
    public LogOptions build() {
      return new LogOptions(this);
    }
  }
}
