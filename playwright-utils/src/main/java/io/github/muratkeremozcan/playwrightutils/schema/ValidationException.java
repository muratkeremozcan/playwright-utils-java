package io.github.muratkeremozcan.playwrightutils.schema;

/** Thrown when a body fails validation. The message lists every broken rule. */
public class ValidationException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final transient ValidationResult result;

  ValidationException(ValidationResult result, Throwable cause) {
    super(result.toString(), cause);
    this.result = result;
  }

  /** Returns the failed result. */
  public ValidationResult result() {
    return result;
  }
}
