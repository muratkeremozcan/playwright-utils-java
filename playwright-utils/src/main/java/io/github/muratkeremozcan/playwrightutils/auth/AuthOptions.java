package io.github.muratkeremozcan.playwrightutils.auth;

import java.util.Optional;

/**
 * The environment and user a caller asks for. What is left out is empty. The session fills in a
 * missing environment from the variable {@code TEST_ENV}, and the provider decides about the rest.
 *
 * @param environment the requested environment, such as {@code staging}
 * @param user the requested user, such as {@code admin}
 */
public record AuthOptions(Optional<String> environment, Optional<String> user) {

  private static final AuthOptions DEFAULTS = builder().build();

  /** Asks for the default environment and user. */
  public static AuthOptions defaults() {
    return DEFAULTS;
  }

  /** Asks for a user in the default environment. */
  public static AuthOptions forUser(String user) {
    return builder().user(user).build();
  }

  /** Starts a request for a specific environment, user or both. */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link AuthOptions}. */
  public static final class Builder {

    private Optional<String> environment = Optional.empty();
    private Optional<String> user = Optional.empty();

    private Builder() {}

    /** Sets the environment. */
    public Builder environment(String environment) {
      this.environment = Optional.of(environment);
      return this;
    }

    /** Sets the user. */
    public Builder user(String user) {
      this.user = Optional.of(user);
      return this;
    }

    /** Returns the options. */
    public AuthOptions build() {
      return new AuthOptions(environment, user);
    }
  }
}
