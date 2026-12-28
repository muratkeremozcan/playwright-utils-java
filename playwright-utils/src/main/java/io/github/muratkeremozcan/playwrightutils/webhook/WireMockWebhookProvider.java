package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;

/**
 * Reads webhooks from the request journal of WireMock, or of any server that offers WireMock's
 * {@code /__admin/requests} API.
 */
public final class WireMockWebhookProvider implements WebhookProvider {

  private static final String REQUESTS = "/__admin/requests";
  private static final int NOT_FOUND = 404;

  private final AdminApi admin;

  /** Creates a provider for the server at the base URL configured in the request utility. */
  public WireMockWebhookProvider(ApiRequest apiRequest) {
    this(apiRequest, null);
  }

  /**
   * Creates a provider for the server at the given base URL.
   *
   * @param apiRequest sends the admin requests
   * @param baseUrl the URL without {@code /__admin}; null means the one configured in the request
   *     utility
   */
  public WireMockWebhookProvider(ApiRequest apiRequest, String baseUrl) {
    admin = new AdminApi(apiRequest, baseUrl, "WireMock");
  }

  @Override
  public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
    var request = admin.request().get(REQUESTS);
    // WireMock returns only what came after `since`, so the filter's own millisecond needs an
    // earlier value. The filter then decides, also for servers that ignore the parameter.
    filter
        .since()
        .map(since -> Instant.ofEpochMilli(since.toEpochMilli() - 1))
        .ifPresent(since -> request.query("since", since));
    var journal = admin.body(admin.send(request, Journal.class), "list");
    if (Boolean.TRUE.equals(journal.requestJournalDisabled())) {
      throw new WebhookProviderException(
          "The mock server's request journal is disabled, so it cannot list webhooks");
    }
    if (journal.requests() == null) {
      throw new WebhookProviderException("The mock server's journal has no \"requests\" list");
    }
    return journal.requests().stream().map(Entry::toWebhook).filter(filter::matches).toList();
  }

  /** Deletes one webhook. A webhook that is already gone counts as deleted. */
  @Override
  public void delete(String id) {
    var response = admin.send(admin.request().delete(REQUESTS + "/" + id), JsonNode.class);
    if (response.status() != NOT_FOUND) {
      AdminApi.requireSuccess(response, "delete");
    }
  }

  @Override
  public void reset() {
    AdminApi.requireSuccess(admin.send(admin.request().delete(REQUESTS), JsonNode.class), "reset");
  }

  /**
   * Counts requests with a WireMock request pattern, such as {@code Map.of("method", "POST",
   * "urlPath", "/webhooks")}.
   */
  public int countByCriteria(Map<String, ?> criteria) {
    var request = admin.request().post(REQUESTS + "/count").body(criteria);
    return admin.body(admin.send(request, Count.class), "count").count();
  }

  /** Deletes the requests that fit a WireMock request pattern. */
  public void removeByCriteria(Map<String, ?> criteria) {
    var request = admin.request().post(REQUESTS + "/remove").body(criteria);
    AdminApi.requireSuccess(admin.send(request, JsonNode.class), "remove");
  }

  private record Journal(List<Entry> requests, Boolean requestJournalDisabled) {}

  private record Count(int count) {}

  /** WireMock keeps {@code loggedDate} in the request. Some compatible servers keep it outside. */
  private record Entry(String id, LoggedRequest request, Long loggedDate) {

    ReceivedWebhook<JsonNode> toWebhook() {
      var receivedAt = request.loggedDate() == null ? loggedDate : request.loggedDate();
      if (receivedAt == null) {
        throw new WebhookProviderException("Journal entry " + id + " has no loggedDate");
      }
      return ReceivedWebhook.parse(
          id,
          request.absoluteUrl() == null ? request.url() : request.absoluteUrl(),
          request.method(),
          request.headerTexts(),
          request.body(),
          Instant.ofEpochMilli(receivedAt));
    }
  }

  private record LoggedRequest(
      String url,
      String absoluteUrl,
      String method,
      Map<String, JsonNode> headers,
      String body,
      Long loggedDate) {

    Map<String, String> headerTexts() {
      var texts = new HashMap<String, String>();
      if (headers != null) {
        headers.forEach((name, value) -> texts.put(name, text(value)));
      }
      return texts;
    }

    // WireMock writes a header that was sent several times as an array.
    private static String text(JsonNode value) {
      return value.isArray()
          ? StreamSupport.stream(value.spliterator(), false)
              .map(JsonNode::asString)
              .collect(Collectors.joining(", "))
          : value.asString();
    }
  }
}
