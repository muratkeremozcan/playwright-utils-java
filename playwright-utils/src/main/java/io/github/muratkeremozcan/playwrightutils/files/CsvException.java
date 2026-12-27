package io.github.muratkeremozcan.playwrightutils.files;

/** Thrown when a CSV file cannot be read. */
public class CsvException extends FileReadException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public CsvException(String path, String problem, Throwable cause) {
    super("CSV", path, problem, cause);
  }
}
