package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Options of a schema validation. Instances are immutable: each method returns a changed copy.
 *
 * <pre>{@code
 * options().shape(shape().field("status", 200)).mode(ValidationMode.RETURN)
 * at("/movies", "POST", 200).strict()
 * }</pre>
 */
public final class ValidateSchemaOptions {

  private static final ValidateSchemaOptions DEFAULTS =
      new ValidateSchemaOptions(Shape.shape(), ValidationMode.THROW, null, false);

  private final Shape expectedShape;
  private final ValidationMode validationMode;
  private final OpenApiOperation operation;
  private final boolean strictLookup;

  private ValidateSchemaOptions(
      Shape expectedShape,
      ValidationMode validationMode,
      OpenApiOperation operation,
      boolean strictLookup) {
    this.expectedShape = expectedShape;
    this.validationMode = validationMode;
    this.operation = operation;
    this.strictLookup = strictLookup;
  }

  /** Returns the default options: no shape, and an exception when the validation fails. */
  public static ValidateSchemaOptions options() {
    return DEFAULTS;
  }

  /**
   * Returns the default options for one response that an OpenAPI document describes.
   *
   * @param path the documented path, such as {@code /movies/{id}}, or a concrete one, such as
   *     {@code /movies/42}
   * @param method the HTTP method, in upper or lower case
   * @param status the HTTP status code
   */
  public static ValidateSchemaOptions at(String path, String method, int status) {
    return new ValidateSchemaOptions(
        Shape.shape(), ValidationMode.THROW, new OpenApiOperation(path, method, status), false);
  }

  /**
   * Makes the validation fail when the OpenAPI document does not describe the response. Without
   * this, the validator logs a warning and only requires a numeric {@code status}.
   */
  public ValidateSchemaOptions strict() {
    return new ValidateSchemaOptions(expectedShape, validationMode, operation, true);
  }

  /** Sets the values that the body must hold besides following the schema. */
  public ValidateSchemaOptions shape(Shape shape) {
    return new ValidateSchemaOptions(
        Objects.requireNonNull(shape, "shape"), validationMode, operation, strictLookup);
  }

  /** Sets the expected values from a map, as {@link Shape#of(Map)} reads it. */
  public ValidateSchemaOptions shape(Map<String, ?> shape) {
    return shape(Shape.of(shape));
  }

  /** Sets what happens when the validation fails. */
  public ValidateSchemaOptions mode(ValidationMode mode) {
    return new ValidateSchemaOptions(
        expectedShape, Objects.requireNonNull(mode, "mode"), operation, strictLookup);
  }

  Shape expectedShape() {
    return expectedShape;
  }

  ValidationMode validationMode() {
    return validationMode;
  }

  /** Returns the documented response to use, if the caller named one. */
  Optional<OpenApiOperation> operation() {
    return Optional.ofNullable(operation);
  }

  boolean strictLookup() {
    return strictLookup;
  }
}
