package io.github.muratkeremozcan.playwrightutils.files;

/** Thrown when a PDF file cannot be read. */
public class PdfException extends FileReadException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public PdfException(String path, String problem, Throwable cause) {
    super("PDF", path, problem, cause);
  }
}
