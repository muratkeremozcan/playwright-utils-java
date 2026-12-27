package io.github.muratkeremozcan.playwrightutils.files;

/** Thrown when an Excel file cannot be read. */
public class XlsxException extends FileReadException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public XlsxException(String path, String problem, Throwable cause) {
    super("Excel", path, problem, cause);
  }
}
