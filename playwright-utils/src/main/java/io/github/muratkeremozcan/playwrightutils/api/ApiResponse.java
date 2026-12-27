package io.github.muratkeremozcan.playwrightutils.api;

import tools.jackson.databind.JsonNode;

/**
 * A response with its status and typed body.
 *
 * @param <T> the type of the body
 */
public final class ApiResponse<T> {

  private final int status;
  private final T body;
  private final JsonNode rawBody;

  ApiResponse(int status, T body, JsonNode rawBody) {
    this.status = status;
    this.body = body;
    this.rawBody = rawBody;
  }

  /** Returns the HTTP status code. */
  public int status() {
    return status;
  }

  /**
   * Returns the body, or null when it is empty, is neither JSON nor text, or does not fit the
   * requested type.
   */
  public T body() {
    return body;
  }

  /**
   * Returns what the server sent, including fields that the body type does not have. Text is a
   * string node. Null means that the body is empty or unreadable.
   */
  JsonNode rawBody() {
    return rawBody;
  }

  @Override
  public String toString() {
    return "ApiResponse[status=" + status + ", body=" + body + "]";
  }
}
