package io.github.muratkeremozcan.playwrightutils.schema;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** Rewrites the keywords of Swagger 2.0 and OpenAPI 3.0 that JSON Schema 2020-12 lacks. */
final class OpenApi30Keywords {

  private static final String NULL = "null";
  private static final String NULLABLE = "nullable";

  private OpenApi30Keywords() {}

  /** Returns the schema with today's keywords. It changes the given copy. */
  static ObjectNode modernize(ObjectNode schema) {
    convertBound(schema, "minimum", "exclusiveMinimum");
    convertBound(schema, "maximum", "exclusiveMaximum");
    var nullable = schema.path(NULLABLE);
    schema.remove(NULLABLE);
    return nullable.isBoolean() && nullable.booleanValue() ? admitNull(schema) : schema;
  }

  /** The exclusive keywords were flags beside a limit. They are limits themselves today. */
  private static void convertBound(ObjectNode schema, String bound, String exclusiveBound) {
    var exclusive = schema.path(exclusiveBound);
    if (!exclusive.isBoolean()) {
      return;
    }
    schema.remove(exclusiveBound);
    if (exclusive.booleanValue() && schema.path(bound).isNumber()) {
      schema.set(exclusiveBound, schema.remove(bound));
    }
  }

  private static ObjectNode admitNull(ObjectNode schema) {
    var type = schema.path("type");
    var values = schema.path("enum");
    if (type.isMissingNode()) {
      // OpenAPI 3.0 gives nullable no effect on a list of values that has no type beside it.
      return values.isArray() ? schema : anyOf(schema);
    }
    if (type.isString()) {
      schema.putArray("type").add(type).add(NULL);
    }
    if (values.isArray() && !contains(values, JsonNodeFactory.instance.nullNode())) {
      schema.putArray("enum").addAll(values.valueStream().toList()).addNull();
    }
    return schema;
  }

  private static ObjectNode anyOf(ObjectNode schema) {
    var union = JsonNodeFactory.instance.objectNode();
    union.putArray("anyOf").add(schema).addObject().put("type", NULL);
    return union;
  }

  private static boolean contains(JsonNode values, JsonNode wanted) {
    return values.valueStream().anyMatch(wanted::equals);
  }
}
