package io.github.muratkeremozcan.playwrightutils.api;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.status;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.TimeoutError;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;

@WireMockTest
class OperationRequestTest {

  private static final String JSON = "application/json";
  private static final String MOVIE = "{\"id\":1,\"name\":\"Inception\"}";

  private static Playwright playwright;

  private final RecordingLogger logger = new RecordingLogger();
  private APIRequestContext requestContext;
  private WireMock server;
  private String serverUrl;
  private ApiRequest apiRequest;

  record NewMovie(String name) {}

  record Movie(int id, String name) {}

  record Filter(List<String> tags) {}

  record MovieQuery(Integer page, Filter filter) {}

  private static ApiOperation<Movie, NewMovie, Void> createMovie() {
    return new ApiOperation<>("POST", "/movies", Movie.class);
  }

  private static ApiOperation<Movie, Void, Void> getMovie(int id) {
    return new ApiOperation<>("GET", "/movies/" + id, Movie.class);
  }

  private static ApiOperation<List<Movie>, Void, MovieQuery> listMovies() {
    return new ApiOperation<>("GET", "/movies", new TypeReference<>() {});
  }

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
  void sendsTheBodyAndReturnsTheResponseTypeOfTheOperation() {
    stub(status(201).withHeader("Content-Type", JSON).withBody(MOVIE));

    ApiResponse<Movie> response =
        apiRequest.operation(createMovie()).body(new NewMovie("Inception")).send();

    assertThat(response.status()).isEqualTo(201);
    assertThat(response.body()).isEqualTo(new Movie(1, "Inception"));
    server.verifyThat(
        1,
        postRequestedFor(urlEqualTo("/movies"))
            .withHeader("Content-Type", equalTo(JSON))
            .withRequestBody(equalToJson("{\"name\":\"Inception\"}")));
  }

  @Test
  void needsNoInputsForAnOperationWithoutBodyAndQuery() {
    stub(okForContentType(JSON, MOVIE));

    var movie = apiRequest.operation(getMovie(1)).send().body();

    assertThat(movie.name()).isEqualTo("Inception");
    assertThat(server.getServeEvents())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.getRequest().getUrl()).isEqualTo("/movies/1");
          assertThat(event.getRequest().getMethod().getName()).isEqualTo("GET");
          assertThat(event.getRequest().getBodyAsString()).isEmpty();
        });
  }

  @Test
  void sendsNestedQueryInBracketNotation() {
    stub(okForContentType(JSON, "[" + MOVIE + "]"));

    List<Movie> movies =
        apiRequest
            .operation(listMovies())
            .query(new MovieQuery(2, new Filter(List.of("a&b", "c d"))))
            .send()
            .body();

    assertThat(movies).containsExactly(new Movie(1, "Inception"));
    assertThat(sentUrl())
        .isEqualTo("/movies?page=2&filter%5Btags%5D%5B0%5D=a%26b&filter%5Btags%5D%5B1%5D=c+d");
  }

  @Test
  void sendsNoQueryWhenEveryValueIsNullOrEmpty() {
    stub(ok());

    apiRequest.operation(listMovies()).query(new MovieQuery(null, new Filter(List.of()))).send();

    assertThat(sentUrl()).isEqualTo("/movies");
  }

  @Test
  void sendsTheRawParameterWhenTheTypedQueryHasTheSameKey() {
    stub(ok());
    var query = new MovieQuery(2, new Filter(List.of("typed", "kept")));

    apiRequest
        .operation(listMovies())
        .param("filter[tags][0]", "raw")
        .query(query)
        .params(Map.of("page", 9))
        .param("filter[tags][1]", null)
        .send();

    assertThat(URLDecoder.decode(sentUrl(), StandardCharsets.UTF_8))
        .isEqualTo("/movies?page=9&filter[tags][0]=raw&filter[tags][1]=kept");
  }

  @Test
  void sendsRawParametersWithoutTypedQuery() {
    stub(ok());

    apiRequest.operation(getMovie(1)).param("full", true).send();

    assertThat(sentUrl()).isEqualTo("/movies/1?full=true");
  }

  @Test
  void sendsHeadersToTheGivenBaseUrl() {
    stub(ok());

    new ApiRequest(requestContext, "http://configured.invalid")
        .operation(getMovie(1))
        .baseUrl(serverUrl + "/v2/")
        .header("Authorization", "Bearer token")
        .headers(Map.of("X-Tenant", "7"))
        .send();

    server.verifyThat(
        1,
        anyRequestedFor(urlEqualTo("/v2/movies/1"))
            .withHeader("Authorization", equalTo("Bearer token"))
            .withHeader("X-Tenant", equalTo("7")));
  }

  @Test
  void retriesTransientServerErrors() {
    stub(status(503));

    var response =
        apiRequest
            .operation(getMovie(1))
            .retry(
                ApiRetryConfig.builder().maxRetries(2).initialDelay(Duration.ofMillis(1)).build())
            .send();

    assertThat(response.status()).isEqualTo(503);
    server.verifyThat(3, anyRequestedFor(urlEqualTo("/movies/1")));
  }

  @Test
  void appliesTheTimeout() {
    stub(ok().withFixedDelay(300));
    var request =
        apiRequest
            .operation(createMovie())
            .body(new NewMovie("Slow"))
            .timeout(Duration.ofMillis(1))
            .retry(ApiRetryConfig.none());

    assertThatThrownBy(request::send)
        .isInstanceOf(ApiNetworkException.class)
        .hasCauseInstanceOf(TimeoutError.class);
  }

  @Test
  void logsOneStepUnlessDisabled() {
    stub(ok());

    apiRequest.operation(getMovie(1)).send();
    apiRequest.operation(getMovie(2)).logStep(false).send();

    assertThat(logger.steps).containsExactly("API GET " + serverUrl + "/movies/1");
  }

  @ParameterizedTest
  @ValueSource(strings = {"get", "TRACE", ""})
  void rejectsUnsupportedMethods(String method) {
    assertThatThrownBy(() -> new ApiOperation<Movie, Void, Void>(method, "/movies", Movie.class))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Unsupported HTTP method: " + method);
  }

  private void stub(ResponseDefinitionBuilder response) {
    server.register(any(anyUrl()).willReturn(response));
  }

  private String sentUrl() {
    var events = server.getServeEvents();
    assertThat(events).hasSize(1);
    return events.getFirst().getRequest().getUrl();
  }
}
