package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * Expected values of some fields of a body. Fields that the shape does not list are ignored.
 * Instances are immutable: each method returns a changed copy.
 *
 * <pre>{@code
 * shape()
 *     .field("status", 200)
 *     .field("data", shape()
 *         .field("name", "Inception")
 *         .matching("year", Integer.class, year -> year >= 1900))
 * }</pre>
 */
public final class Shape {

  private static final Shape EMPTY = new Shape(Map.of());

  private final Map<String, Check> checks;

  private Shape(Map<String, Check> checks) {
    this.checks = checks;
  }

  /** Returns a shape that expects nothing. */
  public static Shape shape() {
    return EMPTY;
  }

  /** Returns a shape with one {@link #field(String, Object)} for each entry of the map. */
  public static Shape of(Map<String, ?> fields) {
    return fromMap(fields);
  }

  /**
   * Expects a field to hold a value.
   *
   * <ul>
   *   <li>A {@link Shape}, a map or an object such as a record: the body needs an object there, and
   *       each listed field is compared.
   *   <li>A {@link Predicate}: it receives the plain Java value and returns true to accept it.
   *   <li>Anything else, lists included: the values must be equal. Numbers are equal when their
   *       values are, so 8 equals 8.0.
   * </ul>
   *
   * @throws IllegalArgumentException if the value cannot be written as JSON
   */
  public Shape field(String name, Object expected) {
    return with(name, toCheck(name, expected));
  }

  /**
   * Expects a field to satisfy a condition. The value is converted to the given type first, and a
   * value of another JSON type fails. The condition receives {@code null} when the field is missing
   * or null. An exception or assertion error that it throws counts as a failure.
   */
  public <T> Shape matching(String name, Class<T> type, Predicate<? super T> condition) {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(condition, "condition");
    return with(name, (actual, path, errors) -> apply(type, condition, actual, path, errors));
  }

  List<ValidationErrorDetail> validate(JsonNode body) {
    var errors = new ArrayList<ValidationErrorDetail>();
    if (!checks.isEmpty()) {
      checkFields(body, JsonPaths.BODY, errors);
    }
    return errors;
  }

  private Shape with(String name, Check check) {
    var copy = new LinkedHashMap<>(checks);
    copy.put(Objects.requireNonNull(name, "name"), check);
    return new Shape(copy);
  }

  private static Shape fromMap(Map<?, ?> fields) {
    var result = EMPTY;
    for (var entry : fields.entrySet()) {
      result = result.field(String.valueOf(entry.getKey()), entry.getValue());
    }
    return result;
  }

  private static Check toCheck(String name, Object expected) {
    if (expected instanceof Shape nested) {
      return nested::checkFields;
    }
    if (expected instanceof Map<?, ?> fields) {
      return fromMap(fields)::checkFields;
    }
    if (expected instanceof Predicate<?> condition) {
      return (actual, path, errors) ->
          apply(Object.class, uncheckedCondition(condition), actual, path, errors);
    }
    return toCheck(Json.tree(expected, "expected value of " + name));
  }

  private static Check toCheck(JsonNode expected) {
    if (!expected.isObject()) {
      return (actual, path, errors) -> compare(expected, actual, path, errors);
    }
    var nested = EMPTY;
    for (var property : expected.properties()) {
      nested = nested.with(property.getKey(), toCheck(property.getValue()));
    }
    return nested::checkFields;
  }

  /** The type of a predicate's argument is unknown at run time. A wrong one fails when applied. */
  @SuppressWarnings("unchecked")
  private static Predicate<Object> uncheckedCondition(Predicate<?> condition) {
    return (Predicate<Object>) condition;
  }

  private void checkFields(JsonNode actual, String path, List<ValidationErrorDetail> errors) {
    if (!actual.isObject()) {
      errors.add(error(path, "is not an object", "object", actual));
      return;
    }
    checks.forEach(
        (name, check) -> check.apply(actual.path(name), JsonPaths.child(path, name), errors));
  }

  private static void compare(
      JsonNode expected, JsonNode actual, String path, List<ValidationErrorDetail> errors) {
    if (!Json.same(expected, actual)) {
      errors.add(error(path, "does not equal the expected value", Json.plain(expected), actual));
    }
  }

  // The caller's condition can throw anything, and each failure belongs in the result.
  private static <T> void apply(
      Class<T> type,
      Predicate<? super T> condition,
      JsonNode actual,
      String path,
      List<ValidationErrorDetail> errors) {
    T value;
    try {
      value = Json.convert(actual, type);
    } catch (JacksonException e) {
      errors.add(error(path, "has the wrong type", type.getSimpleName(), actual));
      return;
    }
    try {
      if (!condition.test(value)) {
        errors.add(error(path, "does not satisfy the condition", "condition to pass", actual));
      }
    } catch (RuntimeException | AssertionError e) {
      errors.add(error(path, "fails the condition with " + e, "condition to pass", actual));
    }
  }

  private static ValidationErrorDetail error(
      String path, String message, Object expected, JsonNode actual) {
    var missing = actual.isMissingNode();
    return new ValidationErrorDetail(
        JsonPaths.display(path),
        missing ? "is missing" : message,
        expected,
        missing ? "missing" : Json.plain(actual));
  }

  /** Adds an error when the actual value is not the expected one. */
  @FunctionalInterface
  private interface Check {
    void apply(JsonNode actual, String path, List<ValidationErrorDetail> errors);
  }
}
