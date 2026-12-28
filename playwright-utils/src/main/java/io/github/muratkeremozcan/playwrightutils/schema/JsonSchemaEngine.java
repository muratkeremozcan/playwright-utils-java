package io.github.muratkeremozcan.playwrightutils.schema;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaException;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/** Applies a JSON Schema to a body. Only this class touches the optional schema library. */
final class JsonSchemaEngine {

  private static final SpecificationVersion DEFAULT_VERSION = SpecificationVersion.DRAFT_2020_12;

  private static final SchemaRegistryConfig CONFIG =
      SchemaRegistryConfig.builder().formatAssertionsEnabled(false).locale(Locale.ENGLISH).build();

  /** Holds only the published metaschemas, so tests can share it. */
  private static final SchemaRegistry METASCHEMAS = newRegistry();

  private JsonSchemaEngine() {}

  static List<ValidationErrorDetail> validate(JsonNode schema, JsonNode body) {
    try {
      requireValidSchema(schema);
      return compile(schema).validate(body).stream().map(JsonSchemaEngine::toDetail).toList();
    } catch (SchemaException e) {
      throw new SchemaSetupException("The schema cannot be used: " + e.getMessage(), e);
    } catch (StackOverflowError e) {
      throw new SchemaSetupException(
          "The schema cannot be used: a $ref leads back to itself without going a level deeper", e);
    }
  }

  private static SchemaRegistry newRegistry() {
    return SchemaRegistry.withDefaultDialect(
        DEFAULT_VERSION, builder -> builder.schemaRegistryConfig(CONFIG));
  }

  private static Schema compile(JsonNode schema) {
    // A registry remembers schemas by $id. A new one keeps two schemas with the same id apart.
    var compiled = newRegistry().getSchema(schema);
    // Finds references that lead nowhere, including those in fields the body does not have.
    compiled.initializeValidators();
    return compiled;
  }

  /**
   * Without this check, a misspelled type or a misplaced keyword would give a misleading result.
   */
  private static void requireValidSchema(JsonNode schema) {
    var version =
        schema.has("$schema")
            ? SpecificationVersion.fromSchemaNode(schema)
            : Optional.of(DEFAULT_VERSION);
    // An unknown version fails with its name when the schema is compiled.
    version.ifPresent(known -> {
      var problems =
          METASCHEMAS.getSchema(SchemaLocation.of(known.getDialectId())).validate(schema);
      if (!problems.isEmpty()) {
        throw new SchemaSetupException(
            problems.stream()
                .map(problem -> path(problem) + ": " + problem.getMessage())
                .collect(Collectors.joining("; ", "The schema is not valid JSON Schema: ", "")));
      }
    });
  }

  private static ValidationErrorDetail toDetail(Error error) {
    var body = error.getInstanceNode();
    var field = error.getProperty();
    return switch (error.getKeyword()) {
      case "required" ->
          new ValidationErrorDetail(
              JsonPaths.child(pointer(error), field), error.getMessage(), "present", "missing");
      case "additionalProperties", "unevaluatedProperties" ->
          new ValidationErrorDetail(
              JsonPaths.child(pointer(error), field),
              error.getMessage(),
              "absent",
              Json.plain(body.path(field)));
      default ->
          new ValidationErrorDetail(
              path(error), error.getMessage(), Json.plain(error.getSchemaNode()), Json.plain(body));
    };
  }

  private static String path(Error error) {
    return JsonPaths.display(pointer(error));
  }

  private static String pointer(Error error) {
    return error.getInstanceLocation().toString();
  }
}
