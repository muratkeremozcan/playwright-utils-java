package io.github.muratkeremozcan.playwrightutils.schema;

import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class SchemaValidatorTest {

  private static final String JSON_FILE = "src/test/resources/schema/movie.json";
  private static final String YAML_FILE = "src/test/resources/schema/movie.yaml";
  private static final Map<String, Object> VALID_BODY = body(Map.of("name", "Dune", "year", 2021));
  private static final Map<String, Object> TWO_WRONG_FIELDS =
      body(Map.of("name", 7, "year", "1994"));
  private static final ValidateSchemaOptions RETURN = options().mode(ValidationMode.RETURN);

  private final SchemaValidator validator = new SchemaValidator();

  @TempDir private Path folder;

  record Movie(int id, String name, int year) {}

  record MovieResponse(int status, Movie data) {}

  @Test
  void givesTheSameResultForEverySchemaSource() throws IOException {
    var tree = new JsonMapper().readTree(Files.readAllBytes(Path.of(JSON_FILE)));
    var map = new JsonMapper().treeToValue(tree, Map.class);
    var expected = validator.validateSchema(tree, TWO_WRONG_FIELDS, RETURN).errors();

    assertThat(expected).hasSize(2);
    assertThat(List.of(map, JSON_FILE, Path.of(JSON_FILE), new File(JSON_FILE), YAML_FILE))
        .allSatisfy(source -> {
          assertThat(validator.validateSchema(source, TWO_WRONG_FIELDS, RETURN).errors())
              .isEqualTo(expected);
          assertThat(validator.validateSchema(source, VALID_BODY).success()).isTrue();
        });
  }

  @Test
  void reportsEveryViolationWithItsPathAndValues() {
    var body =
        Map.of(
            "status",
            200,
            "data",
            Map.of("id", 1, "year", 1800, "tags", List.of("a", 2), "extra/one", true));

    var result = validator.validateSchema(JSON_FILE, body, RETURN);

    assertThat(result.errors())
        .extracting(
            ValidationErrorDetail::path,
            ValidationErrorDetail::expected,
            ValidationErrorDetail::actual)
        .containsExactlyInAnyOrder(
            tuple("/data/name", "present", "missing"),
            tuple("/data/year", 1900, 1800),
            tuple("/data/tags/1", "string", 2),
            tuple("/data/extra~1one", "absent", true));
  }

  @Test
  void throwsAnExceptionThatListsPathsAndValues() {
    var thrown =
        catchThrowableOfType(
            ValidationException.class, () -> validator.validateSchema(JSON_FILE, TWO_WRONG_FIELDS));

    assertThat(thrown.result().success()).isFalse();
    assertThat(thrown.result().errors()).hasSize(2);
    assertThat(thrown.getMessage().lines())
        .containsExactlyInAnyOrder(
            "Schema validation failed with 2 errors:",
            "  /data/name: integer found, string expected (expected: \"string\", actual: 7)",
            "  /data/year: string found, integer expected"
                + " (expected: \"integer\", actual: \"1994\")");
  }

  @Test
  void returnsTheFailedResultInReturnMode() {
    var result = validator.validateSchema(JSON_FILE, TWO_WRONG_FIELDS, RETURN);

    assertThat(result.success()).isFalse();
    assertThat(result.errors()).hasSize(2);
  }

  @Test
  void addsShapeErrorsToSchemaErrors() {
    var result =
        validator.validateSchema(JSON_FILE, TWO_WRONG_FIELDS, RETURN.shape(Map.of("status", 201)));

    assertThat(result.errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactlyInAnyOrder("/data/name", "/data/year", "/status");
  }

  @Test
  void acceptsRecordsAndTreesAsBody() {
    var movie = new MovieResponse(200, new Movie(1, "Dune", 2021));

    assertThat(validator.validateSchema(JSON_FILE, movie).success()).isTrue();
    assertThat(validator.validateSchema(JSON_FILE, new JsonMapper().valueToTree(movie)).success())
        .isTrue();
  }

  @Test
  void letsTheSchemaDecideAboutNullAndScalarBodies() {
    assertThat(validator.validateSchema(Map.of("type", "null"), null).success()).isTrue();
    assertThat(validator.validateSchema(Map.of("type", "string"), "{}").success()).isTrue();
    assertThat(validator.validateSchema(Map.of("type", "object"), null, RETURN).errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactly("root");
  }

  @Test
  void leavesNumericTextAsText() {
    assertThat(validator.validateSchema(Map.of("type", "integer"), "5", RETURN).success())
        .isFalse();
  }

  @Test
  void shortensLongValuesInTheMessageOnly() {
    var longText = "x".repeat(5_000);
    var result = validator.validateSchema(Map.of("type", "integer"), longText, RETURN);

    assertThat(result.toString()).hasSizeLessThan(500).contains("...");
    assertThat(result.errors().getFirst().actual()).isEqualTo(longText);
  }

  @ParameterizedTest
  @ValueSource(strings = {"missing/../nowhere.json", "nowhere.yaml", "nowhere.YML"})
  void namesTheResolvedPathOfMissingFiles(String file) {
    var resolved = Path.of(file).toAbsolutePath().normalize().toString();
    var thrown =
        catchThrowableOfType(
            ValidationException.class, () -> validator.validateSchema(file, VALID_BODY));

    assertThat(thrown).hasMessageContaining("Schema file not found: " + resolved);
    assertThat(validator.validateSchema(file, VALID_BODY, RETURN).errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactly("schema");
  }

  @ParameterizedTest
  @CsvSource({
    "schema.txt, {}, must end with .json",
    "schema.json, {, cannot be read",
    "empty.json, '', must be a JSON object",
    "schema.yaml, 'a: [', cannot be read",
    "list.yml, '- a', must be a JSON object",
  })
  void explainsFilesThatHoldNoSchema(String name, String content, String message)
      throws IOException {
    var file = Files.writeString(folder.resolve(name), content);

    assertThat(validator.validateSchema(file, VALID_BODY, RETURN).toString()).contains(message);
  }

  @Test
  void resolvesYamlAliasesAndMergeKeys() throws IOException {
    var file =
        Files.writeString(
            folder.resolve("aliases.yaml"),
            """
            properties:
              name: &text
                type: string
              director: *text
              title:
                <<: *text
                minLength: 3
            """);

    var result =
        validator.validateSchema(file, Map.of("name", 1, "director", 2, "title", 3), RETURN);

    assertThat(result.errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactlyInAnyOrder("/name", "/director", "/title");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '`',
      value = {
        "{\"properties\":{\"a\":{\"type\":\"strng\"}}} | /properties/a/type",
        "{\"properties\":{\"absent\":{\"$ref\":\"#/$defs/Nope\"}}} | $defs/Nope",
        "{\"$ref\":\"other.json\"} | other.json",
        "{\"$schema\":\"https://example.invalid/meta\"} | https://example.invalid/meta",
        "{\"$schema\":\"http://json-schema.org/draft-07/schema#\",\"type\":\"strng\"} | /type",
      })
  void explainsUnusableSchemas(String schema, String message) {
    var result = validator.validateSchema(new JsonMapper().readTree(schema), VALID_BODY, RETURN);

    assertThat(result.errors())
        .singleElement()
        .satisfies(error -> {
          assertThat(error.path()).isEqualTo("schema");
          assertThat(error.message()).contains(message);
        });
  }

  @Test
  void neverFetchesRemoteReferences() throws IOException {
    var requests = new AtomicInteger();
    var server = countingServer(requests);
    var reference = "http://localhost:" + server.getAddress().getPort() + "/movie.json";

    var result = validator.validateSchema(Map.of("$ref", reference), VALID_BODY, RETURN);
    server.stop(0);

    assertThat(result.toString()).contains(reference);
    assertThat(requests).hasValue(0);
  }

  @Test
  void followsRecursiveReferences() {
    var schema =
        new JsonMapper()
            .readTree(
                """
                {"$ref": "#/$defs/Node", "$defs": {"Node": {"properties": {
                  "name": {"type": "string"},
                  "children": {"type": "array", "items": {"$ref": "#/$defs/Node"}}}}}}
                """);
    var body = Map.of("children", List.of(Map.of("children", List.of(Map.of("name", 1)))));

    assertThat(validator.validateSchema(schema, body, RETURN).errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactly("/children/0/children/0/name");
  }

  @Test
  void followsTheDraftThatTheSchemaNames() {
    var tuple = List.of(Map.of("type", "string"));

    assertThat(
            validator
                .validateSchema(
                    Map.of("$schema", "http://json-schema.org/draft-07/schema#", "items", tuple),
                    List.of(1),
                    RETURN)
                .errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactly("/0");
    assertThat(validator.validateSchema(Map.of("prefixItems", tuple), List.of(1), RETURN).errors())
        .extracting(ValidationErrorDetail::path)
        .containsExactly("/0");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "http://json-schema.org/draft-07/schema#",
        "https://json-schema.org/draft/2020-12/schema"
      })
  void doesNotCheckFormats(String version) {
    var schema = Map.of("$schema", version, "format", "email");

    assertThat(validator.validateSchema(schema, "not an email").success()).isTrue();
  }

  @Test
  void keepsSchemasWithTheSameIdApart() {
    var id = "https://example.invalid/movie";

    assertThat(validator.validateSchema(Map.of("$id", id, "type", "string"), "a").success())
        .isTrue();
    assertThat(validator.validateSchema(Map.of("$id", id, "type", "integer"), 1).success())
        .isTrue();
  }

  @Test
  void writesMessagesInEnglishUnderAnyLocale() {
    var schema = Map.of("type", "string");

    assertThat(underLocale(Locale.GERMAN, () -> validator.validateSchema(schema, 1, RETURN)))
        .asString()
        .contains("integer found, string expected");
  }

  @Test
  void explainsBodiesThatAreNotJson() {
    var body = new Object[1];
    body[0] = body;

    assertThat(validator.validateSchema(JSON_FILE, body, RETURN).toString())
        .contains("The body cannot be written as JSON");
  }

  @Test
  void keepsResultsApartAcrossThreads() {
    var years = IntStream.range(0, 200).boxed().toList();

    var results =
        years.stream()
            .map(year -> CompletableFuture.supplyAsync(() -> yearsReported(year)))
            .toList()
            .stream()
            .map(CompletableFuture::join)
            .toList();

    assertThat(results).isEqualTo(years.stream().map(List::<Object>of).toList());
  }

  @Test
  void exposesNoSchemaLibraryTypeInThePublicApi() {
    assertThat(
            List.of(
                SchemaValidator.class,
                ValidateSchemaOptions.class,
                Shape.class,
                ValidationResult.class,
                ValidationErrorDetail.class,
                ValidationException.class))
        .allSatisfy(
            type -> assertThat(Arrays.toString(type.getMethods())).doesNotContain("networknt"));
  }

  private List<Object> yearsReported(int year) {
    var schema = year % 2 == 0 ? JSON_FILE : YAML_FILE;
    var body = body(Map.of("name", "Dune", "year", year));
    return validator.validateSchema(schema, body, RETURN).errors().stream()
        .map(ValidationErrorDetail::actual)
        .toList();
  }

  private static HttpServer countingServer(AtomicInteger requests) throws IOException {
    var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          requests.incrementAndGet();
          exchange.close();
        });
    server.start();
    return server;
  }

  private static <T> T underLocale(Locale locale, Supplier<T> action) {
    var original = Locale.getDefault();
    Locale.setDefault(locale);
    try {
      return action.get();
    } finally {
      Locale.setDefault(original);
    }
  }

  private static Map<String, Object> body(Map<String, Object> movie) {
    var data = new HashMap<>(movie);
    data.put("id", 1);
    return Map.of("status", 200, "data", data);
  }
}
