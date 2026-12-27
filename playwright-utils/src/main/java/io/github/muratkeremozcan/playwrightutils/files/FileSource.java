package io.github.muratkeremozcan.playwrightutils.files;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Objects;

/** The bytes of one file, and the way every reader turns failures into its own exception. */
record FileSource(FileDetails file, byte[] bytes) {

  static final String BYTES = "<bytes>";
  static final String CONTENT = "<content>";

  /** Creates the exception of one format. */
  @FunctionalInterface
  interface Failure {
    FileReadException create(String path, String problem, Throwable cause);
  }

  /** Reads or parses something that may fail in any way a library chooses. */
  @FunctionalInterface
  interface Reading<T> {
    T run() throws IOException;
  }

  static FileSource of(Path path, String extension, Failure failure) {
    var file = details(path, extension);
    return new FileSource(file, attempt(file, failure, () -> Files.readAllBytes(path)));
  }

  static FileSource of(byte[] bytes, String extension) {
    Objects.requireNonNull(bytes, "bytes");
    return new FileSource(new FileDetails(BYTES, BYTES, extension), bytes);
  }

  static FileDetails details(Path path, String extension) {
    Objects.requireNonNull(path, "path");
    return new FileDetails(
        path.toString(),
        Objects.requireNonNullElse(path.getFileName(), path).toString(),
        extension);
  }

  static <T> T attempt(FileDetails file, Failure failure, Reading<T> reading) {
    try {
      return reading.run();
    } catch (FileReadException e) {
      throw e;
    } catch (NoSuchFileException e) {
      throw failure.create(file.path(), "the file does not exist", e);
    } catch (IOException | RuntimeException e) {
      throw failure.create(file.path(), describe(e), e);
    }
  }

  /**
   * Runs a reading that needs an optional library. The reading must be a lambda that calls another
   * class, so that the library loads inside this method.
   */
  static <T> T attemptWith(String library, FileDetails file, Failure failure, Reading<T> reading) {
    try {
      return attempt(file, failure, reading);
    } catch (NoClassDefFoundError e) {
      throw failure.create(
          file.path(), "a library is missing. Add " + library + " to your test dependencies", e);
    }
  }

  private static String describe(Exception e) {
    return e.getMessage() == null
        ? e.getClass().getSimpleName()
        : e.getClass().getSimpleName() + ": " + e.getMessage();
  }
}
