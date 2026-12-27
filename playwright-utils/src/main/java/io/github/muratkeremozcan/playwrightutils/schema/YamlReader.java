package io.github.muratkeremozcan.playwrightutils.schema;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import org.snakeyaml.engine.v2.schema.CoreSchema;
import tools.jackson.databind.JsonNode;

/**
 * Reads YAML files. It uses the parser that Jackson's YAML module brings, because Jackson itself
 * reads an alias as text and a merge key as a field. Only this class touches the optional library.
 */
final class YamlReader {

  private YamlReader() {}

  static JsonNode read(byte[] content, Path file) {
    var settings =
        LoadSettings.builder()
            .setSchema(new CoreSchema())
            // The limits guard against hostile input. A test's own schema can be large.
            .setCodePointLimit(Integer.MAX_VALUE)
            .setMaxAliasesForCollections(Integer.MAX_VALUE)
            .build();
    try {
      return Json.tree(
          new Load(settings).loadFromInputStream(new ByteArrayInputStream(content)), "schema");
    } catch (YamlEngineException e) {
      throw SchemaSources.unreadable(file, e);
    }
  }
}
