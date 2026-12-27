package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.Map;
import java.util.Objects;

/**
 * Options of a schema validation. Instances are immutable: each method returns a changed copy.
 *
 * <pre>{@code
 * options().shape(shape().field("status", 200)).mode(ValidationMode.RETURN)
 * }</pre>
 */
public final class ValidateSchemaOptions {

  private static final ValidateSchemaOptions DEFAULTS =
      new ValidateSchemaOptions(Shape.shape(), ValidationMode.THROW);

  private final Shape expectedShape;
  private final ValidationMode validationMode;

  private ValidateSchemaOptions(Shape expectedShape, ValidationMode validationMode) {
    this.expectedShape = expectedShape;
    this.validationMode = validationMode;
  }

  /** Returns the default options: no shape, and an exception when the validation fails. */
  public static ValidateSchemaOptions options() {
    return DEFAULTS;
  }

  /** Sets the values that the body must hold besides following the schema. */
  public ValidateSchemaOptions shape(Shape shape) {
    return new ValidateSchemaOptions(Objects.requireNonNull(shape, "shape"), validationMode);
  }

  /** Sets the expected values from a map, as {@link Shape#of(Map)} reads it. */
  public ValidateSchemaOptions shape(Map<String, ?> shape) {
    return shape(Shape.of(shape));
  }

  /** Sets what happens when the validation fails. */
  public ValidateSchemaOptions mode(ValidationMode mode) {
    return new ValidateSchemaOptions(expectedShape, Objects.requireNonNull(mode, "mode"));
  }

  Shape expectedShape() {
    return expectedShape;
  }

  ValidationMode validationMode() {
    return validationMode;
  }
}
