package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.Locale;

/**
 * The documented response to validate against.
 *
 * @param path a documented or a concrete path, or null when the caller named none
 * @param method the HTTP method in any case, or null when the caller named none
 * @param status the HTTP status code
 */
record OpenApiOperation(String path, String method, int status) {

  /** Stands for a response that the caller did not name. */
  static final OpenApiOperation UNKNOWN = new OpenApiOperation(null, null, 0);

  /** Explains which inputs a lookup lacks. */
  void requireComplete() {
    var noPath = isBlank(path);
    var noMethod = isBlank(method);
    if (noPath && noMethod) {
      throw new OpenApiGapException("The OpenAPI lookup needs a path and a method");
    }
    if (noPath) {
      throw new OpenApiGapException("The OpenAPI lookup needs a path");
    }
    if (noMethod) {
      throw new OpenApiGapException("The OpenAPI lookup needs a method");
    }
  }

  /** OpenAPI writes methods as lower case fields. */
  String methodField() {
    return method.toLowerCase(Locale.ROOT);
  }

  String methodName() {
    return method.toUpperCase(Locale.ROOT);
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
