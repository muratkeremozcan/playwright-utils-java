package io.github.muratkeremozcan.playwrightutils.files;

/** Thrown when a ZIP file cannot be read. */
public class ZipException extends FileReadException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public ZipException(String path, String problem, Throwable cause) {
    super("ZIP", path, problem, cause);
  }
}
