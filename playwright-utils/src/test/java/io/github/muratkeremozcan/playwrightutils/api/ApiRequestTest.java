package io.github.muratkeremozcan.playwrightutils.api;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.binaryEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType;
import static com.github.tomakehurst.wiremock.client.WireMock.status;
import static com.github.tomakehurst.wiremock.client.WireMock.temporaryRedirect;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.microsoft.playwright.APIRequest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.TimeoutError;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;

@WireMockTest
class ApiRequestTest {

  private static final String JSON = "application/json";
  private static final String MOVIE = "{\"id\":1,\"name\":\"Inception\"}";

  @RegisterExtension
  private static final WireMockExtension OTHER_SERVER =
      WireMockExtension.newInstance().options(options().dynamicPort()).build();

  private static Playwright playwright;

  private final RecordingLogger logger = new RecordingLogger();
  private APIRequestContext requestContext;
  private WireMock server;
  private String serverUrl;
  private ApiRequest apiRequest;

  record Movie(int id, String name) {}

  record Release(LocalDate date, String note) {}

  record Price(BigDecimal amount) {}

  @BeforeAll
  static void startPlaywright() {
    playwright =
        Playwright.create(
            new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
  }

  @AfterAll
  static void stopPlaywright() {
    playwright.close();
  }

  @BeforeEach
  void setUp(WireMockRuntimeInfo wireMock) {
    Loggers.register(logger);
    server = wireMock.getWireMock();
    serverUrl = wireMock.getHttpBaseUrl();
    requestContext = playwright.request().newContext();
    apiRequest = new ApiRequest(requestContext, serverUrl);
  }

  @AfterEach
  void tearDown() {
    requestContext.dispose();
    Loggers.reset();
  }

  @Test
  void sendsEveryMethod() {
    stub(ok());
    Map<String, Function<String, ApiRequestBuilder>> methods =
        Map.of(
            "GET", apiRequest::get,
            "POST", apiRequest::post,
            "PUT", apiRequest::put,
            "PATCH", apiRequest::patch,
            "DELETE", apiRequest::delete,
            "HEAD", apiRequest::head);

    methods.forEach(
        (name, method) -> assertThat(method.apply("/" + name).send().status()).isEqualTo(200));

    assertThat(server.getServeEvents())
        .extracting(event -> event.getRequest().getMethod().getName())
        .containsExactlyInAnyOrderElementsOf(methods.keySet());
    assertThat(server.getServeEvents())
        .allSatisfy(event ->
            assertThat(event.getRequest().getUrl())
                .isEqualTo("/" + event.getRequest().getMethod().getName()));
  }

  @Test
  void returnsStatusAndTypedBody() {
    stub(status(201).withHeader("Content-Type", JSON).withBody(MOVIE));

    var response = apiRequest.post("/movies").send(Movie.class);

    assertThat(response.status()).isEqualTo(201);
    assertThat(response.body()).isEqualTo(new Movie(1, "Inception"));
  }

  @Test
  void readsGenericTypes() {
    stub(okForContentType(JSON, "[" + MOVIE + "]"));

    List<Movie> movies = apiRequest.get("/movies").send(new TypeReference<List<Movie>>() {}).body();

    assertThat(movies).containsExactly(new Movie(1, "Inception"));
  }

  @Test
  void readsUntypedJsonAsTree() {
    stub(okForContentType(JSON, MOVIE));

    assertThat(apiRequest.get("/movies/1").send().body().get("name").stringValue())
        .isEqualTo("Inception");
  }

  @Test
  void keepsFieldsThatTheTypeDoesNotHave() {
    stub(okForContentType(JSON, "{\"id\":1,\"name\":\"Inception\",\"year\":2010}"));

    var response = apiRequest.get("/movies/1").send(Movie.class);

    assertThat(response.body()).isEqualTo(new Movie(1, "Inception"));
    assertThat(response.rawBody().get("year").intValue()).isEqualTo(2010);
  }

  @Test
  void keepsAllDigitsOfDecimals() {
    stub(okForContentType(JSON, "{\"amount\":12345678901234567890.123456789}"));

    assertThat(apiRequest.get("/price").send(Price.class).body().amount())
        .isEqualTo(new BigDecimal("12345678901234567890.123456789"));
  }

  @Test
  void prefersTheExplicitBaseUrl() {
    stub(ok());
    var configuredElsewhere = new ApiRequest(requestContext, "http://configured.invalid");

    var response = configuredElsewhere.get("/movies").baseUrl(serverUrl + "/explicit").send();

    assertThat(response.status()).isEqualTo(200);
    verifyOneCall("/explicit/movies");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " "})
  void usesTheConfiguredBaseUrlWhenTheExplicitOneIsBlank(String blank) {
    stub(ok());

    apiRequest.get("/movies").baseUrl(blank).send();

    verifyOneCall("/movies");
  }

  @Test
  void usesTheRawPathWithoutBaseUrl() {
    stub(ok());

    new ApiRequest(requestContext).get(serverUrl + "/raw").send();

    verifyOneCall("/raw");
  }

  @Test
  void leavesRelativePathsToTheRequestContextWithoutBaseUrl() {
    stub(ok());
    var context =
        playwright.request().newContext(new APIRequest.NewContextOptions().setBaseURL(serverUrl));

    new ApiRequest(context).get("/movies").send();
    context.dispose();

    verifyOneCall("/movies");
  }

  @ParameterizedTest
  @CsvSource({"/api,movies", "/api/,movies", "/api,/movies", "/api/,/movies", "/api//,//movies"})
  void joinsBaseUrlAndPathWithOneSlash(String base, String path) {
    stub(ok());

    apiRequest.get(path).baseUrl(serverUrl + base).send();

    verifyOneCall("/api/movies");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "application/json",
        "application/json; charset=utf-8",
        "Application/JSON",
        "application/problem+json"
      })
  void parsesJsonContentTypes(String contentType) {
    stub(okForContentType(contentType, MOVIE));

    assertThat(apiRequest.get("/movies/1").send(Movie.class).body())
        .isEqualTo(new Movie(1, "Inception"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"text/plain", "text/html; charset=utf-8"})
  void returnsTextAsString(String contentType) {
    stub(okForContentType(contentType, "{plain} text"));

    var response = apiRequest.get("/health").send(String.class);

    assertThat(response.body()).isEqualTo("{plain} text");
    assertThat(response.rawBody().stringValue()).isEqualTo("{plain} text");
    assertThat(apiRequest.get("/health").send().body().stringValue()).isEqualTo("{plain} text");
  }

  @Test
  void returnsNullBodyForOtherContentTypes() {
    stub(okForContentType("application/pdf", "%PDF"));

    var response = apiRequest.get("/file").send();

    assertThat(response.status()).isEqualTo(200);
    assertThat(response.body()).isNull();
    assertThat(response.rawBody()).isNull();
    assertThat(logger.warnings).isEmpty();
  }

  @Test
  void returnsNullBodyWithoutContentType() {
    stub(ok("text"));

    assertThat(apiRequest.get("/file").send().body()).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"id\":", "<html>", "{} trailing"})
  void warnsAndReturnsNullBodyForBrokenJson(String body) {
    stub(status(400).withHeader("Content-Type", JSON).withBody(body));

    var response = apiRequest.get("/broken").send(Movie.class);

    assertThat(response.status()).isEqualTo(400);
    assertThat(response.body()).isNull();
    assertThat(logger.warnings).singleElement().asString().contains("400").contains("JSON");
  }

  @Test
  void keepsTheRawBodyWhenItDoesNotFitTheType() {
    stub(status(422).withHeader("Content-Type", JSON).withBody("[\"name is required\"]"));

    var response = apiRequest.post("/movies").send(Movie.class);

    assertThat(response.status()).isEqualTo(422);
    assertThat(response.body()).isNull();
    assertThat(response.rawBody().get(0).stringValue()).isEqualTo("name is required");
    assertThat(logger.warnings)
        .singleElement()
        .asString()
        .contains("422")
        .contains(Movie.class.getName());
  }

  @Test
  void treatsAnEmptyJsonBodyAsNullWithoutWarning() {
    stub(okForContentType(JSON, ""));

    assertThat(apiRequest.head("/movies").send(Movie.class).body()).isNull();
    assertThat(apiRequest.delete("/movies/1").send().body()).isNull();
    assertThat(logger.warnings).isEmpty();
  }

  @Test
  void sendsObjectsAsJson() {
    stub(ok());

    apiRequest.post("/releases").body(new Release(LocalDate.of(2010, 7, 16), "İlk")).send();

    server.verifyThat(
        anyRequestedFor(urlEqualTo("/releases"))
            .withHeader("Content-Type", equalTo(JSON))
            .withRequestBody(equalToJson("{\"date\":\"2010-07-16\",\"note\":\"İlk\"}")));
  }

  @Test
  void keepsTheContentTypeOfTheCaller() {
    stub(ok());

    apiRequest
        .patch("/movies/1")
        .header("content-type", "application/merge-patch+json")
        .body(Map.of("name", "Tenet"))
        .send();

    server.verifyThat(
        anyRequestedFor(anyUrl())
            .withHeader("Content-Type", equalTo("application/merge-patch+json"))
            .withRequestBody(equalToJson("{\"name\":\"Tenet\"}")));
  }

  @ParameterizedTest
  @ValueSource(strings = {JSON, "text/plain"})
  void sendsStringsAndBytesUnchanged(String contentType) {
    stub(ok());
    var bytes = new byte[] {0, (byte) 0xFF, 10};

    apiRequest.post("/text").header("Content-Type", contentType).body("{not json").send();
    apiRequest.post("/bytes").header("Content-Type", contentType).body(bytes).send();

    server.verifyThat(anyRequestedFor(urlEqualTo("/text")).withRequestBody(equalTo("{not json")));
    server.verifyThat(anyRequestedFor(urlEqualTo("/bytes")).withRequestBody(binaryEqualTo(bytes)));
  }

  @Test
  void sendsHeadersAndQuery() {
    stub(ok());

    apiRequest
        .get("/search")
        .headers(Map.of("Authorization", "Bearer old", "X-Trace", "7"))
        .header("authorization", "Bearer new")
        .query("q", "search term & more")
        .query(Map.of("active", true))
        .query("page", 1)
        .query("skipped", null)
        .send();

    server.verifyThat(
        anyRequestedFor(anyUrl())
            .withHeader("Authorization", equalTo("Bearer new"))
            .withHeader("X-Trace", equalTo("7"))
            .withQueryParam("q", equalTo("search term & more"))
            .withQueryParam("active", equalTo("true"))
            .withQueryParam("page", equalTo("1"))
            .withQueryParam("skipped", absent()));
  }

  @ParameterizedTest
  @ValueSource(ints = {500, 502, 503, 504})
  void retriesTransientServerErrors(int transientStatus) {
    stubSequence(status(transientStatus), status(transientStatus), okForContentType(JSON, MOVIE));

    var response =
        apiRequest
            .post("/movies")
            .query("notify", true)
            .body(new Movie(1, "Inception"))
            .retry(fast().build())
            .send(Movie.class);

    assertThat(response.status()).isEqualTo(200);
    assertThat(response.body()).isEqualTo(new Movie(1, "Inception"));
    server.verifyThat(
        3, anyRequestedFor(urlEqualTo("/movies?notify=true")).withRequestBody(equalToJson(MOVIE)));
    assertThat(logger.warnings)
        .hasSize(2)
        .first()
        .asString()
        .contains("POST " + serverUrl + "/movies returned " + transientStatus)
        .contains("attempt 1/4");
  }

  @Test
  void retriesByDefault() {
    stubSequence(status(503), ok());

    assertThat(apiRequest.get("/movies").send().status()).isEqualTo(200);
    verifyCalls(2);
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 403, 404, 409, 429, 501})
  void returnsOtherErrorsWithoutRetry(int otherStatus) {
    stub(status(otherStatus));

    assertThat(apiRequest.get("/movies").send().status()).isEqualTo(otherStatus);
    verifyCalls(1);
  }

  @Test
  void returnsTheLastResponseWhenRetriesRunOut() {
    stub(status(503).withHeader("Content-Type", JSON).withBody("{\"error\":\"down\"}"));

    var response = apiRequest.get("/movies").retry(fast().build()).send();

    assertThat(response.status()).isEqualTo(503);
    assertThat(response.body().get("error").stringValue()).isEqualTo("down");
    verifyCalls(4);
  }

  @Test
  void sendsOnceWithoutRetries() {
    stub(status(500));

    assertThat(apiRequest.get("/movies").retry(ApiRetryConfig.none()).send().status())
        .isEqualTo(500);
    verifyCalls(1);
  }

  @Test
  void retriesOnlyTheConfiguredStatusCodes() {
    stub(status(429));

    apiRequest
        .get("/movies")
        .retry(fast().maxRetries(1).retryStatusCodes(Set.of(429)).build())
        .send();

    verifyCalls(2);
  }

  @Test
  void recoversFromConnectionFailure() {
    stubSequence(ok().withFault(Fault.CONNECTION_RESET_BY_PEER), ok());

    assertThat(apiRequest.get("/movies").retry(fast().build()).send().status()).isEqualTo(200);
    assertThat(logger.warnings).hasSize(1);
  }

  @Test
  void throwsWithTheCauseWhenEveryAttemptFailsToConnect() throws Exception {
    var url = "http://127.0.0.1:" + closedPort();

    var failure =
        catchThrowableOfType(
            ApiNetworkException.class,
            () ->
                apiRequest
                    .get("/movies")
                    .baseUrl(url)
                    .header("Authorization", "Bearer secret")
                    .retry(fast().build())
                    .send());

    assertThat(failure)
        .hasCauseInstanceOf(PlaywrightException.class)
        .hasMessageContaining("GET " + url + "/movies")
        .hasMessageContaining("ECONNREFUSED")
        .hasMessageContaining("attempts: 4");
    assertThat(logger.warnings).hasSize(3);
    assertThat(failure.getMessage() + logger.warnings).doesNotContain("secret");
  }

  @Test
  void throwsTheSameExceptionWithoutRetries() throws Exception {
    var request =
        apiRequest
            .get("/movies")
            .baseUrl("http://127.0.0.1:" + closedPort())
            .retry(ApiRetryConfig.none());

    assertThatThrownBy(request::send)
        .isInstanceOf(ApiNetworkException.class)
        .hasCauseInstanceOf(PlaywrightException.class);
    assertThat(logger.warnings).isEmpty();
  }

  @Test
  void appliesTheTimeoutToTheRequest() {
    stub(ok().withFixedDelay(300));

    // Half a millisecond must not round to zero, which would disable the timeout.
    for (var timeout : List.of(Duration.ofMillis(1), Duration.ofNanos(500_000))) {
      var request = apiRequest.get("/slow").timeout(timeout).retry(ApiRetryConfig.none());

      assertThatThrownBy(request::send)
          .isInstanceOf(ApiNetworkException.class)
          .hasCauseInstanceOf(TimeoutError.class)
          .hasMessageContaining("Timeout");
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void waitsWhenTheTimeoutIsZeroOrNegative(int millis) {
    stub(ok().withFixedDelay(50));

    assertThat(apiRequest.get("/slow").timeout(Duration.ofMillis(millis)).send().status())
        .isEqualTo(200);
  }

  @Test
  void stopsRetryingWhenTheThreadIsInterrupted() {
    stub(status(503));
    var request =
        apiRequest.get("/movies").retry(fast().initialDelay(Duration.ofSeconds(5)).build());
    // The interruption has to arrive during the wait, and the first warning comes right before it.
    Loggers.register(
        new RecordingLogger() {
          @Override
          public void warning(String message) {
            Thread.currentThread().interrupt();
          }
        });

    assertThatThrownBy(request::send)
        .isInstanceOf(ApiNetworkException.class)
        .hasCauseInstanceOf(InterruptedException.class);
    assertThat(Thread.interrupted()).isTrue();
    verifyCalls(1);
  }

  @Test
  void sendsOnceWhenTheThreadIsInterruptedDuringTheRequest() throws Exception {
    var caller = Thread.currentThread();
    var connections = new AtomicInteger();
    try (var silentServer = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
      Thread.ofVirtual().start(() -> interruptOnConnection(silentServer, caller, connections));
      var request =
          apiRequest
              .post("/movies")
              .baseUrl("http://127.0.0.1:" + silentServer.getLocalPort())
              .timeout(Duration.ofSeconds(2))
              .retry(fast().maxRetries(1).build());

      var failure = catchThrowableOfType(ApiNetworkException.class, request::send);

      // Reading the flag clears it, so the cleanup below can use Playwright.
      assertThat(Thread.interrupted()).isTrue();
      assertThat(failure)
          .hasRootCauseInstanceOf(InterruptedException.class)
          .hasMessageContaining("POST")
          .hasMessageContaining("interrupted");
      assertThat(connections).hasValue(1);
      assertThat(logger.warnings).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"text/plain", "application/json"})
  void leavesTheBodyOutOfWarnings(String contentType) {
    stub(okForContentType(contentType, "\"secret-token\""));

    assertThat(apiRequest.get("/token").send(Movie.class).body()).isNull();

    assertThat(logger.warnings)
        .singleElement()
        .asString()
        .contains("200")
        .contains(Movie.class.getName())
        .contains("Exception")
        .doesNotContain("secret");
  }

  @Test
  void leavesBrokenJsonOutOfWarnings() {
    stub(okForContentType(JSON, "secret-token"));

    assertThat(apiRequest.get("/token").send(Movie.class).body()).isNull();

    assertThat(logger.warnings)
        .singleElement()
        .asString()
        .contains("line 1")
        .doesNotContain("secret");
  }

  @ParameterizedTest
  @ValueSource(strings = {"127.0.0.1", "localhost"})
  void dropsCredentialsOnRedirectsToAnotherOrigin(String host) {
    // The second server has another port, so the origin differs even on the same host.
    OTHER_SERVER.stubFor(any(anyUrl()).willReturn(ok()));
    stub(temporaryRedirect("http://" + host + ":" + OTHER_SERVER.getPort() + "/target"));

    assertThat(sendCredentials("/start").status()).isEqualTo(200);

    server.verifyThat(
        1,
        anyRequestedFor(urlEqualTo("/start"))
            .withHeader("Authorization", equalTo("Bearer token"))
            .withHeader("Cookie", equalTo("session=1")));
    OTHER_SERVER.verify(
        1,
        anyRequestedFor(urlEqualTo("/target"))
            .withHeader("Authorization", absent())
            .withHeader("Cookie", absent())
            .withHeader("X-Api-Key", equalTo("key")));
  }

  @Test
  void dropsOnlyTheCookieHeaderOnRedirectsWithinTheOrigin() {
    stub(ok());
    server.register(any(urlEqualTo("/start")).willReturn(temporaryRedirect("/target")));

    sendCredentials("/start");

    server.verifyThat(
        1,
        anyRequestedFor(urlEqualTo("/target"))
            .withHeader("Authorization", equalTo("Bearer token"))
            .withHeader("Cookie", absent())
            .withHeader("X-Api-Key", equalTo("key")));
  }

  @Test
  void logsOneStepForEachRequestUnlessDisabled() {
    stubSequence(status(503), ok());

    apiRequest.get("/movies").retry(fast().build()).send();
    apiRequest.get("/quiet").logStep(false).send();

    assertThat(logger.steps).containsExactly("API GET " + serverUrl + "/movies");
  }

  @Test
  void sendsTheSameRequestAgain() {
    stub(ok());
    var request = apiRequest.get("/movies").query("page", 1);

    request.send();
    request.send();

    server.verifyThat(2, anyRequestedFor(urlEqualTo("/movies?page=1")));
  }

  private static ApiRetryConfig.Builder fast() {
    return ApiRetryConfig.builder().initialDelay(Duration.ofMillis(1));
  }

  private ApiResponse<JsonNode> sendCredentials(String path) {
    return apiRequest
        .get(path)
        .header("Authorization", "Bearer token")
        .header("Cookie", "session=1")
        .header("X-Api-Key", "key")
        .send();
  }

  // A connection proves that the request is on its way when the interruption comes.
  private static void interruptOnConnection(
      ServerSocket server, Thread caller, AtomicInteger connections) {
    try {
      while (!server.isClosed()) {
        server.accept();
        connections.incrementAndGet();
        caller.interrupt();
      }
    } catch (IOException expected) {
      // The test is over and has closed the server.
    }
  }

  private static int closedPort() throws Exception {
    try (var socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      return socket.getLocalPort();
    }
  }

  private void stub(ResponseDefinitionBuilder response) {
    server.register(any(anyUrl()).willReturn(response));
  }

  private void stubSequence(ResponseDefinitionBuilder... responses) {
    for (var call = 0; call < responses.length; call++) {
      server.register(
          any(anyUrl())
              .inScenario("sequence")
              .whenScenarioStateIs(call == 0 ? Scenario.STARTED : "call " + call)
              .willSetStateTo("call " + Math.min(call + 1, responses.length - 1))
              .willReturn(responses[call]));
    }
  }

  private void verifyOneCall(String url) {
    server.verifyThat(1, anyRequestedFor(urlEqualTo(url)));
  }

  private void verifyCalls(int count) {
    server.verifyThat(count, anyRequestedFor(anyUrl()));
  }
}
