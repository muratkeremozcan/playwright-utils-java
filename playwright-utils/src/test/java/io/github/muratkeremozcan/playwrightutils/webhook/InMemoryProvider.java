package io.github.muratkeremozcan.playwrightutils.webhook;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** A journal whose clock and order the test controls. */
class InMemoryProvider implements WebhookProvider {

  final List<ReceivedWebhook<JsonNode>> journal = new ArrayList<>();
  final List<String> deleted = new ArrayList<>();
  final List<WebhookFilter> filters = new ArrayList<>();

  void receive(String id, String body, Instant receivedAt) {
    journal.add(ReceivedWebhook.parse(id, "/webhooks", "POST", Map.of(), body, receivedAt));
  }

  @Override
  public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
    filters.add(filter);
    return journal.stream().filter(filter::matches).toList();
  }

  @Override
  public void delete(String id) {
    deleted.add(id);
    journal.removeIf(webhook -> webhook.id().equals(id));
  }

  @Override
  public void reset() {
    journal.clear();
  }
}
