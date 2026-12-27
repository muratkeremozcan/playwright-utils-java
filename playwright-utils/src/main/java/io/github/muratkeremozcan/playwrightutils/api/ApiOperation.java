package io.github.muratkeremozcan.playwrightutils.api;

import java.lang.reflect.Type;
import java.util.Objects;
import java.util.Set;
import tools.jackson.core.type.TypeReference;

/**
 * Describes one API operation. A code generator can emit a method for each operation:
 *
 * <pre>{@code
 * static ApiOperation<Movie, NewMovie, Void> createMovie() {
 *   return new ApiOperation<>("POST", "/movies", Movie.class);
 * }
 * }</pre>
 *
 * <p>Use {@link Void} for a body or a query that the operation does not have.
 *
 * @param <R> the type of the response body
 * @param <B> the type of the request body
 * @param <Q> the type of the query, such as a record or a map
 * @param method GET, POST, PUT, PATCH, DELETE or HEAD
 * @param path the path with its variables filled in
 * @param responseType the type that the response body is read as
 */
public record ApiOperation<R, B, Q>(String method, String path, TypeReference<R> responseType) {

  private static final Set<String> METHODS =
      Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD");

  /**
   * Checks the parts of the operation.
   *
   * @throws IllegalArgumentException if the method is not supported
   */
  public ApiOperation {
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(responseType, "responseType");
    if (!METHODS.contains(Objects.requireNonNull(method, "method"))) {
      throw new IllegalArgumentException("Unsupported HTTP method: " + method);
    }
  }

  /**
   * Describes an operation whose response type is a plain class.
   *
   * @throws IllegalArgumentException if the method is not supported
   */
  public ApiOperation(String method, String path, Class<R> responseType) {
    this(method, path, referenceTo(responseType));
  }

  private static <T> TypeReference<T> referenceTo(Class<T> type) {
    Objects.requireNonNull(type, "responseType");
    return new TypeReference<>() {
      @Override
      public Type getType() {
        return type;
      }
    };
  }
}
