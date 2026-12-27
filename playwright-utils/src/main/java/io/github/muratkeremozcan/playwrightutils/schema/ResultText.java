package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.List;
import java.util.stream.Collectors;

/** Writes validation errors for people to read. */
final class ResultText {

  private static final int MAX_VALUE_LENGTH = 200;

  private ResultText() {}

  static String describe(List<ValidationErrorDetail> errors) {
    if (errors.isEmpty()) {
      return "Schema validation passed";
    }
    var heading = errors.size() == 1 ? "1 error" : errors.size() + " errors";
    return errors.stream()
        .map(ResultText::line)
        .collect(
            Collectors.joining("\n  ", "Schema validation failed with " + heading + ":\n  ", ""));
  }

  private static String line(ValidationErrorDetail error) {
    var text = error.path() + ": " + error.message();
    if (error.expected() == null && error.actual() == null) {
      return text;
    }
    return "%s (expected: %s, actual: %s)"
        .formatted(text, value(error.expected()), value(error.actual()));
  }

  private static String value(Object value) {
    var text = Json.text(value);
    // A large body would bury the other errors. The result still holds the full value.
    return text.length() <= MAX_VALUE_LENGTH ? text : text.substring(0, MAX_VALUE_LENGTH) + "...";
  }
}
