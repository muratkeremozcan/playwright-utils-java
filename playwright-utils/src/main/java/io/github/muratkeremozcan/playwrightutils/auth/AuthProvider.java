package io.github.muratkeremozcan.playwrightutils.auth;

import java.util.Optional;

/**
 * Everything the library needs to know about an application's authentication. The library stores,
 * reuses and renews what {@link #login} returns.
 *
 * <p>Parallel tests share one provider, so its methods must be safe to call from several threads.
 */
public interface AuthProvider {

  /**
   * Returns the environment to use. By default, the requested one or {@code local}. The requested
   * one comes from the caller, or else from the environment variable {@code TEST_ENV}.
   */
  default String environment(AuthOptions requested) {
    return requested.environment().orElse("local");
  }

  /** Returns the user to use. By default, the requested one or {@code default}. */
  default String user(AuthOptions requested) {
    return requested.user().orElse("default");
  }

  /** Returns the raw token inside a storage state, or empty when it holds none. */
  Optional<String> extractToken(StorageState storageState);

  /** Tells whether a raw token can no longer be used. An expired token leads to a new login. */
  boolean isExpired(String token);

  /**
   * Logs in and returns the storage state to keep. It runs on the thread that asked for the token,
   * while every other request for the same environment and user waits.
   *
   * @throws Exception when the login fails; the caller sees it as the cause of an {@link
   *     AuthSessionException}
   */
  StorageState login(LoginContext context) throws Exception;
}
