package io.github.muratkeremozcan.playwrightutils.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;

class WebhookTemplateTest {

  private static final String ORDER =
      """
      {"event": "order.completed", "total": 9.50, "count": 2, "note": null, "paid": true,
       "data": {"id": "item-1", "items": [{"sku": "A"}, {"sku": "B"}], "tags": [1, 2]}}
      """;

  record Order(String event, double total, Data data) {}

  record Data(String id) {}

  @Test
  void matchesOnlyWhenEveryMatcherPasses() {
    var template =
        WebhookTemplate.builder("order", Order.class)
            .matchField("event", "order.completed")
            .matchPartial(Map.of("data", Map.of("id", "item-1")))
            .matchPredicate("total above 9", order -> order.total() > 9)
            .build();

    assertThat(matches(template, ORDER)).isTrue();
    assertThat(matches(template, ORDER.replace("order.completed", "order.failed"))).isFalse();
    assertThat(matches(template, ORDER.replace("item-1", "item-2"))).isFalse();
    assertThat(matches(template, ORDER.replace("9.50", "8.50"))).isFalse();
  }

  @Test
  void matchesEverythingWithoutMatchers() {
    var template = WebhookTemplate.builder("any").build();

    assertThat(matches(template, ORDER)).isTrue();
    assertThat(matches(template, "")).isTrue();
  }

  @Test
  void findsFieldsByPath() {
    assertThat(matchesField("data.id", "item-1")).isTrue();
    assertThat(matchesField("data.items.1.sku", "B")).isTrue();
    assertThat(matchesField("data.tags", List.of(1, 2))).isTrue();
    assertThat(matchesField("paid", true)).isTrue();
    assertThat(matchesField("note", null)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "missing",
        "data.missing",
        "event.length",
        "note.id",
        "data.items.2",
        "data.items.01",
        "data.items.-1",
        "data.items.99999999999",
        "data.items.sku",
        "data.",
        ""
      })
  void treatsMissingPathAsNoMatch(String path) {
    assertThat(matchesField(path, null)).isFalse();
  }

  @Test
  void comparesNumbersByValueAndKeepsTypesApart() {
    assertThat(matchesField("count", 2)).isTrue();
    assertThat(matchesField("count", 2L)).isTrue();
    assertThat(matchesField("count", 2.0)).isTrue();
    assertThat(matchesField("total", 9.5f)).isTrue();
    assertThat(matchesField("total", new BigDecimal("9.500"))).isTrue();
    assertThat(matchesField("count", "2")).isFalse();
    assertThat(matchesField("paid", "true")).isFalse();
    assertThat(matchesField("total", 9.51)).isFalse();
  }

  @Test
  void comparesFloatsAsTheyAreWritten() {
    var template = WebhookTemplate.builder("rating").matchField("rating", 8.7f).build();

    assertThat(matches(template, "{\"rating\": 8.7}")).isTrue();
  }

  @Test
  void ignoresExtraFieldsInPartialMatch() {
    assertThat(
            matchesPartial(
                Map.of("data", Map.of("items", List.of(Map.of("sku", "A"), Map.of()))), ORDER))
        .isTrue();
    assertThat(matchesPartial(Map.of("data", Map.of("extra", 1)), ORDER)).isFalse();
    assertThat(matchesPartial(Map.of("data", "item-1"), ORDER)).isFalse();
    assertThat(matchesPartial(Map.of("event", Map.of("a", 1)), ORDER)).isFalse();
  }

  @Test
  void requiresArraysOfEqualLengthInPartialMatch() {
    assertThat(matchesPartial(List.of(1, 2), "[1, 2, 3]")).isFalse();
    assertThat(matchesPartial(List.of(1, 2, 3), "[1, 2]")).isFalse();
    assertThat(matchesPartial(List.of(1, 2, 3), "[1, 2, 3]")).isTrue();
    assertThat(matchesPartial(List.of(1, 3, 2), "[1, 2, 3]")).isFalse();
    assertThat(matchesPartial(Map.of("data", Map.of("tags", List.of(1))), ORDER)).isFalse();
  }

  @Test
  void requiresNullToBePresentInPartialMatch() {
    var expected = new HashMap<String, Object>();
    expected.put("note", null);

    assertThat(matchesPartial(expected, "{\"note\": null}")).isTrue();
    assertThat(matchesPartial(expected, "{\"note\": 1}")).isFalse();
    assertThat(matchesPartial(expected, "{}")).isFalse();
    assertThat(matchesPartial(Arrays.asList((Object) null), "[null]")).isTrue();
  }

  @Test
  void skipsPredicateForBodiesItCannotRead() {
    var template =
        WebhookTemplate.builder("order", Order.class)
            .matchPredicate("always", order -> order.event() != null)
            .build();

    assertThat(matches(template, ORDER)).isTrue();
    assertThat(matches(template, "plain text")).isFalse();
    assertThat(matches(template, "[1]")).isFalse();
    assertThat(matches(template, "")).isFalse();
  }

  @Test
  void treatsAssertionErrorInPredicateAsNoMatch() {
    var template =
        WebhookTemplate.builder("order", Order.class)
            .matchPredicate(
                "is completed",
                order -> {
                  assertThat(order.event()).isEqualTo("order.completed");
                  return true;
                })
            .build();

    assertThat(matches(template, ORDER)).isTrue();
    assertThat(matches(template, "{\"event\": \"other\", \"total\": 1}")).isFalse();
  }

  @Test
  void stopsAtTheFirstMatcherThatFails() {
    var tested = new ArrayList<JsonNode>();
    var template =
        WebhookTemplate.builder("order")
            .matchField("event", "other")
            .matchPredicate("never runs", tested::add)
            .build();

    assertThat(matches(template, ORDER)).isFalse();
    assertThat(tested).isEmpty();
  }

  @Test
  void keepsCopyAndOriginalApart() {
    var original =
        WebhookTemplate.builder("order")
            .matchField("event", "order.completed")
            .timeout(Duration.ofSeconds(5));

    var copy = original.copy().matchField("data.id", "item-2").timeout(Duration.ofSeconds(9));
    original.matchField("count", 2);

    assertThat(original.build().matcherDetails())
        .containsExactly("field(event=\"order.completed\")", "field(count=2)");
    assertThat(copy.build().matcherDetails())
        .containsExactly("field(event=\"order.completed\")", "field(data.id=\"item-2\")");
    assertThat(original.build().timeout()).contains(Duration.ofSeconds(5));
    assertThat(copy.build().timeout()).contains(Duration.ofSeconds(9));
    assertThat(matches(original.build(), ORDER)).isTrue();
    assertThat(matches(copy.build(), ORDER)).isFalse();
  }

  @Test
  void keepsBuiltTemplateWhenTheBuilderChanges() {
    var builder = WebhookTemplate.builder("order").matchField("event", "order.completed");
    var template = builder.build();

    builder.matchField("event", "other");

    assertThat(template.matcherDetails()).hasSize(1);
  }

  @Test
  void describesEachMatcher() {
    var template =
        WebhookTemplate.builder("order")
            .matchPartial(Map.of("data", Map.of("id", 7)))
            .matchPredicate("has a note", body -> true)
            .build();

    assertThat(template.matcherDetails())
        .containsExactly("partial({\"data\":{\"id\":7}})", "predicate(has a note)");
  }

  @Test
  void readsGenericBodies() {
    var template =
        WebhookTemplate.builder("tags", new TypeReference<Map<String, List<Integer>>>() {})
            .matchPredicate("has two tags", body -> body.get("tags").size() == 2)
            .build();
    var webhook = webhook("{\"tags\": [1, 2]}");

    assertThat(template.matches(webhook)).isTrue();
    assertThat(template.typed(webhook).body()).isEqualTo(Map.of("tags", List.of(1, 2)));
  }

  @Test
  void rejectsDurationsThatAreNotPositive() {
    var builder = WebhookTemplate.builder("order");

    assertThatThrownBy(() -> builder.timeout(Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("timeout must be positive: PT0S");
    assertThatThrownBy(() -> builder.interval(Duration.ofMillis(-1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("interval must be positive: PT-0.001S");
  }

  private static boolean matchesField(String path, Object value) {
    return matches(WebhookTemplate.builder("field").matchField(path, value).build(), ORDER);
  }

  private static boolean matchesPartial(Object expected, String body) {
    return matches(WebhookTemplate.builder("partial").matchPartial(expected).build(), body);
  }

  private static boolean matches(WebhookTemplate<?> template, String body) {
    return template.matches(webhook(body));
  }

  private static ReceivedWebhook<JsonNode> webhook(String body) {
    return ReceivedWebhook.parse("1", "/webhooks", "POST", Map.of(), body, Instant.EPOCH);
  }
}
