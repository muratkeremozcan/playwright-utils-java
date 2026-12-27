package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.recurse.Recurse;
import io.github.muratkeremozcan.playwrightutils.recurse.RecurseOptions;
import io.github.muratkeremozcan.playwrightutils.recurse.RecurseTimeoutException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * Waits for the webhooks of one test.
 *
 * <p>Create the registry before the action that sends the webhook. It remembers what the journal
 * holds at that moment and ignores those webhooks from then on. Clocks play no part in this, so a
 * mock server whose clock differs from the test's works too.
 *
 * <p>Use an instance in one test and on one thread.
 */
public final class WebhookRegistry {

  private final WebhookProvider provider;
  private final WebhookRegistryOptions options;
  private final Set<String> olderIds = new HashSet<>();
  private final Set<String> matchedIds = new LinkedHashSet<>();
  // The newest time in the journal at creation, by the journal's own clock. Null if it was empty.
  private final Instant newestOlder;

  /** Creates a registry with the default options. Reads the journal once. */
  public WebhookRegistry(WebhookProvider provider) {
    this(provider, WebhookRegistryOptions.defaults());
  }

  /** Creates a registry. Reads the journal once. */
  public WebhookRegistry(WebhookProvider provider, WebhookRegistryOptions options) {
    this.provider = Objects.requireNonNull(provider, "provider");
    this.options = Objects.requireNonNull(options, "options");
    var older = provider.list(WebhookFilter.all());
    older.forEach(webhook -> olderIds.add(webhook.id()));
    newestOlder =
        older.stream().map(ReceivedWebhook::receivedAt).max(Comparator.naturalOrder()).orElse(null);
  }

  /**
   * Waits for a webhook that matches the template and returns the earliest one.
   *
   * @throws WebhookTimeoutException if none arrives in time
   * @throws WebhookPayloadException if the body of the match does not fit the template's type
   */
  public <T> ReceivedWebhook<T> waitFor(WebhookTemplate<T> template) {
    return waitForCount(template, 1).getFirst();
  }

  /**
   * Waits until at least {@code count} webhooks match the template and returns the earliest {@code
   * count} of them, oldest first.
   *
   * @throws WebhookTimeoutException if fewer arrive in time
   * @throws WebhookPayloadException if the body of a match does not fit the template's type
   */
  public <T> List<ReceivedWebhook<T>> waitForCount(WebhookTemplate<T> template, int count) {
    if (count <= 0) {
      throw new IllegalArgumentException("count must be at least 1: " + count);
    }
    var matches = matching(template, poll(template, count)).subList(0, count);
    matches.forEach(webhook -> matchedIds.add(webhook.id()));
    return matches.stream().map(template::typed).toList();
  }

  /** Returns the webhooks received since the registry was created, oldest first. */
  public List<ReceivedWebhook<JsonNode>> received() {
    return received(WebhookFilter.all());
  }

  /**
   * Returns the webhooks that were received since the registry was created and pass the filter,
   * oldest first.
   */
  public List<ReceivedWebhook<JsonNode>> received(WebhookFilter filter) {
    // The time only keeps answers small. It includes its own instant, because a new webhook can
    // share it with an older one. The ids tell those apart.
    return provider.list(filter.notBefore(newestOlder)).stream()
        .filter(webhook -> !olderIds.contains(webhook.id()))
        .sorted(Comparator.comparing(ReceivedWebhook::receivedAt))
        .toList();
  }

  /** Deletes every webhook in the journal, including those of other tests. */
  public void resetJournal() {
    provider.reset();
    matchedIds.clear();
  }

  /**
   * Deletes what the {@link CleanupStrategy} says. The JUnit extension calls this after each test.
   */
  public void cleanup() {
    if (options.cleanup() == CleanupStrategy.FULL_RESET) {
      resetJournal();
      return;
    }
    var failures = new ArrayList<RuntimeException>();
    for (var id : matchedIds) {
      try {
        provider.delete(id);
      } catch (RuntimeException failure) {
        failures.add(failure);
      }
    }
    matchedIds.clear();
    if (!failures.isEmpty()) {
      var first = failures.removeFirst();
      failures.forEach(first::addSuppressed);
      throw first;
    }
  }

  private <T> List<ReceivedWebhook<JsonNode>> poll(WebhookTemplate<T> template, int count) {
    var timeout = template.timeout().orElse(options.timeout());
    try {
      return Recurse.recurse(
          this::received,
          received -> matching(template, received).size() >= count,
          RecurseOptions.builder()
              .timeout(timeout)
              .interval(template.interval().orElse(options.interval()))
              .log("Waiting for webhook \"%s\"".formatted(template.name()))
              .build());
    } catch (RecurseTimeoutException expired) {
      @SuppressWarnings("unchecked") // It is the value of the command above.
      var received = (List<ReceivedWebhook<JsonNode>>) expired.lastValue();
      throw new WebhookTimeoutException(template, timeout, count, received, expired);
    }
  }

  private static List<ReceivedWebhook<JsonNode>> matching(
      WebhookTemplate<?> template, List<ReceivedWebhook<JsonNode>> received) {
    return received.stream().filter(template::matches).toList();
  }
}
