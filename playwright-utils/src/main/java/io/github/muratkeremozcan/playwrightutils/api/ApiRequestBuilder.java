package io.github.muratkeremozcan.playwrightutils.api;

import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.RequestOptions;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;

/** Collects the parts of one request. Each {@code send} method sends it. */
public final class ApiRequestBuilder {

  private static final double NANOS_PER_MILLI = 1_000_000;
  private static final String MESSAGE_PREFIX = "message='";

  private final APIRequestContext requestContext;
  private final String configuredBaseUrl;
  private final String method;
  private final String path;
  private final Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  private final Map<String, String> query = new LinkedHashMap<>();
  private Map<String, String> typedQuery = Map.of();
  private String explicitBaseUrl;
  private Object body;
  private Duration timeout;
  private ApiRetryConfig retry = ApiRetryConfig.defaults();
  private boolean logStep = true;

  ApiRequestBuilder(
      APIRequestContext requestContext, String configuredBaseUrl, String method, String path) {
    this.requestContext = requestContext;
    this.configuredBaseUrl = configuredBaseUrl;
    this.method = method;
    this.path = Objects.requireNonNull(path, "path");
  }

  /** Sets the base URL of this request. It wins over the configured one unless null or blank. */
  public ApiRequestBuilder baseUrl(String baseUrl) {
    explicitBaseUrl = baseUrl;
    return this;
  }

  /** Sets one header. Names are case-insensitive, and the last value wins. */
  public ApiRequestBuilder header(String name, String value) {
    headers.put(Objects.requireNonNull(name, "name"), Objects.requireNonNull(value, "value"));
    return this;
  }

  /** Sets several headers and keeps the ones already set. */
  public ApiRequestBuilder headers(Map<String, String> values) {
    values.forEach(this::header);
    return this;
  }

  /**
   * Sets one query parameter to the text form of the value. The last value of a name wins, and a
   * null value adds nothing.
   */
  public ApiRequestBuilder query(String name, Object value) {
    Objects.requireNonNull(name, "name");
    if (value != null) {
      query.put(name, value.toString());
    }
    return this;
  }

  /** Sets several query parameters and keeps the ones already set. */
  public ApiRequestBuilder query(Map<String, ?> values) {
    values.forEach(this::query);
    return this;
  }

  /** Sets the query object of an operation. Parameters set by name win over its entries. */
  void typedQuery(Object value) {
    typedQuery = QueryParameters.of(value);
  }

  /**
   * Sets the request body. A string or a byte array is sent as it is. Any other object is sent as
   * JSON, with the content type {@code application/json} unless a header sets another one. Null
   * sends no body.
   */
  public ApiRequestBuilder body(Object value) {
    body = value;
    return this;
  }

  /**
   * Sets how long each attempt may take. Zero disables the timeout. Without a value, or with a
   * negative one, Playwright's default of 30 seconds applies.
   */
  public ApiRequestBuilder timeout(Duration value) {
    timeout = value;
    return this;
  }

  /** Sets when and how the request is retried. */
  public ApiRequestBuilder retry(ApiRetryConfig config) {
    retry = Objects.requireNonNull(config, "config");
    return this;
  }

  /** Sets whether the request is logged as a step. The default is true. */
  public ApiRequestBuilder logStep(boolean enabled) {
    logStep = enabled;
    return this;
  }

  /**
   * Sends the request and reads the body as the given type.
   *
   * @throws ApiNetworkException if no attempt receives a response
   */
  public <T> ApiResponse<T> send(Class<T> type) {
    return send(JsonBodies.typeOf(type));
  }

  /**
   * Sends the request and reads the body as the given generic type, such as {@code new
   * TypeReference<List<Movie>>() {}}.
   *
   * @throws ApiNetworkException if no attempt receives a response
   */
  public <T> ApiResponse<T> send(TypeReference<T> type) {
    return send(JsonBodies.typeOf(type));
  }

  /**
   * Sends the request and reads the body as a JSON tree. A text body becomes a string node.
   *
   * @throws ApiNetworkException if no attempt receives a response
   */
  public ApiResponse<JsonNode> send() {
    return send(JsonNode.class);
  }

  private <T> ApiResponse<T> send(JavaType type) {
    var url = resolveUrl();
    var options = options();
    if (logStep) {
      Loggers.get().step("API " + method + " " + url);
    }
    var response = fetchWithRetry(url, options);
    try {
      return JsonBodies.read(response, type);
    } finally {
      response.dispose();
    }
  }

  private APIResponse fetchWithRetry(String url, RequestOptions options) {
    var request = method + " " + url;
    var attempts = retry.maxRetries() + 1L;
    for (var attempt = 1; ; attempt++) {
      var lastAttempt = attempt >= attempts;
      String problem;
      try {
        var response = requestContext.fetch(url, options);
        if (lastAttempt || !retry.retryStatusCodes().contains(response.status())) {
          return response;
        }
        problem = "returned " + response.status();
        response.dispose();
      } catch (PlaywrightException failure) {
        if (isInterruption(failure)) {
          // Playwright clears the flag, and the caller needs it to stop its own work.
          Thread.currentThread().interrupt();
          throw new ApiNetworkException(request + " was interrupted", failure);
        }
        problem = "failed: " + summary(failure);
        if (lastAttempt) {
          throw new ApiNetworkException(
              "%s %s (attempts: %d)".formatted(request, problem, attempts), failure);
        }
      }
      var delay = retry.delayAfter(attempt);
      Loggers.get()
          .warning(
              "%s %s (attempt %d/%d), retrying in %d ms"
                  .formatted(request, problem, attempt, attempts, delay.toMillis()));
      pause(request, delay);
    }
  }

  private RequestOptions options() {
    var options = RequestOptions.create().setMethod(method);
    var parameters = new LinkedHashMap<>(typedQuery);
    parameters.putAll(query);
    parameters.forEach(options::setQueryParam);
    headers.forEach(options::setHeader);
    if (timeout != null && !timeout.isNegative()) {
      // Whole milliseconds would turn a shorter timeout into zero, which disables it.
      options.setTimeout(timeout.toNanos() / NANOS_PER_MILLI);
    }
    // Playwright serializes objects with Gson and may quote strings, so it only gets bytes.
    if (body instanceof byte[] bytes) {
      options.setData(bytes);
    } else if (body instanceof String text) {
      options.setData(text.getBytes(StandardCharsets.UTF_8));
    } else if (body != null) {
      if (!headers.containsKey("Content-Type")) {
        options.setHeader("Content-Type", "application/json");
      }
      options.setData(JsonBodies.write(body));
    }
    return options;
  }

  private String resolveUrl() {
    var baseUrl = isBlank(explicitBaseUrl) ? configuredBaseUrl : explicitBaseUrl;
    return isBlank(baseUrl) ? path : join(baseUrl, path);
  }

  private static String join(String baseUrl, String path) {
    var end = baseUrl.length();
    while (end > 0 && baseUrl.charAt(end - 1) == '/') {
      end--;
    }
    var start = 0;
    while (start < path.length() && path.charAt(start) == '/') {
      start++;
    }
    return baseUrl.substring(0, end) + "/" + path.substring(start);
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  // The full message lists the request headers, so logging it would leak tokens and cookies.
  private static String summary(PlaywrightException failure) {
    var lines = failure.getMessage().lines().map(String::strip).toList();
    return lines.stream()
        .filter(line -> line.startsWith(MESSAGE_PREFIX))
        .map(line -> line.substring(MESSAGE_PREFIX.length()))
        .findFirst()
        .orElse(lines.getFirst());
  }

  private static boolean isInterruption(Throwable failure) {
    return Stream.iterate(failure, Objects::nonNull, Throwable::getCause)
        .anyMatch(InterruptedException.class::isInstance);
  }

  private static void pause(String request, Duration delay) {
    try {
      TimeUnit.NANOSECONDS.sleep(delay.toNanos());
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      throw new ApiNetworkException(request + " was interrupted before a retry", interruption);
    }
  }
}
