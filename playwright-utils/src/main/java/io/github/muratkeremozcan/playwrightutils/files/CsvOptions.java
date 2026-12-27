package io.github.muratkeremozcan.playwrightutils.files;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * How to read a CSV file.
 *
 * @param delimiter the text between two fields, or empty to detect it
 * @param encoding the character set of a file or bytes
 * @param parseHeaders whether the first row holds the column names
 * @param trim whether to remove white space around headers and values
 */
public record CsvOptions(
    Optional<String> delimiter, Charset encoding, boolean parseHeaders, boolean trim) {

  /** Starts with a detected delimiter, UTF-8, headers in the first row and trimming. */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link CsvOptions}. */
  public static final class Builder {

    private Optional<String> delimiter = Optional.empty();
    private Charset encoding = StandardCharsets.UTF_8;
    private boolean parseHeaders = true;
    private boolean trim = true;

    private Builder() {}

    /** Sets the delimiter, which turns detection off. */
    public Builder delimiter(String value) {
      if (value.isEmpty()) {
        throw new IllegalArgumentException("The delimiter must not be empty");
      }
      delimiter = Optional.of(value);
      return this;
    }

    /** Sets the character set used to decode a file or bytes. */
    public Builder encoding(Charset value) {
      encoding = Objects.requireNonNull(value, "encoding");
      return this;
    }

    /** Sets whether the first row holds the column names. Without them, keys are 1, 2, 3... */
    public Builder parseHeaders(boolean value) {
      parseHeaders = value;
      return this;
    }

    /** Sets whether to remove white space around headers and values. */
    public Builder trim(boolean value) {
      trim = value;
      return this;
    }

    /** Returns the options. */
    public CsvOptions build() {
      return new CsvOptions(delimiter, encoding, parseHeaders, trim);
    }
  }
}
