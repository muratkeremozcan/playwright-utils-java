package io.github.muratkeremozcan.playwrightutils.webhook;

import java.time.Duration;
import java.util.Objects;

/** Settings of a {@link WebhookRegistry}. Immutable. */
public final class WebhookRegistryOptions {

  private final Duration timeout;
  private final Duration interval;
  private final CleanupStrategy cleanup;

  private WebhookRegistryOptions(Builder builder) {
    timeout = builder.timeout;
    interval = builder.interval;
    cleanup = builder.cleanup;
  }

  /** Returns the defaults: 30 seconds, checked every second, and a full reset. */
  public static WebhookRegistryOptions defaults() {
    return builder().build();
  }

  /** Returns a builder that starts with the defaults. */
  public static Builder builder() {
    return new Builder();
  }

  Duration timeout() {
    return timeout;
  }

  Duration interval() {
    return interval;
  }

  CleanupStrategy cleanup() {
    return cleanup;
  }

  static Duration requirePositive(String name, Duration value) {
    if (!value.isPositive()) {
      throw new IllegalArgumentException(name + " must be positive: " + value);
    }
    return value;
  }

  /** Builds registry options. */
  public static final class Builder {

    private Duration timeout = Duration.ofSeconds(30);
    private Duration interval = Duration.ofSeconds(1);
    private CleanupStrategy cleanup = CleanupStrategy.FULL_RESET;

    private Builder() {}

    /** Sets how long a wait lasts when its template sets no timeout. The default is 30 seconds. */
    public Builder timeout(Duration value) {
      timeout = requirePositive("timeout", value);
      return this;
    }

    /** Sets the pause between checks when the template sets none. The default is 1 second. */
    public Builder interval(Duration value) {
      interval = requirePositive("interval", value);
      return this;
    }

    /** Sets what cleanup deletes. The default is {@link CleanupStrategy#FULL_RESET}. */
    public Builder cleanup(CleanupStrategy value) {
      cleanup = Objects.requireNonNull(value, "value");
      return this;
    }

    /** Returns the options. */
    public WebhookRegistryOptions build() {
      return new WebhookRegistryOptions(this);
    }
  }
}
