package io.github.muratkeremozcan.playwrightutils.auth;

/** Thrown when a token cannot be obtained, stored or cleared. Messages never hold token values. */
public class AuthSessionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates an exception with a message. */
  public AuthSessionException(String message) {
    super(message);
  }

  /** Creates an exception with a message and the failure behind it. */
  public AuthSessionException(String message, Throwable cause) {
    super(message, cause);
  }
}
