package io.github.muratkeremozcan.playwrightutils.webhook;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestBuilder;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;
import io.github.muratkeremozcan.playwrightutils.api.ApiRetryConfig;
import java.util.Objects;

/** Calls the admin API of a mock server and rejects answers that a provider cannot use. */
final class AdminApi {

  private static final int OK = 200;
  private static final int MULTIPLE_CHOICES = 300;

  private final ApiRequest apiRequest;
  private final String baseUrl;
  private final String product;

  /**
   * Creates the caller.
   *
   * @param baseUrl null means the one configured in the request utility
   * @param product the server's name for error messages
   */
  AdminApi(ApiRequest apiRequest, String baseUrl, String product) {
    this.apiRequest = Objects.requireNonNull(apiRequest, "apiRequest");
    this.baseUrl = baseUrl;
    this.product = product;
  }

  ApiRequest request() {
    return apiRequest;
  }

  <T> ApiResponse<T> send(ApiRequestBuilder request, Class<T> type) {
    // Polling already repeats the call, and a step for each one would flood the log.
    return request.baseUrl(baseUrl).logStep(false).retry(ApiRetryConfig.none()).send(type);
  }

  <T> T body(ApiResponse<T> response, String action) {
    requireSuccess(response, action);
    if (response.body() == null) {
      throw new WebhookProviderException(
          "The mock server's answer to the %s request is not in %s's format"
              .formatted(action, product));
    }
    return response.body();
  }

  static void requireSuccess(ApiResponse<?> response, String action) {
    if (response.status() < OK || response.status() >= MULTIPLE_CHOICES) {
      throw new WebhookProviderException(
          "The mock server answered the %s request with status %d"
              .formatted(action, response.status()));
    }
  }
}
