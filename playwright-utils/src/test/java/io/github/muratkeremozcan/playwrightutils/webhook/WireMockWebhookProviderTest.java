package io.github.muratkeremozcan.playwrightutils.webhook;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.within;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.api.ApiNetworkException;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WireMockWebhookProviderTest {

  private static final WebhookRegistryOptions FAST =
      WebhookRegistryOptions.builder()
          .timeout(Duration.ofMillis(100))
          .interval(Duration.ofMillis(20))
          .build();

  private static Playwright playwright;
  private static ApiRequest apiRequest;
  private static WireMockServer server;

  private WireMockWebhookProvider provider;

  record MovieEvent(String event, Movie data) {}

  record Movie(int id, String name) {}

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
    server.stubFor(any(anyUrl()));
    provider = new WireMockWebhookProvider(apiRequest);
  }

  @Test
  void returnsTypedPayloadOfDelayedWebhook() {
    var registry =
        new WebhookRegistry(
            provider, WebhookRegistryOptions.builder().interval(Duration.ofMillis(20)).build());
    var sending =
        MockServerWebhooks.sendLater(
            server.baseUrl(), event("movie.created", 7), Duration.ofMillis(100));

    var webhook = registry.waitFor(created(7));

    sending.join();
    assertThat(webhook.body()).isEqualTo(new MovieEvent("movie.created", new Movie(7, "Dune")));
    assertThat(webhook.method()).isEqualTo("POST");
    assertThat(webhook.url()).isEqualTo(server.baseUrl() + "/webhooks");
    assertThat(webhook.headers()).containsEntry("content-type", "application/json");
    assertThat(webhook.rawBody()).isEqualTo(event("movie.created", 7));
    assertThat(webhook.receivedAt()).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
  }

  @Test
  void returnsExactlyTheRequestedNumber() {
    var registry = new WebhookRegistry(provider, FAST);
    for (var index = 0; index < 3; index++) {
      MockServerWebhooks.send(server.baseUrl(), event("movie.created", 7));
    }

    assertThat(registry.waitForCount(created(7), 2)).hasSize(2);
  }

  @Test
  void ignoresMatchingWebhookFromBeforeTheRegistry() {
    MockServerWebhooks.send(server.baseUrl(), event("movie.created", 7));
    var olderId = provider.list(WebhookFilter.all()).getFirst().id();
    var registry = new WebhookRegistry(provider, FAST);

    assertThatThrownBy(() -> registry.waitFor(created(7)))
        .isInstanceOf(WebhookTimeoutException.class);

    MockServerWebhooks.send(server.baseUrl(), event("movie.created", 7));
    assertThat(registry.waitFor(created(7)).id()).isNotEqualTo(olderId);
  }

  @Test
  void listsTheLastTenOfTwelveWhenNothingMatches() {
    var registry = new WebhookRegistry(provider, FAST);
    IntStream.rangeClosed(1, 12)
        .forEach(id -> MockServerWebhooks.send(server.baseUrl(), event("movie.created", id)));
    var template =
        WebhookTemplate.builder("movie.deleted").matchField("event", "movie.deleted").build();

    var failure =
        catchThrowableOfType(WebhookTimeoutException.class, () -> registry.waitFor(template));

    assertThat(failure.totalReceived()).isEqualTo(12);
    assertThat(failure.receivedWebhooks()).hasSize(10);
    assertThat(failure.receivedWebhooks())
        .isSortedAccordingTo((a, b) -> a.receivedAt().compareTo(b.receivedAt()));
    assertThat(failure.matcherDetails()).containsExactly("field(event=\"movie.deleted\")");
    assertThat(failure)
        .hasMessageContaining("matched 0 of 12 received")
        .hasMessageContaining("field(event=\"movie.deleted\")")
        .hasMessageContaining("Last 10 received:");
    assertThat(failure.getMessage().lines().filter(line -> line.contains("POST"))).hasSize(10);
  }

  @Test
  void showsPlainTextBody() {
    var registry = new WebhookRegistry(provider, FAST);
    MockServerWebhooks.send(server.baseUrl(), "not json");

    assertThatThrownBy(() -> registry.waitFor(created(7)))
        .isInstanceOf(WebhookTimeoutException.class)
        .hasMessageContaining("(not JSON) \"not json\"");
  }

  @Test
  void includesTheMillisecondOfTheTimeFilter() {
    MockServerWebhooks.send(server.baseUrl(), "{}");
    var receivedAt = provider.list(WebhookFilter.all()).getFirst().receivedAt();

    assertThat(provider.list(since(receivedAt))).hasSize(1);
    assertThat(provider.list(since(receivedAt.plusNanos(999_999)))).hasSize(1);
    assertThat(provider.list(since(receivedAt.plusMillis(1)))).isEmpty();
  }

  @Test
  void filtersByMethodAndUrl() {
    MockServerWebhooks.send(server.baseUrl(), "{}");
    apiRequest.get("/health").logStep(false).send();

    assertThat(provider.list(WebhookFilter.builder().method("get").build()))
        .extracting(ReceivedWebhook::url)
        .containsExactly(server.baseUrl() + "/health");
    assertThat(provider.list(WebhookFilter.builder().urlPattern("/webhooks$").build())).hasSize(1);
    assertThat(provider.count(WebhookFilter.all())).isEqualTo(2);
  }

  @Test
  void leavesTheWebhooksOfOtherTests() {
    var matchedOnly =
        WebhookRegistryOptions.builder()
            .interval(Duration.ofMillis(20))
            .cleanup(CleanupStrategy.MATCHED_ONLY)
            .build();
    var first = new WebhookRegistry(provider, matchedOnly);
    final var second = new WebhookRegistry(provider, matchedOnly);
    IntStream.of(1, 2)
        .forEach(id -> MockServerWebhooks.send(server.baseUrl(), event("movie.created", id)));

    first.waitFor(created(1));
    first.cleanup();

    assertThat(second.waitFor(created(2)).body().data().id()).isEqualTo(2);
    assertThat(provider.count(WebhookFilter.all())).isEqualTo(1);
    second.cleanup();
    assertThat(provider.count(WebhookFilter.all())).isZero();
  }

  @Test
  void resetKeepsStubs() {
    MockServerWebhooks.send(server.baseUrl(), "{}");

    provider.reset();

    assertThat(provider.list(WebhookFilter.all())).isEmpty();
    assertThat(server.getStubMappings()).hasSize(1);
  }

  @Test
  void countsAndRemovesByCriteria() {
    MockServerWebhooks.send(server.baseUrl(), "{}");
    apiRequest.get("/health").logStep(false).send();
    var posts = Map.of("method", "POST", "urlPath", "/webhooks");

    assertThat(provider.countByCriteria(posts)).isEqualTo(1);
    provider.removeByCriteria(posts);

    assertThat(provider.countByCriteria(posts)).isZero();
    assertThat(provider.count(WebhookFilter.all())).isEqualTo(1);
  }

  @Test
  void joinsRepeatedHeaders() {
    var webhook =
        compatible(
                """
                {"requests": [{"id": "1", "request": {"url": "/webhooks", "method": "POST",
                  "headers": {"X-Tag": ["a", "b"]}, "body": "{}", "loggedDate": 5}}]}
                """)
            .list(WebhookFilter.all())
            .getFirst();

    assertThat(webhook.headers()).isEqualTo(Map.of("X-Tag", "a, b"));
    assertThat(webhook.url()).isEqualTo("/webhooks");
  }

  @Test
  void readsServerThatKeepsTheDateOutsideAndIgnoresTheTimeFilter() {
    var compatible =
        compatible(
            """
            {"requests": [
              {"id": "old", "loggedDate": 1000, "request": {"url": "/a", "method": "POST"}},
              {"id": "new", "loggedDate": 2000, "request": {"url": "/a", "method": "POST"}}]}
            """);

    assertThat(compatible.list(since(Instant.ofEpochMilli(2000))))
        .extracting(ReceivedWebhook::id)
        .containsExactly("new");
  }

  @Test
  void treatsMissingWebhookAsDeleted() {
    var compatible = compatible("{\"requests\": []}");

    assertThatCode(() -> compatible.delete("gone")).doesNotThrowAnyException();
  }

  @Test
  void explainsAnswersItCannotUse() {
    assertProblem("{\"requests\": [], \"requestJournalDisabled\": true}", "journal is disabled");
    assertProblem("{\"message\": \"hello\"}", "no \"requests\" list");
    assertProblem("[]", "not in WireMock's format");
    assertProblem(
        "{\"requests\": [{\"id\": \"1\", \"request\": {\"url\": \"/a\", \"method\": \"POST\"}}]}",
        "Journal entry 1 has no loggedDate");
  }

  @Test
  void reportsFailedAdminRequests() {
    var compatible = compatible("{\"requests\": []}");
    server.stubFor(
        delete(urlPathEqualTo("/compatible/__admin/requests")).willReturn(serverError()));
    server.stubFor(
        delete(urlPathEqualTo("/compatible/__admin/requests/1")).willReturn(serverError()));

    assertThatThrownBy(compatible::reset)
        .isInstanceOf(WebhookProviderException.class)
        .hasMessage("The mock server answered the reset request with status 500");
    assertThatThrownBy(() -> compatible.delete("1"))
        .isInstanceOf(WebhookProviderException.class)
        .hasMessageContaining("delete request with status 500");
  }

  @Test
  void failsRegistryCreationWhenTheServerIsOffline() {
    var offline = new WireMockWebhookProvider(apiRequest, "http://localhost:1");

    assertThatThrownBy(() -> new WebhookRegistry(offline)).isInstanceOf(ApiNetworkException.class);
  }

  private void assertProblem(String answer, String message) {
    var compatible = compatible(answer);
    assertThatThrownBy(() -> compatible.list(WebhookFilter.all()))
        .isInstanceOf(WebhookProviderException.class)
        .hasMessageContaining(message);
  }

  /** Stubs a server with WireMock's admin API under a path that WireMock does not own. */
  private static WireMockWebhookProvider compatible(String journal) {
    server.stubFor(get(urlPathEqualTo("/compatible/__admin/requests")).willReturn(okJson(journal)));
    server.stubFor(
        delete(urlPathEqualTo("/compatible/__admin/requests/gone"))
            .willReturn(okJson("{\"error\": \"Webhook not found\"}").withStatus(404)));
    return new WireMockWebhookProvider(apiRequest, server.baseUrl() + "/compatible/");
  }

  private static WebhookFilter since(Instant time) {
    return WebhookFilter.builder().since(time).build();
  }

  private static WebhookTemplate<MovieEvent> created(int id) {
    return WebhookTemplate.builder("movie.created", MovieEvent.class)
        .matchField("event", "movie.created")
        .matchField("data.id", id)
        .build();
  }

  private static String event(String name, int id) {
    return "{\"event\":\"%s\",\"data\":{\"id\":%d,\"name\":\"Dune\"}}".formatted(name, id);
  }
}
