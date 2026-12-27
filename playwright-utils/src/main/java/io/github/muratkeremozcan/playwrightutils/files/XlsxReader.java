package io.github.muratkeremozcan.playwrightutils.files;

import java.nio.file.Path;

/** Reads Excel files. Needs {@code org.apache.poi:poi-ooxml} on the classpath. */
public final class XlsxReader {

  private static final String EXTENSION = "xlsx";
  private static final String LIBRARY = "org.apache.poi:poi-ooxml";

  private XlsxReader() {}

  /** Reads a file with the default options. */
  public static XlsxFile read(Path path) {
    return read(path, XlsxOptions.builder().build());
  }

  /** Reads a file. */
  public static XlsxFile read(Path path, XlsxOptions options) {
    return parse(FileSource.of(path, EXTENSION, XlsxException::new), options);
  }

  /** Reads bytes, such as a response body, with the default options. */
  public static XlsxFile read(byte[] bytes) {
    return read(bytes, XlsxOptions.builder().build());
  }

  /** Reads bytes, such as a response body. */
  public static XlsxFile read(byte[] bytes, XlsxOptions options) {
    return parse(FileSource.of(bytes, EXTENSION), options);
  }

  private static XlsxFile parse(FileSource source, XlsxOptions options) {
    return FileSource.attemptWith(
        LIBRARY, source.file(), XlsxException::new, () -> XlsxParsing.parse(source, options));
  }
}
