package io.github.muratkeremozcan.playwrightutils.schema;

/** Signals that a validation could not run, for example because the schema cannot be read. */
class SchemaSetupException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  SchemaSetupException(String message) {
    super(message);
  }

  SchemaSetupException(String message, Throwable cause) {
    super(message, cause);
  }
}
