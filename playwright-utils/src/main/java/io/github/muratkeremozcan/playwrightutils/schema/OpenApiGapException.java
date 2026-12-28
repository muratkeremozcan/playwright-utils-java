package io.github.muratkeremozcan.playwrightutils.schema;

/** Signals that an OpenAPI document does not describe the response that a caller asked for. */
final class OpenApiGapException extends SchemaSetupException {

  private static final long serialVersionUID = 1L;

  OpenApiGapException(String message) {
    super(message);
  }

  OpenApiGapException(String message, Throwable cause) {
    super(message, cause);
  }
}
