package io.github.muratkeremozcan.playwrightutils.auth;

import com.microsoft.playwright.APIRequestContext;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Hands out tokens per environment and user. It logs in once, keeps the result on disk, and logs in
 * again when the token expires. Any number of threads and processes can share a storage folder.
 *
 * <p>When the caller names no environment, the environment variable {@code TEST_ENV} does.
 */
public final class AuthSession {

  private static final String ENVIRONMENT_VARIABLE = "TEST_ENV";
  private static final AtomicReference<AuthSession> CONFIGURED = new AtomicReference<>();

  private final AuthProvider provider;
  private final Path storageDir;
  private final UnaryOperator<String> environmentVariables;

  private AuthSession(Builder builder) {
    this.provider = builder.provider;
    this.storageDir = builder.storageDir.toAbsolutePath().normalize();
    this.environmentVariables = builder.environmentVariables;
  }

  /** Makes a session with default settings the one that {@link #configured()} returns. */
  public static void configure(AuthProvider provider) {
    configure(builder(provider).build());
  }

  /** Makes the given session the one that {@link #configured()} returns. */
  public static void configure(AuthSession session) {
    CONFIGURED.set(Objects.requireNonNull(session, "session"));
  }

  /**
   * Returns the configured session.
   *
   * @throws AuthSessionException when none is configured
   */
  public static AuthSession configured() {
    var session = CONFIGURED.get();
    if (session == null) {
      throw new AuthSessionException(
          "No auth provider is configured. Call AuthSession.configure(provider) before the first"
              + " test asks for a token.");
    }
    return session;
  }

  /** Starts a session that uses the given provider. */
  public static Builder builder(AuthProvider provider) {
    return new Builder(provider);
  }

  /** Returns the default user's token, and logs in with the request context if needed. */
  public String token(APIRequestContext apiRequest) {
    return token(apiRequest, AuthOptions.defaults());
  }

  /**
   * Returns a valid token, and logs in with the request context if needed. The login's cookies stay
   * in that context.
   */
  public String token(APIRequestContext apiRequest, AuthOptions options) {
    return obtain(options, given(apiRequest)).token();
  }

  /**
   * Returns a valid token, and opens a request context only if a login needs one. The caller
   * disposes it.
   */
  String token(Supplier<APIRequestContext> apiRequest, AuthOptions options) {
    return obtain(options, () -> Optional.of(apiRequest.get())).token();
  }

  /** Returns a valid token for a provider that logs in without a request context. */
  public String token(AuthOptions options) {
    return obtain(options, Optional::empty).token();
  }

  /** Returns the storage state that holds a valid token, and logs in if needed. */
  public StorageState storageState(APIRequestContext apiRequest, AuthOptions options) {
    return obtain(options, given(apiRequest)).state();
  }

  /** Returns the storage state for a provider that logs in without a request context. */
  public StorageState storageState(AuthOptions options) {
    return obtain(options, Optional::empty).state();
  }

  /**
   * Deletes the stored token of one environment and user.
   *
   * @return whether there was one
   */
  public boolean clearToken(AuthOptions options) {
    var identity = identify(options);
    return TokenFolder.find(storageDir, identity.environment(), identity.user())
        .map(folder -> folder.whileLocked(folder::delete))
        .orElse(false);
  }

  private static Supplier<Optional<APIRequestContext>> given(APIRequestContext apiRequest) {
    var present = Optional.of(apiRequest);
    return () -> present;
  }

  private Credentials obtain(
      AuthOptions options, Supplier<Optional<APIRequestContext>> apiRequest) {
    var identity = identify(options);
    var folder = TokenFolder.create(storageDir, identity.environment(), identity.user());
    // The login runs under the lock, so everyone else who needs this token waits for its result.
    return folder.whileLocked(() ->
        folder.read().flatMap(this::ifValid).orElseGet(() -> renew(folder, identity, apiRequest)));
  }

  /** Every call goes through here, so one run never uses two environments by accident. */
  private Identity identify(AuthOptions options) {
    var environment =
        options
            .environment()
            .or(() ->
                Optional.ofNullable(environmentVariables.apply(ENVIRONMENT_VARIABLE))
                    .filter(name -> !name.isBlank()));
    var requested = new AuthOptions(environment, options.user());
    return new Identity(provider.environment(requested), provider.user(requested));
  }

  // A provider can fail in any way, and each one means that the stored token is of no use.
  private Optional<Credentials> ifValid(StorageState state) {
    try {
      return credentials(state).filter(stored -> !provider.isExpired(stored.token()));
    } catch (RuntimeException | AssertionError e) {
      // The message could quote the token.
      Loggers.get()
          .warning("The auth provider could not check the stored token: " + e.getClass().getName());
      return Optional.empty();
    }
  }

  private Credentials renew(
      TokenFolder folder, Identity identity, Supplier<Optional<APIRequestContext>> apiRequest) {
    Loggers.get().info("Logging in as " + identity);
    var state = logIn(identity, apiRequest);
    var created =
        newCredentials(state, identity)
            .orElseThrow(() ->
                new AuthSessionException(
                    "The auth provider found no token in the result of its login as " + identity));
    folder.write(state);
    return created;
  }

  // A provider's login can fail in any way, and each one needs the user and environment added.
  private StorageState logIn(Identity identity, Supplier<Optional<APIRequestContext>> apiRequest) {
    try {
      var context = new LoginContext(identity.environment(), identity.user(), apiRequest.get());
      return Objects.requireNonNull(provider.login(context), "login returned null");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw loginFailed(identity, e);
    } catch (Exception | AssertionError e) {
      throw loginFailed(identity, e);
    }
  }

  // The provider's message could quote the token, and a cause would print it in every report.
  @SuppressWarnings("PMD.PreserveStackTrace")
  private Optional<Credentials> newCredentials(StorageState state, Identity identity) {
    try {
      return credentials(state);
    } catch (RuntimeException | AssertionError e) {
      throw new AuthSessionException(
          "The auth provider could not extract the token from the result of its login as %s: %s"
              .formatted(identity, e.getClass().getName()));
    }
  }

  private Optional<Credentials> credentials(StorageState state) {
    return provider
        .extractToken(state)
        .filter(token -> !token.isBlank())
        .map(token -> new Credentials(state, token));
  }

  private static AuthSessionException loginFailed(Identity identity, Throwable cause) {
    return new AuthSessionException("Login failed as " + identity, cause);
  }

  /** The resolved environment and user. */
  private record Identity(String environment, String user) {

    @Override
    public String toString() {
      return "user '%s' in environment '%s'".formatted(user, environment);
    }
  }

  private record Credentials(StorageState state, String token) {}

  /** Builds an {@link AuthSession}. */
  public static final class Builder {

    private final AuthProvider provider;
    private Path storageDir = Path.of(".auth");
    private UnaryOperator<String> environmentVariables = System::getenv;

    private Builder(AuthProvider provider) {
      this.provider = Objects.requireNonNull(provider, "provider");
    }

    /**
     * Sets the folder that holds one folder per environment. The default is {@code .auth} in the
     * working directory.
     */
    public Builder storageDir(Path storageDir) {
      this.storageDir = Objects.requireNonNull(storageDir, "storageDir");
      return this;
    }

    /** Replaces the lookup of environment variables, so that tests can set them. */
    Builder environmentVariables(UnaryOperator<String> environmentVariables) {
      this.environmentVariables = environmentVariables;
      return this;
    }

    /** Returns the session. */
    public AuthSession build() {
      return new AuthSession(this);
    }
  }
}
