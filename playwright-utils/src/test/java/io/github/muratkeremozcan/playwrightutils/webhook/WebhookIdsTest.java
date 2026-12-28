package io.github.muratkeremozcan.playwrightutils.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class WebhookIdsTest {

  private static final ReceivedWebhook<JsonNode> A = webhook("", 1, "a");
  private static final ReceivedWebhook<JsonNode> B = webhook("", 1, "b");
  private static final ReceivedWebhook<JsonNode> C = webhook("", 2, "a");

  private final WebhookIds ids = new WebhookIds();

  @Test
  void givesEachEntryItsOwnId() {
    assertThat(assign(A, A, B, C, C)).doesNotHaveDuplicates().hasSize(5);
  }

  @Test
  void keepsIdsWhenEntriesArrive() {
    var before = assign(A, B);

    assertThat(assign(A, B)).isEqualTo(before);
    assertThat(assign(A, B, A, C)).startsWith(before.toArray(String[]::new)).hasSize(4);
  }

  @Test
  void keepsIdsWhenTheOldestIdenticalEntriesAreDropped() {
    var before = assign(A, A, A, B, C);

    assertThat(assign(A, B, C)).isEqualTo(before.subList(2, 5));
    assertThat(assign(B, C)).isEqualTo(before.subList(3, 5));
  }

  @Test
  void neverReusesTheIdOfDroppedEntry() {
    var before = assign(A, A);

    assertThat(assign(A)).containsExactly(before.get(1));
    assertThat(assign(A, A)).startsWith(before.get(1)).doesNotContain(before.get(0));
    assertThat(assign(B)).hasSize(1);
    assertThat(assign(B, A)).doesNotContainAnyElementsOf(before);
  }

  @Test
  void agreesBetweenInstances() {
    assertThat(assign(A, A, B))
        .isEqualTo(new WebhookIds().assign(List.of(A, A, B)).stream().map(w -> w.id()).toList());
  }

  @Test
  void keepsIdsOfTheServer() {
    assertThat(assign(webhook("server-id", 1, "a"), A)).startsWith("server-id").hasSize(2);
  }

  @SafeVarargs
  private List<String> assign(ReceivedWebhook<JsonNode>... log) {
    return ids.assign(Stream.of(log).toList()).stream().map(ReceivedWebhook::id).toList();
  }

  private static ReceivedWebhook<JsonNode> webhook(String id, long time, String body) {
    return ReceivedWebhook.parse(
        id, "/webhooks", "POST", Map.of(), body, Instant.ofEpochMilli(time));
  }
}
