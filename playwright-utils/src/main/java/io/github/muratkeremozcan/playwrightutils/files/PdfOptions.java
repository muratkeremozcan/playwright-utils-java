package io.github.muratkeremozcan.playwrightutils.files;

/**
 * How to read a PDF file.
 *
 * @param maxPages the number of pages to take text from, counted from the first
 * @param mergePages whether to return the text as one line, without line and page breaks
 */
public record PdfOptions(int maxPages, boolean mergePages) {

  /** Starts with all pages, merged into one line of text. */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link PdfOptions}. */
  public static final class Builder {

    private static final int FEWEST_PAGES = 1;

    private int maxPages = Integer.MAX_VALUE;
    private boolean mergePages = true;

    private Builder() {}

    /** Limits the number of pages to take text from. */
    public Builder maxPages(int value) {
      if (value < FEWEST_PAGES) {
        throw new IllegalArgumentException("maxPages must be at least 1, but is " + value);
      }
      maxPages = value;
      return this;
    }

    /** Sets whether to return the text as one line. Otherwise line and page breaks stay. */
    public Builder mergePages(boolean value) {
      mergePages = value;
      return this;
    }

    /** Returns the options. */
    public PdfOptions build() {
      return new PdfOptions(maxPages, mergePages);
    }
  }
}
