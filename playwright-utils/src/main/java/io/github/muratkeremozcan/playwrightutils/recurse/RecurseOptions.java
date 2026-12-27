package io.github.muratkeremozcan.playwrightutils.recurse;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Settings of a polling run. Immutable, so one instance can serve many tests.
 *
 * <p>The type parameter matters only to the callbacks. {@code RecurseOptions.builder()} fits every
 * command; {@code RecurseOptions.<Movie>builder()} gives the callbacks a typed value.
 *
 * @param <T> the type of value the callbacks receive
 */
public final class RecurseOptions<T> {

  private final Duration timeout;
  private final Duration interval;
  private final String log;
  private final boolean logAttempts;
  private final String errorMessage;
  private final Consumer<RecurseAttempt<T>> onAttempt;
  private final Consumer<RecurseAttempt<T>> post;

  private RecurseOptions(Builder<T> builder) {
    this.timeout = builder.timeout;
    this.interval = builder.interval;
    this.log = builder.log;
    this.logAttempts = builder.logAttempts;
    this.errorMessage = builder.errorMessage;
    this.onAttempt = builder.onAttempt;
    this.post = builder.post;
  }

  /**
   * Starts from the defaults: a 30-second timeout and a 1-second interval.
   *
   * @param <T> the type of value the callbacks receive
   * @return a new builder
   */
  public static <T> Builder<T> builder() {
    return new Builder<>();
  }

  Duration timeout() {
    return timeout;
  }

  Duration interval() {
    return interval;
  }

  Optional<String> log() {
    return Optional.ofNullable(log);
  }

  boolean logAttempts() {
    return logAttempts;
  }

  String errorMessage() {
    return errorMessage;
  }

  Consumer<RecurseAttempt<T>> onAttempt() {
    return onAttempt;
  }

  Consumer<RecurseAttempt<T>> post() {
    return post;
  }

  /**
   * Builds {@link RecurseOptions}.
   *
   * @param <T> the type of value the callbacks receive
   */
  public static final class Builder<T> {

    private Duration timeout = Duration.ofSeconds(30);
    private Duration interval = Duration.ofSeconds(1);
    private String log;
    private boolean logAttempts;
    private String errorMessage = "Polling timed out before the condition was met";
    private Consumer<RecurseAttempt<T>> onAttempt = attempt -> {};
    private Consumer<RecurseAttempt<T>> post = attempt -> {};

    private Builder() {}

    /**
     * Sets how long to keep trying. Zero allows a single attempt.
     *
     * @param timeout zero or longer
     * @return this builder
     */
    public Builder<T> timeout(Duration timeout) {
      if (timeout.isNegative()) {
        throw new IllegalArgumentException("timeout must not be negative: " + timeout);
      }
      this.timeout = timeout;
      return this;
    }

    /**
     * Sets how long to wait after a failed attempt.
     *
     * @param interval longer than zero
     * @return this builder
     */
    public Builder<T> interval(Duration interval) {
      if (!interval.isPositive()) {
        throw new IllegalArgumentException("interval must be positive: " + interval);
      }
      this.interval = interval;
      return this;
    }

    /**
     * Logs this message when polling starts and when it succeeds.
     *
     * @param message what the test is waiting for
     * @return this builder
     */
    public Builder<T> log(String message) {
      this.log = Objects.requireNonNull(message, "message");
      return this;
    }

    /**
     * Logs the outcome and elapsed time of every attempt.
     *
     * @return this builder
     */
    public Builder<T> logAttempts() {
      this.logAttempts = true;
      return this;
    }

    /**
     * Replaces the opening text of the {@link RecurseTimeoutException} message.
     *
     * @param message what went wrong when time runs out
     * @return this builder
     */
    public Builder<T> errorMessage(String message) {
      this.errorMessage = Objects.requireNonNull(message, "message");
      return this;
    }

    /**
     * Calls back after every attempt, failed or successful.
     *
     * @param callback receives the attempt; anything it throws ends the polling
     * @return this builder
     */
    public Builder<T> onAttempt(Consumer<RecurseAttempt<T>> callback) {
      this.onAttempt = Objects.requireNonNull(callback, "callback");
      return this;
    }

    /**
     * Calls back once after polling succeeds.
     *
     * @param callback receives the successful attempt; anything it throws reaches the test
     * @return this builder
     */
    public Builder<T> post(Consumer<RecurseAttempt<T>> callback) {
      this.post = Objects.requireNonNull(callback, "callback");
      return this;
    }

    /**
     * Creates the options.
     *
     * @return immutable options
     */
    public RecurseOptions<T> build() {
      return new RecurseOptions<>(this);
    }
  }
}
