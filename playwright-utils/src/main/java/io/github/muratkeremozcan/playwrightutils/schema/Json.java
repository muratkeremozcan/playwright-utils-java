package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.function.Predicate;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

/** Converts between JSON trees and Java values without changing the type of a value. */
final class Json {

  /**
   * Fails on a conversion between types, so the text {@code "1994"} never passes for a number, and
   * on a value without properties, which would become an empty JSON object that says nothing.
   */
  private static final JsonMapper MAPPER =
      JsonMapper.builder()
          .enable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
          .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
          .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
          .withCoercionConfig(
              LogicalType.Textual,
              config ->
                  config
                      .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                      .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                      .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
          .addModule(new SimpleModule().addSerializer(Predicate.class, new PredicateRejector()))
          .build();

  private Json() {}

  /** Copies any value into a tree that is the same as if it had been parsed from JSON text. */
  static JsonNode tree(Object value, String description) {
    try {
      return MAPPER.readTree(MAPPER.writeValueAsBytes(value));
    } catch (JacksonException e) {
      throw new SchemaSetupException(
          "The %s cannot be written as JSON: %s".formatted(description, e.getOriginalMessage()), e);
    }
  }

  static JsonNode parse(byte[] content) {
    return MAPPER.readTree(content);
  }

  static String text(Object value) {
    return MAPPER.writeValueAsString(value);
  }

  static Object plain(JsonNode node) {
    return convert(node, Object.class);
  }

  static <T> T convert(JsonNode node, Class<T> type) {
    return node.isNull() || node.isMissingNode() ? null : MAPPER.treeToValue(node, type);
  }

  /** Compares two trees. Numbers are equal when their values are, so 8 equals 8.0. */
  static boolean same(JsonNode left, JsonNode right) {
    return left.equals(Json::compareLeaves, right);
  }

  private static int compareLeaves(JsonNode left, JsonNode right) {
    if (left.isNumber() && right.isNumber()) {
      return left.decimalValue().compareTo(right.decimalValue());
    }
    return left.equals(right) ? 0 : 1;
  }

  /** Jackson writes a lambda as an empty object, even when empty objects are switched off. */
  private static final class PredicateRejector extends ValueSerializer<Object> {
    @Override
    public void serialize(Object value, JsonGenerator out, SerializationContext context) {
      context.reportMappingProblem("a condition is not a JSON value");
    }
  }
}
