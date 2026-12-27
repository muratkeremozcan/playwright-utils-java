package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;

/**
 * Creates the provider of each test. Name an implementation in {@link WebhookTest#provider}. It
 * needs a constructor without parameters.
 */
@FunctionalInterface
public interface WebhookProviderFactory {

  /**
   * Creates the provider of one test.
   *
   * @param apiRequest a request utility that belongs to the test and has its own cookies; its base
   *     URL is the one configured for {@code ApiRequestExtension}
   */
  WebhookProvider create(ApiRequest apiRequest);
}
