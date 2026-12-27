package io.github.muratkeremozcan.playwrightutils.webhook;

import java.util.function.Predicate;
import tools.jackson.databind.JsonNode;

/** One condition on a body, with the text that describes it in a timeout report. */
record PayloadMatcher(String description, Predicate<JsonNode> test) {

  static PayloadMatcher field(String path, Object value) {
    var expected = Payloads.toJson(value);
    return new PayloadMatcher(
        "field(%s=%s)".formatted(path, expected),
        body -> Payloads.sameValue(Payloads.at(body, path), expected));
  }

  static PayloadMatcher partial(Object value) {
    var expected = Payloads.toJson(value);
    return new PayloadMatcher(
        "partial(%s)".formatted(expected), body -> Payloads.contains(body, expected));
  }
}
