package io.github.muratkeremozcan.playwrightutils.api;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Says when a request is retried and how long to wait between attempts. Requests that receive no
 * response are retried like the listed status codes.
 */
public final class ApiRetryConfig {

  private static final double JITTER = 0.25;
  private static final ApiRetryConfig DEFAULTS = builder().build();
  private static final ApiRetryConfig NONE = builder().maxRetries(0).build();

  private final int maxRetries;
  private final Duration initialDelay;
  private final double backoffMultiplier;
  private final Duration maxDelay;
  private final boolean jitter;
  private final Set<Integer> retryStatusCodes;

  private ApiRetryConfig(Builder builder) {
    maxRetries = builder.maxRetries;
    initialDelay = builder.initialDelay;
    backoffMultiplier = builder.backoffMultiplier;
    maxDelay = builder.maxDelay;
    jitter = builder.jitter;
    retryStatusCodes = builder.retryStatusCodes;
  }

  /** Returns the defaults that every request starts with. */
  public static ApiRetryConfig defaults() {
    return DEFAULTS;
  }

  /** Returns a configuration that sends the request once. */
  public static ApiRetryConfig none() {
    return NONE;
  }

  /** Returns a builder that starts with the defaults. */
  public static Builder builder() {
    return new Builder();
  }

  int maxRetries() {
    return maxRetries;
  }

  Set<Integer> retryStatusCodes() {
    return retryStatusCodes;
  }

  /** Returns the wait after the given attempt, where the first attempt is 1. */
  Duration delayAfter(int attempt) {
    var backoff = initialDelay.toNanos() * Math.pow(backoffMultiplier, attempt - 1);
    var delay = Math.min(backoff, maxDelay.toNanos());
    if (jitter) {
      delay *= 1 + ThreadLocalRandom.current().nextDouble(-JITTER, JITTER);
    }
    return Duration.ofNanos((long) delay);
  }

  /** Builds a retry configuration. */
  public static final class Builder {

    private int maxRetries = 3;
    private Duration initialDelay = Duration.ofMillis(100);
    private double backoffMultiplier = 2;
    private Duration maxDelay = Duration.ofSeconds(5);
    private boolean jitter = true;
    private Set<Integer> retryStatusCodes = Set.of(500, 502, 503, 504);

    private Builder() {}

    /** Sets how many times a request is sent again. The default is 3, and zero disables retries. */
    public Builder maxRetries(int value) {
      require(value >= 0, "maxRetries must not be negative");
      maxRetries = value;
      return this;
    }

    /** Sets the wait before the first retry. The default is 100 milliseconds. */
    public Builder initialDelay(Duration value) {
      require(!value.isNegative(), "initialDelay must not be negative");
      initialDelay = value;
      return this;
    }

    /** Sets the factor by which each wait grows. The default is 2. */
    public Builder backoffMultiplier(double value) {
      require(value >= 1, "backoffMultiplier must be at least 1");
      backoffMultiplier = value;
      return this;
    }

    /** Sets the longest wait, before jitter. The default is 5 seconds. */
    public Builder maxDelay(Duration value) {
      require(!value.isNegative(), "maxDelay must not be negative");
      maxDelay = value;
      return this;
    }

    /** Sets whether each wait varies at random by up to 25 percent. The default is true. */
    public Builder jitter(boolean value) {
      jitter = value;
      return this;
    }

    /** Sets the status codes to retry. The default is 500, 502, 503 and 504. */
    public Builder retryStatusCodes(Set<Integer> values) {
      retryStatusCodes = Set.copyOf(Objects.requireNonNull(values, "values"));
      return this;
    }

    /** Returns the configuration. */
    public ApiRetryConfig build() {
      return new ApiRetryConfig(this);
    }

    private static void require(boolean valid, String message) {
      if (!valid) {
        throw new IllegalArgumentException(message);
      }
    }
  }
}
