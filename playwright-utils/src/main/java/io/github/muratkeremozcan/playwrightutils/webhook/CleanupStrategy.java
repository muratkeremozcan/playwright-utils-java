package io.github.muratkeremozcan.playwrightutils.webhook;

/** What {@link WebhookRegistry#cleanup} deletes. */
public enum CleanupStrategy {

  /**
   * Deletes every webhook in the journal, including the ones that parallel tests still wait for.
   * Use it when no other test uses the mock server at the same time.
   */
  FULL_RESET,

  /** Deletes only the webhooks that the registry returned from a wait. Safe for parallel tests. */
  MATCHED_ONLY
}
