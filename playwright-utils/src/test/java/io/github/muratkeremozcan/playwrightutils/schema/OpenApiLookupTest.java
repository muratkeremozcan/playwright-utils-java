package io.github.muratkeremozcan.playwrightutils.schema;

import static io.github.muratkeremozcan.playwrightutils.schema.Specs.json;
import static io.github.muratkeremozcan.playwrightutils.schema.Specs.spec;
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;
import tools.jackson.databind.node.ObjectNode;

/** Looks up responses with and without strict mode, on objects and on files. */
class OpenApiLookupTest {

  private static final String SPEC_FILE =
      "src/test/resources/schema/movies-nested-refs.openapi.yml";
  private static final JsonNode SPEC = SchemaSources.load(SPEC_FILE);
  private static final Map<String, Object> NO_MOVIE = Map.of("status", 200);

  private final SchemaValidator validator = new SchemaValidator();
  private final List<String> warnings = new CopyOnWriteArrayList<>();

  @BeforeEach
  void recordWarnings() {
    Loggers.register(new WarningRecorder(warnings));
  }

  @AfterEach
  void restoreLogger() {
    Loggers.reset();
  }

  @Test
  void usesTheDocumentedSchemaWithoutStrictMode() {
    var result = validator.validateSchema(SPEC, NO_MOVIE, inReturnMode(at("/movies", "POST", 200)));

    assertThat(result.errors())
        .containsExactly(
            new ValidationErrorDetail(
                "/data", "required property 'data' not found", "present", "missing"));
    assertThat(warnings).isEmpty();
  }

  @Test
  void givesTheSameResultForFilesObjectsAndTrees() {
    var map = new JsonMapper().treeToValue(SPEC, Map.class);
    var target = inReturnMode(at("/movies/42", "get", 200).strict());

    for (var source : List.of(SPEC_FILE, SPEC, map)) {
      assertThat(validator.validateSchema(source, NO_MOVIE, target).errors())
          .extracting(ValidationErrorDetail::path)
          .containsExactly("/data");
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "/actors | GET    | 200 | Path \"/actors\" is not documented",
        "/movies | DELETE | 200 | Method DELETE is not documented for path \"/movies\"",
        "/movies | GET    | 201 | Status 201 is not documented for GET /movies 201",
        "/movies | POST   | 400 | No JSON response schema is documented for POST /movies 400",
        "        | GET    | 200 | The OpenAPI lookup needs a path",
      })
  void warnsAndRequiresNumericStatusWhenTheLookupFindsNothing(
      String path, String method, int status, String gap) {
    var target = inReturnMode(at(path, method, status));

    assertThat(validator.validateSchema(SPEC, NO_MOVIE, target).success()).isTrue();
    assertThat(warnings).singleElement().asString().startsWith(gap).contains("strict()");
    assertThat(validator.validateSchema(SPEC, Map.of("status", 200, "data", 1), target).success())
        .isTrue();
    assertThat(paths(validator.validateSchema(SPEC, Map.of("status", "200"), target)))
        .containsExactly("/status");
    assertThat(paths(validator.validateSchema(SPEC, Map.of(), target))).containsExactly("/status");
    assertThat(paths(validator.validateSchema(SPEC, "text", target))).containsExactly("root");
  }

  @Test
  void neverPassesSilentlyWhenNoOperationIsNamed() {
    assertThatThrownBy(() -> validator.validateSchema(SPEC, Map.of("any", 1)))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("/status");
    assertThatThrownBy(() -> validator.validateSchema(SPEC, NO_MOVIE, options().strict()))
        .hasMessageContaining("The OpenAPI lookup needs a path and a method");
    warnings.clear();

    assertThat(validator.validateSchema(SPEC, NO_MOVIE).success()).isTrue();
    assertThat(warnings).singleElement().asString().contains("needs a path and a method");
  }

  @Test
  void failsOnBrokenReferencesWithoutStrictModeToo() {
    var broken = (ObjectNode) SPEC.deepCopy();
    ((ObjectNode) broken.at("/components/schemas"))
        .putObject("Director")
        .put("$ref", "#/components/schemas/Missing");

    for (var target : List.of(at("/movies", "GET", 200), at("/movies", "GET", 200).strict())) {
      assertThat(validator.validateSchema(broken, NO_MOVIE, inReturnMode(target)).toString())
          .contains("Unresolved $ref \"#/components/schemas/Missing\"");
    }
    assertThat(warnings).isEmpty();
  }

  @Test
  void rejectsOperationsForOtherSchemas() {
    var schema = json("{'paths': {'/movies': {}}}");

    for (var target : List.of(at("/movies", "GET", 200), options().strict())) {
      assertThat(validator.validateSchema(schema, NO_MOVIE, inReturnMode(target)).toString())
          .contains("need an OpenAPI document");
    }
  }

  @Test
  void combinesTheLookupWithShapes() {
    var result =
        validator.validateSchema(
            SPEC,
            Map.of("status", 404, "error", 1),
            at("/movies/1", "GET", 404)
                .shape(Map.of("status", 500))
                .strict()
                .mode(ValidationMode.RETURN));

    assertThat(paths(result)).containsExactlyInAnyOrder("/error", "/status");
  }

  @Test
  void letsTheDocumentedSchemaDecideAboutNull() {
    var schemas =
        spec(
            "3.0.3",
            Specs.get("/nullable", "{'type': 'string', 'nullable': true}")
                + ","
                + Specs.get("/text", "{'type': 'string'}"),
            "");
    var nullable = inReturnMode(at("/nullable", "GET", 200).strict());
    var text = inReturnMode(at("/text", "GET", 200).strict());

    assertThat(validator.validateSchema(schemas, null, nullable).success()).isTrue();
    assertThat(paths(validator.validateSchema(schemas, null, text))).containsExactly("root");
    assertThat(validator.validateSchema(schemas, MissingNode.getInstance(), nullable).errors())
        .containsExactly(new ValidationErrorDetail("root", "is missing", "a body", "missing"));
  }

  @Test
  void leavesTheDocumentOfTheCallerUnchanged() {
    var document =
        spec(
            "3.0.3",
            Specs.get(
                "/f",
                """
                {'type': 'object', 'nullable': true, 'properties': {
                  'f': {'$ref': '#/components/schemas/F'},
                  'n': {'type': 'integer', 'minimum': 1, 'exclusiveMinimum': true}}}
                """),
            "'schemas': {'F': {'type': 'string', 'enum': ['a'], 'nullable': true}}");
    var before = document.toString();

    validator.validateSchema(document, null, at("/f", "GET", 200).strict());

    assertThat(document).hasToString(before);
  }

  @Test
  void keepsResultsApartAcrossThreads() {
    var target = inReturnMode(at("/movies/1", "GET", 200).strict());
    var years = IntStream.range(0, 100).boxed().toList();

    var reported =
        years.stream()
            .map(year ->
                CompletableFuture.supplyAsync(
                    () -> validator.validateSchema(SPEC, movie(year), target)))
            .toList()
            .stream()
            .map(result -> result.join().errors().getFirst().actual())
            .toList();

    assertThat(reported).isEqualTo(years);
  }

  private static Map<String, Object> movie(int year) {
    return Map.of(
        "status",
        200,
        "data",
        Map.of("id", 1, "name", "Dune", "year", year, "rating", 8.1, "director", "Lynch"));
  }

  private static ValidateSchemaOptions inReturnMode(ValidateSchemaOptions options) {
    return options.mode(ValidationMode.RETURN);
  }

  private static List<String> paths(ValidationResult result) {
    return result.errors().stream().map(ValidationErrorDetail::path).toList();
  }

  private record WarningRecorder(List<String> warnings) implements Logger {

    @Override
    public void warning(String message) {
      warnings.add(message);
    }

    @Override
    public void info(String message) {
      throw new AssertionError(message);
    }

    @Override
    public void step(String message) {
      throw new AssertionError(message);
    }

    @Override
    public void success(String message) {
      throw new AssertionError(message);
    }

    @Override
    public void error(String message) {
      throw new AssertionError(message);
    }

    @Override
    public void debug(String message) {
      throw new AssertionError(message);
    }
  }
}
