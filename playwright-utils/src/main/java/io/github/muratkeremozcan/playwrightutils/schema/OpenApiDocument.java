package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tools.jackson.core.JsonPointer;
import tools.jackson.databind.JsonNode;

/** Finds documented responses in a Swagger 2.0 or OpenAPI 3 document. */
final class OpenApiDocument {

  private static final String OPENAPI = "openapi";
  private static final String SWAGGER = "swagger";
  private static final String PATHS = "paths";
  private static final String SCHEMA = "schema";
  private static final Pattern VERSION_2 = Pattern.compile("2(\\..*)?");
  private static final Pattern VERSION_3 = Pattern.compile("3\\.\\d.*");

  private static final List<Predicate<String>> JSON_PREFERENCES =
      List.of(
          "application/json"::equals,
          OpenApiDocument::isJson,
          type -> "application/*".equals(essence(type)),
          type -> "*/*".equals(essence(type)));

  private final JsonNode document;
  private final boolean jsonSchema2020;
  private final OpenApiReferences references;

  /**
   * Reads the version of the document.
   *
   * @throws SchemaSetupException if the version of the document is unknown, because each version
   *     has its own schema rules
   */
  OpenApiDocument(JsonNode document) {
    this.document = document;
    this.jsonSchema2020 = followsJsonSchema2020(document);
    this.references = new OpenApiReferences(document, jsonSchema2020);
  }

  static boolean describes(JsonNode schema) {
    return schema.has(OPENAPI) || schema.has(SWAGGER);
  }

  /**
   * Returns the schema of a documented response, with every schema it refers to.
   *
   * @throws OpenApiGapException if the document does not describe the response
   * @throws SchemaSetupException if it describes the response with broken references
   */
  JsonNode responseSchema(OpenApiOperation operation) {
    operation.requireComplete();
    var paths = document.path(PATHS);
    if (!paths.isObject()) {
      throw new OpenApiGapException("The OpenAPI document has no \"paths\" object");
    }
    var path = PathTemplate.find(paths.propertyNames(), operation.path());
    var label = "%s %s %d".formatted(operation.methodName(), path, operation.status());

    var pathItem = follow(JsonPointer.empty().appendProperty(PATHS).appendProperty(path), label);
    var method = pathItem.appendProperty(operation.methodField());
    if (!document.at(method).isObject()) {
      throw new OpenApiGapException(
          "Method %s is not documented for path \"%s\"".formatted(operation.methodName(), path));
    }
    var response = follow(findResponse(method, operation.status(), label), label);
    return new OpenApiSchemaExtractor(document, references, !jsonSchema2020)
        .extract(findSchema(response, label), label);
  }

  private JsonPointer findResponse(JsonPointer operation, int status, String label) {
    var place = operation.appendProperty("responses");
    var responses = document.at(place);
    if (!responses.isObject()) {
      throw new OpenApiGapException("No responses are documented for " + label);
    }
    var range = status / 100 + "XX";
    var key =
        Stream.of(Integer.toString(status), range, range.toLowerCase(Locale.ROOT), "default")
            .filter(responses::has)
            .findFirst()
            .orElseThrow(() ->
                new OpenApiGapException(
                    "Status %d is not documented for %s (documented: %s)"
                        .formatted(status, label, String.join(", ", responses.propertyNames()))));
    return place.appendProperty(key);
  }

  /** OpenAPI 3 keeps one schema for each media type. Swagger 2.0 has one for the response. */
  private JsonPointer findSchema(JsonPointer response, String label) {
    var content = document.at(response).path("content");
    var holder = response;
    if (content.isObject()) {
      var mediaType =
          jsonMediaType(List.copyOf(content.propertyNames())).orElseThrow(() -> noSchema(label));
      holder = response.appendProperty("content").appendProperty(mediaType);
    }
    var place = holder.appendProperty(SCHEMA);
    var schema = document.at(place);
    if (schema.isMissingNode()) {
      throw noSchema(label);
    }
    if (!schema.isObject() && !(jsonSchema2020 && schema.isBoolean())) {
      throw new SchemaSetupException("The response schema for " + label + " is not a schema");
    }
    return place;
  }

  /** The most specific type wins. A range that includes every type describes JSON too. */
  private static Optional<String> jsonMediaType(List<String> mediaTypes) {
    return JSON_PREFERENCES.stream()
        .flatMap(preference -> mediaTypes.stream().filter(preference))
        .findFirst();
  }

  private static boolean isJson(String mediaType) {
    var essence = essence(mediaType);
    return "application/json".equals(essence) || essence.endsWith("+json");
  }

  private static String essence(String mediaType) {
    return mediaType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
  }

  private static OpenApiGapException noSchema(String label) {
    return new OpenApiGapException("No JSON response schema is documented for " + label);
  }

  /** Path items and responses can be references to an object elsewhere in the document. */
  private JsonPointer follow(JsonPointer start, String label) {
    var visited = new HashSet<JsonPointer>();
    var place = start;
    var reference = document.at(place).path("$ref");
    while (reference.isString()) {
      place = resolve(reference.asString(), place, label);
      if (!visited.add(place)) {
        throw new OpenApiGapException(
            "Circular $ref \"%s\" while resolving %s".formatted(reference.asString(), label));
      }
      reference = document.at(place).path("$ref");
    }
    return place;
  }

  private JsonPointer resolve(String reference, JsonPointer place, String label) {
    try {
      return references.resolve(reference, references.baseAround(place));
    } catch (OpenApiGapException e) {
      throw new OpenApiGapException(e.getMessage() + " while resolving " + label, e);
    }
  }

  private static boolean followsJsonSchema2020(JsonNode document) {
    var field = document.has(OPENAPI) ? OPENAPI : SWAGGER;
    var version = document.path(field).asString("");
    if (SWAGGER.equals(field) && VERSION_2.matcher(version).matches()) {
      return false;
    }
    if (OPENAPI.equals(field) && VERSION_3.matcher(version).matches()) {
      return !version.startsWith("3.0");
    }
    throw new SchemaSetupException(
        "The %s version \"%s\" is not supported. Use Swagger 2.0 or OpenAPI 3."
            .formatted(field, version));
  }
}
