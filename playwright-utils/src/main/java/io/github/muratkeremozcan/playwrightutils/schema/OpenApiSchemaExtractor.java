package io.github.muratkeremozcan.playwrightutils.schema;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import tools.jackson.core.JsonPointer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Copies one schema of an OpenAPI document, and every schema it refers to, into a JSON Schema that
 * stands on its own. Each referenced schema becomes a definition named after its place in the
 * document, so a schema that refers to itself ends the search too.
 */
final class OpenApiSchemaExtractor {

  /**
   * Texts for people, which cannot break a rule, and the keywords that change how references
   * resolve. The copy holds resolved references only.
   */
  private static final Set<String> LEFT_OUT =
      Set.of(
          "title",
          "description",
          "default",
          "example",
          "examples",
          "$comment",
          "$schema",
          "$id",
          "$anchor",
          "$dynamicAnchor");

  private static final String REFERENCE = "$ref";
  private static final String DYNAMIC_REFERENCE = "$dynamicRef";
  private static final String DEFINITIONS = "$defs";

  private final JsonNode document;
  private final OpenApiReferences references;
  private final boolean oldKeywords;
  private final ObjectNode definitions = JsonNodeFactory.instance.objectNode();
  private final Deque<JsonPointer> waiting = new ArrayDeque<>();
  private final Set<JsonPointer> known = new HashSet<>();
  private final Set<String> problems = new LinkedHashSet<>();

  /**
   * Prepares the copy of one schema.
   *
   * @param oldKeywords whether the document uses the keywords of Swagger 2.0 and OpenAPI 3.0
   */
  OpenApiSchemaExtractor(JsonNode document, OpenApiReferences references, boolean oldKeywords) {
    this.document = document;
    this.references = references;
    this.oldKeywords = oldKeywords;
  }

  /**
   * Copies the schema at the given place.
   *
   * @throws SchemaSetupException if a reference has no target in the document, however deep it is
   */
  JsonNode extract(JsonPointer place, String label) {
    var schema = JsonNodeFactory.instance.objectNode().put(REFERENCE, define(place));
    while (!waiting.isEmpty()) {
      var next = waiting.remove();
      definitions.set(next.toString(), copy(document.at(next), references.baseAround(next), false));
    }
    if (!problems.isEmpty()) {
      throw new SchemaSetupException(
          "The response schema for %s has invalid references: %s"
              .formatted(label, String.join("; ", problems)));
    }
    return schema.set(DEFINITIONS, definitions);
  }

  private String define(JsonPointer place) {
    if (known.add(place)) {
      waiting.add(place);
    }
    var name = place.toString().replace("~", "~0").replace("/", "~1");
    // The schema library only finds names whose tilde is written as it is.
    var encoded =
        URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20").replace("%7E", "~");
    return "#/" + DEFINITIONS + "/" + encoded;
  }

  private JsonNode copy(JsonNode node, URI around, boolean nameMap) {
    if (node.isArray()) {
      var items = JsonNodeFactory.instance.arrayNode();
      node.forEach(item -> items.add(copy(item, around, false)));
      return items;
    }
    if (!node.isObject()) {
      return node;
    }
    var fields = JsonNodeFactory.instance.objectNode();
    if (nameMap) {
      node.forEachEntry((name, schema) -> fields.set(name, copy(schema, around, false)));
      return fields;
    }
    var base = references.baseInside(node, around);
    node.forEachEntry((keyword, value) -> copyKeyword(fields, keyword, value, base));
    return oldKeywords ? OpenApi30Keywords.modernize(fields) : fields;
  }

  private void copyKeyword(ObjectNode schema, String keyword, JsonNode value, URI base) {
    if (LEFT_OUT.contains(keyword) || keyword.startsWith("x-")) {
      return;
    }
    if (REFERENCE.equals(keyword) && value.isString()) {
      copyReference(schema, value.asString(), base);
    } else if (DYNAMIC_REFERENCE.equals(keyword)) {
      problems.add("Unsupported $dynamicRef " + value);
    } else if (SchemaKeywords.holdsData(keyword)) {
      schema.set(keyword, value);
    } else {
      schema.set(keyword, copy(value, base, SchemaKeywords.holdsNamedSchemas(keyword)));
    }
  }

  private void copyReference(ObjectNode schema, String reference, URI base) {
    try {
      schema.put(REFERENCE, define(references.resolve(reference, base)));
    } catch (OpenApiGapException e) {
      problems.add(e.getMessage());
    }
  }
}
