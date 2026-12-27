package io.github.muratkeremozcan.playwrightutils.api;

import java.time.Duration;
import java.util.Map;

/**
 * Collects the inputs of one operation call. {@link #send()} sends it.
 *
 * @param <R> the type of the response body
 * @param <B> the type of the request body
 * @param <Q> the type of the query
 */
public final class OperationRequestBuilder<R, B, Q> {

  private final ApiRequestBuilder request;
  private final ApiOperation<R, B, Q> operation;

  OperationRequestBuilder(ApiRequestBuilder request, ApiOperation<R, B, Q> operation) {
    this.request = request;
    this.operation = operation;
  }

  /** Sets the request body, as {@link ApiRequestBuilder#body(Object)} does. */
  public OperationRequestBuilder<R, B, Q> body(B value) {
    request.body(value);
    return this;
  }

  /**
   * Sets the query. Nested values are sent in bracket notation, such as {@code filter[tags][0]=a}.
   * Null values are left out. Jackson names the fields and formats the values, as it does for a
   * body. Another call replaces the query.
   *
   * @throws IllegalArgumentException if the value has no named fields, such as a list or a string
   */
  public OperationRequestBuilder<R, B, Q> query(Q value) {
    request.typedQuery(value);
    return this;
  }

  /**
   * Sets one raw query parameter to the text form of the value. It wins over an entry of the typed
   * query that is sent under the same name. A null value adds nothing.
   */
  public OperationRequestBuilder<R, B, Q> param(String name, Object value) {
    request.query(name, value);
    return this;
  }

  /** Sets several raw query parameters and keeps the ones already set. */
  public OperationRequestBuilder<R, B, Q> params(Map<String, ?> values) {
    request.query(values);
    return this;
  }

  /** Sets the base URL of this request, as {@link ApiRequestBuilder#baseUrl(String)} does. */
  public OperationRequestBuilder<R, B, Q> baseUrl(String baseUrl) {
    request.baseUrl(baseUrl);
    return this;
  }

  /** Sets one header. Names are case-insensitive, and the last value wins. */
  public OperationRequestBuilder<R, B, Q> header(String name, String value) {
    request.header(name, value);
    return this;
  }

  /** Sets several headers and keeps the ones already set. */
  public OperationRequestBuilder<R, B, Q> headers(Map<String, String> values) {
    request.headers(values);
    return this;
  }

  /** Sets how long each attempt may take, as {@link ApiRequestBuilder#timeout(Duration)} does. */
  public OperationRequestBuilder<R, B, Q> timeout(Duration value) {
    request.timeout(value);
    return this;
  }

  /** Sets when and how the request is retried. */
  public OperationRequestBuilder<R, B, Q> retry(ApiRetryConfig config) {
    request.retry(config);
    return this;
  }

  /** Sets whether the request is logged as a step. The default is true. */
  public OperationRequestBuilder<R, B, Q> logStep(boolean enabled) {
    request.logStep(enabled);
    return this;
  }

  /**
   * Sends the request and reads the body as the response type of the operation.
   *
   * @throws ApiNetworkException if no attempt receives a response
   */
  public ApiResponse<R> send() {
    return request.send(operation.responseType());
  }
}
