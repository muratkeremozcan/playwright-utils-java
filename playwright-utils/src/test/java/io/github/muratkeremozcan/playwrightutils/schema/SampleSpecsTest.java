package io.github.muratkeremozcan.playwrightutils.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Runs every documented response of real documents through strict mode. */
class SampleSpecsTest {

  private static final String FOLDER = "src/test/resources/schema/";
  private static final List<String> MOVIE_API = List.of("openapi.json", "openapi.yml");
  private static final List<String> NESTED_API = List.of("movies-nested-refs.openapi.yml");

  private static final String MOVIE =
      "{'id': 1, 'name': 'Dune', 'year': 2021, 'rating': 8.1, 'director': 'Villeneuve'}";
  private static final String MOVIE_WITHOUT_DIRECTOR =
      "{'id': 1, 'name': 'Dune', 'year': 2021, 'rating': 8.1}";
  private static final String ONE = "{'status': 200, 'data': %s}";
  private static final String MANY = "{'status': 200, 'data': [%s]}";
  private static final String ERROR = "{'status': 404, 'error': 'text'}";
  private static final String ERROR_WITH_NUMBER = "{'status': 404, 'error': 1}";

  /** A null body means that the document gives the status no schema. */
  private record Case(
      List<String> files, String operation, String valid, String broken, String brokenPath) {}

  private static final List<Case> CASES =
      List.of(
          new Case(MOVIE_API, "get / 200", "{'message': 'up'}", "{'message': 1}", "/message"),
          movie(MOVIE_API, "get /movies 200", MANY, "/data/0/director"),
          error(MOVIE_API, "get /movies 404"),
          movie(MOVIE_API, "post /movies 200", ONE, "/data/director"),
          withoutSchema(MOVIE_API, "post /movies 400"),
          error(MOVIE_API, "post /movies 409"),
          withoutSchema(MOVIE_API, "post /movies 500"),
          movie(MOVIE_API, "get /movies/{id} 200", ONE, "/data/director"),
          error(MOVIE_API, "get /movies/{id} 404"),
          movie(MOVIE_API, "put /movies/{id} 200", ONE, "/data/director"),
          error(MOVIE_API, "put /movies/{id} 404"),
          withoutSchema(MOVIE_API, "put /movies/{id} 500"),
          new Case(
              MOVIE_API,
              "delete /movies/{id} 200",
              "{'status': 200, 'message': 'gone'}",
              "{'status': 200}",
              "/message"),
          error(MOVIE_API, "delete /movies/{id} 404"),
          movie(NESTED_API, "get /movies 200", MANY, "/data/0/director"),
          movie(NESTED_API, "post /movies 200", ONE, "/data/director"),
          withoutSchema(NESTED_API, "post /movies 400"),
          movie(NESTED_API, "get /movies/{id} 200", ONE, "/data/director"),
          error(NESTED_API, "get /movies/{id} 404"));

  static final List<String> FILES = Stream.concat(MOVIE_API.stream(), NESTED_API.stream()).toList();

  @ParameterizedTest
  @FieldSource("FILES")
  void coversEveryDocumentedStatus(String file) {
    var documented = new ArrayList<String>();
    SchemaSources.load(FOLDER + file)
        .path("paths")
        .forEachEntry((path, item) ->
            item.forEachEntry((method, operation) ->
                operation
                    .path("responses")
                    .propertyNames()
                    .forEach(status -> documented.add(method + " " + path + " " + status))));

    assertThat(CASES.stream().filter(sample -> sample.files().contains(file)))
        .extracting(Case::operation)
        .containsExactlyInAnyOrderElementsOf(documented);
  }

  static Stream<Arguments> responsesWithSchema() {
    return arguments(sample -> sample.valid() != null);
  }

  static Stream<Arguments> responsesWithoutSchema() {
    return arguments(sample -> sample.valid() == null);
  }

  @ParameterizedTest
  @MethodSource("responsesWithSchema")
  void validatesTheDocumentedResponse(String file, Case sample) {
    assertThat(validate(file, sample, sample.valid()).errors()).isEmpty();
    assertThat(validate(file, sample, sample.broken()).errors())
        .extracting(ValidationErrorDetail::path)
        .contains(sample.brokenPath());
  }

  @ParameterizedTest
  @MethodSource("responsesWithoutSchema")
  void failsWhenTheResponseHasNoSchema(String file, Case sample) {
    assertThat(validate(file, sample, "{}").toString()).contains("No JSON response schema");
  }

  private static Stream<Arguments> arguments(Predicate<Case> wanted) {
    return CASES.stream()
        .filter(wanted)
        .flatMap(sample -> sample.files().stream().map(file -> Arguments.of(file, sample)));
  }

  private static ValidationResult validate(String file, Case sample, String body) {
    var parts = sample.operation().split(" ");
    var path = parts[1].replace("{id}", "42");
    return Specs.strict(FOLDER + file, path, parts[0], Integer.parseInt(parts[2]), body);
  }

  private static Case movie(List<String> files, String operation, String body, String brokenPath) {
    return new Case(
        files,
        operation,
        body.formatted(MOVIE),
        body.formatted(MOVIE_WITHOUT_DIRECTOR),
        brokenPath);
  }

  private static Case error(List<String> files, String operation) {
    return new Case(files, operation, ERROR, ERROR_WITH_NUMBER, "/error");
  }

  private static Case withoutSchema(List<String> files, String operation) {
    return new Case(files, operation, null, null, null);
  }
}
