package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.List;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Builds OpenAPI documents from JSON with single quotes, which reads well in a Java string. */
final class Specs {

  private static final JsonMapper MAPPER =
      JsonMapper.builder().enable(JsonReadFeature.ALLOW_SINGLE_QUOTES).build();

  private Specs() {}

  static JsonNode json(String text) {
    return MAPPER.readTree(text);
  }

  /** A document with one component section, such as {@code 'schemas': {...}}. */
  static JsonNode spec(String version, String paths, String components) {
    return json(
        "{'openapi': '%s', 'paths': {%s}, 'components': {%s}}"
            .formatted(version, paths, components));
  }

  /** A path whose GET answers 200 with the given schema. */
  static String get(String path, String schema) {
    return "'%s': {'get': {'responses': {'200': %s}}}".formatted(path, response(schema));
  }

  static String response(String schema) {
    return "{'description': 'ok', 'content': {'application/json': {'schema': %s}}}"
        .formatted(schema);
  }

  /** Validates in strict mode and returns the paths that errors report. */
  static List<String> errorPaths(JsonNode spec, String path, int status, String body) {
    return strict(spec, path, "GET", status, body).errors().stream()
        .map(ValidationErrorDetail::path)
        .distinct()
        .toList();
  }

  static List<String> errorPaths(JsonNode spec, String path, String body) {
    return errorPaths(spec, path, 200, body);
  }

  static ValidationResult strict(Object spec, String path, String method, int status, String body) {
    return new SchemaValidator()
        .validateSchema(
            spec,
            json(body),
            ValidateSchemaOptions.at(path, method, status).strict().mode(ValidationMode.RETURN));
  }

  /** Returns the message of a validation that could not run. */
  static String gap(JsonNode spec, String path, String method, int status) {
    var error = strict(spec, path, method, status, "{}").errors().getFirst();
    if (!"schema".equals(error.path())) {
      throw new AssertionError("The validation ran: " + error);
    }
    return error.message();
  }
}
