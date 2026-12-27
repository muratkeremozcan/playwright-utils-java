package io.github.muratkeremozcan.playwrightutils.auth;

import com.microsoft.playwright.APIRequestContext;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Hands out tokens per environment and user. It logs in once, keeps the result on disk, and logs in
 * again when the token expires. Any number of threads and processes can share a storage folder.
 */
public final class AuthSession {

  private static final AtomicReference<AuthSession> CONFIGURED = new AtomicReference<>();

  private final AuthProvider provider;
  private final Path storageDir;

  private AuthSession(Builder builder) {
    this.provider = builder.provider;
    this.storageDir = builder.storageDir.toAbsolutePath().normalize();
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
    return obtain(options, Optional.of(apiRequest)).token();
  }

  /** Returns a valid token for a provider that logs in without a request context. */
  public String token(AuthOptions options) {
    return obtain(options, Optional.empty()).token();
  }

  /** Returns the storage state that holds a valid token, and logs in if needed. */
  public StorageState storageState(APIRequestContext apiRequest, AuthOptions options) {
    return obtain(options, Optional.of(apiRequest)).state();
  }

  /** Returns the storage state for a provider that logs in without a request context. */
  public StorageState storageState(AuthOptions options) {
    return obtain(options, Optional.empty()).state();
  }

  /**
   * Deletes the stored token of one environment and user.
   *
   * @return whether there was one
   */
  public boolean clearToken(AuthOptions options) {
    var environment = provider.environment(options);
    var user = provider.user(options);
    return TokenFolder.find(storageDir, environment, user)
        .map(folder -> folder.whileLocked(folder::delete))
        .orElse(false);
  }

  private Credentials obtain(AuthOptions options, Optional<APIRequestContext> apiRequest) {
    var context =
        new LoginContext(provider.environment(options), provider.user(options), apiRequest);
    var folder = TokenFolder.create(storageDir, context.environment(), context.user());
    // The login runs under the lock, so everyone else who needs this token waits for its result.
    return folder.whileLocked(
        () -> folder.read().flatMap(this::ifValid).orElseGet(() -> renew(folder, context)));
  }

  // A provider can fail in any way, and each one means that the stored token is of no use.
  private Optional<Credentials> ifValid(StorageState state) {
    try {
      return credentials(state).filter(stored -> !provider.isExpired(stored.token()));
    } catch (RuntimeException e) {
      // The message could quote the token.
      Loggers.get()
          .warning("The auth provider could not check the stored token: " + e.getClass().getName());
      return Optional.empty();
    }
  }

  private Credentials renew(TokenFolder folder, LoginContext context) {
    Loggers.get().info("Logging in as " + describe(context));
    var state = logIn(context);
    var created =
        credentials(state)
            .orElseThrow(() ->
                new AuthSessionException(
                    "The auth provider found no token in the result of its login as "
                        + describe(context)));
    folder.write(state);
    return created;
  }

  // A provider's login can fail in any way, and each one needs the user and environment added.
  private StorageState logIn(LoginContext context) {
    try {
      return Objects.requireNonNull(provider.login(context), "login returned null");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw loginFailed(context, e);
    } catch (Exception | AssertionError e) {
      throw loginFailed(context, e);
    }
  }

  private Optional<Credentials> credentials(StorageState state) {
    return provider
        .extractToken(state)
        .filter(token -> !token.isBlank())
        .map(token -> new Credentials(state, token));
  }

  private static AuthSessionException loginFailed(LoginContext context, Throwable cause) {
    return new AuthSessionException("Login failed as " + describe(context), cause);
  }

  private static String describe(LoginContext context) {
    return "user '%s' in environment '%s'".formatted(context.user(), context.environment());
  }

  private record Credentials(StorageState state, String token) {}

  /** Builds an {@link AuthSession}. */
  public static final class Builder {

    private final AuthProvider provider;
    private Path storageDir = Path.of(".auth");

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

    /** Returns the session. */
    public AuthSession build() {
      return new AuthSession(this);
    }
  }
}
