package io.github.muratkeremozcan.playwrightutils.api;

import com.microsoft.playwright.APIRequestContext;
import java.util.Objects;

/**
 * Sends typed API requests.
 *
 * <pre>{@code
 * var apiRequest = new ApiRequest(playwright.request().newContext(), "https://api.example.com");
 * var response = apiRequest.get("/users/1").send(User.class);
 * }</pre>
 *
 * <p>Playwright objects are not thread-safe. Use an instance only on the thread that created its
 * request context.
 */
public final class ApiRequest {

  private final APIRequestContext requestContext;
  private final String baseUrl;

  /** Creates a utility without a configured base URL. */
  public ApiRequest(APIRequestContext requestContext) {
    this(requestContext, null);
  }

  /**
   * Creates a utility that sends requests to a configured base URL.
   *
   * @param requestContext sends the requests; the caller disposes it
   * @param baseUrl the base URL of every request that sets none; null or blank means none
   */
  public ApiRequest(APIRequestContext requestContext, String baseUrl) {
    this.requestContext = Objects.requireNonNull(requestContext, "requestContext");
    this.baseUrl = baseUrl;
  }

  /** Starts a GET request. */
  public ApiRequestBuilder get(String path) {
    return request("GET", path);
  }

  /** Starts a POST request. */
  public ApiRequestBuilder post(String path) {
    return request("POST", path);
  }

  /** Starts a PUT request. */
  public ApiRequestBuilder put(String path) {
    return request("PUT", path);
  }

  /** Starts a PATCH request. */
  public ApiRequestBuilder patch(String path) {
    return request("PATCH", path);
  }

  /** Starts a DELETE request. */
  public ApiRequestBuilder delete(String path) {
    return request("DELETE", path);
  }

  /** Starts a HEAD request. */
  public ApiRequestBuilder head(String path) {
    return request("HEAD", path);
  }

  /**
   * Starts a request that takes its method, path and types from an operation.
   *
   * @param <R> the type of the response body
   * @param <B> the type of the request body
   * @param <Q> the type of the query
   */
  public <R, B, Q> OperationRequestBuilder<R, B, Q> operation(ApiOperation<R, B, Q> operation) {
    return new OperationRequestBuilder<>(request(operation.method(), operation.path()), operation);
  }

  private ApiRequestBuilder request(String method, String path) {
    return new ApiRequestBuilder(requestContext, baseUrl, method, path);
  }
}
