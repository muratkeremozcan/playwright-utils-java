package io.github.muratkeremozcan.playwrightutils.api;

import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationException;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationMode;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

/**
 * A response with its status and typed body.
 *
 * @param <T> the type of the body
 */
public final class ApiResponse<T> {

  private final int status;
  private final T body;
  private final JsonNode rawBody;
  private final ValidationResult validationResult;

  ApiResponse(int status, T body, JsonNode rawBody) {
    this(status, body, rawBody, null);
  }

  private ApiResponse(int status, T body, JsonNode rawBody, ValidationResult validationResult) {
    this.status = status;
    this.body = body;
    this.rawBody = rawBody;
    this.validationResult = validationResult;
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

  /**
   * Validates the body with the default options.
   *
   * @see #validateSchema(Object, ValidateSchemaOptions)
   */
  public ApiResponse<T> validateSchema(Object schema) {
    return validateSchema(schema, ValidateSchemaOptions.options());
  }

  /**
   * Validates what the server sent, including fields that the body type does not have. An empty or
   * unreadable body fails.
   *
   * @param schema a JSON Schema or an OpenAPI document, in any form that {@link
   *     SchemaValidator#validateSchema(Object, Object, ValidateSchemaOptions)} accepts
   * @param options the documented response, the shape and the mode
   * @return this response, with the result in {@link #validationResult()}
   * @throws ValidationException if the validation fails in {@link ValidationMode#THROW} mode
   */
  public ApiResponse<T> validateSchema(Object schema, ValidateSchemaOptions options) {
    var sentBody = rawBody == null ? MissingNode.getInstance() : rawBody;
    var result = new SchemaValidator().validateSchema(schema, sentBody, options);
    return new ApiResponse<>(status, body, rawBody, result);
  }

  /**
   * Returns the result of the validation that produced this response.
   *
   * @throws IllegalStateException if this response was not validated
   */
  public ValidationResult validationResult() {
    if (validationResult == null) {
      throw new IllegalStateException("Call validateSchema first and use the response it returns");
    }
    return validationResult;
  }

  @Override
  public String toString() {
    return "ApiResponse[status=" + status + ", body=" + body + "]";
  }
}
