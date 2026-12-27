package io.github.muratkeremozcan.playwrightutils.schema;

/**
 * One rule that the body breaks.
 *
 * <p>Expected and actual values are plain Java values: {@code String}, {@code Boolean}, a {@code
 * Number}, {@code List}, {@code Map} or {@code null}. The actual value of a field that the body
 * lacks is the text {@code missing}.
 *
 * @param path JSON Pointer to the field, such as {@code /data/0/name}. It is {@code root} for the
 *     whole body, and {@code schema} when the validation could not run
 * @param message what is wrong
 * @param expected what the schema or the shape asks for, or {@code null} when validation could not
 *     run
 * @param actual what the body holds, or {@code null} when validation could not run
 */
public record ValidationErrorDetail(String path, String message, Object expected, Object actual) {}
