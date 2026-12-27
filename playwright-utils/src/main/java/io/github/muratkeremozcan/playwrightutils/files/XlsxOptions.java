package io.github.muratkeremozcan.playwrightutils.files;

import java.util.Optional;

/**
 * How to read an Excel file.
 *
 * @param sheetName the sheet to make active, or empty for the first one
 * @param parseHeaders whether the first row of each sheet holds the column names
 */
public record XlsxOptions(Optional<String> sheetName, boolean parseHeaders) {

  /** Starts with the first sheet active and headers in the first row. */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link XlsxOptions}. */
  public static final class Builder {

    private Optional<String> sheetName = Optional.empty();
    private boolean parseHeaders = true;

    private Builder() {}

    /** Sets the active sheet. The first sheet is used when none has this name. */
    public Builder sheetName(String value) {
      sheetName = Optional.of(value);
      return this;
    }

    /** Sets whether the first row holds the column names. Without them, keys are 1, 2, 3... */
    public Builder parseHeaders(boolean value) {
      parseHeaders = value;
      return this;
    }

    /** Returns the options. */
    public XlsxOptions build() {
      return new XlsxOptions(sheetName, parseHeaders);
    }
  }
}
