package io.github.muratkeremozcan.playwrightutils.webhook;

import java.util.Comparator;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.StringNode;

/** Parses, converts and compares webhook bodies. */
final class Payloads {

  private static final JsonMapper MAPPER =
      JsonMapper.builder()
          .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
          .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .build();

  // JSON has one number type, so 1 equals 1.0 whatever Java type each came from.
  private static final Comparator<JsonNode> BY_VALUE =
      (left, right) -> {
        if (left.isNumber() && right.isNumber()) {
          return left.decimalValue().compareTo(right.decimalValue());
        }
        return left.equals(right) ? 0 : 1;
      };

  private static final Pattern ARRAY_INDEX = Pattern.compile("0|[1-9]\\d{0,8}");

  private Payloads() {}

  /** A parsed body. An absent one is null and counts as JSON, because nothing failed to parse. */
  record Parsed(JsonNode body, boolean json) {}

  static Parsed parse(String text) {
    if (text.isBlank()) {
      return new Parsed(null, true);
    }
    try {
      return new Parsed(MAPPER.readTree(text), true);
    } catch (JacksonException failure) {
      return new Parsed(StringNode.valueOf(text), false);
    }
  }

  static JavaType typeOf(Class<?> type) {
    return MAPPER.constructType(type);
  }

  static JavaType typeOf(TypeReference<?> type) {
    return MAPPER.constructType(type);
  }

  static <T> T convert(JsonNode body, JavaType type) {
    return body == null ? null : MAPPER.treeToValue(body, type);
  }

  /** Returns the value as it looks after a trip over the network. */
  static JsonNode toJson(Object value) {
    return MAPPER.readTree(MAPPER.writeValueAsBytes(value));
  }

  static boolean sameValue(JsonNode actual, JsonNode expected) {
    return actual != null && actual.equals(BY_VALUE, expected);
  }

  /** Returns the value at a path such as {@code data.items.0.sku}, or null when it is missing. */
  static JsonNode at(JsonNode body, String path) {
    var current = body;
    for (var segment : path.split("\\.", -1)) {
      if (current == null) {
        return null;
      }
      current = child(current, segment);
    }
    return current;
  }

  private static JsonNode child(JsonNode parent, String segment) {
    if (parent.isArray()) {
      return ARRAY_INDEX.matcher(segment).matches() ? parent.get(Integer.parseInt(segment)) : null;
    }
    return parent.get(segment);
  }

  /** Checks that everything in {@code expected} is in {@code actual}. Arrays keep their length. */
  static boolean contains(JsonNode actual, JsonNode expected) {
    if (actual == null) {
      return false;
    }
    if (expected.isObject()) {
      return actual.isObject()
          && expected.properties().stream()
              .allMatch(entry -> contains(actual.get(entry.getKey()), entry.getValue()));
    }
    if (expected.isArray()) {
      if (!actual.isArray() || actual.size() != expected.size()) {
        return false;
      }
      for (var index = 0; index < expected.size(); index++) {
        if (!contains(actual.get(index), expected.get(index))) {
          return false;
        }
      }
      return true;
    }
    return sameValue(actual, expected);
  }
}
