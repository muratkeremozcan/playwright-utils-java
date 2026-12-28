package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/**
 * Reads webhooks from the event log of MockServer.
 *
 * <p>MockServer cannot delete a single request, so {@link #delete} does nothing.
 */
public final class MockServerWebhookProvider implements WebhookProvider {

  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS", Locale.ROOT);

  private final AdminApi admin;
  private final WebhookIds ids = new WebhookIds();

  /** Creates a provider for the server at the base URL configured in the request utility. */
  public MockServerWebhookProvider(ApiRequest apiRequest) {
    this(apiRequest, null);
  }

  /**
   * Creates a provider for the server at the given base URL.
   *
   * @param apiRequest sends the admin requests
   * @param baseUrl the URL without {@code /mockserver}; null means the one configured in the
   *     request utility
   */
  public MockServerWebhookProvider(ApiRequest apiRequest, String baseUrl) {
    admin = new AdminApi(apiRequest, baseUrl, "MockServer");
  }

  @Override
  public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
    // The JSON format fails for the whole log when one body is broken JSON, and it has no ids.
    var request =
        admin
            .request()
            .put("/mockserver/retrieve")
            .query("type", "REQUESTS")
            .query("format", "LOG_ENTRIES");
    var entries = admin.body(admin.send(request, Entry[].class), "list");
    return ids.assign(Arrays.stream(entries).map(Entry::toWebhook).toList()).stream()
        .filter(filter::matches)
        .toList();
  }

  /** Does nothing, because MockServer cannot delete a single request. */
  @Override
  public void delete(String id) {
    // Failing here would make matched-only cleanup unusable.
  }

  /** Clears the log and keeps the expectations. */
  @Override
  public void reset() {
    var request = admin.request().put("/mockserver/clear").query("type", "log");
    AdminApi.requireSuccess(admin.send(request, JsonNode.class), "reset");
  }

  private record Entry(
      String correlationId, Long epochTime, String timestamp, LoggedRequest httpRequest) {

    ReceivedWebhook<JsonNode> toWebhook() {
      if (httpRequest == null) {
        throw new WebhookProviderException("A MockServer log entry has no httpRequest");
      }
      return ReceivedWebhook.parse(
          correlationId == null ? "" : correlationId,
          httpRequest.url(),
          httpRequest.method() == null ? "" : httpRequest.method().toUpperCase(Locale.ROOT),
          httpRequest.headerTexts(),
          httpRequest.bodyText(),
          receivedAt());
    }

    // Older versions write only the text, which names no time zone. Their image runs in UTC.
    private Instant receivedAt() {
      if (epochTime != null) {
        return Instant.ofEpochMilli(epochTime);
      }
      try {
        return LocalDateTime.parse(String.valueOf(timestamp), TIMESTAMP).toInstant(ZoneOffset.UTC);
      } catch (DateTimeException failure) {
        throw new WebhookProviderException(
            "A MockServer log entry has no usable time: " + timestamp, failure);
      }
    }
  }

  private record LoggedRequest(
      String method,
      String path,
      Map<String, List<String>> queryStringParameters,
      Map<String, List<String>> headers,
      JsonNode body) {

    String url() {
      var target = path == null ? "" : path;
      if (queryStringParameters == null || queryStringParameters.isEmpty()) {
        return target;
      }
      return queryStringParameters.entrySet().stream()
          .flatMap(parameter ->
              parameter.getValue().stream()
                  .map(value -> encode(parameter.getKey()) + "=" + encode(value)))
          .collect(Collectors.joining("&", target + "?", ""));
    }

    Map<String, String> headerTexts() {
      var texts = new HashMap<String, String>();
      if (headers != null) {
        headers.forEach((name, values) -> texts.put(name, String.join(", ", values)));
      }
      return texts;
    }

    /** MockServer embeds a JSON body as JSON and writes any other body as a string. */
    String bodyText() {
      if (body == null || body.isNull()) {
        return "";
      }
      return body.isString() ? body.asString() : body.toString();
    }

    private static String encode(String text) {
      // Senders usually leave these as they are, and the other providers report what was sent.
      return URLEncoder.encode(text, StandardCharsets.UTF_8)
          .replace("+", "%20")
          .replace("%3A", ":")
          .replace("%2F", "/")
          .replace("%2C", ",")
          .replace("%40", "@");
    }
  }
}
