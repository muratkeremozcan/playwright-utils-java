package io.github.muratkeremozcan.playwrightutils.api;

import com.microsoft.playwright.APIResponse;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.util.Locale;
import java.util.function.Supplier;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.StringNode;

/** Writes request bodies as JSON and reads response bodies by content type. */
final class JsonBodies {

  private static final JsonMapper MAPPER = new JsonMapper();

  private JsonBodies() {}

  static JavaType typeOf(Class<?> type) {
    return MAPPER.constructType(type);
  }

  static JavaType typeOf(TypeReference<?> type) {
    return MAPPER.constructType(type);
  }

  static byte[] write(Object body) {
    return MAPPER.writeValueAsBytes(body);
  }

  static JsonNode toTree(Object value) {
    return MAPPER.valueToTree(value);
  }

  static <T> ApiResponse<T> read(APIResponse response, JavaType type) {
    var status = response.status();
    var mediaType = mediaType(response);
    if (isJson(mediaType)) {
      var content = response.body();
      var raw = orNull(status, "JSON", () -> presentOrNull(MAPPER.readTree(content)));
      // Reading the bytes again keeps decimals that the tree rounds to a double.
      return respond(status, raw, type, () -> MAPPER.readValue(content, type));
    }
    if (mediaType.startsWith("text/")) {
      var raw = StringNode.valueOf(response.text());
      return respond(status, raw, type, () -> MAPPER.treeToValue(raw, type));
    }
    return new ApiResponse<>(status, null, null);
  }

  private static <T> ApiResponse<T> respond(
      int status, JsonNode raw, JavaType type, Supplier<T> reader) {
    return new ApiResponse<>(
        status, raw == null ? null : orNull(status, type.toCanonical(), reader), raw);
  }

  private static <R> R orNull(int status, String target, Supplier<R> reader) {
    try {
      return reader.get();
    } catch (JacksonException failure) {
      Loggers.get()
          .warning(
              "Could not read the body of status %d as %s: %s"
                  .formatted(status, target, describe(failure)));
      return null;
    }
  }

  // Jackson's message quotes the body, so logging it could leak a token.
  private static String describe(JacksonException failure) {
    var kind = failure.getClass().getSimpleName();
    var location = failure.getLocation();
    return location == null || location.getLineNr() < 1
        ? kind
        : "%s at line %d, column %d".formatted(kind, location.getLineNr(), location.getColumnNr());
  }

  private static String mediaType(APIResponse response) {
    var contentType = response.headers().getOrDefault("content-type", "");
    return contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
  }

  private static boolean isJson(String mediaType) {
    return "application/json".equals(mediaType) || mediaType.endsWith("+json");
  }

  // An empty body, such as the one of a HEAD response, has nothing to parse.
  private static JsonNode presentOrNull(JsonNode node) {
    return node.isMissingNode() ? null : node;
  }
}
