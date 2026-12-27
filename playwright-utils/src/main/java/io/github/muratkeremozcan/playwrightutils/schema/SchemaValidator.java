package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import tools.jackson.databind.JsonNode;

/**
 * Validates any body against a JSON Schema and an optional {@link Shape}. A validator has no state,
 * so tests that run in parallel can share one.
 */
public final class SchemaValidator {

  /**
   * Validates a body with the default options.
   *
   * @see #validateSchema(Object, Object, ValidateSchemaOptions)
   */
  public ValidationResult validateSchema(Object schema, Object body) {
    return validateSchema(schema, body, ValidateSchemaOptions.options());
  }

  /**
   * Validates a body. A schema that cannot be used, such as a missing file, is a failure too and
   * follows the same mode.
   *
   * @param schema the path of a {@code .json}, {@code .yaml} or {@code .yml} file as a {@code
   *     String}, {@code Path} or {@code File}, or the schema itself as a map, a {@code JsonNode} or
   *     any object that Jackson writes as a JSON object
   * @param body the body as a map, a {@code JsonNode}, a record or any other value that Jackson can
   *     write. A {@code String} is a JSON string
   * @param options the shape and the mode
   * @return the result, which can be a failed one only in {@link ValidationMode#RETURN} mode
   * @throws ValidationException if the validation fails in {@link ValidationMode#THROW} mode
   */
  public ValidationResult validateSchema(
      Object schema, Object body, ValidateSchemaOptions options) {
    Objects.requireNonNull(schema, "schema");
    Objects.requireNonNull(options, "options");
    try {
      var errors = findErrors(schema, body, options.expectedShape());
      return finish(new ValidationResult(errors), options, null);
    } catch (SchemaSetupException e) {
      var error = new ValidationErrorDetail("schema", e.getMessage(), null, null);
      return finish(new ValidationResult(List.of(error)), options, e);
    }
  }

  private static ValidationResult finish(
      ValidationResult result, ValidateSchemaOptions options, Throwable cause) {
    if (!result.success() && options.validationMode() == ValidationMode.THROW) {
      throw new ValidationException(result, cause);
    }
    return result;
  }

  private static List<ValidationErrorDetail> findErrors(Object schema, Object body, Shape shape) {
    var schemaTree = SchemaSources.load(schema);
    var bodyTree = Json.tree(body, "body");
    var errors = new ArrayList<>(applySchema(schemaTree, bodyTree));
    errors.addAll(shape.validate(bodyTree));
    return errors;
  }

  private static List<ValidationErrorDetail> applySchema(JsonNode schema, JsonNode body) {
    try {
      return JsonSchemaEngine.validate(schema, body);
    } catch (NoClassDefFoundError e) {
      throw new SchemaSetupException(
          "Schema validation needs the library com.networknt:json-schema-validator."
              + " Add it to your test dependencies.",
          e);
    }
  }
}
