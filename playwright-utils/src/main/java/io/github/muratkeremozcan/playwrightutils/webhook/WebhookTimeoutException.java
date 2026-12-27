package io.github.muratkeremozcan.playwrightutils.webhook;

import java.time.Duration;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Thrown when too few matching webhooks arrive in time. The message lists the matchers and the last
 * ten received webhooks with their bodies.
 */
public final class WebhookTimeoutException extends RuntimeException {

  private static final long serialVersionUID = 1L;
  private static final int SHOWN = 10;
  private static final int TEXT_LIMIT = 1_000;

  private final String templateName;
  private final Duration timeout;
  private final int totalReceived;
  // JSON bodies and the lists need not be serializable.
  private final transient List<ReceivedWebhook<JsonNode>> receivedWebhooks;
  private final transient List<String> matcherDetails;

  /** Takes every received webhook, oldest first. */
  WebhookTimeoutException(
      WebhookTemplate<?> template,
      Duration timeout,
      int expected,
      List<ReceivedWebhook<JsonNode>> received,
      Throwable cause) {
    super(message(template, timeout, expected, received), cause);
    this.templateName = template.name();
    this.timeout = timeout;
    this.totalReceived = received.size();
    this.receivedWebhooks = last(received);
    this.matcherDetails = template.matcherDetails();
  }

  /** Returns the name of the template that found no match. */
  public String templateName() {
    return templateName;
  }

  /** Returns how long the wait lasted. */
  public Duration timeout() {
    return timeout;
  }

  /** Returns how many webhooks arrived during the test, matching or not. */
  public int totalReceived() {
    return totalReceived;
  }

  /** Returns the last ten webhooks that arrived during the test, oldest first. */
  public List<ReceivedWebhook<JsonNode>> receivedWebhooks() {
    return receivedWebhooks;
  }

  /** Returns a description of each matcher. */
  public List<String> matcherDetails() {
    return matcherDetails;
  }

  private static String message(
      WebhookTemplate<?> template,
      Duration timeout,
      int expected,
      List<ReceivedWebhook<JsonNode>> received) {
    var matched = received.stream().filter(template::matches).count();
    var message =
        new StringBuilder(
            "Webhook \"%s\" not received within %d ms. Expected %d, matched %d of %d received."
                .formatted(
                    template.name(), timeout.toMillis(), expected, matched, received.size()));
    var matchers = template.matcherDetails();
    message
        .append("\nMatchers: ")
        .append(matchers.isEmpty() ? "none" : String.join(", ", matchers));
    // A wrong body type makes every predicate fail, which looks like a webhook that never came.
    received.stream()
        .filter(ReceivedWebhook::json)
        .flatMap(webhook -> template.misfit(webhook).stream())
        .findFirst()
        .ifPresent(problem -> message.append("\nA body does not fit ").append(cut(problem)));
    if (!received.isEmpty()) {
      message.append(received.size() > SHOWN ? "\nLast " + SHOWN + " received:" : "\nReceived:");
      last(received).forEach(webhook -> message.append(line(webhook)));
    }
    return message.toString();
  }

  private static String line(ReceivedWebhook<JsonNode> webhook) {
    String body;
    if (webhook.body() == null) {
      body = "(no body)";
    } else if (webhook.json()) {
      body = webhook.body().toString();
    } else {
      // A string node prints with quotes and escapes, which keeps the text on one line.
      body = "(not JSON) " + webhook.body();
    }
    return "\n  "
        + String.join(
            " ", webhook.receivedAt().toString(), webhook.method(), webhook.url(), cut(body));
  }

  private static String cut(String text) {
    return text.length() > TEXT_LIMIT
        ? text.substring(0, TEXT_LIMIT) + "... (cut, see receivedWebhooks())"
        : text;
  }

  private static <E> List<E> last(List<E> received) {
    return List.copyOf(received.subList(Math.max(0, received.size() - SHOWN), received.size()));
  }
}
