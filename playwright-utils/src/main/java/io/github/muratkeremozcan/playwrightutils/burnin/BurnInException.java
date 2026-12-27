package io.github.muratkeremozcan.playwrightutils.burnin;

/** Thrown when the changes of a project cannot be determined. */
public class BurnInException extends RuntimeException {

  /** Creates an exception with a message. */
  public BurnInException(String message) {
    super(message);
  }

  /** Creates an exception with a message and its cause. */
  public BurnInException(String message, Throwable cause) {
    super(message, cause);
  }
}
