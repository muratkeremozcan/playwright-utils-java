package io.github.muratkeremozcan.playwrightutils.files;

/** Thrown when a file is missing, corrupt or otherwise unreadable. Each format has a subclass. */
public class FileReadException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String path;

  /** Creates the exception. The message names the format, the path and the problem. */
  protected FileReadException(String format, String path, String problem, Throwable cause) {
    super("Cannot read " + format + " file " + path + ": " + problem, cause);
    this.path = path;
  }

  /** Returns the path as given, or a placeholder when the source was bytes or text. */
  public String path() {
    return path;
  }
}
