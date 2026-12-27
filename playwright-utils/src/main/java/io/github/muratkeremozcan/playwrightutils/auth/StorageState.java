package io.github.muratkeremozcan.playwrightutils.auth;

import java.util.Optional;
import java.util.stream.Stream;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** An immutable Playwright storage state: cookies, and local storage per origin. */
public final class StorageState {

  private static final JsonMapper MAPPER = JsonMapper.shared();
  private static final String COOKIES = "cookies";
  private static final String ORIGINS = "origins";
  private static final String NAME = "name";
  private static final String VALUE = "value";

  private final JsonNode root;

  private StorageState(JsonNode root) {
    this.root = root;
  }

  /**
   * Reads storage state JSON, such as the result of {@code APIRequestContext.storageState()}.
   *
   * @throws AuthSessionException when the text is not a JSON object
   */
  public static StorageState parse(String json) {
    return new StorageState(readObject(json));
  }

  /**
   * Wraps a token that did not arrive as a cookie, such as one from a response body, in a session
   * cookie for the given domain.
   */
  public static StorageState ofCookie(String name, String value, String domain) {
    var root = MAPPER.createObjectNode();
    root.putArray(COOKIES)
        .addObject()
        .put(NAME, name)
        .put(VALUE, value)
        .put("domain", domain)
        .put("path", "/")
        .put("expires", -1)
        .put("httpOnly", true)
        .put("secure", true)
        .put("sameSite", "Lax");
    root.putArray(ORIGINS);
    return new StorageState(root);
  }

  /** Returns the value of the first cookie with the given name. */
  public Optional<String> cookie(String name) {
    return valueOf(root.path(COOKIES).valueStream(), name);
  }

  /** Returns the first local storage value with the given name, from any origin. */
  public Optional<String> localStorage(String name) {
    return valueOf(
        root.path(ORIGINS)
            .valueStream()
            .flatMap(origin -> origin.path("localStorage").valueStream()),
        name);
  }

  /** Returns the JSON that Playwright's {@code setStorageState} accepts. It holds credentials. */
  public String json() {
    return MAPPER.writeValueAsString(root);
  }

  /** Hides the content, because it holds credentials. */
  @Override
  public String toString() {
    return "StorageState[content hidden]";
  }

  private static Optional<String> valueOf(Stream<JsonNode> entries, String name) {
    return entries
        .filter(entry -> name.equals(entry.path(NAME).stringValue(null)))
        .flatMap(entry -> Stream.ofNullable(entry.path(VALUE).stringValue(null)))
        .findFirst();
  }

  // Jackson quotes the text it cannot read, so its exception must not become the cause.
  @SuppressWarnings("PMD.PreserveStackTrace")
  private static JsonNode readObject(String json) {
    JsonNode node;
    try {
      node = MAPPER.readTree(json);
    } catch (JacksonException e) {
      throw new AuthSessionException("The storage state is not valid JSON");
    }
    if (!node.isObject()) {
      throw new AuthSessionException("The storage state is not a JSON object");
    }
    return node;
  }
}
