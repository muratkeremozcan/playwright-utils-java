package io.github.muratkeremozcan.playwrightutils.api;

/** Reports a request that received no response. The cause is the error of the last attempt. */
public final class ApiNetworkException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  ApiNetworkException(String message, Throwable cause) {
    super(message, cause);
  }
}
