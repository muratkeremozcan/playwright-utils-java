package io.github.muratkeremozcan.playwrightutils.api;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType;
import static com.github.tomakehurst.wiremock.client.WireMock.status;
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationErrorDetail;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationException;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationMode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

@WireMockTest
class ApiResponseValidationTest {

  private static final String JSON = "application/json";
  private static final String SPEC = "src/test/resources/schema/openapi.yml";
  private static final String NESTED_SPEC =
      "src/test/resources/schema/movies-nested-refs.openapi.yml";
  private static final String VALID =
      """
      {"status": 200, "data":
        {"id": 1, "name": "Dune", "year": 2021, "rating": 8.1, "director": "Villeneuve"}}
      """;
  private static final String WITHOUT_DIRECTOR =
      """
      {"status": 200, "data": {"id": 1, "name": "Dune", "year": 2021, "rating": 8.1}}
      """;

  private static Playwright playwright;

  private WireMockRuntimeInfo server;
  private ApiRequest apiRequest;

  /** Has no director, so only the raw body can show whether the server sent one. */
  record Movie(int id, String name) {}

  record CreateMovieResponse(int status, Movie data) {}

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
    server = wireMock;
    apiRequest = new ApiRequest(playwright.request().newContext(), wireMock.getHttpBaseUrl());
  }

  @Test
  void returnsTheResponseWithItsResult() {
    stub(okForContentType(JSON, VALID));

    ApiResponse<CreateMovieResponse> response =
        apiRequest
            .post("/movies")
            .send(CreateMovieResponse.class)
            .validateSchema(SPEC, at("/movies", "POST", 200).strict());

    assertThat(response.status()).isEqualTo(200);
    assertThat(response.body()).isEqualTo(new CreateMovieResponse(200, new Movie(1, "Dune")));
    assertThat(response.validationResult().success()).isTrue();
  }

  @Test
  void checksFieldsThatTheTypeLacks() {
    stub(okForContentType(JSON, WITHOUT_DIRECTOR));
    var response = apiRequest.get("/movies/42").send(CreateMovieResponse.class);

    assertThatThrownBy(
            () -> response.validateSchema(NESTED_SPEC, at("/movies/42", "GET", 200).strict()))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("/data/director");
  }

  @Test
  void givesTheSameResultAsTheStandaloneValidator() {
    stub(okForContentType(JSON, WITHOUT_DIRECTOR));
    var target = at("/movies", "POST", 200).strict().mode(ValidationMode.RETURN);

    var chained = apiRequest.post("/movies").send().validateSchema(SPEC, target);
    var standalone =
        new SchemaValidator()
            .validateSchema(SPEC, new JsonMapper().readTree(WITHOUT_DIRECTOR), target);

    assertThat(chained.validationResult().success()).isFalse();
    assertThat(chained.validationResult().errors())
        .isEqualTo(standalone.errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactly("/data/director");
    assertThat(chained.body().at("/data/name").asString()).isEqualTo("Dune");
  }

  @Test
  void validatesAgainstPlainSchemas() {
    stub(okForContentType(JSON, VALID));
    var response = apiRequest.get("/movies/1").send(CreateMovieResponse.class);

    assertThat(
            response
                .validateSchema(Map.of("required", List.of("status")))
                .validationResult()
                .success())
        .isTrue();
    assertThatThrownBy(() -> response.validateSchema(Map.of("type", "string")))
        .isInstanceOf(ValidationException.class);
  }

  @Test
  void validatesTextAsString() {
    stub(okForContentType("text/plain", "pong"));

    assertThat(
            apiRequest
                .get("/ping")
                .send(String.class)
                .validateSchema(Map.of("const", "pong"))
                .validationResult()
                .success())
        .isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{broken"})
  void failsWithoutReadableBody(String content) {
    stub(status(200).withHeader("Content-Type", JSON).withBody(content));

    var response =
        apiRequest
            .get("/movies")
            .send()
            .validateSchema(Map.of(), options().mode(ValidationMode.RETURN));

    assertThat(response.validationResult().errors())
        .containsExactly(new ValidationErrorDetail("root", "is missing", "a body", "missing"));
  }

  @Test
  void hasNoResultBeforeTheValidation() {
    stub(okForContentType(JSON, VALID));
    var response = apiRequest.get("/movies/1").send();

    assertThatThrownBy(response::validationResult)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("validateSchema");

    assertThat(response.validateSchema(Map.of("type", "object"))).isSameAs(response);
    assertThat(response.validationResult().success()).isTrue();
  }

  private void stub(ResponseDefinitionBuilder response) {
    server.getWireMock().register(any(anyUrl()).willReturn(response));
  }
}
