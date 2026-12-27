package io.github.muratkeremozcan.playwrightutils.webhook;

import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Reads and clears the journal of a mock server that receives webhooks. Implement it to use a
 * server that has no built-in provider.
 *
 * <p>One test uses an instance, on one thread. Methods report a failure with an unchecked
 * exception, such as {@link WebhookProviderException}.
 */
public interface WebhookProvider {

  /**
   * Returns the received webhooks that pass the filter.
   *
   * <p>A webhook must have the same id each time it is listed, and no other webhook may have that
   * id. The registry tells older webhooks from new ones by their ids. When the server supplies no
   * id, derive one from what the server recorded.
   *
   * <p>{@link WebhookFilter#matches} applies the whole filter. A provider may also let the server
   * filter, as long as the result is the same.
   */
  List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter);

  /**
   * Deletes one webhook. Does nothing when the webhook is gone or the server cannot delete single
   * webhooks.
   */
  void delete(String id);

  /** Deletes every received webhook and keeps the server's stubs. */
  void reset();

  /** Counts the received webhooks that pass the filter. */
  default int count(WebhookFilter filter) {
    return list(filter).size();
  }

  /** Prepares the provider. The JUnit extension calls this before it creates the registry. */
  default void setUp() {
    // Most providers need no preparation.
  }

  /** Releases what the provider holds. The JUnit extension calls this after cleanup. */
  default void tearDown() {
    // Most providers hold nothing.
  }
}
