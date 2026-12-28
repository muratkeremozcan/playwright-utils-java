package io.github.muratkeremozcan.playwrightutils.webhook;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * Derives ids for the log entries of servers that supply none.
 *
 * <p>An id consists of the time, a hash of the content, and the position among entries that agree
 * in both. A server with a full log drops its oldest entries, which moves the positions of the
 * others. This class therefore remembers how many it has seen, so one instance must read every
 * version of a log.
 */
final class WebhookIds {

  private final Map<String, Window> windows = new HashMap<>();

  /**
   * Replaces the ids of a complete log. Entries that already have an id keep it.
   *
   * @param log every entry the server holds, oldest first; an empty id means that the server
   *     supplied none
   */
  List<ReceivedWebhook<JsonNode>> assign(List<ReceivedWebhook<JsonNode>> log) {
    var counts = new HashMap<String, Integer>();
    log.stream()
        .filter(webhook -> webhook.id().isEmpty())
        .forEach(webhook -> counts.merge(key(webhook), 1, Integer::sum));
    windows.replaceAll((key, window) -> window.resize(counts.getOrDefault(key, 0)));
    counts.forEach((key, count) -> windows.putIfAbsent(key, new Window(0, count)));

    var positions = new HashMap<String, Integer>();
    return log.stream()
        .map(webhook -> {
          if (!webhook.id().isEmpty()) {
            return webhook;
          }
          var key = key(webhook);
          var position = windows.get(key).first() + positions.merge(key, 1, Integer::sum) - 1;
          return webhook.withId(key + "-" + position);
        })
        .toList();
  }

  private static String key(ReceivedWebhook<JsonNode> webhook) {
    var content =
        List.of(webhook.method(), webhook.url(), webhook.headers(), webhook.rawBody()).toString();
    return webhook.receivedAt().toEpochMilli()
        + "-"
        + UUID.nameUUIDFromBytes(content.getBytes(StandardCharsets.UTF_8));
  }

  /** The positions that identical entries occupy in the log. */
  private record Window(int first, int count) {

    /** Fewer entries mean that the oldest were dropped. More mean that new ones arrived. */
    Window resize(int newCount) {
      return new Window(first + Math.max(0, count - newCount), newCount);
    }
  }
}
