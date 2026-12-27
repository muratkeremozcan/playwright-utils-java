package io.github.muratkeremozcan.playwrightutils.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.regex.PatternSyntaxException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class WebhookFilterTest {

  private static final Instant TIME = Instant.parse("2026-01-01T10:00:00.123Z");
  private static final ReceivedWebhook<JsonNode> WEBHOOK =
      ReceivedWebhook.parse("1", "http://mock/webhooks/v1", "POST", Map.of(), "{}", TIME);

  @Test
  void includesTheWholeMillisecondOfItsTime() {
    assertThat(since(TIME)).isTrue();
    assertThat(since(TIME.plusNanos(999_999))).isTrue();
    assertThat(since(TIME.plusMillis(1))).isFalse();
  }

  @Test
  void filtersByMethodInAnyCase() {
    assertThat(WebhookFilter.builder().method("post").build().matches(WEBHOOK)).isTrue();
    assertThat(WebhookFilter.builder().method("GET").build().matches(WEBHOOK)).isFalse();
  }

  @Test
  void findsThePatternAnywhereInTheUrl() {
    assertThat(WebhookFilter.builder().urlPattern("/webhooks").build().matches(WEBHOOK)).isTrue();
    assertThat(WebhookFilter.builder().urlPattern("/v\\d$").build().matches(WEBHOOK)).isTrue();
    assertThat(WebhookFilter.builder().urlPattern("/other").build().matches(WEBHOOK)).isFalse();
  }

  @Test
  void rejectsInvalidPattern() {
    var builder = WebhookFilter.builder();

    assertThatThrownBy(() -> builder.urlPattern("[invalid"))
        .isInstanceOf(PatternSyntaxException.class);
  }

  @Test
  void keepsTheLaterTimeAndTheOtherConditions() {
    var filter = WebhookFilter.builder().method("POST").urlPattern("/webhooks").since(TIME).build();

    assertThat(filter.notBefore(null)).isSameAs(filter);
    assertThat(filter.notBefore(TIME.minusSeconds(1)).since()).contains(TIME);
    var later = filter.notBefore(TIME.plusSeconds(1));
    assertThat(later.since()).contains(TIME.plusSeconds(1));
    assertThat(later.method()).contains("POST");
    assertThat(later.urlPattern()).map(Object::toString).contains("/webhooks");
  }

  private static boolean since(Instant time) {
    return WebhookFilter.builder().since(time).build().matches(WEBHOOK);
  }
}
