package io.github.muratkeremozcan.playwrightutils.schema;

import static io.github.muratkeremozcan.playwrightutils.schema.Shape.shape;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class ShapeTest {

  private static final String BODY =
      """
      {"status": 200, "note": null, "tags": ["a", "b"],
       "data": {"id": 7, "name": "Dune", "year": 2021, "rating": 8.0, "director": {"name": "V"}}}
      """;

  record Director(String name) {}

  record Movie(String name, double rating, Director director) {}

  @Test
  void acceptsListedValuesAndIgnoresTheOthers() {
    var movie = new Movie("Dune", 8, new Director("V"));

    assertThat(errors(shape().field("status", 200).field("data", movie))).isEmpty();
    assertThat(errors(shape().field("tags", List.of("a", "b")).field("note", null))).isEmpty();
    assertThat(errors(Shape.of(Map.of("data", Map.of("rating", 8, "id", 7L))))).isEmpty();
    assertThat(errors(shape())).isEmpty();
  }

  @Test
  void reportsNestedMismatches() {
    var expected =
        shape()
            .field("status", "200")
            .field("tags", List.of("b", "a"))
            .field(
                "data",
                shape()
                    .field("name", "Arrival")
                    .field("director", Map.of("name", "W"))
                    .field("genre", "drama")
                    .field("sequel", null));

    assertThat(errors(expected))
        .extracting(
            ValidationErrorDetail::path,
            ValidationErrorDetail::expected,
            ValidationErrorDetail::actual)
        .containsExactly(
            tuple("/status", "200", 200),
            tuple("/tags", List.of("b", "a"), List.of("a", "b")),
            tuple("/data/name", "Arrival", "Dune"),
            tuple("/data/director/name", "W", "V"),
            tuple("/data/genre", "drama", "missing"),
            tuple("/data/sequel", null, "missing"));
  }

  @Test
  void reportsValuesThatAreNoObjects() {
    assertThat(errors(shape().field("status", shape().field("code", 1))))
        .containsExactly(new ValidationErrorDetail("/status", "is not an object", "object", 200));
    assertThat(shape().field("a", 1).validate(new JsonMapper().readTree("[1]")))
        .extracting(ValidationErrorDetail::path)
        .containsExactly("root");
  }

  @ParameterizedTest
  @CsvSource({"1900, true", "2021, true", "1899, false"})
  void appliesConditionsToTheActualValue(int year, boolean accepted) {
    var body = new JsonMapper().valueToTree(Map.of("data", Map.of("year", year)));
    var expected = shape().field("data", shape().matching("year", Integer.class, y -> y >= 1900));

    assertThat(expected.validate(body).isEmpty()).isEqualTo(accepted);
  }

  @Test
  void convertsTheValueOnlyWithinItsJsonType() {
    Predicate<Object> any = value -> true;

    assertThat(errors(data(shape().matching("rating", Double.class, any)))).isEmpty();
    assertThat(errors(data(shape().matching("year", Double.class, any)))).isEmpty();
    assertThat(
            errors(data(shape().matching("director", Director.class, d -> "V".equals(d.name())))))
        .isEmpty();
    assertThat(errors(data(shape().matching("year", String.class, any))))
        .containsExactly(
            new ValidationErrorDetail("/data/year", "has the wrong type", "String", 2021));
    assertThat(errors(data(shape().matching("name", Integer.class, any))))
        .containsExactly(
            new ValidationErrorDetail("/data/name", "has the wrong type", "Integer", "Dune"));
  }

  @Test
  void reportsConditionsThatThrow() {
    var expected =
        shape()
            .matching(
                "status", Integer.class, status -> List.<Integer>of().getFirst().equals(status))
            .matching(
                "tags",
                List.class,
                tags -> {
                  assertThat(tags.size()).isEqualTo(3);
                  return true;
                });

    assertThat(errors(expected)).hasSize(2);
    assertThat(errors(expected).getFirst().message()).contains("NoSuchElementException");
  }

  @Test
  void givesNullToConditionsOnMissingFields() {
    var received = new AtomicReference<Object>("untouched");

    assertThat(errors(shape().matching("nope", String.class, Objects::isNull))).isEmpty();
    assertThat(
            errors(
                shape()
                    .matching(
                        "nope",
                        String.class,
                        value -> {
                          received.set(value);
                          return !value.isEmpty();
                        })))
        .singleElement()
        .extracting(ValidationErrorDetail::message)
        .isEqualTo("is missing");
    assertThat(received).hasNullValue();
  }

  @Test
  void acceptsPredicatesInsideMaps() {
    Predicate<Integer> modern = year -> year >= 1900;
    Predicate<Integer> ancient = year -> year < 1900;

    assertThat(errors(Shape.of(Map.of("data", Map.of("year", modern))))).isEmpty();
    assertThat(errors(Shape.of(Map.of("data", Map.of("year", ancient)))))
        .extracting(ValidationErrorDetail::path)
        .containsExactly("/data/year");
    assertThat(errors(Shape.of(Map.of("data", Map.of("name", modern)))))
        .singleElement()
        .extracting(ValidationErrorDetail::message)
        .asString()
        .contains("ClassCastException");
  }

  @Test
  void rejectsConditionsAndShapesInsideLists() {
    Predicate<Object> any = value -> true;

    assertThatIllegalArgumentException()
        .isThrownBy(() -> errors(shape().field("tags", List.of(any))))
        .withMessageContaining("expected value of tags");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> errors(shape().field("tags", List.of(shape().field("a", 1)))));
  }

  @Test
  void leavesTheOriginalUnchanged() {
    var original = shape().field("status", 200);
    var changed = original.field("status", 201);

    assertThat(errors(original)).isEmpty();
    assertThat(errors(changed)).hasSize(1);
  }

  private static Shape data(Shape shape) {
    return shape().field("data", shape);
  }

  private static List<ValidationErrorDetail> errors(Shape shape) {
    return shape.validate(new JsonMapper().readTree(BODY));
  }
}
