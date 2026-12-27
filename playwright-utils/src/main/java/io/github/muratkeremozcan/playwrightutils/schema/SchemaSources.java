package io.github.muratkeremozcan.playwrightutils.schema;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/** Turns every supported form of a schema into a JSON tree of its own. */
final class SchemaSources {

  private SchemaSources() {}

  static JsonNode load(Object source) {
    var schema =
        switch (source) {
          case String path -> read(Path.of(path));
          case Path path -> read(path);
          case File file -> read(file.toPath());
          default -> Json.tree(source, "schema");
        };
    if (!schema.isObject()) {
      throw new SchemaSetupException(
          "The schema must be a JSON object, but it is " + schema.getNodeType());
    }
    return schema;
  }

  private static JsonNode read(Path path) {
    var resolved = path.toAbsolutePath().normalize();
    var name = resolved.toString().toLowerCase(Locale.ROOT);
    var yaml = name.endsWith(".yaml") || name.endsWith(".yml");
    if (!yaml && !name.endsWith(".json")) {
      throw new SchemaSetupException(
          "A schema file must end with .json, .yaml or .yml: " + resolved);
    }
    if (!Files.isRegularFile(resolved)) {
      throw new SchemaSetupException("Schema file not found: " + resolved);
    }
    try {
      var content = Files.readAllBytes(resolved);
      return yaml ? parseYaml(content, resolved) : Json.parse(content);
    } catch (IOException | JacksonException e) {
      throw unreadable(resolved, e);
    }
  }

  private static JsonNode parseYaml(byte[] content, Path file) {
    try {
      return YamlReader.read(content, file);
    } catch (NoClassDefFoundError e) {
      throw new SchemaSetupException(
          "YAML schema files need the library tools.jackson.dataformat:jackson-dataformat-yaml."
              + " Add it to your test dependencies.",
          e);
    }
  }

  static SchemaSetupException unreadable(Path file, Exception cause) {
    return new SchemaSetupException(
        "Schema file cannot be read: %s: %s".formatted(file, cause.getMessage()), cause);
  }
}
