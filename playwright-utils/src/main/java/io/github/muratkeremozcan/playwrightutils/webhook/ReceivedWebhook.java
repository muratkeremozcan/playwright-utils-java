package io.github.muratkeremozcan.playwrightutils.webhook;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import tools.jackson.databind.JsonNode;

/**
 * A webhook that a mock server received.
 *
 * @param <T> the type of the body
 * @param id identifies the webhook in the journal
 * @param url the URL as the mock server reports it, which may be only a path
 * @param method the HTTP method in upper case
 * @param headers the request headers; lookups ignore the case of names
 * @param body the body, or null when the request had none
 * @param rawBody the body as text, empty when the request had none
 * @param json whether the body is JSON; the body is a string node when it is other text
 * @param receivedAt when the webhook arrived, by the mock server's clock
 */
public record ReceivedWebhook<T>(
    String id,
    String url,
    String method,
    Map<String, String> headers,
    T body,
    String rawBody,
    boolean json,
    Instant receivedAt) {

  /** Copies the headers. */
  public ReceivedWebhook {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(receivedAt, "receivedAt");
    var copy = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
    copy.putAll(headers);
    headers = Collections.unmodifiableMap(copy);
  }

  /** Creates a webhook from its raw parts and parses the body. Providers call this. */
  public static ReceivedWebhook<JsonNode> parse(
      String id,
      String url,
      String method,
      Map<String, String> headers,
      String rawBody,
      Instant receivedAt) {
    var text = rawBody == null ? "" : rawBody;
    var parsed = Payloads.parse(text);
    return new ReceivedWebhook<>(
        id, url, method, headers, parsed.body(), text, parsed.json(), receivedAt);
  }

  ReceivedWebhook<T> withId(String newId) {
    return new ReceivedWebhook<>(newId, url, method, headers, body, rawBody, json, receivedAt);
  }

  <R> ReceivedWebhook<R> withBody(R newBody) {
    return new ReceivedWebhook<>(id, url, method, headers, newBody, rawBody, json, receivedAt);
  }
}
