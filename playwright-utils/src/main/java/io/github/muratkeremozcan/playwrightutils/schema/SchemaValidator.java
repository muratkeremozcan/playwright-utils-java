package io.github.muratkeremozcan.playwrightutils.schema;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

/**
 * Validates any body against a JSON Schema or an OpenAPI document, and an optional {@link Shape}. A
 * validator has no state, so tests that run in parallel can share one.
 */
public final class SchemaValidator {

  private static final JsonNode NUMERIC_STATUS =
      Json.tree(
          Map.of(
              "type",
              "object",
              "required",
              List.of("status"),
              "properties",
              Map.of("status", Map.of("type", "number"))),
          "schema");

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
   * <p>An OpenAPI document needs {@link ValidateSchemaOptions#at} to choose a documented response.
   * When the document does not describe that response, or none is chosen, the validator logs a
   * warning and only requires a numeric {@code status}. {@link ValidateSchemaOptions#strict} turns
   * this into a failure.
   *
   * @param schema the path of a {@code .json}, {@code .yaml} or {@code .yml} file as a {@code
   *     String}, {@code Path} or {@code File}, or the schema itself as a map, a {@code JsonNode} or
   *     any object that Jackson writes as a JSON object. An OpenAPI document has the same forms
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
      var errors = findErrors(schema, body, options);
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

  private static List<ValidationErrorDetail> findErrors(
      Object schema, Object body, ValidateSchemaOptions options) {
    var schemaTree = chooseSchema(SchemaSources.load(schema), options);
    if (body instanceof MissingNode) {
      return List.of(
          new ValidationErrorDetail(
              JsonPaths.display(JsonPaths.BODY), "is missing", "a body", "missing"));
    }
    var bodyTree = Json.tree(body, "body");
    var errors = new ArrayList<>(applySchema(schemaTree, bodyTree));
    errors.addAll(options.expectedShape().validate(bodyTree));
    return errors;
  }

  /**
   * An OpenAPI document has no JSON Schema keywords at its top, so every body would pass if it were
   * applied as it is.
   */
  private static JsonNode chooseSchema(JsonNode schema, ValidateSchemaOptions options) {
    if (!OpenApiDocument.describes(schema)) {
      if (options.strictLookup() || options.operation().isPresent()) {
        throw new SchemaSetupException(
            "at() and strict() need an OpenAPI document,"
                + " but the schema has no \"openapi\" or \"swagger\" field");
      }
      return schema;
    }
    try {
      return new OpenApiDocument(schema)
          .responseSchema(options.operation().orElse(OpenApiOperation.UNKNOWN));
    } catch (OpenApiGapException e) {
      if (options.strictLookup()) {
        throw e;
      }
      Loggers.get()
          .warning(
              e.getMessage()
                  + ". The body is only checked for a numeric status."
                  + " Use strict() to make this a failure.");
      return NUMERIC_STATUS;
    }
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
