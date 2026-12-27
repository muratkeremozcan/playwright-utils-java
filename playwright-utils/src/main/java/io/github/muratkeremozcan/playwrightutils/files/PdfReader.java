package io.github.muratkeremozcan.playwrightutils.files;

import java.nio.file.Path;

/** Reads PDF files. Needs {@code org.apache.pdfbox:pdfbox} on the classpath. */
public final class PdfReader {

  private static final String EXTENSION = "pdf";
  private static final String LIBRARY = "org.apache.pdfbox:pdfbox";

  private PdfReader() {}

  /** Reads a file with the default options. */
  public static PdfFile read(Path path) {
    return read(path, PdfOptions.builder().build());
  }

  /** Reads a file. */
  public static PdfFile read(Path path, PdfOptions options) {
    return parse(FileSource.of(path, EXTENSION, PdfException::new), options);
  }

  /** Reads bytes, such as a response body, with the default options. */
  public static PdfFile read(byte[] bytes) {
    return read(bytes, PdfOptions.builder().build());
  }

  /** Reads bytes, such as a response body. */
  public static PdfFile read(byte[] bytes, PdfOptions options) {
    return parse(FileSource.of(bytes, EXTENSION), options);
  }

  private static PdfFile parse(FileSource source, PdfOptions options) {
    return FileSource.attemptWith(
        LIBRARY, source.file(), PdfException::new, () -> PdfParsing.parse(source, options));
  }
}
