package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestBuilder;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/**
 * Reads webhooks from the transaction log of Mockoon's admin API.
 *
 * <p>Mockoon cannot delete a single log entry, so {@link #delete} does nothing.
 */
public final class MockoonWebhookProvider implements WebhookProvider {

  private static final String ADMIN = "/mockoon-admin";
  private static final String LOGS = ADMIN + "/logs";
  private static final int UNAUTHORIZED = 401;

  private final AdminApi admin;
  private final String adminToken;
  private final WebhookIds ids = new WebhookIds();

  /**
   * Creates a provider for the server at the given base URL.
   *
   * @param apiRequest sends the admin requests
   * @param baseUrl the URL without {@code /mockoon-admin}; null means the one configured in the
   *     request utility
   * @param adminToken the value of Mockoon's {@code --admin-api-token} flag; null for versions that
   *     need no token
   */
  public MockoonWebhookProvider(ApiRequest apiRequest, String baseUrl, String adminToken) {
    admin = new AdminApi(apiRequest, baseUrl, "Mockoon");
    this.adminToken = adminToken;
  }

  @Override
  public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
    // Without a limit, Mockoon returns only the ten oldest entries.
    var request = admin.request().get(LOGS).query("limit", Integer.MAX_VALUE);
    var entries = admin.body(send(request, Entry[].class), "list");
    return ids
        .assign(Arrays.stream(entries).filter(Entry::isReceived).map(Entry::toWebhook).toList())
        .stream()
        .filter(filter::matches)
        .toList();
  }

  /** Does nothing, because Mockoon cannot delete a single log entry. */
  @Override
  public void delete(String id) {
    // Failing here would make matched-only cleanup unusable.
  }

  /** Clears the log and keeps the routes. */
  @Override
  public void reset() {
    var request = admin.request().post(LOGS + "/purge");
    AdminApi.requireSuccess(send(request, JsonNode.class), "reset");
  }

  private <T> ApiResponse<T> send(ApiRequestBuilder request, Class<T> type) {
    if (adminToken != null) {
      request.header("Authorization", "Bearer " + adminToken);
    }
    var response = admin.send(request, type);
    if (response.status() == UNAUTHORIZED) {
      throw new WebhookProviderException(
          "Mockoon rejected the admin token. Start it with --admin-api-token and pass the same"
              + " value to MockoonWebhookProvider");
    }
    return response;
  }

  private record Entry(String uuid, String type, Long timestampMs, LoggedRequest request) {

    /** The log also holds callbacks that Mockoon sent and rejected calls to its admin API. */
    boolean isReceived() {
      return !"callback".equals(type) && !(request != null && request.path().startsWith(ADMIN));
    }

    ReceivedWebhook<JsonNode> toWebhook() {
      if (request == null || timestampMs == null) {
        throw new WebhookProviderException("A Mockoon log entry has no request or timestampMs");
      }
      return ReceivedWebhook.parse(
          uuid == null ? "" : uuid,
          request.url(),
          request.method() == null ? "" : request.method().toUpperCase(Locale.ROOT),
          request.headerTexts(),
          request.body(),
          Instant.ofEpochMilli(timestampMs));
    }
  }

  private record Header(String key, String value) {}

  private record LoggedRequest(
      String method, String urlPath, String query, List<Header> headers, String body) {

    String path() {
      return urlPath == null ? "" : urlPath;
    }

    String url() {
      return query == null || query.isEmpty() ? path() : path() + "?" + query;
    }

    Map<String, String> headerTexts() {
      var texts = new HashMap<String, String>();
      if (headers != null) {
        headers.forEach(header -> texts.put(header.key(), header.value()));
      }
      return texts;
    }
  }
}
