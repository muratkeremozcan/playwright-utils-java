package io.github.muratkeremozcan.playwrightutils.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRetryConfig;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

/** Runs the same tests against real servers. Each server answers {@code /webhooks} with 201. */
@Tag("docker")
class WebhookContainersTest {

  private static final int CREATED = 201;

  @Nested
  class MockServer extends Contract {

    MockServer() {
      super(mockServer("9.4.1"), 1080);
    }

    @Override
    WebhookProvider provider(ApiRequest apiRequest) {
      return new MockServerWebhookProvider(apiRequest);
    }

    @Override
    void configureStub(ApiRequest apiRequest) {
      addExpectation(apiRequest);
    }
  }

  /** This version supplies no ids. */
  @Nested
  class OldMockServer extends Contract {

    OldMockServer() {
      super(mockServer("5.15.0"), 1080);
    }

    @Override
    WebhookProvider provider(ApiRequest apiRequest) {
      return new MockServerWebhookProvider(apiRequest);
    }

    @Override
    void configureStub(ApiRequest apiRequest) {
      addExpectation(apiRequest);
    }
  }

  @Nested
  class Mockoon extends Contract {

    Mockoon() {
      super(mockoon("9.12.0", "--admin-api-token", "t0ken"), 3000);
    }

    @Override
    WebhookProvider provider(ApiRequest apiRequest) {
      return new MockoonWebhookProvider(apiRequest, null, "t0ken");
    }
  }

  /** This version supplies no ids and needs no token. */
  @Nested
  class OldMockoon extends Contract {

    OldMockoon() {
      super(mockoon("9.5.0"), 3000);
    }

    @Override
    WebhookProvider provider(ApiRequest apiRequest) {
      return new MockoonWebhookProvider(apiRequest, null, null);
    }
  }

  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  abstract static class Contract {

    private final GenericContainer<?> container;
    private final int port;

    private Playwright playwright;
    private ApiRequest apiRequest;
    private String baseUrl;
    private WebhookProvider provider;

    Contract(GenericContainer<?> container, int port) {
      this.container = container;
      this.port = port;
    }

    abstract WebhookProvider provider(ApiRequest apiRequest);

    void configureStub(ApiRequest apiRequest) {
      // Mockoon reads its routes from the data file.
    }

    @BeforeAll
    void start() {
      container.start();
      baseUrl = "http://%s:%d".formatted(container.getHost(), container.getMappedPort(port));
      playwright = Playwright.create();
      apiRequest = new ApiRequest(playwright.request().newContext(), baseUrl);
      configureStub(apiRequest);
    }

    @AfterAll
    void stop() {
      if (playwright != null) {
        playwright.close();
      }
      container.stop();
    }

    @BeforeEach
    void emptyLog() {
      provider = provider(apiRequest);
      provider.reset();
    }

    @Test
    void returnsTheNewWebhookAndIgnoresTheOlderOne() {
      MockServerWebhooks.send(baseUrl, movie(7));
      final var olderId = provider.list(WebhookFilter.all()).getFirst().id();
      var registry = registry(CleanupStrategy.FULL_RESET);

      assertThatThrownBy(() -> registry.waitFor(created(7)))
          .isInstanceOf(WebhookTimeoutException.class);

      MockServerWebhooks.send(baseUrl, movie(7));
      var webhook = registry.waitFor(created(7));

      assertThat(webhook.body()).isEqualTo(new Movie(7, "Dune"));
      assertThat(webhook.id()).isNotEqualTo(olderId);
      assertThat(webhook.method()).isEqualTo("POST");
      assertThat(webhook.url()).isEqualTo("/webhooks");
      assertThat(webhook.headers()).containsEntry("content-type", "application/json");
      registry.cleanup();
      assertThat(provider.list(WebhookFilter.all())).isEmpty();
    }

    @Test
    void listsBrokenJsonNextToOtherWebhooks() {
      var registry = registry(CleanupStrategy.FULL_RESET);
      MockServerWebhooks.send(baseUrl, "not json");
      MockServerWebhooks.send(baseUrl, movie(7));

      assertThat(registry.waitFor(created(7)).body().id()).isEqualTo(7);
      assertThatThrownBy(() -> registry.waitFor(created(8)))
          .hasMessageContaining("matched 0 of 2 received")
          .hasMessageContaining("(not JSON) \"not json\"");
    }

    @Test
    void filtersByTimeMethodAndUrl() {
      MockServerWebhooks.send(baseUrl, movie(7));
      // MockServer answers unknown paths with an error status, which would be retried.
      apiRequest.get("/health").logStep(false).retry(ApiRetryConfig.none()).send();
      var all = provider.list(WebhookFilter.all());
      var last = all.getLast();

      assertThat(all).hasSize(2);
      assertThat(provider.list(WebhookFilter.builder().method("GET").build()))
          .containsExactly(last);
      assertThat(provider.list(WebhookFilter.builder().urlPattern("/webhooks$").build()))
          .containsExactly(all.getFirst());
      assertThat(provider.list(WebhookFilter.builder().since(last.receivedAt()).build()))
          .contains(last);
      assertThat(
              provider.list(WebhookFilter.builder().since(last.receivedAt().plusMillis(1)).build()))
          .isEmpty();
    }

    @Test
    void givesSimultaneousIdenticalWebhooksStableIds() {
      IntStream.range(0, 12)
          .parallel()
          .forEach(index -> MockServerWebhooks.send(baseUrl, movie(7)));
      var before = provider.list(WebhookFilter.all());

      MockServerWebhooks.send(baseUrl, movie(7));
      var after = provider.list(WebhookFilter.all());

      assertThat(before).hasSize(12);
      assertThat(after).extracting(ReceivedWebhook::id).hasSize(13).doesNotHaveDuplicates();
      assertThat(after).containsAll(before);
    }

    @Test
    void keepsIdsWhenTheLogOverflows() {
      IntStream.range(0, 10).forEach(id -> MockServerWebhooks.send(baseUrl, movie(id)));
      var before = idsByBody();

      var next = 10;
      var after = idsByBody();
      while (after.keySet().containsAll(before.keySet()) && next < 200) {
        MockServerWebhooks.send(baseUrl, movie(next));
        next++;
        after = idsByBody();
      }

      after.keySet().retainAll(before.keySet());
      assertThat(after).isNotEmpty().hasSizeLessThan(10);
      assertThat(before).containsAllEntriesOf(after);
    }

    @Test
    void leavesTheEntryAfterMatchedOnlyCleanup() {
      var registry = registry(CleanupStrategy.MATCHED_ONLY);
      MockServerWebhooks.send(baseUrl, movie(7));
      var matched = registry.waitFor(created(7));

      registry.cleanup();

      assertThat(provider.list(WebhookFilter.all()))
          .extracting(ReceivedWebhook::id)
          .containsExactly(matched.id());
    }

    @Test
    void resetEmptiesTheLogAndKeepsTheStub() {
      MockServerWebhooks.send(baseUrl, movie(7));
      assertThat(provider.count(WebhookFilter.all())).isEqualTo(1);

      provider.reset();

      assertThat(provider.list(WebhookFilter.all())).isEmpty();
      assertThat(apiRequest.post("/webhooks").logStep(false).send().status()).isEqualTo(CREATED);
    }

    private Map<String, String> idsByBody() {
      return provider.list(WebhookFilter.all()).stream()
          .collect(Collectors.toMap(ReceivedWebhook::rawBody, ReceivedWebhook::id));
    }

    private WebhookRegistry registry(CleanupStrategy cleanup) {
      return new WebhookRegistry(
          provider,
          WebhookRegistryOptions.builder()
              .timeout(Duration.ofMillis(500))
              .interval(Duration.ofMillis(50))
              .cleanup(cleanup)
              .build());
    }
  }

  record Movie(int id, String name) {}

  private static WebhookTemplate<Movie> created(int id) {
    return WebhookTemplate.builder("movie " + id, Movie.class).matchField("id", id).build();
  }

  private static String movie(int id) {
    return "{\"id\":%d,\"name\":\"Dune\"}".formatted(id);
  }

  private static GenericContainer<?> mockServer(String version) {
    return new GenericContainer<>("mockserver/mockserver:" + version)
        .withExposedPorts(1080)
        .withEnv("MOCKSERVER_MAX_LOG_ENTRIES", "100")
        .waitingFor(Wait.forHttp("/mockserver/status").withMethod("PUT").forPort(1080));
  }

  private static void addExpectation(ApiRequest apiRequest) {
    var expectation =
        Map.of(
            "httpRequest", Map.of("path", "/webhooks"),
            "httpResponse", Map.of("statusCode", CREATED));
    var response =
        apiRequest.put("/mockserver/expectation").logStep(false).body(expectation).send();
    assertThat(response.status()).isEqualTo(CREATED);
  }

  private static GenericContainer<?> mockoon(String version, String... flags) {
    var routes =
        """
        {"uuid": "e", "lastMigration": 33, "name": "webhooks", "port": 3000, "hostname": "",
         "routes": [{"uuid": "r", "type": "http", "method": "post", "endpoint": "webhooks",
           "responses": [{"uuid": "s", "statusCode": 201, "body": "", "headers": [],
             "default": true}]}],
         "rootChildren": [{"type": "route", "uuid": "r"}]}
        """;
    var command = "--data /tmp/webhooks.json --max-transaction-logs 30 " + String.join(" ", flags);
    return new GenericContainer<>("mockoon/cli:" + version)
        .withExposedPorts(3000)
        .withCopyToContainer(Transferable.of(routes), "/tmp/webhooks.json")
        .withCommand(command.strip().split(" "))
        .waitingFor(Wait.forLogMessage(".*Server started.*", 1));
  }
}
