package io.github.muratkeremozcan.playwrightutils.webhook;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.unauthorized;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.JsonNode;

/**
 * Reads logs recorded from real servers. Each one received a JSON webhook with a repeated header, a
 * broken JSON webhook, and {@code GET /health?b=1&a=x%20y}.
 */
class LogProvidersTest {

  private static final String TOKEN = "t0ken";

  private static Playwright playwright;
  private static ApiRequest apiRequest;
  private static WireMockServer server;

  enum Recording {
    MOCKSERVER("mockserver-9.4.1.json", LogProvidersTest::mockServer),
    OLD_MOCKSERVER("mockserver-5.15.0.json", LogProvidersTest::mockServer),
    MOCKOON("mockoon-9.12.0.json", LogProvidersTest::mockoon),
    OLD_MOCKOON("mockoon-9.5.0.json", LogProvidersTest::mockoon);

    private final String file;
    private final Function<String, WebhookProvider> factory;

    Recording(String file, Function<String, WebhookProvider> factory) {
      this.file = file;
      this.factory = factory;
    }

    WebhookProvider provider() {
      try (InputStream log = LogProvidersTest.class.getResourceAsStream("/webhook/" + file)) {
        return factory.apply(new String(log.readAllBytes(), StandardCharsets.UTF_8));
      } catch (IOException failure) {
        throw new UncheckedIOException(failure);
      }
    }
  }

  @BeforeAll
  static void start() {
    server = new WireMockServer(options().dynamicPort());
    server.start();
    playwright = Playwright.create();
    apiRequest = new ApiRequest(playwright.request().newContext(), server.baseUrl());
  }

  @AfterAll
  static void stop() {
    playwright.close();
    server.stop();
  }

  @BeforeEach
  void resetServer() {
    server.resetAll();
  }

  @ParameterizedTest
  @EnumSource
  void readsRecordedWebhooks(Recording recording) {
    var webhooks = recording.provider().list(WebhookFilter.all());

    assertThat(webhooks).extracting(ReceivedWebhook::method).containsExactly("POST", "POST", "GET");
    assertThat(webhooks)
        // Mockoon 9.5.0 logs the query decoded.
        .extracting(webhook -> webhook.url().replace(" ", "%20"))
        .containsExactly("/webhooks", "/webhooks", "/health?b=1&a=x%20y");
    assertThat(webhooks).extracting(ReceivedWebhook::json).containsExactly(true, false, true);
    assertThat(webhooks).extracting(ReceivedWebhook::id).doesNotHaveDuplicates().doesNotContain("");
    assertThat(webhooks)
        .allSatisfy(webhook ->
            assertThat(webhook.receivedAt())
                .isBetween(
                    Instant.parse("2026-12-28T00:00:00Z"), Instant.parse("2026-12-29T00:00:00Z")));
    var first = webhooks.getFirst();
    assertThat(first.body().at("/data/id").asInt()).isEqualTo(7);
    assertThat(first.headers())
        .containsEntry("content-type", "application/json")
        .containsEntry("x-tag", "a, b");
    assertThat(webhooks.get(1).rawBody()).isEqualTo("not json");
    assertThat(webhooks.get(2).body()).isNull();
  }

  @ParameterizedTest
  @EnumSource
  void returnsOnlyWhatPassesTheFilter(Recording recording) {
    var provider = recording.provider();
    var all = provider.list(WebhookFilter.all());
    var last = all.getLast();

    assertThat(provider.list(WebhookFilter.builder().method("post").build()))
        .isEqualTo(all.subList(0, 2));
    assertThat(provider.list(WebhookFilter.builder().urlPattern("/webhooks$").build()))
        .isEqualTo(all.subList(0, 2));
    assertThat(provider.list(WebhookFilter.builder().since(last.receivedAt()).build()))
        .contains(last)
        .allSatisfy(
            webhook -> assertThat(webhook.receivedAt()).isAfterOrEqualTo(last.receivedAt()));
    assertThat(
            provider.list(WebhookFilter.builder().since(last.receivedAt().plusMillis(1)).build()))
        .isEmpty();
    assertThat(provider.count(WebhookFilter.builder().method("GET").build())).isEqualTo(1);
  }

  @ParameterizedTest
  @EnumSource
  void leavesTheEntryAfterMatchedOnlyCleanup(Recording recording) {
    var recorded = recording.provider();
    var started = new StartsEmpty(recorded);
    var registry =
        new WebhookRegistry(
            started,
            WebhookRegistryOptions.builder()
                .timeout(Duration.ofMillis(100))
                .cleanup(CleanupStrategy.MATCHED_ONLY)
                .build());
    var template = WebhookTemplate.builder("movie").matchField("data.id", 7).build();
    var matched = registry.waitFor(template);

    registry.cleanup();

    assertThat(started.deleted).isEqualTo(matched.id());
    assertThat(recorded.list(WebhookFilter.all())).hasSize(3).contains(matched);
  }

  @Test
  void leavesOutCallbacksAndAdminRequestsOfMockoon() {
    var provider =
        mockoon(
            """
            [{"type": "callback", "uuid": "1", "timestampMs": 1,
              "request": {"method": "post", "urlPath": "http://other/webhooks"}},
             {"uuid": "2", "timestampMs": 2,
              "request": {"method": "get", "urlPath": "/mockoon-admin/logs"}},
             {"uuid": "3", "timestampMs": 3,
              "request": {"method": "post", "urlPath": "/webhooks", "query": "a=1"}}]
            """);

    assertThat(provider.list(WebhookFilter.all()))
        .singleElement()
        .satisfies(webhook -> {
          assertThat(webhook.id()).isEqualTo("3");
          assertThat(webhook.url()).isEqualTo("/webhooks?a=1");
        });
  }

  @Test
  void keepsTheCharactersThatQueriesUseAsTheyAre() {
    var provider =
        mockServer(
            """
            [{"epochTime": 1, "httpRequest": {"method": "GET", "path": "/search",
              "queryStringParameters": {"at": ["10:00"], "of": ["a/b,c@d"], "q": ["x y&z"]}}}]
            """);

    assertThat(provider.list(WebhookFilter.all()))
        .singleElement()
        .extracting(ReceivedWebhook::url)
        .isEqualTo("/search?at=10:00&of=a/b,c@d&q=x%20y%26z");
  }

  @Test
  void explainsRejectedMockoonToken() {
    var provider = mockoon("[]");
    var wrongToken = new MockoonWebhookProvider(apiRequest, null, "wrong");
    var noToken = new MockoonWebhookProvider(apiRequest, null, null);

    assertThat(provider.list(WebhookFilter.all())).isEmpty();
    for (var rejected : List.of(wrongToken, noToken)) {
      assertThatThrownBy(() -> rejected.list(WebhookFilter.all()))
          .isInstanceOf(WebhookProviderException.class)
          .hasMessageContaining("--admin-api-token");
      assertThatThrownBy(rejected::reset).hasMessageContaining("--admin-api-token");
    }
  }

  @Test
  void explainsAnswersItCannotUse() {
    assertProblem(mockServer("{}"), "not in MockServer's format");
    assertProblem(mockServer("[{\"epochTime\": 1}]"), "no httpRequest");
    assertProblem(mockServer("[{\"httpRequest\": {}}]"), "no usable time: null");
    assertProblem(
        mockServer("[{\"httpRequest\": {}, \"timestamp\": \"noon\"}]"), "no usable time: noon");
    assertProblem(mockoon("{\"message\": \"hello\"}"), "not in Mockoon's format");
    assertProblem(mockoon("[{\"timestampMs\": 1}]"), "no request or timestampMs");
    assertProblem(mockoon("[{\"request\": {}}]"), "no request or timestampMs");
  }

  @Test
  void reportsFailedAdminRequests() {
    server.stubFor(any(anyUrl()).willReturn(serverError()));

    for (var provider :
        List.of(
            new MockServerWebhookProvider(apiRequest),
            new MockoonWebhookProvider(apiRequest, null, TOKEN))) {
      assertProblem(provider, "list request with status 500");
      assertThatThrownBy(provider::reset)
          .isInstanceOf(WebhookProviderException.class)
          .hasMessageContaining("reset request with status 500");
    }
  }

  private static void assertProblem(WebhookProvider provider, String message) {
    assertThatThrownBy(() -> provider.list(WebhookFilter.all()))
        .isInstanceOf(WebhookProviderException.class)
        .hasMessageContaining(message);
  }

  private static WebhookProvider mockServer(String log) {
    server.stubFor(
        put(urlPathEqualTo("/mockserver/retrieve"))
            .withQueryParam("type", equalTo("REQUESTS"))
            .withQueryParam("format", equalTo("LOG_ENTRIES"))
            .willReturn(okJson(log)));
    return new MockServerWebhookProvider(apiRequest);
  }

  private static WebhookProvider mockoon(String log) {
    server.stubFor(any(anyUrl()).willReturn(unauthorized()));
    server.stubFor(
        get(urlPathEqualTo("/mockoon-admin/logs"))
            .withHeader("Authorization", equalTo("Bearer " + TOKEN))
            .withQueryParam("limit", equalTo("2147483647"))
            .willReturn(okJson(log)));
    server.stubFor(
        post("/mockoon-admin/logs/purge")
            .withHeader("Authorization", equalTo("Bearer " + TOKEN))
            .willReturn(okJson("{}")));
    return new MockoonWebhookProvider(apiRequest, null, TOKEN);
  }

  /** Shows an empty log to the registry's first read, so that the recording counts as new. */
  private static final class StartsEmpty implements WebhookProvider {

    private final WebhookProvider recorded;
    private boolean started;
    private String deleted;

    StartsEmpty(WebhookProvider recorded) {
      this.recorded = recorded;
    }

    @Override
    public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
      if (!started) {
        started = true;
        return List.of();
      }
      return recorded.list(filter);
    }

    @Override
    public void delete(String id) {
      deleted = id;
      recorded.delete(id);
    }

    @Override
    public void reset() {
      recorded.reset();
    }
  }
}
