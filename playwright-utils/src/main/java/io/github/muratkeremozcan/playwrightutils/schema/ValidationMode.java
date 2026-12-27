package io.github.muratkeremozcan.playwrightutils.schema;

/** What a validator does with a failed result. */
public enum ValidationMode {
  /** Throws a {@link ValidationException} that carries the result. */
  THROW,

  /** Returns the failed result. */
  RETURN
}
