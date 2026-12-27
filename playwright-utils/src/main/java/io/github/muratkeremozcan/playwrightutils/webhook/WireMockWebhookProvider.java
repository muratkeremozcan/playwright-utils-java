package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestBuilder;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;
import io.github.muratkeremozcan.playwrightutils.api.ApiRetryConfig;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;

/**
 * Reads webhooks from the request journal of WireMock, or of any server that offers WireMock's
 * {@code /__admin/requests} API.
 */
public final class WireMockWebhookProvider implements WebhookProvider {

  private static final String REQUESTS = "/__admin/requests";
  private static final int OK = 200;
  private static final int MULTIPLE_CHOICES = 300;
  private static final int NOT_FOUND = 404;

  private final ApiRequest apiRequest;
  private final String baseUrl;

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
    this.apiRequest = Objects.requireNonNull(apiRequest, "apiRequest");
    this.baseUrl = baseUrl;
  }

  @Override
  public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
    var request = apiRequest.get(REQUESTS);
    // WireMock returns only what came after `since`, so the filter's own millisecond needs an
    // earlier value. The filter then decides, also for servers that ignore the parameter.
    filter
        .since()
        .map(since -> Instant.ofEpochMilli(since.toEpochMilli() - 1))
        .ifPresent(since -> request.query("since", since));
    var journal = body(send(request, Journal.class), "list");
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
    var response = send(apiRequest.delete(REQUESTS + "/" + id), JsonNode.class);
    if (response.status() != NOT_FOUND) {
      requireSuccess(response, "delete");
    }
  }

  @Override
  public void reset() {
    requireSuccess(send(apiRequest.delete(REQUESTS), JsonNode.class), "reset");
  }

  /**
   * Counts requests with a WireMock request pattern, such as {@code Map.of("method", "POST",
   * "urlPath", "/webhooks")}.
   */
  public int countByCriteria(Map<String, ?> criteria) {
    var request = apiRequest.post(REQUESTS + "/count").body(criteria);
    return body(send(request, Count.class), "count").count();
  }

  /** Deletes the requests that fit a WireMock request pattern. */
  public void removeByCriteria(Map<String, ?> criteria) {
    var request = apiRequest.post(REQUESTS + "/remove").body(criteria);
    requireSuccess(send(request, JsonNode.class), "remove");
  }

  private <T> ApiResponse<T> send(ApiRequestBuilder request, Class<T> type) {
    // Polling already repeats the call, and a step for each one would flood the log.
    return request.baseUrl(baseUrl).logStep(false).retry(ApiRetryConfig.none()).send(type);
  }

  private static <T> T body(ApiResponse<T> response, String action) {
    requireSuccess(response, action);
    if (response.body() == null) {
      throw new WebhookProviderException(
          "The mock server's answer to the %s request is not in WireMock's format"
              .formatted(action));
    }
    return response.body();
  }

  private static void requireSuccess(ApiResponse<?> response, String action) {
    if (response.status() < OK || response.status() >= MULTIPLE_CHOICES) {
      throw new WebhookProviderException(
          "The mock server answered the %s request with status %d"
              .formatted(action, response.status()));
    }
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
